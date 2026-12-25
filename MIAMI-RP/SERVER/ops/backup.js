import path from 'node:path';
import { loadConfig } from '../Core/config.js';
import { openDatabase } from '../Database/db.js';
import { createBackup, verifyBackup } from '../Database/backupService.js';

const config = loadConfig();
const backupDir = process.env.BACKUP_DIR || path.join(path.dirname(config.dbPath), 'backups');
const label = process.argv[2] || 'scheduled';

const db = openDatabase(config.dbPath);
try {
  const created = createBackup(db, backupDir, label);
  const check = verifyBackup(created.backupPath);
  if (!check.ok) {
    console.error('Backup verification failed:', check);
    process.exitCode = 1;
  } else {
    console.log(JSON.stringify({ ok: true, ...created, integrity: check.integrity }, null, 2));
  }
} finally {
  db.close();
}
