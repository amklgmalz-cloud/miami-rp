-- Miami RP (ميامي ار بي) Launcher — Cloudflare D1 SQLite Schema

CREATE TABLE IF NOT EXISTS admin_auth (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  salt_hex TEXT NOT NULL,
  password_hash_hex TEXT NOT NULL,
  iterations INTEGER NOT NULL DEFAULT 100000,
  created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS admin_sessions (
  token_hash TEXT PRIMARY KEY,
  expires_at INTEGER NOT NULL,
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
  external_url TEXT,
  storage_mode TEXT NOT NULL DEFAULT 'EXTERNAL',
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS d1_file_chunks (
  path TEXT NOT NULL,
  chunk_index INTEGER NOT NULL,
  data_base64 TEXT NOT NULL,
  PRIMARY KEY (path, chunk_index)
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

CREATE TABLE IF NOT EXISTS gitops_state (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  release_id TEXT NOT NULL,
  applied_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS server_host_state (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  online INTEGER NOT NULL DEFAULT 1,
  max_players INTEGER NOT NULL DEFAULT 50,
  motd TEXT NOT NULL DEFAULT 'مرحبا بك في ميامي ار بي',
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS active_players (
  player_id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  x REAL NOT NULL DEFAULT 0,
  y REAL NOT NULL DEFAULT 0,
  z REAL NOT NULL DEFAULT 18,
  yaw REAL NOT NULL DEFAULT 0,
  shirt INTEGER NOT NULL DEFAULT 0,
  hat INTEGER NOT NULL DEFAULT 0,
  car_index INTEGER NOT NULL DEFAULT -1,
  last_seen INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS server_chat (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  player_id TEXT NOT NULL,
  name TEXT NOT NULL,
  text TEXT NOT NULL,
  created_at TEXT NOT NULL
);

INSERT OR IGNORE INTO server_host_state (id, online, max_players, motd, updated_at)
VALUES (1, 1, 50, 'مرحبا بك في ميامي ار بي', '2026-12-25T00:00:00.000Z');

-- Default Miami RP branding seed
INSERT OR IGNORE INTO branding (
  id, server_name, server_host, server_port, logo_url, splash_bg_url, home_bg_url,
  discord_url, website_url, support_url, latest_version
) VALUES (
  1,
  'ميامي ار بي',
  'miami-rp.amklgmalz.workers.dev',
  443,
  NULL,
  NULL,
  NULL,
  'https://discord.gg/pQWK9BeSw',
  'https://discord.gg/pQWK9BeSw',
  'https://discord.gg/pQWK9BeSw',
  '1.0.5-mylife-host50'
);

