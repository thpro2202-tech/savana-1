-- Live Content Management System (CMS) additive schema for Savanna Strike
-- Preserves all existing tables and data from migrations 0001..0003.

CREATE TABLE IF NOT EXISTS content_assets (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  kind TEXT NOT NULL CHECK (kind IN ('map_bundle', 'banner_image', 'icon')),
  mime_type TEXT NOT NULL,
  byte_size INTEGER NOT NULL,
  sha256 TEXT NOT NULL,
  storage_backend TEXT NOT NULL CHECK (storage_backend IN ('d1', 'r2')),
  r2_key TEXT,
  created_by TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  created_at INTEGER NOT NULL,
  deleted_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_content_assets_kind_created ON content_assets(kind, created_at DESC);

CREATE TABLE IF NOT EXISTS content_asset_blobs (
  asset_id TEXT PRIMARY KEY REFERENCES content_assets(id) ON DELETE CASCADE,
  data_base64 TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS content_maps (
  id TEXT PRIMARY KEY,
  map_key TEXT NOT NULL,
  version INTEGER NOT NULL,
  mode TEXT NOT NULL CHECK (mode IN ('parkour', 'shooter')),
  display_name_fa TEXT NOT NULL,
  display_name_en TEXT NOT NULL,
  description_fa TEXT NOT NULL,
  description_en TEXT NOT NULL,
  schema_version INTEGER NOT NULL DEFAULT 1,
  min_client_version INTEGER NOT NULL DEFAULT 1,
  asset_id TEXT NOT NULL REFERENCES content_assets(id) ON DELETE RESTRICT,
  sha256 TEXT NOT NULL,
  byte_size INTEGER NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('draft', 'published', 'unpublished')),
  created_by TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  created_at INTEGER NOT NULL,
  published_at INTEGER,
  UNIQUE (map_key, version)
);

CREATE INDEX IF NOT EXISTS idx_content_maps_status_mode ON content_maps(status, mode, created_at DESC);

CREATE TABLE IF NOT EXISTS content_announcements (
  id TEXT PRIMARY KEY,
  kind TEXT NOT NULL CHECK (kind IN ('news', 'update', 'event')),
  title_fa TEXT NOT NULL,
  title_en TEXT NOT NULL,
  body_fa TEXT NOT NULL,
  body_en TEXT NOT NULL,
  banner_asset_id TEXT REFERENCES content_assets(id) ON DELETE SET NULL,
  starts_at INTEGER,
  ends_at INTEGER,
  priority INTEGER NOT NULL DEFAULT 0,
  min_client_version INTEGER NOT NULL DEFAULT 1,
  status TEXT NOT NULL CHECK (status IN ('draft', 'published', 'unpublished')),
  created_by TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  created_at INTEGER NOT NULL,
  published_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_content_announcements_status_prio
  ON content_announcements(status, priority DESC, created_at DESC);

CREATE TABLE IF NOT EXISTS content_config_releases (
  version INTEGER PRIMARY KEY AUTOINCREMENT,
  config_json TEXT NOT NULL,
  note TEXT NOT NULL,
  min_client_version INTEGER NOT NULL DEFAULT 1,
  status TEXT NOT NULL CHECK (status IN ('draft', 'published', 'rolled_back')),
  created_by TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  created_at INTEGER NOT NULL,
  published_at INTEGER
);

CREATE TABLE IF NOT EXISTS content_releases (
  id TEXT PRIMARY KEY,
  release_version INTEGER NOT NULL UNIQUE,
  summary TEXT NOT NULL,
  manifest_json TEXT NOT NULL,
  min_client_version INTEGER NOT NULL DEFAULT 1,
  status TEXT NOT NULL CHECK (status IN ('published', 'rolled_back')),
  created_by TEXT NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
  created_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_content_releases_version ON content_releases(release_version DESC);

CREATE TABLE IF NOT EXISTS content_state (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  active_release_version INTEGER NOT NULL DEFAULT 0,
  active_config_version INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL
);

INSERT OR IGNORE INTO content_state (id, active_release_version, active_config_version, updated_at)
VALUES (1, 0, 0, 0);
