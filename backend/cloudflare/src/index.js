/**
 * Miami RP (ميامي ار بي) — Cloudflare Workers + D1 Backend (ZERO R2 / NO Bank Card Needed!)
 * Supports:
 * - Free GitHub Releases / direct HTTPS download links for unlimited 2GB APKs & GTA mod packs
 * - Built-in browser-side SHA-256 & byte size auto-calculator right inside /admin
 * - Optional direct upload into D1 (files up to 2 MB) with HTTP Range streaming
 * - Optional R2 bucket support if ever added later
 * - PBKDF2 admin password hashing + SHA-256 session tokens stored in D1
 */

import { GITOPS_RELEASE } from './releaseBundle.js';

const SESSION_TTL_MS = 12 * 60 * 60 * 1000;
const PBKDF2_ITERATIONS = 100000;
const D1_MAX_DIRECT_UPLOAD_BYTES = 2 * 1024 * 1024; // 2 MB
const D1_CHUNK_SIZE = 256 * 1024; // 256 KB per D1 row

const DEFAULT_BRANDING = {
  serverName: GITOPS_RELEASE.branding.serverName || 'ميامي ار بي',
  serverHost: GITOPS_RELEASE.branding.serverHost || '127.0.0.1',
  serverPort: GITOPS_RELEASE.branding.serverPort || 8080,
  logoUrl: GITOPS_RELEASE.branding.logoUrl || null,
  splashBgUrl: GITOPS_RELEASE.branding.splashBgUrl || null,
  homeBgUrl: GITOPS_RELEASE.branding.homeBgUrl || null,
  discordUrl: GITOPS_RELEASE.branding.discordUrl || 'https://discord.gg/pQWK9BeSw',
  websiteUrl: GITOPS_RELEASE.branding.websiteUrl || 'https://discord.gg/pQWK9BeSw',
  supportUrl: GITOPS_RELEASE.branding.supportUrl || 'https://discord.gg/pQWK9BeSw',
  latestManifestVersion: GITOPS_RELEASE.version.version || '1.0.2-mandatory',
};

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'X-Content-Type-Options': 'nosniff',
      'Referrer-Policy': 'same-origin',
      ...extraHeaders,
    },
  });
}

function bytesToHex(bytes) {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

function hexToBytes(hex) {
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

function bytesToBase64(bytes) {
  let binary = '';
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize));
  }
  return btoa(binary);
}

function base64ToBytes(b64) {
  const binary = atob(b64);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

function timingSafeEqualHex(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

async function sha256Hex(buffer) {
  const digest = await crypto.subtle.digest('SHA-256', buffer);
  return bytesToHex(new Uint8Array(digest));
}

async function pbkdf2Hex(password, saltHex, iterations = PBKDF2_ITERATIONS) {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey('raw', enc.encode(password), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits(
    { name: 'PBKDF2', salt: hexToBytes(saltHex), iterations, hash: 'SHA-256' },
    key,
    256,
  );
  return bytesToHex(new Uint8Array(bits));
}

function isSafeHttpsUrl(url) {
  if (!url) return false;
  return typeof url === 'string' && /^https:\/\//i.test(url.trim());
}

function isValidSha256(hash) {
  return typeof hash === 'string' && /^[a-f0-9]{64}$/i.test(hash.trim());
}

function normalizeSafePath(raw) {
  if (typeof raw !== 'string' || !raw.trim()) throw new Error('Empty path rejected');
  if (raw.includes('\0')) throw new Error('Null byte rejected');
  const clean = raw.replace(/\\/g, '/').replace(/^\/+/, '');
  const segments = clean.split('/');
  if (segments.some((s) => s === '..' || s === '.' || s.trim() === '')) {
    throw new Error('Invalid path segment rejected');
  }
  return clean;
}

function getBaseUrl(request, env) {
  if (env.PUBLIC_BASE_URL && env.PUBLIC_BASE_URL.trim().length > 0) {
    return env.PUBLIC_BASE_URL.trim().replace(/\/$/, '');
  }
  const u = new URL(request.url);
  return `${u.protocol}//${u.host}`;
}

function hasDb(env) {
  return Boolean(env && env.DB && typeof env.DB.prepare === 'function');
}

function hasR2(env) {
  return Boolean(env && env.GAME_FILES && typeof env.GAME_FILES.get === 'function');
}

// Auto-initializes and migrates D1 schema + applies GITOPS_RELEASE on first request after every deploy.
let schemaReady = false;
let gitopsSynced = false;
let lastSchemaError = null;
let lastGitopsError = null;

async function ensureGitopsReleaseApplied(env) {
  if (!hasDb(env) || gitopsSynced) return;
  lastGitopsError = null;
  try {
    const current = await env.DB.prepare('SELECT release_id FROM gitops_state WHERE id = 1').first();
    if (current && current.release_id === GITOPS_RELEASE.releaseId) {
      gitopsSynced = true;
      return;
    }

    const nowIso = new Date().toISOString();
    const b = GITOPS_RELEASE.branding;
    const v = GITOPS_RELEASE.version;

    await env.DB.prepare(`
      INSERT INTO branding (id, server_name, server_host, server_port, logo_url, splash_bg_url, home_bg_url, discord_url, website_url, support_url, latest_version)
      VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        server_name = excluded.server_name,
        server_host = excluded.server_host,
        server_port = excluded.server_port,
        logo_url = excluded.logo_url,
        splash_bg_url = excluded.splash_bg_url,
        home_bg_url = excluded.home_bg_url,
        discord_url = excluded.discord_url,
        website_url = excluded.website_url,
        support_url = excluded.support_url,
        latest_version = excluded.latest_version
    `).bind(
      b.serverName,
      b.serverHost,
      b.serverPort,
      b.logoUrl || null,
      b.splashBgUrl || null,
      b.homeBgUrl || null,
      b.discordUrl,
      b.websiteUrl,
      b.supportUrl,
      v.version,
    ).run();

    await env.DB.prepare(`
      INSERT INTO versions (version, release_type, title_ar, title_en, notes_ar, notes_en, min_app_version, released_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(version) DO UPDATE SET
        release_type = excluded.release_type,
        title_ar = excluded.title_ar,
        title_en = excluded.title_en,
        notes_ar = excluded.notes_ar,
        notes_en = excluded.notes_en,
        min_app_version = excluded.min_app_version,
        released_at = excluded.released_at
    `).bind(
      v.version,
      v.releaseType,
      v.titleAr,
      v.titleEn,
      v.notesAr,
      v.notesEn,
      v.minAppVersion || '1.0.0',
      nowIso,
    ).run();

    if (GITOPS_RELEASE.replaceManifestFiles) {
      await env.DB.prepare('DELETE FROM d1_file_chunks').run();
      const hasGitopsApk = (GITOPS_RELEASE.externalLinks || []).some((l) => l.fileType === 'APK');
      if (hasGitopsApk) {
        await env.DB.prepare('DELETE FROM manifest_files').run();
      } else {
        await env.DB.prepare(
          "DELETE FROM manifest_files WHERE NOT (file_type = 'APK' AND storage_mode = 'EXTERNAL')",
        ).run();
      }
    }

    for (const f of (GITOPS_RELEASE.bundledFiles || [])) {
      await env.DB.prepare('DELETE FROM d1_file_chunks WHERE path = ?').bind(f.path).run();
      for (let i = 0; i < f.chunks.length; i++) {
        await env.DB.prepare(
          'INSERT INTO d1_file_chunks (path, chunk_index, data_base64) VALUES (?, ?, ?)',
        ).bind(f.path, i, f.chunks[i]).run();
      }
      await env.DB.prepare(`
        INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, external_url, storage_mode, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, NULL, 'D1', ?)
        ON CONFLICT(path) DO UPDATE SET
          sha256 = excluded.sha256,
          size_bytes = excluded.size_bytes,
          file_type = excluded.file_type,
          required = excluded.required,
          version_tag = excluded.version_tag,
          external_url = NULL,
          storage_mode = 'D1',
          updated_at = excluded.updated_at
      `).bind(f.path, f.sha256, f.sizeBytes, f.fileType, f.required ? 1 : 0, v.version, nowIso).run();
    }

    for (const link of (GITOPS_RELEASE.externalLinks || [])) {
      await env.DB.prepare(`
        INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, external_url, storage_mode, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, 'EXTERNAL', ?)
        ON CONFLICT(path) DO UPDATE SET
          sha256 = excluded.sha256,
          size_bytes = excluded.size_bytes,
          file_type = excluded.file_type,
          required = excluded.required,
          version_tag = excluded.version_tag,
          external_url = excluded.external_url,
          storage_mode = 'EXTERNAL',
          updated_at = excluded.updated_at
      `).bind(link.path, link.sha256, link.sizeBytes, link.fileType, link.required ? 1 : 0, v.version, link.externalUrl, nowIso).run();
    }

    for (const n of (GITOPS_RELEASE.news || [])) {
      await env.DB.prepare(`
        INSERT INTO news (id, title_ar, title_en, body_ar, body_en, category, image_url, pinned, published_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(id) DO UPDATE SET
          title_ar = excluded.title_ar,
          title_en = excluded.title_en,
          body_ar = excluded.body_ar,
          body_en = excluded.body_en,
          category = excluded.category,
          image_url = excluded.image_url,
          pinned = excluded.pinned,
          published_at = excluded.published_at
      `).bind(
        n.id,
        n.titleAr,
        n.titleEn,
        n.bodyAr,
        n.bodyEn,
        n.category,
        n.imageUrl || null,
        n.pinned ? 1 : 0,
        n.publishedAt || nowIso.slice(0, 10),
      ).run();
    }

    await env.DB.prepare(`
      INSERT INTO gitops_state (id, release_id, applied_at)
      VALUES (1, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        release_id = excluded.release_id,
        applied_at = excluded.applied_at
    `).bind(GITOPS_RELEASE.releaseId, nowIso).run();

    gitopsSynced = true;
  } catch (e) {
    lastGitopsError = String(e?.message || e);
  }
}

async function ensureSchemaUpgraded(env) {
  if (!hasDb(env)) return;
  if (!schemaReady) {
    lastSchemaError = null;
    const ddlStatements = [
      'CREATE TABLE IF NOT EXISTS admin_auth (id INTEGER PRIMARY KEY CHECK (id = 1), salt_hex TEXT NOT NULL, password_hash_hex TEXT NOT NULL, iterations INTEGER NOT NULL DEFAULT 100000, created_at TEXT NOT NULL)',
      'CREATE TABLE IF NOT EXISTS admin_sessions (token_hash TEXT PRIMARY KEY, expires_at INTEGER NOT NULL, created_at TEXT NOT NULL)',
      'CREATE TABLE IF NOT EXISTS branding (id INTEGER PRIMARY KEY CHECK (id = 1), server_name TEXT NOT NULL, server_host TEXT NOT NULL, server_port INTEGER NOT NULL, logo_url TEXT, splash_bg_url TEXT, home_bg_url TEXT, discord_url TEXT NOT NULL, website_url TEXT NOT NULL, support_url TEXT NOT NULL, latest_version TEXT NOT NULL)',
      "CREATE TABLE IF NOT EXISTS versions (version TEXT PRIMARY KEY, release_type TEXT NOT NULL, title_ar TEXT NOT NULL, title_en TEXT NOT NULL, notes_ar TEXT NOT NULL, notes_en TEXT NOT NULL, min_app_version TEXT NOT NULL DEFAULT '1.0.0', released_at TEXT NOT NULL)",
      "CREATE TABLE IF NOT EXISTS manifest_files (path TEXT PRIMARY KEY, sha256 TEXT NOT NULL, size_bytes INTEGER NOT NULL, file_type TEXT NOT NULL DEFAULT 'DATA', required INTEGER NOT NULL DEFAULT 1, version_tag TEXT NOT NULL, external_url TEXT, storage_mode TEXT NOT NULL DEFAULT 'EXTERNAL', updated_at TEXT NOT NULL)",
      'CREATE TABLE IF NOT EXISTS d1_file_chunks (path TEXT NOT NULL, chunk_index INTEGER NOT NULL, data_base64 TEXT NOT NULL, PRIMARY KEY (path, chunk_index))',
      'CREATE TABLE IF NOT EXISTS news (id TEXT PRIMARY KEY, title_ar TEXT NOT NULL, title_en TEXT NOT NULL, body_ar TEXT NOT NULL, body_en TEXT NOT NULL, category TEXT NOT NULL, image_url TEXT, pinned INTEGER NOT NULL DEFAULT 0, published_at TEXT NOT NULL)',
      'CREATE TABLE IF NOT EXISTS telemetry (id INTEGER PRIMARY KEY AUTOINCREMENT, event_type TEXT NOT NULL, manifest_version TEXT NOT NULL, file_path TEXT, error_detail TEXT, app_version TEXT, created_at TEXT NOT NULL)',
      'CREATE TABLE IF NOT EXISTS gitops_state (id INTEGER PRIMARY KEY CHECK (id = 1), release_id TEXT NOT NULL, applied_at TEXT NOT NULL)',
      "CREATE TABLE IF NOT EXISTS server_host_state (id INTEGER PRIMARY KEY CHECK (id = 1), online INTEGER NOT NULL DEFAULT 1, max_players INTEGER NOT NULL DEFAULT 50, motd TEXT NOT NULL DEFAULT 'مرحبا بك في ميامي ار بي', updated_at TEXT NOT NULL)",
      'CREATE TABLE IF NOT EXISTS active_players (player_id TEXT PRIMARY KEY, name TEXT NOT NULL, x REAL NOT NULL DEFAULT 0, y REAL NOT NULL DEFAULT 0, z REAL NOT NULL DEFAULT 18, yaw REAL NOT NULL DEFAULT 0, shirt INTEGER NOT NULL DEFAULT 0, hat INTEGER NOT NULL DEFAULT 0, car_index INTEGER NOT NULL DEFAULT -1, last_seen INTEGER NOT NULL)',
      'CREATE TABLE IF NOT EXISTS server_chat (id INTEGER PRIMARY KEY AUTOINCREMENT, player_id TEXT NOT NULL, name TEXT NOT NULL, text TEXT NOT NULL, created_at TEXT NOT NULL)',
    ];
    let allCreated = true;
    for (const sql of ddlStatements) {
      try {
        await env.DB.prepare(sql).run();
      } catch (e) {
        allCreated = false;
        lastSchemaError = String(e?.message || e);
      }
    }
    try {
      await env.DB.prepare('ALTER TABLE manifest_files ADD COLUMN external_url TEXT').run();
    } catch (_) {}
    try {
      await env.DB.prepare("ALTER TABLE manifest_files ADD COLUMN storage_mode TEXT NOT NULL DEFAULT 'EXTERNAL'").run();
    } catch (_) {}
    try {
      await env.DB.prepare('ALTER TABLE active_players ADD COLUMN hat INTEGER NOT NULL DEFAULT 0').run();
    } catch (_) {}
    try {
      await env.DB.prepare(
        'INSERT OR IGNORE INTO branding (id, server_name, server_host, server_port, logo_url, splash_bg_url, home_bg_url, discord_url, website_url, support_url, latest_version) VALUES (?, ?, ?, ?, NULL, NULL, NULL, ?, ?, ?, ?)',
      ).bind(
        1,
        DEFAULT_BRANDING.serverName,
        DEFAULT_BRANDING.serverHost,
        DEFAULT_BRANDING.serverPort,
        DEFAULT_BRANDING.discordUrl,
        DEFAULT_BRANDING.websiteUrl,
        DEFAULT_BRANDING.supportUrl,
        DEFAULT_BRANDING.latestManifestVersion,
      ).run();
    } catch (e) {
      allCreated = false;
      lastSchemaError = String(e?.message || e);
    }
    try {
      await env.DB.prepare(
        "INSERT OR IGNORE INTO server_host_state (id, online, max_players, motd, updated_at) VALUES (1, 1, 50, 'مرحبا بك في ميامي ار بي', ?)",
      ).bind(new Date().toISOString()).run();
    } catch (_) {}
    if (allCreated) schemaReady = true;
  }
  await ensureGitopsReleaseApplied(env);
}

const PLAYER_TTL_MS = 25000;
const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, PUT, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, Authorization',
};

async function getHostSnapshot(env) {
  const now = Date.now();
  await env.DB.prepare('DELETE FROM active_players WHERE last_seen < ?').bind(now - PLAYER_TTL_MS).run();
  const state = await env.DB.prepare('SELECT online, max_players, motd, updated_at FROM server_host_state WHERE id = 1').first();
  const playersRes = await env.DB.prepare(
    'SELECT player_id, name, x, y, z, yaw, shirt, hat, car_index, last_seen FROM active_players ORDER BY last_seen DESC LIMIT 50',
  ).all();
  const list = playersRes.results || [];
  const online = state ? Boolean(state.online) : true;
  const maxPlayers = Math.min(50, Math.max(1, Number(state?.max_players || 50)));
  const motd = String(state?.motd || 'مرحبا بك في ميامي ار بي');
  return {
    online,
    maxPlayers,
    motd,
    players: online ? list.length : 0,
    list: online ? list : [],
    updatedAt: state?.updated_at || new Date().toISOString(),
  };
}

function sanitizePlayerName(raw) {
  const s = String(raw || '').trim().slice(0, 24);
  return s || 'Player';
}

function sanitizePlayerId(raw) {
  const s = String(raw || '').replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 48);
  return s;
}

function sanitizeChatText(raw) {
  return String(raw || '').replace(/[\r\n\t]+/g, ' ').trim().slice(0, 120);
}

async function isAdminConfigured(env) {
  if (env.ADMIN_PASSWORD && env.ADMIN_PASSWORD.trim().length > 0) return true;
  if (!hasDb(env)) return false;
  const row = await env.DB.prepare('SELECT id FROM admin_auth WHERE id = 1').first();
  return Boolean(row);
}

async function verifyAdminPassword(candidate, env) {
  if (typeof candidate !== 'string' || !candidate) return false;
  if (env.ADMIN_PASSWORD && env.ADMIN_PASSWORD.trim().length > 0) {
    const enc = new TextEncoder();
    const a = await sha256Hex(enc.encode(candidate));
    const b = await sha256Hex(enc.encode(env.ADMIN_PASSWORD));
    return timingSafeEqualHex(a, b);
  }
  if (!hasDb(env)) return false;
  const row = await env.DB.prepare(
    'SELECT salt_hex, password_hash_hex, iterations FROM admin_auth WHERE id = 1',
  ).first();
  if (!row) return false;
  const hash = await pbkdf2Hex(candidate, row.salt_hex, row.iterations || PBKDF2_ITERATIONS);
  return timingSafeEqualHex(hash, row.password_hash_hex);
}

async function createSession(env) {
  const tokenBytes = crypto.getRandomValues(new Uint8Array(32));
  const token = bytesToHex(tokenBytes);
  const tokenHash = await sha256Hex(new TextEncoder().encode(token));
  const expiresAt = Date.now() + SESSION_TTL_MS;
  await env.DB.prepare('DELETE FROM admin_sessions WHERE expires_at < ?').bind(Date.now()).run();
  await env.DB.prepare(
    'INSERT INTO admin_sessions (token_hash, expires_at, created_at) VALUES (?, ?, ?)',
  ).bind(tokenHash, expiresAt, new Date().toISOString()).run();
  return token;
}

async function requireAdmin(request, env) {
  if (!hasDb(env)) return null;
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return null;
  const token = auth.slice(7).trim();
  if (!token) return null;
  const tokenHash = await sha256Hex(new TextEncoder().encode(token));
  const row = await env.DB.prepare(
    'SELECT expires_at FROM admin_sessions WHERE token_hash = ?',
  ).bind(tokenHash).first();
  if (!row || row.expires_at < Date.now()) {
    if (row) {
      await env.DB.prepare('DELETE FROM admin_sessions WHERE token_hash = ?').bind(tokenHash).run();
    }
    return null;
  }
  return tokenHash;
}

async function signManifestIfConfigured(payloadStr, env) {
  if (!env.MANIFEST_PRIVATE_KEY_JWK) return null;
  try {
    const jwk = JSON.parse(env.MANIFEST_PRIVATE_KEY_JWK);
    const privKey = await crypto.subtle.importKey(
      'jwk',
      jwk,
      { name: 'ECDSA', namedCurve: 'P-256' },
      false,
      ['sign'],
    );
    const sig = await crypto.subtle.sign(
      { name: 'ECDSA', hash: 'SHA-256' },
      privKey,
      new TextEncoder().encode(payloadStr),
    );
    return btoa(String.fromCharCode(...new Uint8Array(sig)));
  } catch (_) {
    return null;
  }
}

async function storeFileInD1(env, relPath, arrayBuffer) {
  const bytes = new Uint8Array(arrayBuffer);
  await env.DB.prepare('DELETE FROM d1_file_chunks WHERE path = ?').bind(relPath).run();
  let chunkIndex = 0;
  for (let offset = 0; offset < bytes.length; offset += D1_CHUNK_SIZE) {
    const slice = bytes.subarray(offset, Math.min(offset + D1_CHUNK_SIZE, bytes.length));
    await env.DB.prepare(
      'INSERT INTO d1_file_chunks (path, chunk_index, data_base64) VALUES (?, ?, ?)',
    ).bind(relPath, chunkIndex, bytesToBase64(slice)).run();
    chunkIndex++;
  }
}

async function readFileFromD1(env, relPath) {
  const res = await env.DB.prepare(
    'SELECT data_base64 FROM d1_file_chunks WHERE path = ? ORDER BY chunk_index ASC',
  ).bind(relPath).all();
  const rows = res.results || [];
  if (rows.length === 0) return null;
  const arrays = rows.map((r) => base64ToBytes(r.data_base64));
  const totalLen = arrays.reduce((s, a) => s + a.length, 0);
  const full = new Uint8Array(totalLen);
  let pos = 0;
  for (const a of arrays) {
    full.set(a, pos);
    pos += a.length;
  }
  return full;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;
    const method = request.method;

    try {
      await ensureSchemaUpgraded(env);

      // ---------- Root ----------
      if (method === 'GET' && path === '/') {
        return json({ ok: true, service: 'miami-rp' });
      }

      // ---------- Admin HTML UI ----------
      if (method === 'GET' && path === '/admin') {
        return new Response(ADMIN_HTML, {
          headers: {
            'Content-Type': 'text/html; charset=utf-8',
            'X-Content-Type-Options': 'nosniff',
            'Referrer-Policy': 'same-origin',
          },
        });
      }

      // ---------- Health ----------
      if (method === 'GET' && path === '/api/v1/health') {
        return json({
          ok: true,
          service: 'miami-rp-launcher-api',
          dbConnected: hasDb(env),
          schemaReady,
          schemaError: lastSchemaError,
          gitopsSynced,
          gitopsError: lastGitopsError,
          activeReleaseId: GITOPS_RELEASE.releaseId,
          releaseVersion: GITOPS_RELEASE.version.version,
          gameVersionCode: GITOPS_RELEASE.gameUpdate?.version || 24,
          r2Connected: hasR2(env),
          storageMode: hasR2(env) ? 'R2+LINKS' : 'GITHUB_LINKS+D1',
          server: `${DEFAULT_BRANDING.serverHost}:${DEFAULT_BRANDING.serverPort}`,
        });
      }

      // ---------- Godot Game Forced-Update Endpoint (MyLife-v16 UPDATE_URL) ----------
      if (method === 'OPTIONS' && path === '/api/v1/game-update') {
        return new Response(null, {
          status: 204,
          headers: {
            'Access-Control-Allow-Origin': '*',
            'Access-Control-Allow-Methods': 'GET, OPTIONS',
            'Access-Control-Allow-Headers': 'Content-Type',
          },
        });
      }
      if (method === 'GET' && path === '/api/v1/game-update') {
        const gu = GITOPS_RELEASE.gameUpdate || { version: 22, link: '', webUrl: '', releaseType: 'mandatory', notes: '' };
        let link = isSafeHttpsUrl(gu.link) ? gu.link.trim() : '';
        const webUrl = isSafeHttpsUrl(gu.webUrl) ? gu.webUrl.trim() : '';
        if (!link && hasDb(env)) {
          const apkRow = await env.DB.prepare(
            "SELECT external_url FROM manifest_files WHERE file_type = 'APK' AND external_url IS NOT NULL ORDER BY updated_at DESC LIMIT 1",
          ).first();
          if (apkRow && isSafeHttpsUrl(apkRow.external_url)) {
            link = apkRow.external_url.trim();
          }
        }
        return json(
          {
            version: Number(gu.version || 16),
            link,
            webUrl,
            releaseType: gu.releaseType || 'mandatory',
            notes: gu.notes || '',
          },
          200,
          { 'Access-Control-Allow-Origin': '*' },
        );
      }

      // ---------- Public LauncherAPI v1 ----------
      if (method === 'GET' && path === '/api/v1/branding') {
        if (!hasDb(env)) return json(DEFAULT_BRANDING);
        const row = await env.DB.prepare('SELECT * FROM branding WHERE id = 1').first();
        return json({
          serverName: row?.server_name || DEFAULT_BRANDING.serverName,
          serverHost: row?.server_host || DEFAULT_BRANDING.serverHost,
          serverPort: row?.server_port || DEFAULT_BRANDING.serverPort,
          logoUrl: row?.logo_url || null,
          splashBgUrl: row?.splash_bg_url || null,
          homeBgUrl: row?.home_bg_url || null,
          discordUrl: row?.discord_url || DEFAULT_BRANDING.discordUrl,
          websiteUrl: row?.website_url || DEFAULT_BRANDING.websiteUrl,
          supportUrl: row?.support_url || DEFAULT_BRANDING.supportUrl,
          latestManifestVersion: row?.latest_version || DEFAULT_BRANDING.latestManifestVersion,
        });
      }

      if (method === 'OPTIONS' && path.startsWith('/api/v1/server/')) {
        return new Response(null, { status: 204, headers: CORS_HEADERS });
      }

      if (method === 'GET' && path === '/api/v1/server/status') {
        let brand = DEFAULT_BRANDING;
        let snap = { online: true, maxPlayers: 50, players: 0, motd: 'مرحبا بك في ميامي ار بي', updatedAt: new Date().toISOString() };
        if (hasDb(env)) {
          const row = await env.DB.prepare('SELECT server_name, server_host, server_port FROM branding WHERE id = 1').first();
          if (row) {
            brand = { serverName: row.server_name, serverHost: row.server_host, serverPort: row.server_port };
          }
          snap = await getHostSnapshot(env);
        }
        return json(
          {
            online: snap.online,
            serverName: brand.serverName,
            host: brand.serverHost,
            port: brand.serverPort,
            players: snap.players,
            maxPlayers: snap.maxPlayers,
            motd: snap.motd,
            gamemode: `MyLife v24 • ${snap.online ? 'ONLINE' : 'OFFLINE'}`,
            pingMs: 1,
            updatedAt: snap.updatedAt,
          },
          200,
          CORS_HEADERS,
        );
      }

      if (method === 'POST' && (path === '/api/v1/server/join' || path === '/api/v1/server/heartbeat')) {
        if (!hasDb(env)) {
          return json({ ok: false, error: 'DB_UNAVAILABLE', message: 'قاعدة البيانات غير متصلة' }, 503, CORS_HEADERS);
        }
        const body = await request.json().catch(() => ({}));
        const playerId = sanitizePlayerId(body.playerId);
        if (!playerId) {
          return json({ ok: false, error: 'INVALID_PLAYER_ID', message: 'معرّف اللاعب غير صالح' }, 400, CORS_HEADERS);
        }
        const snap = await getHostSnapshot(env);
        if (!snap.online) {
          return json(
            {
              ok: false,
              online: false,
              error: 'HOST_OFFLINE',
              players: 0,
              maxPlayers: snap.maxPlayers,
              message: 'الهوست مغلق الآن — انتظر تشغيل السيرفر من الإدارة',
            },
            403,
            CORS_HEADERS,
          );
        }
        const alreadyIn = snap.list.some((p) => p.player_id === playerId);
        if (!alreadyIn && snap.players >= snap.maxPlayers) {
          return json(
            {
              ok: false,
              online: true,
              error: 'SERVER_FULL',
              players: snap.players,
              maxPlayers: snap.maxPlayers,
              message: `السيرفر ممتلئ (${snap.players}/${snap.maxPlayers})`,
            },
            409,
            CORS_HEADERS,
          );
        }
        const name = sanitizePlayerName(body.name);
        const x = Number.isFinite(Number(body.x)) ? Number(body.x) : 0;
        const y = Number.isFinite(Number(body.y)) ? Math.max(-5, Math.min(80, Number(body.y))) : 0;
        const z = Number.isFinite(Number(body.z)) ? Number(body.z) : 18;
        const yaw = Number.isFinite(Number(body.yaw)) ? Number(body.yaw) : 0;
        const shirt = Math.max(0, Math.min(20, Math.trunc(Number(body.shirt || 0))));
        const hat = Math.max(0, Math.min(10, Math.trunc(Number(body.hat || 0))));
        const carIndex = Math.max(-1, Math.min(10, Math.trunc(Number(body.carIndex ?? -1))));
        const now = Date.now();
        await env.DB.prepare(`
          INSERT INTO active_players (player_id, name, x, y, z, yaw, shirt, hat, car_index, last_seen)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          ON CONFLICT(player_id) DO UPDATE SET
            name = excluded.name,
            x = excluded.x,
            y = excluded.y,
            z = excluded.z,
            yaw = excluded.yaw,
            shirt = excluded.shirt,
            hat = excluded.hat,
            car_index = excluded.car_index,
            last_seen = excluded.last_seen
        `).bind(playerId, name, x, y, z, yaw, shirt, hat, carIndex, now).run();

        const updated = await getHostSnapshot(env);
        const others = updated.list
          .filter((p) => p.player_id !== playerId)
          .map((p) => ({
            playerId: p.player_id,
            name: p.name,
            x: p.x,
            y: p.y,
            z: p.z,
            yaw: p.yaw,
            shirt: p.shirt,
            hat: Number(p.hat || 0),
            carIndex: p.car_index,
          }));

        return json(
          {
            ok: true,
            online: true,
            players: updated.players,
            maxPlayers: updated.maxPlayers,
            motd: updated.motd,
            others,
          },
          200,
          CORS_HEADERS,
        );
      }

      if (method === 'POST' && path === '/api/v1/server/leave') {
        if (!hasDb(env)) return json({ ok: true }, 200, CORS_HEADERS);
        const body = await request.json().catch(() => ({}));
        const playerId = sanitizePlayerId(body.playerId);
        if (playerId) {
          await env.DB.prepare('DELETE FROM active_players WHERE player_id = ?').bind(playerId).run();
        }
        const updated = await getHostSnapshot(env);
        return json({ ok: true, players: updated.players, maxPlayers: updated.maxPlayers }, 200, CORS_HEADERS);
      }

      if (method === 'GET' && path === '/api/v1/server/chat') {
        if (!hasDb(env)) return json({ ok: true, messages: [] }, 200, CORS_HEADERS);
        const res = await env.DB.prepare(
          'SELECT id, player_id, name, text, created_at FROM server_chat ORDER BY id DESC LIMIT 40',
        ).all();
        const messages = (res.results || []).reverse().map((m) => ({
          id: m.id,
          playerId: m.player_id,
          name: m.name,
          text: m.text,
          createdAt: m.created_at,
        }));
        return json({ ok: true, messages }, 200, CORS_HEADERS);
      }

      if (method === 'POST' && path === '/api/v1/server/chat') {
        if (!hasDb(env)) {
          return json({ ok: false, error: 'DB_UNAVAILABLE' }, 503, CORS_HEADERS);
        }
        const snap = await getHostSnapshot(env);
        if (!snap.online) {
          return json({ ok: false, error: 'HOST_OFFLINE', message: 'الهوست مغلق الآن' }, 403, CORS_HEADERS);
        }
        const body = await request.json().catch(() => ({}));
        const playerId = sanitizePlayerId(body.playerId) || 'guest';
        const name = sanitizePlayerName(body.name);
        const text = sanitizeChatText(body.text);
        if (!text) {
          return json({ ok: false, error: 'EMPTY_MESSAGE', message: 'اكتب رسالة أولًا' }, 400, CORS_HEADERS);
        }
        const createdAt = new Date().toISOString();
        await env.DB.prepare(
          'INSERT INTO server_chat (player_id, name, text, created_at) VALUES (?, ?, ?, ?)',
        ).bind(playerId, name, text, createdAt).run();
        // Retain latest 40 messages only
        await env.DB.prepare(
          'DELETE FROM server_chat WHERE id NOT IN (SELECT id FROM server_chat ORDER BY id DESC LIMIT 40)',
        ).run();
        const res = await env.DB.prepare(
          'SELECT id, player_id, name, text, created_at FROM server_chat ORDER BY id DESC LIMIT 40',
        ).all();
        const messages = (res.results || []).reverse().map((m) => ({
          id: m.id,
          playerId: m.player_id,
          name: m.name,
          text: m.text,
          createdAt: m.created_at,
        }));
        return json({ ok: true, messages }, 200, CORS_HEADERS);
      }

      if (method === 'GET' && path === '/api/v1/manifest') {
        if (!hasDb(env)) {
          return json({
            version: '1.0.0',
            minAppVersion: '1.0.0',
            releaseType: 'optional',
            titleAr: 'ميامي ار بي',
            titleEn: 'Miami RP',
            notesAr: 'الخادم جاهز. اربط قاعدة بيانات D1 لنشر التحديثات.',
            notesEn: 'Backend is live. Bind D1 (DB) to publish updates.',
            totalSizeBytes: 0,
            releasedAt: new Date().toISOString(),
            files: [],
            signature: null,
            publicKey: null,
          });
        }
        const brand = await env.DB.prepare('SELECT latest_version FROM branding WHERE id = 1').first();
        const latestVer = brand?.latest_version || '1.0.0';
        const verRow = (await env.DB.prepare('SELECT * FROM versions WHERE version = ?').bind(latestVer).first()) ||
          (await env.DB.prepare('SELECT * FROM versions ORDER BY released_at DESC LIMIT 1').first());
        const filesRes = await env.DB.prepare('SELECT * FROM manifest_files ORDER BY path ASC').all();
        const baseUrl = getBaseUrl(request, env);

        const files = (filesRes.results || []).map((f) => ({
          path: f.path,
          sha256: f.sha256,
          sizeBytes: f.size_bytes,
          url: (f.external_url && isSafeHttpsUrl(f.external_url))
            ? f.external_url
            : `${baseUrl}/api/v1/files/${f.path.split('/').map(encodeURIComponent).join('/')}`,
          fileType: f.file_type,
          required: Boolean(f.required),
        }));
        const totalSizeBytes = files.reduce((sum, f) => sum + Number(f.sizeBytes || 0), 0);

        const payload = {
          version: verRow?.version || latestVer,
          minAppVersion: verRow?.min_app_version || '1.0.0',
          releaseType: verRow?.release_type || 'optional',
          titleAr: verRow?.title_ar || 'تحديث جديد',
          titleEn: verRow?.title_en || 'New Update',
          notesAr: verRow?.notes_ar || '',
          notesEn: verRow?.notes_en || '',
          totalSizeBytes,
          releasedAt: verRow?.released_at || new Date().toISOString(),
          files,
        };
        const signature = await signManifestIfConfigured(JSON.stringify(payload), env);
        return json({ ...payload, signature, publicKey: env.MANIFEST_PUBLIC_KEY_PEM || null });
      }

      if (method === 'GET' && path === '/api/v1/news') {
        if (!hasDb(env)) return json([]);
        const res = await env.DB.prepare('SELECT * FROM news ORDER BY pinned DESC, published_at DESC').all();
        return json(
          (res.results || []).map((r) => ({
            id: r.id,
            titleAr: r.title_ar,
            titleEn: r.title_en,
            bodyAr: r.body_ar,
            bodyEn: r.body_en,
            category: r.category,
            imageUrl: r.image_url,
            publishedAt: r.published_at,
            pinned: Boolean(r.pinned),
          })),
        );
      }

      if (method === 'GET' && path === '/api/v1/versions') {
        if (!hasDb(env)) return json([]);
        const res = await env.DB.prepare('SELECT * FROM versions ORDER BY released_at DESC').all();
        const totalRow = await env.DB.prepare('SELECT COALESCE(SUM(size_bytes), 0) AS total FROM manifest_files').first();
        const totalBytes = totalRow?.total || 0;
        return json(
          (res.results || []).map((v) => ({
            version: v.version,
            releaseType: v.release_type,
            notesAr: v.notes_ar,
            notesEn: v.notes_en,
            totalSizeBytes: totalBytes,
            releasedAt: v.released_at,
          })),
        );
      }

      // Serves files from R2 (if bound) OR from D1 chunks (no bank card needed!)
      if (method === 'GET' && path.startsWith('/api/v1/files/')) {
        const rawRel = decodeURIComponent(path.slice('/api/v1/files/'.length));
        const key = normalizeSafePath(rawRel);
        const rangeHeader = request.headers.get('Range');

        if (hasDb(env)) {
          const meta = await env.DB.prepare(
            'SELECT external_url FROM manifest_files WHERE path = ?',
          ).bind(key).first();
          if (meta && meta.external_url && isSafeHttpsUrl(meta.external_url)) {
            return Response.redirect(meta.external_url, 302);
          }
        }

        if (hasR2(env)) {
          if (rangeHeader) {
            const match = /bytes=(\d+)-(\d*)/.exec(rangeHeader);
            if (!match) return new Response(null, { status: 416 });
            const offset = Number(match[1]);
            const end = match[2] ? Number(match[2]) : undefined;
            const length = end !== undefined ? end - offset + 1 : undefined;
            const obj = await env.GAME_FILES.get(key, {
              range: length !== undefined ? { offset, length } : { offset },
            });
            if (obj) {
              const realEnd = end !== undefined ? Math.min(end, obj.size - 1) : obj.size - 1;
              return new Response(obj.body, {
                status: 206,
                headers: {
                  'Content-Type': 'application/octet-stream',
                  'Accept-Ranges': 'bytes',
                  'Content-Range': `bytes ${offset}-${realEnd}/${obj.size}`,
                  'X-Content-Type-Options': 'nosniff',
                },
              });
            }
          } else {
            const obj = await env.GAME_FILES.get(key);
            if (obj) {
              return new Response(obj.body, {
                headers: {
                  'Content-Type': 'application/octet-stream',
                  'Accept-Ranges': 'bytes',
                  'Content-Length': String(obj.size),
                  'X-Content-Type-Options': 'nosniff',
                },
              });
            }
          }
        }

        // D1 fallback streaming with Range support (no R2 needed!)
        if (hasDb(env)) {
          const data = await readFileFromD1(env, key);
          if (data) {
            if (rangeHeader) {
              const match = /bytes=(\d+)-(\d*)/.exec(rangeHeader);
              if (!match) return new Response(null, { status: 416 });
              const start = Number(match[1]);
              const end = match[2] ? Math.min(Number(match[2]), data.length - 1) : data.length - 1;
              if (start >= data.length || start > end) return new Response(null, { status: 416 });
              const slice = data.subarray(start, end + 1);
              return new Response(slice, {
                status: 206,
                headers: {
                  'Content-Type': 'application/octet-stream',
                  'Accept-Ranges': 'bytes',
                  'Content-Range': `bytes ${start}-${end}/${data.length}`,
                  'Content-Length': String(slice.length),
                  'X-Content-Type-Options': 'nosniff',
                },
              });
            }
            return new Response(data, {
              headers: {
                'Content-Type': 'application/octet-stream',
                'Accept-Ranges': 'bytes',
                'Content-Length': String(data.length),
                'X-Content-Type-Options': 'nosniff',
              },
            });
          }
        }

        return json({ error: 'File not found' }, 404);
      }

      if (method === 'POST' && path === '/api/v1/telemetry/download') {
        if (!hasDb(env)) return json({ ok: true, persisted: false });
        const body = await request.json().catch(() => ({}));
        const allowed = ['download_complete', 'download_failed', 'rollback', 'repair_complete'];
        if (!allowed.includes(body.eventType)) return json({ error: 'Invalid eventType' }, 400);
        await env.DB.prepare(
          'INSERT INTO telemetry (event_type, manifest_version, file_path, error_detail, app_version, created_at) VALUES (?, ?, ?, ?, ?, ?)',
        ).bind(
          body.eventType,
          String(body.manifestVersion || ''),
          body.filePath ? String(body.filePath).slice(0, 260) : null,
          body.errorDetail ? String(body.errorDetail).slice(0, 400) : null,
          String(body.appVersion || ''),
          new Date().toISOString(),
        ).run();
        return json({ ok: true });
      }

      // ---------- Admin Auth ----------
      if (method === 'GET' && path === '/api/admin/auth/status') {
        return json({
          configured: await isAdminConfigured(env),
          dbConnected: hasDb(env),
          schemaReady,
          schemaError: lastSchemaError,
          r2Connected: hasR2(env),
        });
      }

      if (method === 'POST' && path === '/api/admin/auth/bootstrap') {
        if (!hasDb(env)) return json({ error: 'اربط قاعدة بيانات D1 باسم DB أولًا' }, 503);
        if (await isAdminConfigured(env)) return json({ error: 'Admin password already configured' }, 403);
        const body = await request.json().catch(() => ({}));
        const password = String(body.password || '');
        if (password.length < 8) return json({ error: 'كلمة المرور يجب أن تكون 8 أحرف على الأقل' }, 400);
        const saltHex = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
        const hashHex = await pbkdf2Hex(password, saltHex, PBKDF2_ITERATIONS);
        await env.DB.prepare(
          'INSERT INTO admin_auth (id, salt_hex, password_hash_hex, iterations, created_at) VALUES (1, ?, ?, ?, ?)',
        ).bind(saltHex, hashHex, PBKDF2_ITERATIONS, new Date().toISOString()).run();
        return json({ token: await createSession(env) });
      }

      if (method === 'POST' && path === '/api/admin/auth/login') {
        if (!hasDb(env)) return json({ error: 'اربط قاعدة بيانات D1 باسم DB أولًا' }, 503);
        const body = await request.json().catch(() => ({}));
        const ok = await verifyAdminPassword(String(body.password || ''), env);
        if (!ok) return json({ error: 'كلمة المرور غير صحيحة' }, 401);
        return json({ token: await createSession(env) });
      }

      if (method === 'POST' && path === '/api/admin/auth/logout') {
        const tokenHash = await requireAdmin(request, env);
        if (tokenHash && hasDb(env)) {
          await env.DB.prepare('DELETE FROM admin_sessions WHERE token_hash = ?').bind(tokenHash).run();
        }
        return json({ ok: true });
      }

      // ---------- Protected Admin Routes ----------
      if (path.startsWith('/api/admin/')) {
        if (!hasDb(env)) return json({ error: 'D1 database binding (DB) is required' }, 503);
        const session = await requireAdmin(request, env);
        if (!session) return json({ error: 'Unauthorized' }, 401);

        if (method === 'PUT' && path === '/api/admin/branding') {
          const b = await request.json().catch(() => ({}));
          for (const field of ['logoUrl', 'splashBgUrl', 'homeBgUrl', 'discordUrl', 'websiteUrl', 'supportUrl']) {
            if (b[field] && !isSafeHttpsUrl(b[field])) {
              return json({ error: `يجب استخدام رابط HTTPS آمن في ${field}` }, 400);
            }
          }
          await env.DB.prepare(`
            UPDATE branding SET
              server_name = ?, server_host = ?, server_port = ?,
              logo_url = ?, splash_bg_url = ?, home_bg_url = ?,
              discord_url = ?, website_url = ?, support_url = ?, latest_version = ?
            WHERE id = 1
          `).bind(
            String(b.serverName || DEFAULT_BRANDING.serverName).slice(0, 60),
            String(b.serverHost || DEFAULT_BRANDING.serverHost).slice(0, 120),
            Math.min(65535, Math.max(1, Number(b.serverPort || DEFAULT_BRANDING.serverPort))),
            b.logoUrl || null,
            b.splashBgUrl || null,
            b.homeBgUrl || null,
            String(b.discordUrl || DEFAULT_BRANDING.discordUrl),
            String(b.websiteUrl || DEFAULT_BRANDING.websiteUrl),
            String(b.supportUrl || DEFAULT_BRANDING.supportUrl),
            String(b.latestManifestVersion || '1.0.0').slice(0, 32),
          ).run();
          return json({ ok: true });
        }

        if (method === 'POST' && path === '/api/admin/versions') {
          const v = await request.json().catch(() => ({}));
          const version = String(v.version || '').trim();
          if (!version) return json({ error: 'Version is required' }, 400);
          const releaseType = ['mandatory', 'optional', 'urgent'].includes(v.releaseType) ? v.releaseType : 'optional';
          await env.DB.prepare(`
            INSERT INTO versions (version, release_type, title_ar, title_en, notes_ar, notes_en, min_app_version, released_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(version) DO UPDATE SET
              release_type = excluded.release_type,
              title_ar = excluded.title_ar,
              title_en = excluded.title_en,
              notes_ar = excluded.notes_ar,
              notes_en = excluded.notes_en,
              min_app_version = excluded.min_app_version,
              released_at = excluded.released_at
          `).bind(
            version,
            releaseType,
            String(v.titleAr || 'تحديث جديد'),
            String(v.titleEn || 'New Update'),
            String(v.notesAr || ''),
            String(v.notesEn || ''),
            String(v.minAppVersion || '1.0.0'),
            new Date().toISOString(),
          ).run();
          await env.DB.prepare('UPDATE branding SET latest_version = ? WHERE id = 1').bind(version).run();
          return json({ ok: true, version });
        }

        if (method === 'GET' && path === '/api/admin/versions') {
          const res = await env.DB.prepare('SELECT * FROM versions ORDER BY released_at DESC').all();
          return json(res.results || []);
        }

        if (method === 'GET' && path === '/api/admin/host') {
          const snap = await getHostSnapshot(env);
          return json(snap);
        }

        if (method === 'PUT' && path === '/api/admin/host') {
          const body = await request.json().catch(() => ({}));
          const online = Boolean(body.online) ? 1 : 0;
          const maxPlayers = Math.min(50, Math.max(1, Math.trunc(Number(body.maxPlayers || 50))));
          const motd = String(body.motd || 'مرحبا بك في ميامي ار بي').slice(0, 120);
          await env.DB.prepare(`
            INSERT INTO server_host_state (id, online, max_players, motd, updated_at)
            VALUES (1, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
              online = excluded.online,
              max_players = excluded.max_players,
              motd = excluded.motd,
              updated_at = excluded.updated_at
          `).bind(online, maxPlayers, motd, new Date().toISOString()).run();
          if (!online) {
            await env.DB.prepare('DELETE FROM active_players').run();
          }
          const snap = await getHostSnapshot(env);
          return json({ ok: true, ...snap });
        }

        if (method === 'DELETE' && path === '/api/admin/versions') {
          const body = await request.json().catch(() => ({}));
          const version = String(body.version || '').trim();
          if (!version) return json({ error: 'Version is required' }, 400);
          await env.DB.prepare('DELETE FROM versions WHERE version = ?').bind(version).run();
          const latest = await env.DB.prepare('SELECT version FROM versions ORDER BY released_at DESC LIMIT 1').first();
          await env.DB.prepare('UPDATE branding SET latest_version = ? WHERE id = 1').bind(latest?.version || '1.0.0').run();
          return json({ ok: true, latestVersion: latest?.version || '1.0.0' });
        }

        // NO-R2 FREE SOLUTION: Register direct HTTPS link (e.g. GitHub Releases — free up to 2GB!)
        if (method === 'POST' && path === '/api/admin/files/link') {
          const body = await request.json().catch(() => ({}));
          const relPath = normalizeSafePath(String(body.relativePath || ''));
          const extUrl = String(body.externalUrl || '').trim();
          if (!isSafeHttpsUrl(extUrl)) {
            return json({ error: 'أدخل رابط HTTPS مباشر صحيح (مثال: رابط GitHub Releases)' }, 400);
          }
          const sha256 = String(body.sha256 || '').trim().toLowerCase();
          if (!isValidSha256(sha256)) {
            return json({ error: 'بصمة SHA-256 غير صحيحة (اختر الملف من الزر بالأعلى لحسابها تلقائيًا)' }, 400);
          }
          const sizeBytes = Math.max(1, Number(body.sizeBytes || 0));
          const fileType = body.fileType === 'APK' ? 'APK' : 'DATA';
          const versionTag = String(body.versionTag || '1.0.0');

          await env.DB.prepare(`
            INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, external_url, storage_mode, updated_at)
            VALUES (?, ?, ?, ?, 1, ?, ?, 'EXTERNAL', ?)
            ON CONFLICT(path) DO UPDATE SET
              sha256 = excluded.sha256, size_bytes = excluded.size_bytes,
              file_type = excluded.file_type, version_tag = excluded.version_tag,
              external_url = excluded.external_url, storage_mode = 'EXTERNAL',
              updated_at = excluded.updated_at
          `).bind(relPath, sha256, sizeBytes, fileType, versionTag, extUrl, new Date().toISOString()).run();

          return json({ ok: true, path: relPath, storageMode: 'EXTERNAL' });
        }

        // Direct upload: uses R2 if bound, otherwise stores files up to 2MB directly in D1!
        if (method === 'POST' && path === '/api/admin/files/upload') {
          const form = await request.formData();
          const file = form.get('file');
          if (!file || typeof file === 'string') return json({ error: 'No file uploaded' }, 400);
          const relPath = normalizeSafePath(String(form.get('relativePath') || file.name));
          const fileType = form.get('fileType') === 'APK' ? 'APK' : 'DATA';
          const versionTag = String(form.get('versionTag') || '1.0.0');
          const buf = await file.arrayBuffer();
          const hash = await sha256Hex(buf);

          let mode = 'D1';
          if (hasR2(env)) {
            await env.GAME_FILES.put(relPath, buf, { httpMetadata: { contentType: 'application/octet-stream' } });
            mode = 'R2';
          } else {
            if (buf.byteLength > D1_MAX_DIRECT_UPLOAD_BYTES) {
              return json({
                error: 'الملف أكبر من 2 MB. ارفعه مجانًا على GitHub Releases (بدون بطاقة بنكية) والصق رابطه المباشر في قسم «إضافة رابط مباشر» بالأعلى!',
              }, 413);
            }
            await storeFileInD1(env, relPath, buf);
          }

          await env.DB.prepare(`
            INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, external_url, storage_mode, updated_at)
            VALUES (?, ?, ?, ?, 1, ?, NULL, ?, ?)
            ON CONFLICT(path) DO UPDATE SET
              sha256 = excluded.sha256, size_bytes = excluded.size_bytes,
              file_type = excluded.file_type, version_tag = excluded.version_tag,
              external_url = NULL, storage_mode = excluded.storage_mode,
              updated_at = excluded.updated_at
          `).bind(relPath, hash, buf.byteLength, fileType, versionTag, mode, new Date().toISOString()).run();

          return json({ ok: true, path: relPath, sha256: hash, sizeBytes: buf.byteLength, storageMode: mode });
        }

        if (method === 'GET' && path === '/api/admin/files') {
          const res = await env.DB.prepare('SELECT * FROM manifest_files ORDER BY updated_at DESC').all();
          return json(res.results || []);
        }

        if (method === 'DELETE' && path === '/api/admin/files') {
          const body = await request.json().catch(() => ({}));
          const key = normalizeSafePath(String(body.path || ''));
          if (hasR2(env)) await env.GAME_FILES.delete(key);
          await env.DB.prepare('DELETE FROM d1_file_chunks WHERE path = ?').bind(key).run();
          await env.DB.prepare('DELETE FROM manifest_files WHERE path = ?').bind(key).run();
          return json({ ok: true });
        }

        if (method === 'POST' && path === '/api/admin/news') {
          const n = await request.json().catch(() => ({}));
          const id = n.id ? String(n.id) : crypto.randomUUID();
          if (n.imageUrl && !isSafeHttpsUrl(n.imageUrl)) return json({ error: 'HTTPS imageUrl required' }, 400);
          await env.DB.prepare(`
            INSERT INTO news (id, title_ar, title_en, body_ar, body_en, category, image_url, pinned, published_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
              title_ar = excluded.title_ar, title_en = excluded.title_en,
              body_ar = excluded.body_ar, body_en = excluded.body_en,
              category = excluded.category, image_url = excluded.image_url,
              pinned = excluded.pinned
          `).bind(
            id,
            String(n.titleAr || ''),
            String(n.titleEn || ''),
            String(n.bodyAr || ''),
            String(n.bodyEn || ''),
            ['update', 'event', 'contest', 'maintenance', 'announcement'].includes(n.category) ? n.category : 'announcement',
            n.imageUrl || null,
            n.pinned ? 1 : 0,
            new Date().toISOString().slice(0, 10),
          ).run();
          return json({ ok: true, id });
        }

        if (method === 'GET' && path === '/api/admin/stats') {
          const summary = await env.DB.prepare('SELECT event_type, COUNT(*) AS total FROM telemetry GROUP BY event_type').all();
          const failures = await env.DB.prepare(
            "SELECT * FROM telemetry WHERE event_type IN ('download_failed', 'rollback') ORDER BY created_at DESC LIMIT 25",
          ).all();
          return json({ summary: summary.results || [], recentFailures: failures.results || [] });
        }
      }

      return json({ error: 'Not found' }, 404);
    } catch (err) {
      return json({ error: err.message || 'Server error' }, 400);
    }
  },
};

const ADMIN_HTML = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>لوحة إدارة ميامي ار بي — بدون R2</title>
  <style>
    :root { --bg:#0a0d13; --card:rgba(16,22,32,0.92); --border:rgba(255,255,255,0.14); --orange:#ff7a00; --orange2:#ffae1f; --green:#2fe07d; --red:#ff5757; --warn:#ffb74d; --text:#f6f8fc; --muted:#98a3b5; }
    * { box-sizing:border-box; font-family:system-ui,-apple-system,'Segoe UI',Tahoma,sans-serif; }
    body { margin:0; background:radial-gradient(circle at top right,#21160f,var(--bg) 55%); color:var(--text); min-height:100vh; padding:18px; }
    .container { max-width:980px; margin:0 auto; }
    .card { background:var(--card); border:1px solid var(--border); border-radius:18px; padding:18px; margin-bottom:14px; }
    .row { display:grid; grid-template-columns:repeat(auto-fit,minmax(210px,1fr)); gap:12px; }
    input,select,textarea { width:100%; padding:10px 12px; border-radius:10px; border:1px solid var(--border); background:#0c1018; color:var(--text); margin-top:4px; }
    label { font-size:13px; color:var(--muted); display:block; margin-bottom:8px; }
    button { border:0; border-radius:12px; padding:11px 18px; font-weight:700; cursor:pointer; background:linear-gradient(90deg,var(--orange),var(--orange2)); color:#140b02; }
    button.secondary { background:rgba(255,255,255,0.09); color:var(--text); border:1px solid var(--border); }
    table { width:100%; border-collapse:collapse; font-size:12px; margin-top:10px; }
    th,td { border-bottom:1px solid var(--border); padding:8px; text-align:right; word-break:break-all; }
    .ok { color:var(--green); margin-top:8px; font-size:13px; }
    .err { color:var(--red); margin-top:8px; font-size:13px; }
    .tip { color:var(--muted); font-size:12px; background:rgba(47,224,125,0.08); border:1px solid rgba(47,224,125,0.28); border-radius:10px; padding:9px 12px; margin-bottom:10px; }
    .badge { display:inline-block; padding:4px 10px; border-radius:999px; font-size:12px; margin-left:8px; border:1px solid var(--border); }
    .hidden { display:none; }
  </style>
</head>
<body>
<div class="container">
  <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px">
    <h1 style="margin:0;font-size:22px">لوحة إدارة ميامي ار بي</h1>
    <button id="logoutBtn" class="secondary hidden">خروج</button>
  </div>
  <div class="card">
    <span id="dbBadge" class="badge">D1: ...</span>
    <span id="modeBadge" class="badge" style="color:var(--green)">التخزين: GitHub Auto-Sync + D1 (مجاني بدون بطاقة)</span>
    <span id="serverBadge" class="badge">127.0.0.1:8080</span>
  </div>
  <div id="authCard" class="card">
    <h2 id="authTitle">تسجيل الدخول</h2>
    <p id="authSub" style="color:var(--muted);font-size:13px"></p>
    <label>كلمة مرور الإدارة<input id="pw" type="password" /></label>
    <button id="authBtn">دخول</button>
    <div id="authMsg"></div>
  </div>
  <div id="dash" class="hidden">
    <div class="card" style="border-color:rgba(47,224,125,0.4)">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:10px">
        <h2 style="margin:0">🎮 التحكم المباشر في الهوست (50 لاعب)</h2>
        <div>
          <span id="hostStateBadge" class="badge">...</span>
          <span id="hostCountBadge" class="badge">0 / 50</span>
        </div>
      </div>
      <div class="row">
        <label>الحد الأقصى للاعبين (حتى 50)<input id="hMax" type="number" min="1" max="50" value="50"/></label>
        <label>رسالة الترحيب<input id="hMotd" value="مرحبا بك في ميامي ار بي"/></label>
      </div>
      <div style="display:flex;gap:10px;flex-wrap:wrap;margin-top:6px">
        <button id="hostOnBtn" style="background:linear-gradient(90deg,#16a34a,#2fe07d);color:#041a0d">تشغيل الهوست</button>
        <button id="hostOffBtn" style="background:linear-gradient(90deg,#dc2626,#ff5757);color:#fff">إيقاف الهوست (فصل الجميع)</button>
        <button id="hostRefreshBtn" class="secondary">تحديث العدد</button>
      </div>
      <div id="hostMsg"></div>
      <table id="playersTbl"><thead><tr><th>اللاعب</th><th>الموقع (X, Z)</th><th>المعرف</th></tr></thead><tbody></tbody></table>
    </div>
    <div class="card">
      <h2>إعدادات السيرفر والواجهة</h2>
      <div class="row">
        <label>اسم السيرفر<input id="bName"/></label>
        <label>IP السيرفر<input id="bHost"/></label>
        <label>Port<input id="bPort" type="number"/></label>
        <label>رابط Discord<input id="bDiscord"/></label>
        <label>رابط الشعار (HTTPS)<input id="bLogo"/></label>
        <label>الإصدار النشط<input id="bVer"/></label>
      </div>
      <button id="saveBrandBtn">حفظ الإعدادات</button><div id="brandMsg"></div>
    </div>
    <div class="card">
      <h2>نشر إصدار جديد</h2>
      <div class="row">
        <label>الإصدار<input id="vNum" placeholder="1.1.0"/></label>
        <label>النوع<select id="vType"><option value="optional">اختياري</option><option value="mandatory">إجباري</option><option value="urgent">عاجل</option></select></label>
        <label>عنوان عربي<input id="vTitleAr" value="تحديث جديد"/></label>
        <label>English Title<input id="vTitleEn" value="New Update"/></label>
      </div>
      <div class="row">
        <label>وصف التحديث<textarea id="vNotesAr" rows="2"></textarea></label>
        <label>Notes (EN)<textarea id="vNotesEn" rows="2"></textarea></label>
      </div>
      <button id="pubVerBtn">نشر الإصدار</button><div id="verMsg"></div>
      <table id="versTbl"><thead><tr><th>الإصدار</th><th>النوع</th><th>العنوان</th><th>إجراء</th></tr></thead><tbody></tbody></table>
    </div>
    <div class="card">
      <h2>إضافة تحديث برابط مباشر (GitHub Releases — مجاني 100% بدون R2!)</h2>
      <div class="tip">ارفع ملف الـ APK أو ملفات المودات مجانًا في <b>GitHub → Releases</b> (يدعم حتى 2 GB بدون بطاقة بنكية!)، ثم اختر نفس الملف هنا لحساب بصمة <b>SHA-256</b> والحجم تلقائيًا، والصق رابط التحميل المباشر.</div>
      <div class="row">
        <label>اختر الملف لحساب SHA-256 تلقائيًا (لا يُرفع!)<input id="hashFile" type="file"/></label>
        <label>المسار داخل اللانشر<input id="lPath" placeholder="updates/miami-rp.apk"/></label>
        <label>النوع<select id="lType"><option value="APK">تحديث لانشر (APK)</option><option value="DATA">ملف لعبة (DATA)</option></select></label>
      </div>
      <div class="row">
        <label>رابط التحميل المباشر (HTTPS من GitHub Releases)<input id="lUrl" placeholder="https://github.com/.../releases/download/v1.1.0/miami-rp.apk"/></label>
        <label>SHA-256 (يُحسب تلقائيًا)<input id="lSha"/></label>
        <label>الحجم بالبايت (يُحسب تلقائيًا)<input id="lSize" type="number"/></label>
      </div>
      <button id="linkBtn">إضافة التحديث إلى Manifest</button><div id="linkMsg"></div>
    </div>
    <div class="card">
      <h2>رفع ملف صغير مباشرة إلى D1 (حتى 2 MB — بدون R2)</h2>
      <div class="row">
        <label>الملف الصغير<input id="fInput" type="file"/></label>
        <label>المسار<input id="fPath" placeholder="config/server.cfg"/></label>
        <label>النوع<select id="fType"><option value="DATA">ملف لعبة (DATA)</option><option value="APK">APK</option></select></label>
      </div>
      <button id="upBtn">رفع مباشر</button><div id="upMsg"></div>
      <table id="filesTbl"><thead><tr><th>المسار</th><th>المصدر</th><th>الحجم</th><th>SHA-256</th><th>إجراء</th></tr></thead><tbody></tbody></table>
    </div>
    <div class="card">
      <h2>نشر خبر</h2>
      <div class="row">
        <label>عنوان عربي<input id="nTitleAr"/></label>
        <label>Title (EN)<input id="nTitleEn"/></label>
        <label>التصنيف<select id="nCat"><option value="announcement">إعلان</option><option value="update">تحديث</option><option value="event">فعالية</option><option value="maintenance">صيانة</option></select></label>
      </div>
      <div class="row">
        <label>النص بالعربية<textarea id="nBodyAr" rows="2"></textarea></label>
        <label>Body (EN)<textarea id="nBodyEn" rows="2"></textarea></label>
      </div>
      <button id="newsBtn">نشر الخبر</button><div id="newsMsg"></div>
    </div>
  </div>
</div>
<script>
  let token = null, configured = true;
  const $ = (id) => document.getElementById(id);
  const msg = (id, t, ok = true) => { $(id).className = ok ? 'ok' : 'err'; $(id).textContent = t; };
  const hdr = (extra = {}) => Object.assign({ Authorization: 'Bearer ' + token }, extra);

  $('hashFile').onchange = async () => {
    const f = $('hashFile').files[0]; if (!f) return;
    msg('linkMsg', 'جارٍ حساب بصمة SHA-256 داخل المتصفح...');
    const buf = await f.arrayBuffer();
    const digest = await crypto.subtle.digest('SHA-256', buf);
    const hex = Array.from(new Uint8Array(digest)).map(b => b.toString(16).padStart(2,'0')).join('');
    $('lSha').value = hex;
    $('lSize').value = f.size;
    if (!$('lPath').value) $('lPath').value = f.name.endsWith('.apk') ? ('updates/' + f.name) : ('data/' + f.name);
    if (f.name.endsWith('.apk')) $('lType').value = 'APK';
    msg('linkMsg', 'تم حساب SHA-256 والحجم بنجاح! الصق رابط GitHub Releases واضغط إضافة.');
  };

  (async () => {
    try {
      const r = await fetch('/api/admin/auth/status', { cache: 'no-store' });
      const d = await r.json();
      if (!r.ok) {
        $('dbBadge').textContent = 'D1: خطأ في الجداول';
        $('dbBadge').style.color = 'var(--red)';
        return msg('authMsg', d.error || 'تعذر قراءة حالة قاعدة البيانات', false);
      }
      $('dbBadge').textContent = 'D1: ' + (d.dbConnected ? 'متصل ✓' : 'غير مربوط');
      $('dbBadge').style.color = d.dbConnected ? 'var(--green)' : 'var(--warn)';
      if (d.schemaError) msg('authMsg', 'خطأ في الجداول: ' + d.schemaError, false);
      if (d.r2Connected) $('modeBadge').textContent = 'التخزين: R2 + GitHub Releases + D1';
      configured = d.configured;
      if (!configured && d.dbConnected) {
        $('authTitle').textContent = 'إعداد كلمة مرور الإدارة لأول مرة';
        $('authSub').textContent = 'أدخل كلمة مرور قوية (8 أحرف على الأقل) لحماية لوحة التحكم.';
        $('authBtn').textContent = 'حفظ والدخول';
      }
    } catch (e) {
      msg('authMsg', 'فشل الاتصال بالخادم: ' + (e.message || e), false);
    }
  })();

  $('authBtn').onclick = async () => {
    const r = await fetch(configured ? '/api/admin/auth/login' : '/api/admin/auth/bootstrap', {
      method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({password:$('pw').value})
    });
    const d = await r.json();
    if (!r.ok) return msg('authMsg', d.error || 'خطأ', false);
    token = d.token; $('authCard').classList.add('hidden'); $('dash').classList.remove('hidden'); $('logoutBtn').classList.remove('hidden');
    load();
  };
  $('logoutBtn').onclick = async () => {
    await fetch('/api/admin/auth/logout', { method:'POST', headers:hdr() });
    token = null; location.reload();
  };
  async function load() {
    const b = await (await fetch('/api/v1/branding')).json();
    $('bName').value=b.serverName; $('bHost').value=b.serverHost; $('bPort').value=b.serverPort;
    $('bDiscord').value=b.discordUrl; $('bLogo').value=b.logoUrl||''; $('bVer').value=b.latestManifestVersion;
    if ($('serverBadge')) $('serverBadge').textContent = b.serverHost + ':' + b.serverPort;
    await loadHost();
    const files = await (await fetch('/api/admin/files', { headers:hdr() })).json();
    const tb = $('filesTbl').querySelector('tbody'); tb.innerHTML='';
    files.forEach(f => {
      const tr = document.createElement('tr');
      [f.path, f.external_url ? 'رابط خارجي' : (f.storage_mode || 'D1'), (f.size_bytes/1048576).toFixed(2)+' MB', f.sha256.slice(0,16)+'…'].forEach(v => {
        const td = document.createElement('td'); td.textContent = v; tr.appendChild(td);
      });
      const tdAct = document.createElement('td');
      const del = document.createElement('button');
      del.className = 'secondary'; del.textContent = 'حذف'; del.style.padding = '6px 10px';
      del.onclick = async () => {
        if (!confirm('حذف الملف ' + f.path + '؟')) return;
        const r = await fetch('/api/admin/files', { method:'DELETE', headers:hdr({'Content-Type':'application/json'}), body:JSON.stringify({ path: f.path }) });
        msg('upMsg', r.ok ? 'تم حذف الملف' : 'تعذر الحذف', r.ok);
        if (r.ok) load();
      };
      tdAct.appendChild(del); tr.appendChild(tdAct);
      tb.appendChild(tr);
    });
    const vers = await (await fetch('/api/admin/versions', { headers:hdr() })).json();
    const vtb = $('versTbl').querySelector('tbody'); vtb.innerHTML='';
    vers.forEach(v => {
      const tr = document.createElement('tr');
      [v.version, v.release_type, v.title_ar].forEach(val => {
        const td = document.createElement('td'); td.textContent = val; tr.appendChild(td);
      });
      const tdAct = document.createElement('td');
      const del = document.createElement('button');
      del.className = 'secondary'; del.textContent = 'حذف'; del.style.padding = '6px 10px';
      del.onclick = async () => {
        if (!confirm('حذف الإصدار ' + v.version + '؟')) return;
        const r = await fetch('/api/admin/versions', { method:'DELETE', headers:hdr({'Content-Type':'application/json'}), body:JSON.stringify({ version: v.version }) });
        msg('verMsg', r.ok ? 'تم حذف الإصدار' : 'تعذر الحذف', r.ok);
        if (r.ok) load();
      };
      tdAct.appendChild(del); tr.appendChild(tdAct);
      vtb.appendChild(tr);
    });
  }
  async function loadHost() {
    const r = await fetch('/api/admin/host', { headers:hdr(), cache:'no-store' });
    if (!r.ok) return;
    const h = await r.json();
    $('hostStateBadge').textContent = h.online ? 'الهوست شغال ✅' : 'الهوست مغلق ⛔';
    $('hostStateBadge').style.color = h.online ? 'var(--green)' : 'var(--red)';
    $('hostCountBadge').textContent = h.players + ' / ' + h.maxPlayers + ' لاعب';
    $('hMax').value = h.maxPlayers;
    $('hMotd').value = h.motd || '';
    const ptb = $('playersTbl').querySelector('tbody'); ptb.innerHTML = '';
    (h.list || []).forEach(p => {
      const tr = document.createElement('tr');
      [p.name, Math.round(p.x) + ', ' + Math.round(p.z), p.player_id].forEach(val => {
        const td = document.createElement('td'); td.textContent = val; tr.appendChild(td);
      });
      ptb.appendChild(tr);
    });
  }
  async function setHostOnline(online) {
    const r = await fetch('/api/admin/host', {
      method:'PUT', headers:hdr({'Content-Type':'application/json'}),
      body:JSON.stringify({ online, maxPlayers: Number($('hMax').value || 50), motd: $('hMotd').value })
    });
    const d = await r.json();
    msg('hostMsg', r.ok ? (online ? 'تم تشغيل الهوست! السيرفر يستقبل حتى ' + d.maxPlayers + ' لاعب' : 'تم إيقاف الهوست وفصل جميع اللاعبين') : (d.error || 'خطأ'), r.ok);
    if (r.ok) loadHost();
  }
  $('hostOnBtn').onclick = () => setHostOnline(true);
  $('hostOffBtn').onclick = () => setHostOnline(false);
  $('hostRefreshBtn').onclick = () => loadHost();
  $('saveBrandBtn').onclick = async () => {
    const r = await fetch('/api/admin/branding', {
      method:'PUT', headers:hdr({'Content-Type':'application/json'}),
      body:JSON.stringify({ serverName:$('bName').value, serverHost:$('bHost').value, serverPort:Number($('bPort').value), discordUrl:$('bDiscord').value, websiteUrl:$('bDiscord').value, supportUrl:$('bDiscord').value, logoUrl:$('bLogo').value||null, latestManifestVersion:$('bVer').value })
    });
    msg('brandMsg', r.ok ? 'تم الحفظ بنجاح' : 'خطأ', r.ok);
  };
  $('pubVerBtn').onclick = async () => {
    const r = await fetch('/api/admin/versions', {
      method:'POST', headers:hdr({'Content-Type':'application/json'}),
      body:JSON.stringify({ version:$('vNum').value, releaseType:$('vType').value, titleAr:$('vTitleAr').value, titleEn:$('vTitleEn').value, notesAr:$('vNotesAr').value, notesEn:$('vNotesEn').value })
    });
    msg('verMsg', r.ok ? 'تم نشر الإصدار بنجاح' : 'خطأ', r.ok);
    if (r.ok) load();
  };
  $('linkBtn').onclick = async () => {
    const r = await fetch('/api/admin/files/link', {
      method:'POST', headers:hdr({'Content-Type':'application/json'}),
      body:JSON.stringify({ relativePath:$('lPath').value, externalUrl:$('lUrl').value, sha256:$('lSha').value, sizeBytes:Number($('lSize').value), fileType:$('lType').value, versionTag:$('bVer').value||'1.0.0' })
    });
    const d = await r.json();
    msg('linkMsg', r.ok ? 'تمت إضافة التحديث بنجاح بدون R2!' : (d.error||'خطأ'), r.ok);
    if (r.ok) load();
  };
  $('upBtn').onclick = async () => {
    const f = $('fInput').files[0]; if (!f) return msg('upMsg', 'اختر ملفًا', false);
    const fd = new FormData(); fd.append('file', f); fd.append('relativePath', $('fPath').value || f.name); fd.append('fileType', $('fType').value); fd.append('versionTag', $('bVer').value || '1.0.0');
    const r = await fetch('/api/admin/files/upload', { method:'POST', headers:hdr(), body:fd });
    const d = await r.json();
    msg('upMsg', r.ok ? 'تم الرفع إلى D1 بنجاح!' : (d.error||'خطأ'), r.ok);
    if (r.ok) load();
  };
  $('newsBtn').onclick = async () => {
    const r = await fetch('/api/admin/news', {
      method:'POST', headers:hdr({'Content-Type':'application/json'}),
      body:JSON.stringify({ titleAr:$('nTitleAr').value, titleEn:$('nTitleEn').value, bodyAr:$('nBodyAr').value, bodyEn:$('nBodyEn').value, category:$('nCat').value })
    });
    msg('newsMsg', r.ok ? 'تم نشر الخبر' : 'خطأ', r.ok);
  };
</script>
</body>
</html>`;
