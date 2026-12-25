import test from 'node:test';
import assert from 'node:assert/strict';
import { createMiamiRpServer } from '../SERVER/index.js';
import { hashPassword, verifyPassword } from '../SERVER/Security/crypto.js';
import { runMigrations } from '../DATABASE/Migrations/migrate.js';

test('scrypt password hashing and verification work reliably', () => {
  const { salt, hash } = hashPassword('StrongPass!2026');
  assert.equal(verifyPassword('StrongPass!2026', salt, hash), true);
  assert.equal(verifyPassword('WrongPass', salt, hash), false);
  assert.notEqual(salt.length, 0);
  assert.equal(hash.length, 128);
});

test('database migrations and seeds are idempotent and populate reference tables', () => {
  const { db } = createMiamiRpServer({ dbPath: ':memory:' });
  // Re-running migrations must succeed without duplicating seed data
  runMigrations(db);
  const roles = db.prepare('SELECT COUNT(*) AS c FROM admin_roles').get().c;
  const jobs = db.prepare('SELECT COUNT(*) AS c FROM jobs').get().c;
  const factions = db.prepare('SELECT COUNT(*) AS c FROM factions').get().c;
  const items = db.prepare('SELECT COUNT(*) AS c FROM inventory_items').get().c;
  assert.equal(roles, 6);
  assert.equal(jobs, 10);
  assert.equal(factions, 3);
  assert.ok(items >= 6);
  db.close();
});

test('auth registration, duplicate rejection, login, lockout, and logout', () => {
  const { db, services } = createMiamiRpServer({ dbPath: ':memory:', maxLoginAttempts: 3 });
  const reg = services.auth.register({ username: 'Miami_Dev', email: 'dev@miamirp.local', password: 'Password123!' });
  assert.ok(reg.token);
  assert.throws(() => {
    services.auth.register({ username: 'Miami_Dev', email: 'other@miamirp.local', password: 'Password123!' });
  }, /already exists/);

  assert.equal(services.auth.verifySession(reg.token)?.username, 'Miami_Dev');
  assert.equal(services.auth.logout(reg.token), true);
  assert.equal(services.auth.verifySession(reg.token), null);

  for (let i = 0; i < 3; i++) {
    assert.throws(() => services.auth.login({ username: 'Miami_Dev', password: 'wrong' }), /Invalid/);
  }
  assert.throws(() => services.auth.login({ username: 'Miami_Dev', password: 'Password123!' }), /locked/);
  db.close();
});

test('character creation enforces uniqueness and economy prevents double-spend & overdraft', () => {
  const { db, services } = createMiamiRpServer({ dbPath: ':memory:' });
  const u1 = services.auth.register({ username: 'PlayerOne', email: 'p1@miamirp.local', password: 'Password123!' });
  const u2 = services.auth.register({ username: 'PlayerTwo', email: 'p2@miamirp.local', password: 'Password123!' });

  const c1 = services.characters.createCharacter(u1.user.id, { firstName: 'Alex', lastName: 'Mercer', gender: 'male' });
  const c2 = services.characters.createCharacter(u2.user.id, { firstName: 'Sara', lastName: 'Lopez', gender: 'female' });
  assert.equal(c1.cash, 1500);
  assert.equal(c1.bank_balance, 5000);
  assert.throws(() => {
    services.characters.createCharacter(u2.user.id, { firstName: 'Alex', lastName: 'Mercer', gender: 'male' });
  }, /already taken/);

  const dep1 = services.economy.deposit(u1.user.id, { characterId: c1.id, amount: 500, idempotencyKey: 'dep-001' });
  const depDup = services.economy.deposit(u1.user.id, { characterId: c1.id, amount: 500, idempotencyKey: 'dep-001' });
  assert.equal(dep1.duplicate, false);
  assert.equal(dep1.cash, 1000);
  assert.equal(dep1.bankBalance, 5500);
  assert.equal(depDup.duplicate, true);

  assert.throws(() => {
    services.economy.withdraw(u1.user.id, { characterId: c1.id, amount: 999999 });
  }, /Insufficient bank balance/);

  const tx = services.economy.transferBank(u1.user.id, { fromCharacterId: c1.id, toCharacterId: c2.id, amount: 1500, idempotencyKey: 'tx-001' });
  assert.equal(tx.senderBankBalance, 4000);
  assert.equal(tx.receiverBankBalance, 6500);
  db.close();
});

test('admin RBAC blocks unauthorized users and owner ban revokes target session', () => {
  const { db, services } = createMiamiRpServer({ dbPath: ':memory:' });
  const owner = services.auth.register({ username: 'OwnerUser', email: 'owner@miamirp.local', password: 'Password123!' });
  const target = services.auth.register({ username: 'TargetUser', email: 'target@miamirp.local', password: 'Password123!' });

  assert.throws(() => {
    services.admin.banUser(target.user.id, { targetUserId: owner.user.id, reason: 'Bypass attempt' });
  }, /Missing required admin permission/);

  db.prepare('UPDATE users SET admin_role_id = 1 WHERE id = ?').run(owner.user.id);
  const ban = services.admin.banUser(owner.user.id, { targetUserId: target.user.id, reason: 'Rule violation' });
  assert.ok(ban.banId > 0);
  assert.equal(services.auth.verifySession(target.token), null);
  assert.throws(() => services.auth.login({ username: 'TargetUser', password: 'Password123!' }), /banned/);
  assert.equal(services.admin.listLogs(owner.user.id).length, 1);
  db.close();
});

test('HTTP API endpoints respond accurately end-to-end', async () => {
  const { server, db } = createMiamiRpServer({ dbPath: ':memory:' });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;
  try {
    const health = await (await fetch(`${base}/api/health`)).json();
    assert.equal(health.ok, true);
    assert.equal(health.service, 'miami-rp-server');

    const regRes = await fetch(`${base}/api/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: 'HttpUser', email: 'http@miamirp.local', password: 'Password123!' }),
    });
    assert.equal(regRes.status, 201);
    const { token } = await regRes.json();

    const charRes = await fetch(`${base}/api/characters`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
      body: JSON.stringify({ firstName: 'Marco', lastName: 'Silva', gender: 'male' }),
    });
    assert.equal(charRes.status, 201);
    const { character } = await charRes.json();
    assert.equal(character.full_name, 'Marco_Silva');

    const unauth = await fetch(`${base}/api/characters`);
    assert.equal(unauth.status, 401);
  } finally {
    server.close();
    db.close();
  }
});
