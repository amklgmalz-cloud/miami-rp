/**
 * Miami RP (ميامي ار بي) — Cloudflare Workers Backend
 * Works out-of-the-box on Cloudflare Workers immediately, and automatically enables
 * full persistent CRUD, Admin Auth, and R2 Range file streaming once D1 (binding: DB)
 * and R2 (binding: GAME_FILES) are attached in Cloudflare Dashboard → Settings → Bindings
 * (or uncommented in root wrangler.toml).
 */

const SESSION_TTL_MS = 12 * 60 * 60 * 1000;
const PBKDF2_ITERATIONS = 100000;

const DEFAULT_BRANDING = {
  serverName: 'ميامي ار بي',
  serverHost: '45.154.98.154',
  serverPort: 7793,
  logoUrl: null,
  splashBgUrl: null,
  homeBgUrl: null,
  discordUrl: 'https://discord.gg/pQWK9BeSw',
  websiteUrl: 'https://discord.gg/pQWK9BeSw',
  supportUrl: 'https://discord.gg/pQWK9BeSw',
  latestManifestVersion: '1.0.0',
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

function isSafeHttpUrl(url) {
  if (!url) return true;
  return typeof url === 'string' && /^https:\/\//i.test(url.trim());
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

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;
    const method = request.method;

    try {
      // ---------- Admin HTML UI ----------
      if (method === 'GET' && (path === '/' || path === '/admin')) {
        return new Response(ADMIN_HTML, {
          headers: {
            'Content-Type': 'text/html; charset=utf-8',
            'X-Content-Type-Options': 'nosniff',
            'Referrer-Policy': 'same-origin',
          },
        });
      }

      // ---------- Health / Bindings Status ----------
      if (method === 'GET' && path === '/api/v1/health') {
        return json({
          ok: true,
          service: 'miami-rp-launcher-api',
          dbConnected: hasDb(env),
          r2Connected: hasR2(env),
          server: `${DEFAULT_BRANDING.serverHost}:${DEFAULT_BRANDING.serverPort}`,
        });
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

      if (method === 'GET' && path === '/api/v1/server/status') {
        let brand = DEFAULT_BRANDING;
        if (hasDb(env)) {
          const row = await env.DB.prepare('SELECT server_name, server_host, server_port FROM branding WHERE id = 1').first();
          if (row) {
            brand = {
              serverName: row.server_name,
              serverHost: row.server_host,
              serverPort: row.server_port,
            };
          }
        }
        return json({
          online: false,
          serverName: brand.serverName,
          host: brand.serverHost,
          port: brand.serverPort,
          players: 0,
          maxPlayers: 0,
          gamemode: '',
          pingMs: null,
          updatedAt: new Date().toISOString(),
        });
      }

      if (method === 'GET' && path === '/api/v1/manifest') {
        if (!hasDb(env)) {
          return json({
            version: '1.0.0',
            minAppVersion: '1.0.0',
            releaseType: 'optional',
            titleAr: 'ميامي ار بي',
            titleEn: 'Miami RP',
            notesAr: 'الخادم جاهز. اربط قاعدة بيانات D1 ومخزن R2 لإضافة ملفات التحديثات.',
            notesEn: 'Backend is live. Bind D1 (DB) and R2 (GAME_FILES) to publish updates.',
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
          url: `${baseUrl}/api/v1/files/${f.path.split('/').map(encodeURIComponent).join('/')}`,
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

      if (method === 'GET' && path.startsWith('/api/v1/files/')) {
        if (!hasR2(env)) {
          return json({ error: 'R2 bucket GAME_FILES is not bound yet' }, 503);
        }
        const rawRel = decodeURIComponent(path.slice('/api/v1/files/'.length));
        const key = normalizeSafePath(rawRel);
        const rangeHeader = request.headers.get('Range');

        if (rangeHeader) {
          const match = /bytes=(\d+)-(\d*)/.exec(rangeHeader);
          if (!match) return new Response(null, { status: 416 });
          const offset = Number(match[1]);
          const end = match[2] ? Number(match[2]) : undefined;
          const length = end !== undefined ? end - offset + 1 : undefined;
          const obj = await env.GAME_FILES.get(key, {
            range: length !== undefined ? { offset, length } : { offset },
          });
          if (!obj) return json({ error: 'File not found' }, 404);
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

        const obj = await env.GAME_FILES.get(key);
        if (!obj) return json({ error: 'File not found' }, 404);
        return new Response(obj.body, {
          headers: {
            'Content-Type': 'application/octet-stream',
            'Accept-Ranges': 'bytes',
            'Content-Length': String(obj.size),
            'X-Content-Type-Options': 'nosniff',
          },
        });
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
          r2Connected: hasR2(env),
        });
      }

      if (method === 'POST' && path === '/api/admin/auth/bootstrap') {
        if (!hasDb(env)) {
          return json({ error: 'اربط قاعدة بيانات D1 باسم DB أولًا من إعدادات Cloudflare' }, 503);
        }
        if (await isAdminConfigured(env)) {
          return json({ error: 'Admin password already configured' }, 403);
        }
        const body = await request.json().catch(() => ({}));
        const password = String(body.password || '');
        if (password.length < 8) return json({ error: 'Password must be at least 8 characters' }, 400);
        const saltHex = bytesToHex(crypto.getRandomValues(new Uint8Array(16)));
        const hashHex = await pbkdf2Hex(password, saltHex, PBKDF2_ITERATIONS);
        await env.DB.prepare(
          'INSERT INTO admin_auth (id, salt_hex, password_hash_hex, iterations, created_at) VALUES (1, ?, ?, ?, ?)',
        ).bind(saltHex, hashHex, PBKDF2_ITERATIONS, new Date().toISOString()).run();
        return json({ token: await createSession(env) });
      }

      if (method === 'POST' && path === '/api/admin/auth/login') {
        if (!hasDb(env)) {
          return json({ error: 'اربط قاعدة بيانات D1 باسم DB أولًا من إعدادات Cloudflare' }, 503);
        }
        const body = await request.json().catch(() => ({}));
        const ok = await verifyAdminPassword(String(body.password || ''), env);
        if (!ok) return json({ error: 'Invalid credentials' }, 401);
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
        if (!hasDb(env)) {
          return json({ error: 'D1 database binding (DB) is required' }, 503);
        }
        const session = await requireAdmin(request, env);
        if (!session) return json({ error: 'Unauthorized' }, 401);

        if (method === 'PUT' && path === '/api/admin/branding') {
          const b = await request.json().catch(() => ({}));
          for (const field of ['logoUrl', 'splashBgUrl', 'homeBgUrl', 'discordUrl', 'websiteUrl', 'supportUrl']) {
            if (b[field] && !isSafeHttpUrl(b[field])) {
              return json({ error: `HTTPS URL required for ${field}` }, 400);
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

        if (method === 'POST' && path === '/api/admin/files/upload') {
          if (!hasR2(env)) {
            return json({ error: 'اربط مخزن R2 باسم GAME_FILES أولًا من إعدادات Cloudflare' }, 503);
          }
          const form = await request.formData();
          const file = form.get('file');
          if (!file || typeof file === 'string') return json({ error: 'No file uploaded' }, 400);
          const relPath = normalizeSafePath(String(form.get('relativePath') || file.name));
          const fileType = form.get('fileType') === 'APK' ? 'APK' : 'DATA';
          const versionTag = String(form.get('versionTag') || '1.0.0');
          const buf = await file.arrayBuffer();
          const hash = await sha256Hex(buf);

          await env.GAME_FILES.put(relPath, buf, {
            httpMetadata: { contentType: 'application/octet-stream' },
          });
          await env.DB.prepare(`
            INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, updated_at)
            VALUES (?, ?, ?, ?, 1, ?, ?)
            ON CONFLICT(path) DO UPDATE SET
              sha256 = excluded.sha256, size_bytes = excluded.size_bytes,
              file_type = excluded.file_type, version_tag = excluded.version_tag, updated_at = excluded.updated_at
          `).bind(relPath, hash, buf.byteLength, fileType, versionTag, new Date().toISOString()).run();

          return json({ ok: true, path: relPath, sha256: hash, sizeBytes: buf.byteLength });
        }

        if (method === 'GET' && path === '/api/admin/files') {
          const res = await env.DB.prepare('SELECT * FROM manifest_files ORDER BY updated_at DESC').all();
          return json(res.results || []);
        }

        if (method === 'DELETE' && path === '/api/admin/files') {
          const body = await request.json().catch(() => ({}));
          const key = normalizeSafePath(String(body.path || ''));
          if (hasR2(env)) await env.GAME_FILES.delete(key);
          await env.DB.prepare('DELETE FROM manifest_files WHERE path = ?').bind(key).run();
          return json({ ok: true });
        }

        if (method === 'POST' && path === '/api/admin/news') {
          const n = await request.json().catch(() => ({}));
          const id = n.id ? String(n.id) : crypto.randomUUID();
          if (n.imageUrl && !isSafeHttpUrl(n.imageUrl)) return json({ error: 'HTTPS imageUrl required' }, 400);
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
  <title>لوحة إدارة ميامي ار بي — Cloudflare</title>
  <style>
    :root { --bg:#0a0d13; --card:rgba(16,22,32,0.9); --border:rgba(255,255,255,0.14); --orange:#ff7a00; --orange2:#ffae1f; --green:#2fe07d; --red:#ff5757; --warn:#ffb74d; --text:#f6f8fc; --muted:#98a3b5; }
    * { box-sizing:border-box; font-family:system-ui,-apple-system,'Segoe UI',Tahoma,sans-serif; }
    body { margin:0; background:radial-gradient(circle at top right,#21160f,var(--bg) 55%); color:var(--text); min-height:100vh; padding:20px; }
    .container { max-width:980px; margin:0 auto; }
    .card { background:var(--card); border:1px solid var(--border); border-radius:18px; padding:20px; margin-bottom:16px; }
    .row { display:grid; grid-template-columns:repeat(auto-fit,minmax(210px,1fr)); gap:12px; }
    input,select,textarea { width:100%; padding:10px 12px; border-radius:10px; border:1px solid var(--border); background:#0c1018; color:var(--text); margin-top:4px; }
    label { font-size:13px; color:var(--muted); display:block; margin-bottom:8px; }
    button { border:0; border-radius:12px; padding:11px 18px; font-weight:700; cursor:pointer; background:linear-gradient(90deg,var(--orange),var(--orange2)); color:#140b02; }
    button.secondary { background:rgba(255,255,255,0.09); color:var(--text); border:1px solid var(--border); }
    table { width:100%; border-collapse:collapse; font-size:13px; margin-top:10px; }
    th,td { border-bottom:1px solid var(--border); padding:8px; text-align:right; word-break:break-all; }
    .ok { color:var(--green); margin-top:8px; font-size:13px; }
    .err { color:var(--red); margin-top:8px; font-size:13px; }
    .warn { color:var(--warn); background:rgba(255,183,77,0.12); border:1px solid rgba(255,183,77,0.35); border-radius:12px; padding:10px 14px; margin-bottom:14px; font-size:13px; }
    .badge { display:inline-block; padding:4px 10px; border-radius:999px; font-size:12px; margin-left:8px; border:1px solid var(--border); }
    .hidden { display:none; }
  </style>
</head>
<body>
<div class="container">
  <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:16px">
    <h1>لوحة إدارة ميامي ار بي (Cloudflare)</h1>
    <button id="logoutBtn" class="secondary hidden">خروج</button>
  </div>
  <div id="statusBar" class="card">
    <span id="dbBadge" class="badge">D1: ...</span>
    <span id="r2Badge" class="badge">R2: ...</span>
    <span class="badge">السيرفر: 45.154.98.154:7793</span>
  </div>
  <div id="bindWarn" class="warn hidden"></div>
  <div id="authCard" class="card">
    <h2 id="authTitle">تسجيل الدخول</h2>
    <p id="authSub" style="color:var(--muted);font-size:13px"></p>
    <label>كلمة مرور الإدارة<input id="pw" type="password" /></label>
    <button id="authBtn">دخول</button>
    <div id="authMsg"></div>
  </div>
  <div id="dash" class="hidden">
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
    </div>
    <div class="card">
      <h2>رفع ملف أو تحديث APK إلى R2</h2>
      <div class="row">
        <label>الملف<input id="fInput" type="file"/></label>
        <label>المسار<input id="fPath" placeholder="updates/miami-rp.apk"/></label>
        <label>النوع<select id="fType"><option value="DATA">ملف لعبة (DATA)</option><option value="APK">تحديث لانشر (APK)</option></select></label>
      </div>
      <button id="upBtn">رفع وحساب SHA-256</button><div id="upMsg"></div>
      <table id="filesTbl"><thead><tr><th>المسار</th><th>الحجم</th><th>SHA-256</th></tr></thead><tbody></tbody></table>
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
  (async () => {
    const d = await (await fetch('/api/admin/auth/status')).json();
    $('dbBadge').textContent = 'D1: ' + (d.dbConnected ? 'متصل' : 'غير مربوط');
    $('dbBadge').style.color = d.dbConnected ? 'var(--green)' : 'var(--warn)';
    $('r2Badge').textContent = 'R2: ' + (d.r2Connected ? 'متصل' : 'غير مربوط');
    $('r2Badge').style.color = d.r2Connected ? 'var(--green)' : 'var(--warn)';
    if (!d.dbConnected || !d.r2Connected) {
      $('bindWarn').classList.remove('hidden');
      $('bindWarn').textContent = 'الباك إند يعمل الآن بنجاح! لتفعيل الحفظ ورفع التحديثات، اربط قاعدة بيانات D1 باسم DB ومخزن R2 باسم GAME_FILES من إعدادات Cloudflare Worker (Settings → Bindings).';
    }
    configured = d.configured;
    if (!configured && d.dbConnected) {
      $('authTitle').textContent = 'إعداد كلمة مرور الإدارة لأول مرة';
      $('authSub').textContent = 'أدخل كلمة مرور قوية (8 أحرف على الأقل) لحماية لوحة التحكم.';
      $('authBtn').textContent = 'حفظ والدخول';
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
    const files = await (await fetch('/api/admin/files', { headers:hdr() })).json();
    const tb = $('filesTbl').querySelector('tbody'); tb.innerHTML='';
    files.forEach(f => {
      const tr = document.createElement('tr');
      [f.path, (f.size_bytes/1048576).toFixed(2)+' MB', f.sha256.slice(0,18)+'…'].forEach(v => {
        const td = document.createElement('td'); td.textContent = v; tr.appendChild(td);
      });
      tb.appendChild(tr);
    });
  }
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
  };
  $('upBtn').onclick = async () => {
    const f = $('fInput').files[0]; if (!f) return msg('upMsg', 'اختر ملفًا', false);
    const fd = new FormData(); fd.append('file', f); fd.append('relativePath', $('fPath').value || f.name); fd.append('fileType', $('fType').value); fd.append('versionTag', $('bVer').value || '1.0.0');
    const r = await fetch('/api/admin/files/upload', { method:'POST', headers:hdr(), body:fd });
    const d = await r.json();
    msg('upMsg', r.ok ? 'تم الرفع إلى R2 بنجاح' : (d.error||'خطأ'), r.ok);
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
