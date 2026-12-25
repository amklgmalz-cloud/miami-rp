import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DB_ROOT = path.resolve(__dirname, '..');

/**
 * Applies all SQL schema files and seed files in lexical order.
 * Idempotent: tracks executed schema filenames in schema_migrations.
 */
export function runMigrations(db) {
  db.exec('PRAGMA foreign_keys = ON;');
  db.exec('CREATE TABLE IF NOT EXISTS schema_migrations (version TEXT PRIMARY KEY, applied_at TEXT NOT NULL);');

  const schemasDir = path.join(DB_ROOT, 'Schemas');
  const schemaFiles = fs.readdirSync(schemasDir).filter((f) => f.endsWith('.sql')).sort();

  const appliedRows = db.prepare('SELECT version FROM schema_migrations').all();
  const appliedSet = new Set(appliedRows.map((r) => r.version));

  const insertMigration = db.prepare('INSERT INTO schema_migrations (version, applied_at) VALUES (?, ?)');
  for (const file of schemaFiles) {
    if (appliedSet.has(file)) continue;
    const sql = fs.readFileSync(path.join(schemasDir, file), 'utf8');
    db.exec('BEGIN;');
    try {
      db.exec(sql);
      insertMigration.run(file, new Date().toISOString());
      db.exec('COMMIT;');
    } catch (err) {
      db.exec('ROLLBACK;');
      throw new Error(`Migration ${file} failed: ${err.message}`);
    }
  }

  const seedsDir = path.join(DB_ROOT, 'Seeds');
  const seedFiles = fs.readdirSync(seedsDir).filter((f) => f.endsWith('.sql')).sort();
  for (const file of seedFiles) {
    const sql = fs.readFileSync(path.join(seedsDir, file), 'utf8');
    db.exec(sql);
  }
}
