import { loadConfig } from '../Core/config.js';
import { openDatabase } from '../Database/db.js';
import { createAuthService } from '../Authentication/authService.js';

const username = process.env.OWNER_USERNAME || '';
const email = process.env.OWNER_EMAIL || '';
const password = process.env.OWNER_PASSWORD || '';

if (!username || !email || !password) {
  console.error('Set OWNER_USERNAME, OWNER_EMAIL, and OWNER_PASSWORD env vars before running this script.');
  console.error('Example: OWNER_USERNAME=Boss OWNER_EMAIL=boss@example.com OWNER_PASSWORD=... node ops/create-owner.js');
  process.exit(1);
}

const config = loadConfig();
const db = openDatabase(config.dbPath);
const auth = createAuthService(db, config);

try {
  const existing = db.prepare('SELECT id, username FROM users WHERE LOWER(username) = LOWER(?)').get(username);
  if (existing) {
    db.prepare('UPDATE users SET admin_role_id = 1, updated_at = ? WHERE id = ?').run(new Date().toISOString(), existing.id);
    console.log(JSON.stringify({ ok: true, promotedExisting: true, userId: existing.id, username: existing.username }));
  } else {
    const reg = auth.register({ username, email, password, ip: '127.0.0.1', deviceLabel: 'ops-bootstrap' });
    db.prepare('UPDATE users SET admin_role_id = 1, updated_at = ? WHERE id = ?').run(new Date().toISOString(), reg.user.id);
    console.log(JSON.stringify({ ok: true, createdOwner: true, userId: reg.user.id, username: reg.user.username }));
  }
} finally {
  db.close();
}
