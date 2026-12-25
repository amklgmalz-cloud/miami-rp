import path from 'node:path';
import { loadConfig } from '../Core/config.js';
import { resolveSafeBackupPath, restoreBackup } from '../Database/backupService.js';

const filename = process.argv[2];
if (!filename) {
  console.error('Usage: node ops/restore.js <backup_filename.db>');
  process.exit(1);
}

const config = loadConfig();
const backupDir = process.env.BACKUP_DIR || path.join(path.dirname(config.dbPath), 'backups');
const backupPath = resolveSafeBackupPath(backupDir, filename);

const result = restoreBackup(backupPath, config.dbPath);
console.log(JSON.stringify({ ok: true, ...result }, null, 2));
