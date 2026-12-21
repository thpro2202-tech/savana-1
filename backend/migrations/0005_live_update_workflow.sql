-- Owner-Approved Live Update Workflow (additive migration)
-- Preserves all existing tables, schemas, and records from migrations 0001..0004.

CREATE TABLE IF NOT EXISTS content_lifecycle_items (
  id TEXT PRIMARY KEY,
  content_type TEXT NOT NULL CHECK (content_type IN ('map', 'announcement', 'asset', 'config')),
  content_id TEXT NOT NULL,
  display_name TEXT NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  min_client_version INTEGER NOT NULL DEFAULT 1,
  workflow_status TEXT NOT NULL CHECK (
    workflow_status IN (
      'DRAFT',
      'PREVIEW_READY',
      'TESTING',
      'APPROVED',
      'PUBLISHED',
      'UNPUBLISHED',
      'ROLLED_BACK'
    )
  ),
  preview_enabled INTEGER NOT NULL DEFAULT 0,
  test_status TEXT NOT NULL DEFAULT 'NOT_STARTED' CHECK (
    test_status IN ('NOT_STARTED', 'IN_PROGRESS', 'PASSED', 'FAILED')
  ),
  download_status TEXT NOT NULL DEFAULT 'PENDING',
  sha256_verified INTEGER NOT NULL DEFAULT 0,
  compatibility_ok INTEGER NOT NULL DEFAULT 0,
  map_load_status TEXT NOT NULL DEFAULT 'N/A',
  asset_validation_status TEXT NOT NULL DEFAULT 'PENDING',
  test_error TEXT,
  test_notes TEXT,
  tested_at INTEGER,
  tested_by TEXT,
  approved_at INTEGER,
  approved_by TEXT,
  rejected_reason TEXT,
  published_at INTEGER,
  published_by TEXT,
  published_release_version INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  UNIQUE (content_type, content_id)
);

CREATE INDEX IF NOT EXISTS idx_lifecycle_status_updated
  ON content_lifecycle_items(workflow_status, updated_at DESC);

CREATE INDEX IF NOT EXISTS idx_lifecycle_type_id
  ON content_lifecycle_items(content_type, content_id);
