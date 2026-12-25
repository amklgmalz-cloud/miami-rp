import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';

function sha256File(filePath) {
  const hash = crypto.createHash('sha256');
  hash.update(fs.readFileSync(filePath));
  return hash.digest('hex');
}

function escapeSqlString(value) {
  return `'${String(value).replace(/'/g, "''")}'`;
}

export function resolveSafeBackupPath(backupDir, filename) {
  const root = path.resolve(backupDir);
  const candidate = path.resolve(root, String(filename || ''));
  if (!candidate.startsWith(root + path.sep)) {
    throw new Error('Invalid backup path.');
  }
  return candidate;
}

/**
 * Creates an online, consistent SQLite snapshot using VACUUM INTO and writes a SHA-256 sidecar.
 */
export function createBackup(db, backupDir, label = 'manual') {
  fs.mkdirSync(backupDir, { recursive: true });
  const safeLabel = String(label || 'manual').replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 24) || 'manual';
  const stamp = new Date().toISOString().replace(/[:.]/g, '-');
  const filename = `miami_rp_${safeLabel}_${stamp}.db`;
  const backupPath = resolveSafeBackupPath(backupDir, filename);

  db.exec(`VACUUM INTO ${escapeSqlString(backupPath)};`);
  const sha256 = sha256File(backupPath);
  fs.writeFileSync(`${backupPath}.sha256`, `${sha256}  ${filename}\n`, 'utf8');
  const sizeBytes = fs.statSync(backupPath).size;

  return { filename, backupPath, sha256, sizeBytes, createdAt: new Date().toISOString() };
}

export function verifyBackup(backupPath) {
  if (!fs.existsSync(backupPath)) {
    return { ok: false, reason: 'Backup file does not exist.' };
  }
  const shaPath = `${backupPath}.sha256`;
  if (!fs.existsSync(shaPath)) {
    return { ok: false, reason: 'Missing SHA-256 checksum file.' };
  }

  const expected = fs.readFileSync(shaPath, 'utf8').trim().split(/\s+/)[0];
  const actual = sha256File(backupPath);
  if (expected.length !== 64 || !crypto.timingSafeEqual(Buffer.from(expected, 'hex'), Buffer.from(actual, 'hex'))) {
    return { ok: false, reason: 'SHA-256 checksum mismatch (backup may be corrupted or tampered).' };
  }

  const testDb = new DatabaseSync(backupPath, { readOnly: true });
  try {
    const check = testDb.prepare('PRAGMA integrity_check;').get();
    const ok = check && check.integrity_check === 'ok';
    return { ok, sha256: actual, integrity: check?.integrity_check || 'unknown' };
  } finally {
    testDb.close();
  }
}

export function listBackups(backupDir) {
  if (!fs.existsSync(backupDir)) return [];
  return fs.readdirSync(backupDir)
    .filter((f) => f.endsWith('.db'))
    .sort()
    .reverse()
    .map((filename) => {
      const full = path.join(backupDir, filename);
      const stat = fs.statSync(full);
      return {
        filename,
        sizeBytes: stat.size,
        hasChecksum: fs.existsSync(`${full}.sha256`),
        modifiedAt: stat.mtime.toISOString(),
      };
    });
}

export function restoreBackup(backupPath, targetDbPath) {
  const verification = verifyBackup(backupPath);
  if (!verification.ok) {
    throw new Error(`Refusing to restore invalid backup: ${verification.reason || verification.integrity}`);
  }

  fs.mkdirSync(path.dirname(targetDbPath), { recursive: true });
  let safetyCopyPath = null;
  if (fs.existsSync(targetDbPath)) {
    safetyCopyPath = `${targetDbPath}.pre-restore.bak`;
    fs.copyFileSync(targetDbPath, safetyCopyPath);
  }

  for (const suffix of ['-wal', '-shm']) {
    const sidecar = `${targetDbPath}${suffix}`;
    if (fs.existsSync(sidecar)) fs.unlinkSync(sidecar);
  }

  fs.copyFileSync(backupPath, targetDbPath);
  return { restored: true, targetDbPath, safetyCopyPath, sha256: verification.sha256 };
}
