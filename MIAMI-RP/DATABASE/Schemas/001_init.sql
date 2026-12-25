-- MIAMI RP MOBILE — Core Relational Database Schema (SQLite / PostgreSQL portable design)
-- Migration 001: Accounts, Characters, World Entities, Economy, Factions, Admin, Versioning

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS schema_migrations (
  version TEXT PRIMARY KEY,
  applied_at TEXT NOT NULL
);

-- 1. Accounts & Sessions
CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT NOT NULL UNIQUE,
  email TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  password_salt TEXT NOT NULL,
  admin_role_id INTEGER REFERENCES admin_roles(id) ON DELETE SET NULL,
  failed_login_attempts INTEGER NOT NULL DEFAULT 0,
  locked_until TEXT,
  is_verified INTEGER NOT NULL DEFAULT 0,
  last_login_at TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions (
  token_hash TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_label TEXT,
  ip_address TEXT,
  expires_at TEXT NOT NULL,
  revoked_at TEXT,
  created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_sessions_user ON sessions(user_id);
CREATE INDEX IF NOT EXISTS idx_sessions_expires ON sessions(expires_at);

CREATE TABLE IF NOT EXISTS login_history (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  username_attempted TEXT NOT NULL,
  ip_address TEXT,
  device_label TEXT,
  succeeded INTEGER NOT NULL,
  failure_reason TEXT,
  created_at TEXT NOT NULL
);

-- 2. Factions & Jobs (referenced by characters)
CREATE TABLE IF NOT EXISTS factions (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT NOT NULL UNIQUE,
  name_ar TEXT NOT NULL,
  name_en TEXT NOT NULL,
  faction_type TEXT NOT NULL CHECK (faction_type IN ('police', 'medical', 'government', 'civilian', 'gang')),
  created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS jobs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT NOT NULL UNIQUE,
  name_ar TEXT NOT NULL,
  name_en TEXT NOT NULL,
  description_ar TEXT NOT NULL,
  description_en TEXT NOT NULL,
  base_salary INTEGER NOT NULL CHECK (base_salary >= 0),
  min_level INTEGER NOT NULL DEFAULT 1,
  district TEXT NOT NULL,
  is_active INTEGER NOT NULL DEFAULT 1
);

-- 3. Characters & Appearance
CREATE TABLE IF NOT EXISTS characters (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  first_name TEXT NOT NULL,
  last_name TEXT NOT NULL,
  full_name TEXT NOT NULL UNIQUE,
  gender TEXT NOT NULL CHECK (gender IN ('male', 'female', 'other')),
  health REAL NOT NULL DEFAULT 100.0 CHECK (health >= 0 AND health <= 100),
  armor REAL NOT NULL DEFAULT 0.0 CHECK (armor >= 0 AND armor <= 100),
  hunger REAL NOT NULL DEFAULT 100.0 CHECK (hunger >= 0 AND hunger <= 100),
  cash INTEGER NOT NULL DEFAULT 1500 CHECK (cash >= 0),
  reputation INTEGER NOT NULL DEFAULT 0,
  play_time_seconds INTEGER NOT NULL DEFAULT 0,
  job_id INTEGER REFERENCES jobs(id) ON DELETE SET NULL,
  faction_id INTEGER REFERENCES factions(id) ON DELETE SET NULL,
  pos_x REAL NOT NULL DEFAULT 0.0,
  pos_y REAL NOT NULL DEFAULT 2.0,
  pos_z REAL NOT NULL DEFAULT 0.0,
  rot_y REAL NOT NULL DEFAULT 0.0,
  district TEXT NOT NULL DEFAULT 'downtown',
  is_active INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_characters_user ON characters(user_id);

CREATE TABLE IF NOT EXISTS character_appearance (
  character_id INTEGER PRIMARY KEY REFERENCES characters(id) ON DELETE CASCADE,
  skin_tone TEXT NOT NULL DEFAULT 'medium',
  hair_style TEXT NOT NULL DEFAULT 'short_01',
  hair_color TEXT NOT NULL DEFAULT '#1a1a1a',
  outfit_id TEXT NOT NULL DEFAULT 'starter_casual_01',
  accessories_json TEXT NOT NULL DEFAULT '[]',
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS faction_members (
  character_id INTEGER PRIMARY KEY REFERENCES characters(id) ON DELETE CASCADE,
  faction_id INTEGER NOT NULL REFERENCES factions(id) ON DELETE CASCADE,
  rank_level INTEGER NOT NULL DEFAULT 1 CHECK (rank_level >= 1),
  rank_title TEXT NOT NULL,
  joined_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS job_progress (
  character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  job_id INTEGER NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
  xp INTEGER NOT NULL DEFAULT 0 CHECK (xp >= 0),
  level INTEGER NOT NULL DEFAULT 1 CHECK (level >= 1),
  completed_tasks INTEGER NOT NULL DEFAULT 0,
  updated_at TEXT NOT NULL,
  PRIMARY KEY (character_id, job_id)
);

-- 4. Economy & Banking
CREATE TABLE IF NOT EXISTS bank_accounts (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  character_id INTEGER NOT NULL UNIQUE REFERENCES characters(id) ON DELETE CASCADE,
  account_number TEXT NOT NULL UNIQUE,
  balance INTEGER NOT NULL DEFAULT 5000 CHECK (balance >= 0),
  is_frozen INTEGER NOT NULL DEFAULT 0,
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS transactions (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  idempotency_key TEXT UNIQUE,
  tx_type TEXT NOT NULL CHECK (tx_type IN ('deposit', 'withdraw', 'transfer', 'purchase', 'sale', 'salary', 'fine', 'admin_adjust')),
  from_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  to_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  amount INTEGER NOT NULL CHECK (amount > 0),
  currency_pool TEXT NOT NULL CHECK (currency_pool IN ('cash', 'bank')),
  description TEXT NOT NULL,
  created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_tx_from ON transactions(from_character_id);
CREATE INDEX IF NOT EXISTS idx_tx_to ON transactions(to_character_id);
CREATE INDEX IF NOT EXISTS idx_tx_created ON transactions(created_at);

-- 5. Vehicles & Ownership
CREATE TABLE IF NOT EXISTS vehicles (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  model_code TEXT NOT NULL,
  category TEXT NOT NULL CHECK (category IN ('sedan', 'suv', 'sports', 'supercar', 'pickup', 'motorcycle', 'emergency', 'utility')),
  plate_number TEXT NOT NULL UNIQUE,
  color_hex TEXT NOT NULL DEFAULT '#1f2937',
  fuel REAL NOT NULL DEFAULT 100.0 CHECK (fuel >= 0 AND fuel <= 100),
  health REAL NOT NULL DEFAULT 1000.0 CHECK (health >= 0 AND health <= 1000),
  is_locked INTEGER NOT NULL DEFAULT 1,
  garage_id TEXT,
  pos_x REAL NOT NULL DEFAULT 0.0,
  pos_y REAL NOT NULL DEFAULT 1.0,
  pos_z REAL NOT NULL DEFAULT 0.0,
  rot_y REAL NOT NULL DEFAULT 0.0,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS vehicle_ownership (
  vehicle_id INTEGER PRIMARY KEY REFERENCES vehicles(id) ON DELETE CASCADE,
  owner_character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  registered_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_vehicle_owner ON vehicle_ownership(owner_character_id);

-- 6. Properties & Ownership
CREATE TABLE IF NOT EXISTS properties (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT NOT NULL UNIQUE,
  property_type TEXT NOT NULL CHECK (property_type IN ('house', 'apartment', 'shop', 'garage', 'office')),
  district TEXT NOT NULL,
  price INTEGER NOT NULL CHECK (price >= 0),
  rent_price INTEGER NOT NULL DEFAULT 0 CHECK (rent_price >= 0),
  pos_x REAL NOT NULL,
  pos_y REAL NOT NULL,
  pos_z REAL NOT NULL,
  parking_slots INTEGER NOT NULL DEFAULT 1,
  is_for_sale INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS property_ownership (
  property_id INTEGER PRIMARY KEY REFERENCES properties(id) ON DELETE CASCADE,
  owner_character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  ownership_type TEXT NOT NULL CHECK (ownership_type IN ('owned', 'rented')),
  bills_due INTEGER NOT NULL DEFAULT 0 CHECK (bills_due >= 0),
  acquired_at TEXT NOT NULL
);

-- 7. Inventory & Items
CREATE TABLE IF NOT EXISTS inventory_items (
  id TEXT PRIMARY KEY,
  name_ar TEXT NOT NULL,
  name_en TEXT NOT NULL,
  description_ar TEXT NOT NULL,
  description_en TEXT NOT NULL,
  icon_key TEXT NOT NULL,
  category TEXT NOT NULL CHECK (category IN ('consumable', 'tool', 'clothing', 'document', 'misc')),
  weight REAL NOT NULL DEFAULT 0.1 CHECK (weight >= 0),
  stack_limit INTEGER NOT NULL DEFAULT 10 CHECK (stack_limit >= 1),
  base_price INTEGER NOT NULL DEFAULT 0 CHECK (base_price >= 0)
);

CREATE TABLE IF NOT EXISTS inventory (
  character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  item_id TEXT NOT NULL REFERENCES inventory_items(id) ON DELETE RESTRICT,
  quantity INTEGER NOT NULL CHECK (quantity > 0),
  updated_at TEXT NOT NULL,
  PRIMARY KEY (character_id, item_id)
);

-- 8. Police & Medical Systems
CREATE TABLE IF NOT EXISTS fines (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  target_character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  officer_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  reason TEXT NOT NULL,
  amount INTEGER NOT NULL CHECK (amount > 0),
  is_paid INTEGER NOT NULL DEFAULT 0,
  issued_at TEXT NOT NULL,
  paid_at TEXT
);

CREATE TABLE IF NOT EXISTS jail_records (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  target_character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  officer_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  reason TEXT NOT NULL,
  duration_seconds INTEGER NOT NULL CHECK (duration_seconds > 0),
  started_at TEXT NOT NULL,
  release_at TEXT NOT NULL,
  released_early INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS medical_records (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  patient_character_id INTEGER NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
  medic_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  diagnosis TEXT NOT NULL,
  treatment TEXT NOT NULL,
  cost INTEGER NOT NULL DEFAULT 0 CHECK (cost >= 0),
  created_at TEXT NOT NULL
);

-- 9. Moderation, Reports, Roles & Admin Logs
CREATE TABLE IF NOT EXISTS admin_roles (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT NOT NULL UNIQUE,
  name_ar TEXT NOT NULL,
  name_en TEXT NOT NULL,
  priority INTEGER NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS admin_permissions (
  role_id INTEGER NOT NULL REFERENCES admin_roles(id) ON DELETE CASCADE,
  permission_key TEXT NOT NULL,
  PRIMARY KEY (role_id, permission_key)
);

CREATE TABLE IF NOT EXISTS player_reports (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  reporter_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  target_character_id INTEGER REFERENCES characters(id) ON DELETE SET NULL,
  category TEXT NOT NULL,
  details TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'reviewing', 'resolved', 'dismissed')),
  handled_by_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL,
  resolved_at TEXT
);

CREATE TABLE IF NOT EXISTS bans (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  admin_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  reason TEXT NOT NULL,
  expires_at TEXT,
  is_active INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL,
  lifted_at TEXT
);

CREATE TABLE IF NOT EXISTS warnings (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  admin_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  reason TEXT NOT NULL,
  created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS admin_logs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  admin_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  target_id TEXT,
  action TEXT NOT NULL,
  reason TEXT,
  result TEXT NOT NULL,
  created_at TEXT NOT NULL
);

-- 10. Server Settings, Announcements & Game Versions
CREATE TABLE IF NOT EXISTS server_settings (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS announcements (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title_ar TEXT NOT NULL,
  title_en TEXT NOT NULL,
  body_ar TEXT NOT NULL,
  body_en TEXT NOT NULL,
  priority TEXT NOT NULL DEFAULT 'normal' CHECK (priority IN ('normal', 'important', 'emergency')),
  published_by_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS game_versions (
  version TEXT PRIMARY KEY,
  build_number INTEGER NOT NULL UNIQUE,
  min_compatible_build INTEGER NOT NULL,
  release_notes_ar TEXT NOT NULL,
  release_notes_en TEXT NOT NULL,
  is_required INTEGER NOT NULL DEFAULT 0,
  maintenance_mode INTEGER NOT NULL DEFAULT 0,
  download_url TEXT,
  sha256 TEXT,
  released_at TEXT NOT NULL
);
