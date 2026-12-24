/**
 * Miami RP (ميامي ار بي) SA-MP Launcher Backend (LauncherAPI + LauncherAdmin + LauncherDatabase)
 * Features:
 * - Parameterized SQLite storage (branding, versions, manifest files, news, telemetry, admin auth)
 * - Real UDP SA-MP Query Protocol endpoint (/api/v1/server/status)
 * - HTTP Range resumable file streaming with strict path traversal protection
 * - ECDSA SHA-256 signed update manifests (private key strictly server-side)
 * - Safe single-file and ZIP uploads with automatic SHA-256 calculation
 * - scrypt-hashed Admin authentication with first-run claim flow & in-memory Bearer tokens
 */
const express = require('express');
const path = require('path');
const fs = require('fs');
const crypto = require('crypto');
const dgram = require('dgram');
const dns = require('dns').promises;
const Database = require('better-sqlite3');
const multer = require('multer');
const AdmZip = require('adm-zip');

const PORT = Number(process.env.PORT || 3000);
const PUBLIC_BASE_URL = (process.env.PUBLIC_BASE_URL || `http://localhost:${PORT}`).replace(/\/$/, '');
const DATA_DIR = path.resolve(__dirname, 'data');
const FILES_DIR = path.resolve(DATA_DIR, 'files');
const UPLOAD_TMP_DIR = path.resolve(DATA_DIR, 'uploads_tmp');
const KEYS_DIR = path.resolve(DATA_DIR, 'keys');
const DB_PATH = path.resolve(DATA_DIR, 'launcher.db');

for (const dir of [DATA_DIR, FILES_DIR, UPLOAD_TMP_DIR, KEYS_DIR]) {
  fs.mkdirSync(dir, { recursive: true });
}

// ---------- SQLite Database Initialization ----------
const db = new Database(DB_PATH);
db.pragma('journal_mode = WAL');
db.exec(`
  CREATE TABLE IF NOT EXISTS admin_auth (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    salt TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    created_at TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS branding (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    server_name TEXT NOT NULL,
    server_host TEXT NOT NULL,
    server_port INTEGER NOT NULL,
    logo_url TEXT,
    splash_bg_url TEXT,
    home_bg_url TEXT,
    discord_url TEXT NOT NULL,
    website_url TEXT NOT NULL,
    support_url TEXT NOT NULL,
    latest_version TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS versions (
    version TEXT PRIMARY KEY,
    release_type TEXT NOT NULL,
    title_ar TEXT NOT NULL,
    title_en TEXT NOT NULL,
    notes_ar TEXT NOT NULL,
    notes_en TEXT NOT NULL,
    min_app_version TEXT NOT NULL DEFAULT '1.0.0',
    released_at TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS manifest_files (
    path TEXT PRIMARY KEY,
    sha256 TEXT NOT NULL,
    size_bytes INTEGER NOT NULL,
    file_type TEXT NOT NULL DEFAULT 'DATA',
    required INTEGER NOT NULL DEFAULT 1,
    version_tag TEXT NOT NULL,
    updated_at TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS news (
    id TEXT PRIMARY KEY,
    title_ar TEXT NOT NULL,
    title_en TEXT NOT NULL,
    body_ar TEXT NOT NULL,
    body_en TEXT NOT NULL,
    category TEXT NOT NULL,
    image_url TEXT,
    pinned INTEGER NOT NULL DEFAULT 0,
    published_at TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS telemetry (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    event_type TEXT NOT NULL,
    manifest_version TEXT NOT NULL,
    file_path TEXT,
    error_detail TEXT,
    app_version TEXT,
    created_at TEXT NOT NULL
  );
`);

const existingBrand = db.prepare('SELECT id FROM branding WHERE id = 1').get();
if (!existingBrand) {
  db.prepare(`
    INSERT INTO branding (
      id, server_name, server_host, server_port, logo_url, splash_bg_url, home_bg_url,
      discord_url, website_url, support_url, latest_version
    ) VALUES (1, ?, ?, ?, NULL, NULL, NULL, ?, ?, ?, ?)
  `).run(
    'ميامي ار بي',
    '45.154.98.154',
    7793,
    'https://discord.gg/pQWK9BeSw',
    'https://discord.gg/pQWK9BeSw',
    'https://discord.gg/pQWK9BeSw',
    '1.0.0',
  );
}

// ---------- ECDSA Manifest Signing Keypair ----------
function loadOrCreateSigningKeys() {
  if (process.env.MANIFEST_PRIVATE_KEY) {
    const priv = crypto.createPrivateKey(process.env.MANIFEST_PRIVATE_KEY);
    const pub = crypto.createPublicKey(priv);
    return {
      privateKeyPem: priv.export({ type: 'pkcs8', format: 'pem' }),
      publicKeyPem: pub.export({ type: 'spki', format: 'pem' }),
    };
  }
  const privPath = path.join(KEYS_DIR, 'manifest_private.pem');
  const pubPath = path.join(KEYS_DIR, 'manifest_public.pem');
  if (fs.existsSync(privPath) && fs.existsSync(pubPath)) {
    return {
      privateKeyPem: fs.readFileSync(privPath, 'utf8'),
      publicKeyPem: fs.readFileSync(pubPath, 'utf8'),
    };
  }
  const { privateKey, publicKey } = crypto.generateKeyPairSync('ec', {
    namedCurve: 'prime256v1',
    publicKeyEncoding: { type: 'spki', format: 'pem' },
    privateKeyEncoding: { type: 'pkcs8', format: 'pem' },
  });
  fs.writeFileSync(privPath, privateKey, { mode: 0o600 });
  fs.writeFileSync(pubPath, publicKey, { mode: 0o644 });
  return { privateKeyPem: privateKey, publicKeyPem: publicKey };
}
const signingKeys = loadOrCreateSigningKeys();

function signManifestPayload(payloadString) {
  const signer = crypto.createSign('SHA256');
  signer.update(payloadString);
  signer.end();
  return signer.sign(signingKeys.privateKeyPem, 'base64');
}

// ---------- Security Helpers ----------
function resolveSafeChild(baseDir, rawRelative) {
  if (typeof rawRelative !== 'string' || !rawRelative.trim()) {
    throw new Error('Empty path rejected');
  }
  if (rawRelative.includes('\0')) {
    throw new Error('Null byte rejected');
  }
  const normalized = rawRelative.replace(/\\/g, '/').replace(/^\/+/, '');
  const segments = normalized.split('/');
  if (segments.some((s) => s === '..' || s === '.' || s.trim() === '')) {
    throw new Error('Invalid path segment rejected');
  }
  const resolved = path.resolve(baseDir, normalized);
  const basePrefix = baseDir.endsWith(path.sep) ? baseDir : baseDir + path.sep;
  if (!resolved.startsWith(basePrefix)) {
    throw new Error('Path traversal blocked');
  }
  return { normalized, resolved };
}

function sha256File(filePath) {
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash('sha256');
    const stream = fs.createReadStream(filePath);
    stream.on('data', (chunk) => hash.update(chunk));
    stream.on('end', () => resolve(hash.digest('hex')));
    stream.on('error', reject);
  });
}

function isSafeHttpUrl(url) {
  if (!url) return true;
  return typeof url === 'string' && /^https?:\/\//i.test(url.trim());
}

// ---------- Admin Auth (scrypt + in-memory Bearer sessions) ----------
const activeSessions = new Map(); // token -> { expiresAt }
const SESSION_TTL_MS = 12 * 60 * 60 * 1000;

function hashPassword(password, salt) {
  return crypto.scryptSync(password, salt, 64).toString('hex');
}

function isAdminConfigured() {
  if (process.env.ADMIN_PASSWORD && process.env.ADMIN_PASSWORD.trim().length > 0) {
    return true;
  }
  return Boolean(db.prepare('SELECT id FROM admin_auth WHERE id = 1').get());
}

function verifyAdminPassword(candidate) {
  if (typeof candidate !== 'string' || !candidate) return false;
  const envPw = process.env.ADMIN_PASSWORD;
  if (envPw && envPw.trim().length > 0) {
    const a = Buffer.from(candidate);
    const b = Buffer.from(envPw);
    return a.length === b.length && crypto.timingSafeEqual(a, b);
  }
  const row = db.prepare('SELECT salt, password_hash FROM admin_auth WHERE id = 1').get();
  if (!row) return false;
  const computed = Buffer.from(hashPassword(candidate, row.salt), 'hex');
  const stored = Buffer.from(row.password_hash, 'hex');
  return computed.length === stored.length && crypto.timingSafeEqual(computed, stored);
}

function requireAdminAuth(req, res, next) {
  const header = req.headers.authorization || '';
  if (!header.startsWith('Bearer ')) {
    return res.status(401).json({ error: 'Unauthorized' });
  }
  const token = header.slice(7).trim();
  const session = activeSessions.get(token);
  if (!session || session.expiresAt < Date.now()) {
    activeSessions.delete(token);
    return res.status(401).json({ error: 'Session expired' });
  }
  return next();
}

// ---------- Real SA-MP UDP Query ----------
async function querySampServer(host, port, timeoutMs = 2000) {
  try {
    const { address } = await dns.lookup(host, { family: 4 });
    const octets = address.split('.').map(Number);
    if (octets.length !== 4) return { online: false, players: 0, maxPlayers: 0, pingMs: null };

    const packet = Buffer.alloc(11);
    packet.write('SAMP', 0, 'ascii');
    for (let i = 0; i < 4; i++) packet[4 + i] = octets[i];
    packet.writeUInt16LE(port, 8);
    packet.write('i', 10, 'ascii');

    return await new Promise((resolve) => {
      const socket = dgram.createSocket('udp4');
      const start = Date.now();
      let settled = false;
      const done = (result) => {
        if (settled) return;
        settled = true;
        try { socket.close(); } catch (_) {}
        resolve(result);
      };
      const timer = setTimeout(() => done({ online: false, players: 0, maxPlayers: 0, pingMs: null }), timeoutMs);
      socket.on('error', () => {
        clearTimeout(timer);
        done({ online: false, players: 0, maxPlayers: 0, pingMs: null });
      });
      socket.on('message', (msg) => {
        clearTimeout(timer);
        const pingMs = Math.max(1, Date.now() - start);
        if (msg.length < 16 || msg.toString('ascii', 0, 4) !== 'SAMP' || msg[10] !== 'i'.charCodeAt(0)) {
          return done({ online: false, players: 0, maxPlayers: 0, pingMs: null });
        }
        try {
          let offset = 11;
          offset += 1; // passworded
          const players = msg.readUInt16LE(offset); offset += 2;
          const maxPlayers = msg.readUInt16LE(offset); offset += 2;
          const hostnameLen = msg.readUInt32LE(offset); offset += 4;
          const hostname = msg.toString('latin1', offset, offset + hostnameLen); offset += hostnameLen;
          const modeLen = msg.readUInt32LE(offset); offset += 4;
          const gamemode = msg.toString('latin1', offset, offset + modeLen);
          done({ online: true, players, maxPlayers, serverName: hostname, gamemode, pingMs });
        } catch (_) {
          done({ online: false, players: 0, maxPlayers: 0, pingMs: null });
        }
      });
      socket.send(packet, port, address);
    });
  } catch (_) {
    return { online: false, players: 0, maxPlayers: 0, pingMs: null };
  }
}

// ---------- Express App Setup ----------
const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '2mb' }));

// Security headers
app.use((req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'same-origin');
  next();
});

const upload = multer({
  dest: UPLOAD_TMP_DIR,
  limits: { fileSize: 512 * 1024 * 1024 },
});

// Serve Admin Panel static UI
app.get('/admin', (req, res) => {
  res.sendFile(path.join(__dirname, 'public', 'admin.html'));
});

// ---------- Public LauncherAPI v1 Endpoints ----------
app.get('/api/v1/branding', (req, res) => {
  const row = db.prepare('SELECT * FROM branding WHERE id = 1').get();
  res.json({
    serverName: row.server_name,
    serverHost: row.server_host,
    serverPort: row.server_port,
    logoUrl: row.logo_url,
    splashBgUrl: row.splash_bg_url,
    homeBgUrl: row.home_bg_url,
    discordUrl: row.discord_url,
    websiteUrl: row.website_url,
    supportUrl: row.support_url,
    latestManifestVersion: row.latest_version,
  });
});

app.get('/api/v1/server/status', async (req, res) => {
  const brand = db.prepare('SELECT server_name, server_host, server_port FROM branding WHERE id = 1').get();
  const result = await querySampServer(brand.server_host, brand.server_port);
  res.json({
    online: result.online,
    serverName: result.serverName || brand.server_name,
    host: brand.server_host,
    port: brand.server_port,
    players: result.players,
    maxPlayers: result.maxPlayers,
    gamemode: result.gamemode || '',
    pingMs: result.pingMs,
    updatedAt: new Date().toISOString(),
  });
});

app.get('/api/v1/manifest', (req, res) => {
  const brand = db.prepare('SELECT latest_version FROM branding WHERE id = 1').get();
  const latestVersion = db.prepare('SELECT * FROM versions WHERE version = ?').get(brand.latest_version) ||
    db.prepare('SELECT * FROM versions ORDER BY released_at DESC LIMIT 1').get();
  const fileRows = db.prepare('SELECT * FROM manifest_files ORDER BY path ASC').all();

  const files = fileRows.map((f) => ({
    path: f.path,
    sha256: f.sha256,
    sizeBytes: f.size_bytes,
    url: `${PUBLIC_BASE_URL}/api/v1/files/${f.path.split('/').map(encodeURIComponent).join('/')}`,
    fileType: f.file_type,
    required: Boolean(f.required),
  }));

  const totalSizeBytes = files.reduce((sum, f) => sum + Number(f.sizeBytes || 0), 0);
  const corePayload = {
    version: latestVersion ? latestVersion.version : brand.latest_version,
    minAppVersion: latestVersion ? latestVersion.min_app_version : '1.0.0',
    releaseType: latestVersion ? latestVersion.release_type : 'optional',
    titleAr: latestVersion ? latestVersion.title_ar : 'تحديث جديد',
    titleEn: latestVersion ? latestVersion.title_en : 'New Update',
    notesAr: latestVersion ? latestVersion.notes_ar : '',
    notesEn: latestVersion ? latestVersion.notes_en : '',
    totalSizeBytes,
    releasedAt: latestVersion ? latestVersion.released_at : new Date().toISOString(),
    files,
  };

  const signature = signManifestPayload(JSON.stringify(corePayload));
  res.json({
    ...corePayload,
    signature,
    publicKey: signingKeys.publicKeyPem,
  });
});

app.get('/api/v1/news', (req, res) => {
  const rows = db.prepare('SELECT * FROM news ORDER BY pinned DESC, published_at DESC').all();
  res.json(
    rows.map((r) => ({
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
});

app.get('/api/v1/versions', (req, res) => {
  const rows = db.prepare('SELECT * FROM versions ORDER BY released_at DESC').all();
  const totalBytes = db.prepare('SELECT COALESCE(SUM(size_bytes), 0) AS total FROM manifest_files').get().total;
  res.json(
    rows.map((v) => ({
      version: v.version,
      releaseType: v.release_type,
      notesAr: v.notes_ar,
      notesEn: v.notes_en,
      totalSizeBytes: totalBytes,
      releasedAt: v.released_at,
    })),
  );
});

// Resumable HTTP Range file streaming with strict path confinement
app.get('/api/v1/files/*', (req, res) => {
  try {
    const rawPath = req.params[0];
    const { resolved } = resolveSafeChild(FILES_DIR, rawPath);
    if (!fs.existsSync(resolved) || !fs.statSync(resolved).isFile()) {
      return res.status(404).json({ error: 'File not found' });
    }
    const stat = fs.statSync(resolved);
    const total = stat.size;
    const range = req.headers.range;

    res.setHeader('Accept-Ranges', 'bytes');
    res.setHeader('Content-Type', 'application/octet-stream');

    if (range) {
      const match = /bytes=(\d+)-(\d*)/.exec(range);
      if (!match) return res.status(416).end();
      const start = Number(match[1]);
      const end = match[2] ? Math.min(Number(match[2]), total - 1) : total - 1;
      if (start >= total || start > end) return res.status(416).end();
      res.status(206);
      res.setHeader('Content-Range', `bytes ${start}-${end}/${total}`);
      res.setHeader('Content-Length', end - start + 1);
      fs.createReadStream(resolved, { start, end }).pipe(res);
    } else {
      res.setHeader('Content-Length', total);
      fs.createReadStream(resolved).pipe(res);
    }
  } catch (err) {
    res.status(400).json({ error: 'Invalid file path' });
  }
});

app.post('/api/v1/telemetry/download', (req, res) => {
  const { eventType, manifestVersion, filePath, errorDetail, appVersion } = req.body || {};
  const allowed = ['download_complete', 'download_failed', 'rollback', 'repair_complete'];
  if (!allowed.includes(eventType)) {
    return res.status(400).json({ error: 'Invalid eventType' });
  }
  db.prepare(`
    INSERT INTO telemetry (event_type, manifest_version, file_path, error_detail, app_version, created_at)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(
    eventType,
    String(manifestVersion || ''),
    filePath ? String(filePath).slice(0, 260) : null,
    errorDetail ? String(errorDetail).slice(0, 400) : null,
    String(appVersion || ''),
    new Date().toISOString(),
  );
  res.json({ ok: true });
});

// ---------- Admin Auth Endpoints ----------
app.get('/api/admin/auth/status', (req, res) => {
  res.json({ configured: isAdminConfigured() });
});

app.post('/api/admin/auth/bootstrap', (req, res) => {
  if (isAdminConfigured()) {
    return res.status(403).json({ error: 'Admin password already configured' });
  }
  const password = String((req.body && req.body.password) || '');
  if (password.length < 8) {
    return res.status(400).json({ error: 'Password must be at least 8 characters' });
  }
  const salt = crypto.randomBytes(16).toString('hex');
  const hash = hashPassword(password, salt);
  db.prepare('INSERT INTO admin_auth (id, salt, password_hash, created_at) VALUES (1, ?, ?, ?)').run(
    salt,
    hash,
    new Date().toISOString(),
  );
  const token = crypto.randomBytes(32).toString('hex');
  activeSessions.set(token, { expiresAt: Date.now() + SESSION_TTL_MS });
  res.json({ token });
});

app.post('/api/admin/auth/login', (req, res) => {
  const password = String((req.body && req.body.password) || '');
  if (!verifyAdminPassword(password)) {
    return res.status(401).json({ error: 'Invalid credentials' });
  }
  const token = crypto.randomBytes(32).toString('hex');
  activeSessions.set(token, { expiresAt: Date.now() + SESSION_TTL_MS });
  res.json({ token });
});

app.post('/api/admin/auth/logout', requireAdminAuth, (req, res) => {
  const token = (req.headers.authorization || '').slice(7).trim();
  activeSessions.delete(token);
  res.json({ ok: true });
});

// ---------- Protected Admin Endpoints ----------
app.put('/api/admin/branding', requireAdminAuth, (req, res) => {
  const b = req.body || {};
  for (const field of ['logoUrl', 'splashBgUrl', 'homeBgUrl', 'discordUrl', 'websiteUrl', 'supportUrl']) {
    if (b[field] && !isSafeHttpUrl(b[field])) {
      return res.status(400).json({ error: `Invalid URL in ${field}` });
    }
  }
  db.prepare(`
    UPDATE branding SET
      server_name = ?, server_host = ?, server_port = ?,
      logo_url = ?, splash_bg_url = ?, home_bg_url = ?,
      discord_url = ?, website_url = ?, support_url = ?, latest_version = ?
    WHERE id = 1
  `).run(
    String(b.serverName || 'ميامي ار بي').slice(0, 60),
    String(b.serverHost || '45.154.98.154').slice(0, 120),
    Math.min(65535, Math.max(1, Number(b.serverPort || 7793))),
    b.logoUrl || null,
    b.splashBgUrl || null,
    b.homeBgUrl || null,
    String(b.discordUrl || 'https://discord.gg/pQWK9BeSw'),
    String(b.websiteUrl || 'https://discord.gg/pQWK9BeSw'),
    String(b.supportUrl || 'https://discord.gg/pQWK9BeSw'),
    String(b.latestManifestVersion || '1.0.0').slice(0, 32),
  );
  res.json({ ok: true });
});

app.post('/api/admin/versions', requireAdminAuth, (req, res) => {
  const v = req.body || {};
  const version = String(v.version || '').trim();
  if (!version) return res.status(400).json({ error: 'Version is required' });
  const releaseType = ['mandatory', 'optional', 'urgent'].includes(v.releaseType) ? v.releaseType : 'optional';
  db.prepare(`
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
  `).run(
    version,
    releaseType,
    String(v.titleAr || 'تحديث جديد'),
    String(v.titleEn || 'New Update'),
    String(v.notesAr || ''),
    String(v.notesEn || ''),
    String(v.minAppVersion || '1.0.0'),
    new Date().toISOString(),
  );
  db.prepare('UPDATE branding SET latest_version = ? WHERE id = 1').run(version);
  res.json({ ok: true, version });
});

app.post('/api/admin/files/upload', requireAdminAuth, upload.single('file'), async (req, res) => {
  if (!req.file) return res.status(400).json({ error: 'No file uploaded' });
  const versionTag = String(req.body.versionTag || '1.0.0');
  const fileType = req.body.fileType === 'APK' ? 'APK' : 'DATA';
  const relativeDir = String(req.body.relativePath || req.file.originalname);

  try {
    if (req.file.originalname.toLowerCase().endsWith('.zip') && req.body.extractZip === 'true') {
      const zip = new AdmZip(req.file.path);
      const entries = zip.getEntries();
      const added = [];
      for (const entry of entries) {
        if (entry.isDirectory) continue;
        const { normalized, resolved } = resolveSafeChild(FILES_DIR, entry.entryName);
        fs.mkdirSync(path.dirname(resolved), { recursive: true });
        fs.writeFileSync(resolved, entry.getData());
        const hash = await sha256File(resolved);
        const size = fs.statSync(resolved).size;
        db.prepare(`
          INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, updated_at)
          VALUES (?, ?, ?, 'DATA', 1, ?, ?)
          ON CONFLICT(path) DO UPDATE SET
            sha256 = excluded.sha256, size_bytes = excluded.size_bytes,
            version_tag = excluded.version_tag, updated_at = excluded.updated_at
        `).run(normalized, hash, size, versionTag, new Date().toISOString());
        added.push({ path: normalized, sha256: hash, sizeBytes: size });
      }
      fs.unlinkSync(req.file.path);
      return res.json({ ok: true, extractedCount: added.length, files: added });
    }

    const { normalized, resolved } = resolveSafeChild(FILES_DIR, relativeDir);
    fs.mkdirSync(path.dirname(resolved), { recursive: true });
    fs.renameSync(req.file.path, resolved);
    const hash = await sha256File(resolved);
    const size = fs.statSync(resolved).size;
    db.prepare(`
      INSERT INTO manifest_files (path, sha256, size_bytes, file_type, required, version_tag, updated_at)
      VALUES (?, ?, ?, ?, 1, ?, ?)
      ON CONFLICT(path) DO UPDATE SET
        sha256 = excluded.sha256, size_bytes = excluded.size_bytes,
        file_type = excluded.file_type, version_tag = excluded.version_tag, updated_at = excluded.updated_at
    `).run(normalized, hash, size, fileType, versionTag, new Date().toISOString());
    res.json({ ok: true, path: normalized, sha256: hash, sizeBytes: size });
  } catch (err) {
    if (fs.existsSync(req.file.path)) fs.unlinkSync(req.file.path);
    res.status(400).json({ error: err.message });
  }
});

app.get('/api/admin/files', requireAdminAuth, (req, res) => {
  res.json(db.prepare('SELECT * FROM manifest_files ORDER BY updated_at DESC').all());
});

app.delete('/api/admin/files', requireAdminAuth, (req, res) => {
  try {
    const { normalized, resolved } = resolveSafeChild(FILES_DIR, String(req.body.path || ''));
    if (fs.existsSync(resolved)) fs.unlinkSync(resolved);
    db.prepare('DELETE FROM manifest_files WHERE path = ?').run(normalized);
    res.json({ ok: true });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/admin/news', requireAdminAuth, (req, res) => {
  const n = req.body || {};
  const id = n.id ? String(n.id) : crypto.randomUUID();
  if (n.imageUrl && !isSafeHttpUrl(n.imageUrl)) {
    return res.status(400).json({ error: 'Invalid imageUrl' });
  }
  db.prepare(`
    INSERT INTO news (id, title_ar, title_en, body_ar, body_en, category, image_url, pinned, published_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
    ON CONFLICT(id) DO UPDATE SET
      title_ar = excluded.title_ar, title_en = excluded.title_en,
      body_ar = excluded.body_ar, body_en = excluded.body_en,
      category = excluded.category, image_url = excluded.image_url,
      pinned = excluded.pinned
  `).run(
    id,
    String(n.titleAr || ''),
    String(n.titleEn || ''),
    String(n.bodyAr || ''),
    String(n.bodyEn || ''),
    ['update', 'event', 'contest', 'maintenance', 'announcement'].includes(n.category) ? n.category : 'announcement',
    n.imageUrl || null,
    n.pinned ? 1 : 0,
    new Date().toISOString().slice(0, 10),
  );
  res.json({ ok: true, id });
});

app.delete('/api/admin/news/:id', requireAdminAuth, (req, res) => {
  db.prepare('DELETE FROM news WHERE id = ?').run(req.params.id);
  res.json({ ok: true });
});

app.get('/api/admin/stats', requireAdminAuth, (req, res) => {
  const summary = db.prepare(`
    SELECT event_type, COUNT(*) AS total
    FROM telemetry GROUP BY event_type
  `).all();
  const recentFailures = db.prepare(`
    SELECT * FROM telemetry WHERE event_type IN ('download_failed', 'rollback')
    ORDER BY created_at DESC LIMIT 25
  `).all();
  res.json({ summary, recentFailures });
});

app.listen(PORT, () => {
  console.log(`Miami RP LauncherAPI listening on http://localhost:${PORT}`);
  console.log(`Admin Panel available at http://localhost:${PORT}/admin`);
});
