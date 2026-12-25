import {
  generateSessionToken,
  hashPassword,
  isValidEmail,
  isValidUsername,
  sanitizeText,
  sha256Hex,
  verifyPassword,
} from '../Security/crypto.js';

export class AuthError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

export function createAuthService(db, config) {
  function recordLoginAttempt({ userId = null, username, ip = null, device = null, succeeded, reason = null }) {
    db.prepare(
      'INSERT INTO login_history (user_id, username_attempted, ip_address, device_label, succeeded, failure_reason, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)',
    ).run(userId, sanitizeText(username, 64), ip, device, succeeded ? 1 : 0, reason, new Date().toISOString());
  }

  function createSession(userId, { device = null, ip = null } = {}) {
    const token = generateSessionToken();
    const tokenHash = sha256Hex(token);
    const now = new Date();
    const expiresAt = new Date(now.getTime() + config.sessionTtlMs).toISOString();
    db.prepare(
      'INSERT INTO sessions (token_hash, user_id, device_label, ip_address, expires_at, created_at) VALUES (?, ?, ?, ?, ?, ?)',
    ).run(tokenHash, userId, sanitizeText(device, 80) || null, ip, expiresAt, now.toISOString());
    return { token, expiresAt };
  }

  function register({ username, email, password, device = null, ip = null }) {
    const cleanUser = sanitizeText(username, 24);
    const cleanEmail = sanitizeText(email, 120).toLowerCase();
    if (!isValidUsername(cleanUser)) {
      throw new AuthError('Username must be 3-24 alphanumeric characters or underscores.', 400);
    }
    if (!isValidEmail(cleanEmail)) {
      throw new AuthError('A valid email address is required.', 400);
    }
    if (typeof password !== 'string' || password.length < 8) {
      throw new AuthError('Password must be at least 8 characters.', 400);
    }
    const existing = db.prepare('SELECT id FROM users WHERE username = ? OR email = ?').get(cleanUser, cleanEmail);
    if (existing) {
      throw new AuthError('Username or email already exists.', 409);
    }
    const { salt, hash } = hashPassword(password);
    const now = new Date().toISOString();
    const res = db.prepare(
      'INSERT INTO users (username, email, password_hash, password_salt, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)',
    ).run(cleanUser, cleanEmail, hash, salt, now, now);
    const userId = Number(res.lastInsertRowid);
    const session = createSession(userId, { device, ip });
    return {
      user: { id: userId, username: cleanUser, email: cleanEmail, adminRoleId: null },
      ...session,
    };
  }

  function login({ username, password, device = null, ip = null }) {
    const cleanUser = sanitizeText(username, 120);
    const user = db.prepare('SELECT * FROM users WHERE username = ? OR email = ?').get(cleanUser, cleanUser.toLowerCase());
    if (!user) {
      recordLoginAttempt({ username: cleanUser, ip, device, succeeded: false, reason: 'user_not_found' });
      throw new AuthError('Invalid username or password.', 401);
    }

    const activeBan = db.prepare(
      "SELECT reason, expires_at FROM bans WHERE user_id = ? AND is_active = 1 AND (expires_at IS NULL OR expires_at > ?) LIMIT 1",
    ).get(user.id, new Date().toISOString());
    if (activeBan) {
      recordLoginAttempt({ userId: user.id, username: cleanUser, ip, device, succeeded: false, reason: 'banned' });
      throw new AuthError(`Account is banned: ${activeBan.reason}`, 403);
    }

    if (user.locked_until && user.locked_until > new Date().toISOString()) {
      recordLoginAttempt({ userId: user.id, username: cleanUser, ip, device, succeeded: false, reason: 'locked' });
      throw new AuthError('Account temporarily locked due to repeated failed attempts.', 423);
    }

    if (!verifyPassword(password, user.password_salt, user.password_hash)) {
      const attempts = Number(user.failed_login_attempts || 0) + 1;
      const lockedUntil = attempts >= config.maxLoginAttempts
        ? new Date(Date.now() + config.lockoutMs).toISOString()
        : null;
      db.prepare('UPDATE users SET failed_login_attempts = ?, locked_until = ?, updated_at = ? WHERE id = ?')
        .run(attempts, lockedUntil, new Date().toISOString(), user.id);
      recordLoginAttempt({ userId: user.id, username: cleanUser, ip, device, succeeded: false, reason: 'bad_password' });
      throw new AuthError('Invalid username or password.', 401);
    }

    const now = new Date().toISOString();
    db.prepare('UPDATE users SET failed_login_attempts = 0, locked_until = NULL, last_login_at = ?, updated_at = ? WHERE id = ?')
      .run(now, now, user.id);
    recordLoginAttempt({ userId: user.id, username: cleanUser, ip, device, succeeded: true });
    const session = createSession(user.id, { device, ip });
    return {
      user: { id: user.id, username: user.username, email: user.email, adminRoleId: user.admin_role_id },
      ...session,
    };
  }

  function verifySession(rawToken) {
    if (!rawToken) return null;
    const tokenHash = sha256Hex(rawToken);
    const row = db.prepare(`
      SELECT s.token_hash, s.user_id, s.expires_at, s.revoked_at, u.username, u.email, u.admin_role_id
      FROM sessions s JOIN users u ON u.id = s.user_id
      WHERE s.token_hash = ?
    `).get(tokenHash);
    if (!row || row.revoked_at || row.expires_at <= new Date().toISOString()) return null;
    return {
      tokenHash: row.token_hash,
      userId: row.user_id,
      username: row.username,
      email: row.email,
      adminRoleId: row.admin_role_id,
    };
  }

  function logout(rawToken) {
    if (!rawToken) return false;
    const res = db.prepare('UPDATE sessions SET revoked_at = ? WHERE token_hash = ? AND revoked_at IS NULL')
      .run(new Date().toISOString(), sha256Hex(rawToken));
    return res.changes > 0;
  }

  return { register, login, verifySession, logout };
}
