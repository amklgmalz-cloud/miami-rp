import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const SERVER_ROOT = path.resolve(__dirname, '..');

export function loadConfig(overrides = {}) {
  const env = process.env;
  return {
    nodeEnv: overrides.nodeEnv || env.NODE_ENV || 'development',
    host: overrides.host || env.HOST || '0.0.0.0',
    port: Number(overrides.port ?? env.PORT ?? 8080),
    dbPath: overrides.dbPath || env.DB_PATH || path.join(SERVER_ROOT, 'data', 'miami_rp.db'),
    sessionTtlMs: Number(overrides.sessionTtlHours ?? env.SESSION_TTL_HOURS ?? 24) * 60 * 60 * 1000,
    maxLoginAttempts: Number(overrides.maxLoginAttempts ?? env.MAX_LOGIN_ATTEMPTS ?? 5),
    lockoutMs: Number(overrides.lockoutMinutes ?? env.LOCKOUT_MINUTES ?? 15) * 60 * 1000,
    protocolVersion: 1,
    serverName: 'MIAMI RP',
  };
}
