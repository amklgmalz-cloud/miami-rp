import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createMiamiRpServer } from '../SERVER/index.js';
import { openDatabase } from '../SERVER/Database/db.js';
import {
  createBackup,
  verifyBackup,
  restoreBackup,
  listBackups,
  resolveSafeBackupPath,
} from '../SERVER/Database/backupService.js';

test('online backup, integrity check, tamper detection, path traversal guard, and restore work end-to-end', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'miami-rp-p5-'));
  const dbPath = path.join(tmpDir, 'live.db');
  const backupDir = path.join(tmpDir, 'backups');

  try {
    let ctx = createMiamiRpServer({ dbPath });
    const reg = ctx.services.auth.register({ username: 'backup_hero', email: 'bh@miami.rp', password: 'StrongPassword1!' });
    const ch = ctx.services.characters.createCharacter(reg.user.id, { firstName: 'Omar', lastName: 'Nasser', gender: 'male' });
    ctx.db.prepare('UPDATE characters SET cash = 9999 WHERE id = ?').run(ch.id);

    const snap = createBackup(ctx.db, backupDir, 'test');
    assert.ok(snap.sizeBytes > 0);
    assert.equal(verifyBackup(snap.backupPath).ok, true);
    assert.equal(listBackups(backupDir).length, 1);

    // Path traversal must be blocked.
    assert.throws(() => resolveSafeBackupPath(backupDir, '../../etc/passwd'), /Invalid backup path/);

    // Mutate live DB after backup.
    ctx.db.prepare('UPDATE characters SET cash = 1 WHERE id = ?').run(ch.id);
    assert.equal(ctx.db.prepare('SELECT cash FROM characters WHERE id = ?').get(ch.id).cash, 1);
    ctx.db.close();

    // Restore must bring cash back to 9999 and leave a safety copy.
    const restored = restoreBackup(snap.backupPath, dbPath);
    assert.equal(restored.restored, true);
    assert.ok(fs.existsSync(restored.safetyCopyPath));

    const reopened = openDatabase(dbPath);
    assert.equal(reopened.prepare('SELECT cash FROM characters WHERE id = ?').get(ch.id).cash, 9999);
    reopened.close();

    // Tampered backup must fail verification and be refused by restoreBackup.
    const badFile = path.join(backupDir, 'corrupt.db');
    fs.copyFileSync(snap.backupPath, badFile);
    fs.copyFileSync(`${snap.backupPath}.sha256`, `${badFile}.sha256`);
    fs.appendFileSync(badFile, 'tampered');
    assert.equal(verifyBackup(badFile).ok, false);
    assert.throws(() => restoreBackup(badFile, dbPath), /Refusing to restore invalid backup/);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('server resists SQL injection, oversized payloads, cross-user access, auth bursts, and handles concurrent reads', async () => {
  const ctx = createMiamiRpServer({ dbPath: ':memory:' });
  const owner = ctx.services.auth.register({ username: 'sec_owner', email: 'so@miami.rp', password: 'StrongPassword1!' });
  ctx.db.prepare('UPDATE users SET admin_role_id = 1 WHERE id = ?').run(owner.user.id);
  const victim = ctx.services.auth.register({ username: 'sec_victim', email: 'sv@miami.rp', password: 'StrongPassword1!' });
  const attacker = ctx.services.auth.register({ username: 'sec_atk', email: 'sa@miami.rp', password: 'StrongPassword1!' });
  const victimChar = ctx.services.characters.createCharacter(victim.user.id, { firstName: 'Karim', lastName: 'Haddad', gender: 'male' });

  await new Promise((resolve) => ctx.server.listen(0, '127.0.0.1', resolve));
  const baseUrl = `http://127.0.0.1:${ctx.server.address().port}`;

  try {
    // 1. SQL injection probes must fail safely without corrupting tables.
    const sqliLogin = await fetch(`${baseUrl}/api/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: "' OR 1=1 --", password: 'x' }),
    });
    assert.equal(sqliLogin.status, 401);

    const sqliProps = await fetch(`${baseUrl}/api/properties?district=${encodeURIComponent("downtown' OR '1'='1")}`);
    assert.equal(sqliProps.status, 200);
    const propsData = await sqliProps.json();
    assert.equal(propsData.properties.length, 0);

    const sqliPlayers = await fetch(`${baseUrl}/api/admin/players?q=${encodeURIComponent("'; DROP TABLE users; --")}`, {
      headers: { Authorization: `Bearer ${owner.token}` },
    });
    assert.equal(sqliPlayers.status, 200);
    assert.ok(ctx.db.prepare('SELECT COUNT(*) AS c FROM users').get().c >= 3);

    // 2. Cross-user access to private character inventory must be rejected.
    const stealInv = await fetch(`${baseUrl}/api/inventory?characterId=${victimChar.id}`, {
      headers: { Authorization: `Bearer ${attacker.token}` },
    });
    assert.equal(stealInv.status, 404);

    // 3. Oversized payload (> 64KB) must return 413.
    const hugeBody = JSON.stringify({ category: 'bug', details: 'A'.repeat(70 * 1024) });
    const bigRes = await fetch(`${baseUrl}/api/reports`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${attacker.token}` },
      body: hugeBody,
    });
    assert.equal(bigRes.status, 413);

    // 4. Light concurrent read load (25 parallel requests).
    const endpoints = ['/api/health', '/api/properties', '/api/shop/items', '/api/factions', '/api/announcements'];
    const requests = Array.from({ length: 25 }, (_, i) => fetch(`${baseUrl}${endpoints[i % endpoints.length]}`));
    const responses = await Promise.all(requests);
    assert.equal(responses.every((r) => r.status === 200), true);

    // 5. Auth rate limiter triggers 429 on burst.
    let saw429 = false;
    for (let i = 0; i < 35; i += 1) {
      const r = await fetch(`${baseUrl}/api/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: 'nobody_here', password: 'wrong' }),
      });
      if (r.status === 429) {
        saw429 = true;
        break;
      }
    }
    assert.equal(saw429, true);
  } finally {
    ctx.server.close();
    ctx.db.close();
  }
});
