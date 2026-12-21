import type { Env } from './types';
import {
  buildCurrentLiveSnapshot,
  CMS_MAP_SCHEMA_VERSION,
  detectImageMimeFromMagic,
  getActiveConfig,
  getPublicContentManifest,
  readCmsAssetBytes,
  sanitizeCmsText,
  sha256Hex,
  validateRemoteGameConfig,
  validateSavannaMapBundle,
  type PublishedAnnouncementEntry,
  type PublishedMapEntry,
  type ReleaseManifestSnapshot,
  type RemoteGameConfig,
} from './cms';

export type WorkflowContentType = 'map' | 'announcement' | 'asset' | 'config';

export type WorkflowStatus =
  | 'DRAFT'
  | 'PREVIEW_READY'
  | 'TESTING'
  | 'APPROVED'
  | 'PUBLISHED'
  | 'UNPUBLISHED'
  | 'ROLLED_BACK';

export type TestResultStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'PASSED' | 'FAILED';

export interface WorkflowItemDto {
  id: string;
  contentType: WorkflowContentType;
  contentId: string;
  displayName: string;
  version: number;
  minClientVersion: number;
  workflowStatus: WorkflowStatus;
  previewEnabled: boolean;
  testStatus: TestResultStatus;
  downloadStatus: string;
  sha256Verified: boolean;
  compatibilityOk: boolean;
  mapLoadStatus: string;
  assetValidationStatus: string;
  testError: string | null;
  testNotes: string | null;
  testedAt: number | null;
  testedBy: string | null;
  approvedAt: number | null;
  approvedBy: string | null;
  rejectedReason: string | null;
  publishedAt: number | null;
  publishedBy: string | null;
  publishedReleaseVersion: number | null;
  createdAt: number;
  updatedAt: number;
  previewPath: string | null;
  meta: Record<string, unknown>;
}

export interface ValidationCheckReport {
  ok: boolean;
  contentType: WorkflowContentType;
  contentId: string;
  displayName: string;
  version: number;
  minClientVersion: number;
  downloadStatus: 'OK' | 'FAILED' | 'N/A';
  sha256Verified: boolean;
  compatibilityOk: boolean;
  mapLoadStatus: 'OK' | 'FAILED' | 'N/A';
  assetValidationStatus: 'OK' | 'FAILED' | 'N/A';
  errorDetails: string | null;
  checks: Array<{ name: string; ok: boolean; detail: string }>;
}

export interface OwnerPreviewManifest extends ReleaseManifestSnapshot {
  isPreview: true;
  previewItems: Array<{
    contentType: WorkflowContentType;
    contentId: string;
    displayName: string;
    workflowStatus: WorkflowStatus;
  }>;
  previewAssets: Array<{
    id: string;
    name: string;
    kind: string;
    mimeType: string;
    fileSize: number;
    sha256: string;
    downloadPath: string;
  }>;
}

export function lifecycleKey(contentType: WorkflowContentType, contentId: string): string {
  return `${contentType}:${contentId}`;
}

export function isValidWorkflowType(raw: string): raw is WorkflowContentType {
  return raw === 'map' || raw === 'announcement' || raw === 'asset' || raw === 'config';
}

function legacyStatusToWorkflow(legacyStatus: string): WorkflowStatus {
  switch (legacyStatus) {
    case 'published':
      return 'PUBLISHED';
    case 'unpublished':
      return 'UNPUBLISHED';
    case 'rolled_back':
      return 'ROLLED_BACK';
    default:
      return 'DRAFT';
  }
}

export async function ensureLifecycleRow(
  db: D1Database,
  params: {
    contentType: WorkflowContentType;
    contentId: string;
    displayName: string;
    version: number;
    minClientVersion: number;
    workflowStatus?: WorkflowStatus;
    nowMs?: number;
  }
): Promise<string> {
  const nowMs = params.nowMs ?? Date.now();
  const id = lifecycleKey(params.contentType, params.contentId);
  const status: WorkflowStatus = params.workflowStatus ?? 'DRAFT';
  await db
    .prepare(
      `INSERT OR IGNORE INTO content_lifecycle_items (
         id, content_type, content_id, display_name, version, min_client_version,
         workflow_status, preview_enabled, test_status, download_status,
         sha256_verified, compatibility_ok, map_load_status, asset_validation_status,
         created_at, updated_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'NOT_STARTED', 'PENDING', 0, 0, ?, 'PENDING', ?, ?)`
    )
    .bind(
      id,
      params.contentType,
      params.contentId,
      sanitizeCmsText(params.displayName, 100) || params.contentId,
      Math.max(1, Math.floor(params.version)),
      Math.max(1, Math.floor(params.minClientVersion)),
      status,
      params.contentType === 'map' ? 'PENDING' : 'N/A',
      nowMs,
      nowMs
    )
    .run();
  return id;
}

/**
 * Ensures any pre-existing records from migration 0004 have matching rows in
 * content_lifecycle_items without ever promoting or publishing drafts.
 */
export async function syncAllLifecycleItems(db: D1Database): Promise<void> {
  const nowMs = Date.now();
  const [maps, anns, assets, configs] = await Promise.all([
    db
      .prepare(
        `SELECT id, map_key, version, display_name_en, min_client_version, status, created_at
         FROM content_maps`
      )
      .all<{
        id: string;
        map_key: string;
        version: number;
        display_name_en: string;
        min_client_version: number;
        status: string;
        created_at: number;
      }>(),
    db
      .prepare(
        `SELECT id, title_en, min_client_version, status, created_at
         FROM content_announcements`
      )
      .all<{
        id: string;
        title_en: string;
        min_client_version: number;
        status: string;
        created_at: number;
      }>(),
    db
      .prepare(
        `SELECT id, name, kind, created_at
         FROM content_assets
         WHERE deleted_at IS NULL AND kind IN ('banner_image', 'icon')`
      )
      .all<{
        id: string;
        name: string;
        kind: string;
        created_at: number;
      }>(),
    db
      .prepare(
        `SELECT version, note, min_client_version, status, created_at
         FROM content_config_releases`
      )
      .all<{
        version: number;
        note: string;
        min_client_version: number;
        status: string;
        created_at: number;
      }>(),
  ]);

  const stmts: D1PreparedStatement[] = [];
  for (const m of maps.results) {
    const id = lifecycleKey('map', m.id);
    stmts.push(
      db
        .prepare(
          `INSERT OR IGNORE INTO content_lifecycle_items (
             id, content_type, content_id, display_name, version, min_client_version,
             workflow_status, preview_enabled, test_status, download_status,
             sha256_verified, compatibility_ok, map_load_status, asset_validation_status,
             created_at, updated_at
           ) VALUES (?, 'map', ?, ?, ?, ?, ?, 0, 'NOT_STARTED', 'PENDING', 0, 0, 'PENDING', 'PENDING', ?, ?)`
        )
        .bind(id, m.id, `${m.display_name_en} (${m.map_key})`, m.version, m.min_client_version, legacyStatusToWorkflow(m.status), m.created_at, nowMs)
    );
  }
  for (const a of anns.results) {
    const id = lifecycleKey('announcement', a.id);
    stmts.push(
      db
        .prepare(
          `INSERT OR IGNORE INTO content_lifecycle_items (
             id, content_type, content_id, display_name, version, min_client_version,
             workflow_status, preview_enabled, test_status, download_status,
             sha256_verified, compatibility_ok, map_load_status, asset_validation_status,
             created_at, updated_at
           ) VALUES (?, 'announcement', ?, ?, 1, ?, ?, 0, 'NOT_STARTED', 'PENDING', 0, 0, 'N/A', 'PENDING', ?, ?)`
        )
        .bind(id, a.id, a.title_en, a.min_client_version, legacyStatusToWorkflow(a.status), a.created_at, nowMs)
    );
  }
  for (const ast of assets.results) {
    const id = lifecycleKey('asset', ast.id);
    stmts.push(
      db
        .prepare(
          `INSERT OR IGNORE INTO content_lifecycle_items (
             id, content_type, content_id, display_name, version, min_client_version,
             workflow_status, preview_enabled, test_status, download_status,
             sha256_verified, compatibility_ok, map_load_status, asset_validation_status,
             created_at, updated_at
           ) VALUES (?, 'asset', ?, ?, 1, 1, 'DRAFT', 0, 'NOT_STARTED', 'PENDING', 0, 0, 'N/A', 'PENDING', ?, ?)`
        )
        .bind(id, ast.id, ast.name, ast.created_at, nowMs)
    );
  }
  for (const cfg of configs.results) {
    const id = lifecycleKey('config', String(cfg.version));
    stmts.push(
      db
        .prepare(
          `INSERT OR IGNORE INTO content_lifecycle_items (
             id, content_type, content_id, display_name, version, min_client_version,
             workflow_status, preview_enabled, test_status, download_status,
             sha256_verified, compatibility_ok, map_load_status, asset_validation_status,
             created_at, updated_at
           ) VALUES (?, 'config', ?, ?, ?, ?, ?, 0, 'NOT_STARTED', 'PENDING', 0, 0, 'N/A', 'PENDING', ?, ?)`
        )
        .bind(id, String(cfg.version), `Config v${cfg.version}: ${cfg.note}`, cfg.version, cfg.min_client_version, legacyStatusToWorkflow(cfg.status), cfg.created_at, nowMs)
    );
  }

  if (stmts.length > 0) {
    const chunkSize = 50;
    for (let i = 0; i < stmts.length; i += chunkSize) {
      await db.batch(stmts.slice(i, i + chunkSize));
    }
  }
}

type LifecycleRow = {
  id: string;
  content_type: WorkflowContentType;
  content_id: string;
  display_name: string;
  version: number;
  min_client_version: number;
  workflow_status: WorkflowStatus;
  preview_enabled: number;
  test_status: TestResultStatus;
  download_status: string;
  sha256_verified: number;
  compatibility_ok: number;
  map_load_status: string;
  asset_validation_status: string;
  test_error: string | null;
  test_notes: string | null;
  tested_at: number | null;
  tested_by: string | null;
  approved_at: number | null;
  approved_by: string | null;
  rejected_reason: string | null;
  published_at: number | null;
  published_by: string | null;
  published_release_version: number | null;
  created_at: number;
  updated_at: number;
};

function rowToDto(r: LifecycleRow, meta: Record<string, unknown> = {}): WorkflowItemDto {
  let previewPath: string | null = null;
  if (r.content_type === 'asset') {
    previewPath = `/admin/api/content/preview/assets/${r.content_id}`;
  } else {
    previewPath = `/admin/api/content/preview/manifest?type=${encodeURIComponent(r.content_type)}&id=${encodeURIComponent(r.content_id)}`;
  }
  return {
    id: r.id,
    contentType: r.content_type,
    contentId: r.content_id,
    displayName: r.display_name,
    version: r.version,
    minClientVersion: r.min_client_version,
    workflowStatus: r.workflow_status,
    previewEnabled: r.preview_enabled === 1,
    testStatus: r.test_status,
    downloadStatus: r.download_status,
    sha256Verified: r.sha256_verified === 1,
    compatibilityOk: r.compatibility_ok === 1,
    mapLoadStatus: r.map_load_status,
    assetValidationStatus: r.asset_validation_status,
    testError: r.test_error,
    testNotes: r.test_notes,
    testedAt: r.tested_at,
    testedBy: r.tested_by,
    approvedAt: r.approved_at,
    approvedBy: r.approved_by,
    rejectedReason: r.rejected_reason,
    publishedAt: r.published_at,
    publishedBy: r.published_by,
    publishedReleaseVersion: r.published_release_version,
    createdAt: r.created_at,
    updatedAt: r.updated_at,
    previewPath,
    meta,
  };
}

export async function getWorkflowItem(
  db: D1Database,
  contentType: WorkflowContentType,
  contentId: string
): Promise<WorkflowItemDto | null> {
  const row = await db
    .prepare(`SELECT * FROM content_lifecycle_items WHERE content_type = ? AND content_id = ?`)
    .bind(contentType, contentId)
    .first<LifecycleRow>();
  if (!row) return null;
  return rowToDto(row, await loadItemMetadata(db, contentType, contentId));
}

async function loadItemMetadata(
  db: D1Database,
  contentType: WorkflowContentType,
  contentId: string
): Promise<Record<string, unknown>> {
  if (contentType === 'map') {
    const m = await db
      .prepare(
        `SELECT map_key, mode, display_name_fa, display_name_en, description_fa, description_en,
                schema_version, asset_id, sha256, byte_size, status
         FROM content_maps WHERE id = ?`
      )
      .bind(contentId)
      .first<Record<string, unknown>>();
    return m ?? {};
  }
  if (contentType === 'announcement') {
    const a = await db
      .prepare(
        `SELECT kind, title_fa, title_en, body_fa, body_en, banner_asset_id,
                starts_at, ends_at, priority, status
         FROM content_announcements WHERE id = ?`
      )
      .bind(contentId)
      .first<Record<string, unknown>>();
    return a ?? {};
  }
  if (contentType === 'asset') {
    const ast = await db
      .prepare(
        `SELECT name, kind, mime_type, byte_size, sha256, storage_backend
         FROM content_assets WHERE id = ? AND deleted_at IS NULL`
      )
      .bind(contentId)
      .first<Record<string, unknown>>();
    return ast ?? {};
  }
  if (contentType === 'config') {
    const ver = Number.parseInt(contentId, 10);
    if (!Number.isFinite(ver)) return {};
    const cfg = await db
      .prepare(
        `SELECT version, config_json, note, min_client_version, status
         FROM content_config_releases WHERE version = ?`
      )
      .bind(ver)
      .first<{ version: number; config_json: string; note: string; min_client_version: number; status: string }>();
    if (!cfg) return {};
    let parsed: Record<string, unknown> = {};
    try {
      parsed = JSON.parse(cfg.config_json) as Record<string, unknown>;
    } catch {
      parsed = {};
    }
    return { version: cfg.version, note: cfg.note, minClientVersion: cfg.min_client_version, status: cfg.status, config: parsed };
  }
  return {};
}

export async function listWorkflowItems(
  db: D1Database,
  statusFilter?: WorkflowStatus | null
): Promise<WorkflowItemDto[]> {
  await syncAllLifecycleItems(db);

  const query = statusFilter
    ? db
        .prepare(
          `SELECT * FROM content_lifecycle_items WHERE workflow_status = ? ORDER BY updated_at DESC LIMIT 120`
        )
        .bind(statusFilter)
    : db
        .prepare(`SELECT * FROM content_lifecycle_items ORDER BY updated_at DESC LIMIT 200`);

  const rows = await query.all<LifecycleRow>();

  const [maps, anns, assets, configs] = await Promise.all([
    db
      .prepare(
        `SELECT id, map_key, mode, display_name_fa, display_name_en, description_fa, description_en,
                schema_version, asset_id, sha256, byte_size, status
         FROM content_maps`
      )
      .all<Record<string, unknown>>(),
    db
      .prepare(
        `SELECT id, kind, title_fa, title_en, body_fa, body_en, banner_asset_id,
                starts_at, ends_at, priority, status
         FROM content_announcements`
      )
      .all<Record<string, unknown>>(),
    db
      .prepare(
        `SELECT id, name, kind, mime_type, byte_size, sha256, storage_backend
         FROM content_assets WHERE deleted_at IS NULL`
      )
      .all<Record<string, unknown>>(),
    db
      .prepare(
        `SELECT version, config_json, note, min_client_version, status
         FROM content_config_releases`
      )
      .all<{ version: number; config_json: string; note: string; min_client_version: number; status: string }>(),
  ]);

  const mapById = new Map(maps.results.map((m) => [String(m.id), m]));
  const annById = new Map(anns.results.map((a) => [String(a.id), a]));
  const assetById = new Map(assets.results.map((a) => [String(a.id), a]));
  const cfgById = new Map(
    configs.results.map((c) => {
      let configObj: Record<string, unknown> = {};
      try {
        configObj = JSON.parse(c.config_json) as Record<string, unknown>;
      } catch {
        configObj = {};
      }
      return [String(c.version), { version: c.version, note: c.note, minClientVersion: c.min_client_version, status: c.status, config: configObj }];
    })
  );

  return rows.results.map((r) => {
    let meta: Record<string, unknown> = {};
    if (r.content_type === 'map') meta = mapById.get(r.content_id) ?? {};
    else if (r.content_type === 'announcement') meta = annById.get(r.content_id) ?? {};
    else if (r.content_type === 'asset') meta = assetById.get(r.content_id) ?? {};
    else if (r.content_type === 'config') meta = cfgById.get(r.content_id) ?? {};
    return rowToDto(r, meta);
  });
}

/**
 * Returns ONLY the asset IDs referenced by the currently active published release.
 * Used by the public /content/assets/:id endpoint so draft/preview assets are never leaked.
 */
export async function getPublishedAssetIds(db: D1Database): Promise<Set<string>> {
  const ids = new Set<string>();
  const state = await db
    .prepare(`SELECT active_release_version FROM content_state WHERE id = 1`)
    .first<{ active_release_version: number }>();
  const activeVer = Number(state?.active_release_version ?? 0);
  if (activeVer > 0) {
    const rel = await db
      .prepare(`SELECT manifest_json FROM content_releases WHERE release_version = ?`)
      .bind(activeVer)
      .first<{ manifest_json: string }>();
    if (rel) {
      try {
        const snap = JSON.parse(rel.manifest_json) as ReleaseManifestSnapshot;
        for (const m of snap.maps ?? []) {
          if (m.assetId) ids.add(m.assetId);
        }
        for (const a of snap.announcements ?? []) {
          if (a.bannerAssetId) ids.add(a.bannerAssetId);
        }
      } catch {
        // Fail closed
      }
    }
  }

  // Also allow standalone published image assets (explicitly approved & published via workflow)
  const pubAssets = await db
    .prepare(
      `SELECT content_id FROM content_lifecycle_items
       WHERE content_type = 'asset' AND workflow_status = 'PUBLISHED'`
    )
    .all<{ content_id: string }>();
  for (const r of pubAssets.results) {
    if (r.content_id) ids.add(r.content_id);
  }

  return ids;
}

export async function runContentValidationChecks(
  env: Env,
  contentType: WorkflowContentType,
  contentId: string
): Promise<ValidationCheckReport> {
  const checks: Array<{ name: string; ok: boolean; detail: string }> = [];

  if (contentType === 'map') {
    const m = await env.DB
      .prepare(
        `SELECT id, map_key, version, mode, display_name_en, schema_version, min_client_version,
                asset_id, sha256, byte_size
         FROM content_maps WHERE id = ?`
      )
      .bind(contentId)
      .first<{
        id: string;
        map_key: string;
        version: number;
        mode: 'parkour' | 'shooter';
        display_name_en: string;
        schema_version: number;
        min_client_version: number;
        asset_id: string;
        sha256: string;
        byte_size: number;
      }>();

    if (!m) {
      return {
        ok: false,
        contentType,
        contentId,
        displayName: contentId,
        version: 1,
        minClientVersion: 1,
        downloadStatus: 'FAILED',
        sha256Verified: false,
        compatibilityOk: false,
        mapLoadStatus: 'FAILED',
        assetValidationStatus: 'FAILED',
        errorDetails: 'Map record not found.',
        checks: [{ name: 'record_exists', ok: false, detail: 'Map record missing in D1.' }],
      };
    }

    const compatOk = m.schema_version === CMS_MAP_SCHEMA_VERSION && m.min_client_version >= 1;
    checks.push({
      name: 'compatibility',
      ok: compatOk,
      detail: compatOk
        ? `schemaVersion=${m.schema_version}, minClientVersion=${m.min_client_version}`
        : `Unsupported schemaVersion=${m.schema_version} or minClientVersion=${m.min_client_version}`,
    });

    const asset = await readCmsAssetBytes(env, m.asset_id);
    if (!asset) {
      checks.push({ name: 'asset_download', ok: false, detail: `Asset ${m.asset_id} is missing or unreadable.` });
      return {
        ok: false,
        contentType,
        contentId,
        displayName: `${m.display_name_en} (${m.map_key})`,
        version: m.version,
        minClientVersion: m.min_client_version,
        downloadStatus: 'FAILED',
        sha256Verified: false,
        compatibilityOk: compatOk,
        mapLoadStatus: 'FAILED',
        assetValidationStatus: 'FAILED',
        errorDetails: `Asset ${m.asset_id} is missing or unreadable.`,
        checks,
      };
    }
    checks.push({ name: 'asset_download', ok: true, detail: `Read ${asset.bytes.byteLength} bytes.` });

    const actualSha = await sha256Hex(asset.bytes);
    const shaOk = actualSha === m.sha256 && actualSha === asset.sha256 && asset.bytes.byteLength === m.byte_size;
    checks.push({
      name: 'sha256',
      ok: shaOk,
      detail: shaOk ? `Verified ${actualSha.slice(0, 16)}...` : `Hash/size mismatch (expected ${m.sha256.slice(0, 12)}, got ${actualSha.slice(0, 12)}).`,
    });

    let mapLoadOk = false;
    let mapDetail = '';
    try {
      const parsedJson = JSON.parse(new TextDecoder().decode(asset.bytes));
      const validated = validateSavannaMapBundle(parsedJson);
      if (validated.ok && validated.mapKey === m.map_key && validated.mode === m.mode) {
        mapLoadOk = true;
        mapDetail = `savanna_map_v1 valid (${validated.mode}:${validated.mapKey})`;
      } else {
        mapDetail = validated.ok ? 'Bundle mapKey/mode mismatch with DB record.' : validated.error;
      }
    } catch (err) {
      mapDetail = err instanceof Error ? err.message : 'Invalid map JSON.';
    }
    checks.push({ name: 'map_load', ok: mapLoadOk, detail: mapDetail });

    const ok = compatOk && shaOk && mapLoadOk;
    return {
      ok,
      contentType,
      contentId,
      displayName: `${m.display_name_en} (${m.map_key})`,
      version: m.version,
      minClientVersion: m.min_client_version,
      downloadStatus: 'OK',
      sha256Verified: shaOk,
      compatibilityOk: compatOk,
      mapLoadStatus: mapLoadOk ? 'OK' : 'FAILED',
      assetValidationStatus: shaOk && mapLoadOk ? 'OK' : 'FAILED',
      errorDetails: ok ? null : checks.filter((c) => !c.ok).map((c) => c.detail).join(' | '),
      checks,
    };
  }

  if (contentType === 'announcement') {
    const a = await env.DB
      .prepare(
        `SELECT id, kind, title_en, body_en, banner_asset_id, starts_at, ends_at, min_client_version
         FROM content_announcements WHERE id = ?`
      )
      .bind(contentId)
      .first<{
        id: string;
        kind: string;
        title_en: string;
        body_en: string;
        banner_asset_id: string | null;
        starts_at: number | null;
        ends_at: number | null;
        min_client_version: number;
      }>();
    if (!a) {
      return {
        ok: false,
        contentType,
        contentId,
        displayName: contentId,
        version: 1,
        minClientVersion: 1,
        downloadStatus: 'FAILED',
        sha256Verified: false,
        compatibilityOk: false,
        mapLoadStatus: 'N/A',
        assetValidationStatus: 'FAILED',
        errorDetails: 'Announcement record not found.',
        checks: [{ name: 'record_exists', ok: false, detail: 'Announcement not found in D1.' }],
      };
    }

    const compatOk = a.min_client_version >= 1;
    checks.push({ name: 'compatibility', ok: compatOk, detail: `minClientVersion=${a.min_client_version}` });

    const scheduleOk = a.starts_at === null || a.ends_at === null || a.ends_at > a.starts_at;
    checks.push({ name: 'schedule', ok: scheduleOk, detail: scheduleOk ? 'Schedule window valid.' : 'endsAt must be after startsAt.' });

    let dlStatus: 'OK' | 'FAILED' | 'N/A' = 'N/A';
    let shaOk = true;
    let assetOk = true;
    if (a.banner_asset_id) {
      const asset = await readCmsAssetBytes(env, a.banner_asset_id);
      if (!asset) {
        dlStatus = 'FAILED';
        shaOk = false;
        assetOk = false;
        checks.push({ name: 'banner_asset', ok: false, detail: `Banner asset ${a.banner_asset_id} not accessible.` });
      } else {
        dlStatus = 'OK';
        const actualSha = await sha256Hex(asset.bytes);
        shaOk = actualSha === asset.sha256;
        const mime = detectImageMimeFromMagic(asset.bytes);
        assetOk = shaOk && mime !== null;
        checks.push({
          name: 'banner_asset',
          ok: assetOk,
          detail: assetOk
            ? `Banner ${mime} verified (${actualSha.slice(0, 12)}...)`
            : `Banner validation failed (shaOk=${shaOk}, mime=${mime ?? 'invalid'}).`,
        });
      }
    } else {
      checks.push({ name: 'banner_asset', ok: true, detail: 'No banner attached.' });
    }

    const ok = compatOk && scheduleOk && shaOk && assetOk;
    return {
      ok,
      contentType,
      contentId,
      displayName: a.title_en,
      version: 1,
      minClientVersion: a.min_client_version,
      downloadStatus: dlStatus,
      sha256Verified: shaOk,
      compatibilityOk: compatOk,
      mapLoadStatus: 'N/A',
      assetValidationStatus: assetOk ? 'OK' : 'FAILED',
      errorDetails: ok ? null : checks.filter((c) => !c.ok).map((c) => c.detail).join(' | '),
      checks,
    };
  }

  if (contentType === 'asset') {
    const asset = await readCmsAssetBytes(env, contentId);
    if (!asset) {
      return {
        ok: false,
        contentType,
        contentId,
        displayName: contentId,
        version: 1,
        minClientVersion: 1,
        downloadStatus: 'FAILED',
        sha256Verified: false,
        compatibilityOk: false,
        mapLoadStatus: 'N/A',
        assetValidationStatus: 'FAILED',
        errorDetails: 'Asset not found or unreadable.',
        checks: [{ name: 'asset_download', ok: false, detail: 'Asset missing or deleted.' }],
      };
    }
    const actualSha = await sha256Hex(asset.bytes);
    const shaOk = actualSha === asset.sha256;
    const isJson = asset.mimeType.includes('json');
    let formatOk = false;
    let formatDetail = '';
    if (isJson) {
      try {
        const res = validateSavannaMapBundle(JSON.parse(new TextDecoder().decode(asset.bytes)));
        formatOk = res.ok;
        formatDetail = res.ok ? `Map JSON valid (${res.mapKey})` : res.error;
      } catch (err) {
        formatDetail = err instanceof Error ? err.message : 'Invalid JSON';
      }
    } else {
      const mime = detectImageMimeFromMagic(asset.bytes);
      formatOk = mime !== null;
      formatDetail = mime ? `Valid binary image (${mime})` : 'Invalid image magic bytes.';
    }
    checks.push({ name: 'asset_download', ok: true, detail: `Read ${asset.bytes.byteLength} bytes.` });
    checks.push({ name: 'sha256', ok: shaOk, detail: shaOk ? `Verified ${actualSha.slice(0, 16)}...` : 'SHA-256 mismatch.' });
    checks.push({ name: 'format_validation', ok: formatOk, detail: formatDetail });

    const ok = shaOk && formatOk;
    return {
      ok,
      contentType,
      contentId,
      displayName: asset.name,
      version: 1,
      minClientVersion: 1,
      downloadStatus: 'OK',
      sha256Verified: shaOk,
      compatibilityOk: true,
      mapLoadStatus: isJson ? (formatOk ? 'OK' : 'FAILED') : 'N/A',
      assetValidationStatus: formatOk ? 'OK' : 'FAILED',
      errorDetails: ok ? null : checks.filter((c) => !c.ok).map((c) => c.detail).join(' | '),
      checks,
    };
  }

  // config
  const ver = Number.parseInt(contentId, 10);
  const cfgRow = await env.DB
    .prepare(`SELECT version, config_json, note, min_client_version FROM content_config_releases WHERE version = ?`)
    .bind(ver)
    .first<{ version: number; config_json: string; note: string; min_client_version: number }>();
  if (!cfgRow) {
    return {
      ok: false,
      contentType,
      contentId,
      displayName: `Config v${contentId}`,
      version: 1,
      minClientVersion: 1,
      downloadStatus: 'FAILED',
      sha256Verified: false,
      compatibilityOk: false,
      mapLoadStatus: 'N/A',
      assetValidationStatus: 'FAILED',
      errorDetails: 'Configuration revision not found.',
      checks: [{ name: 'record_exists', ok: false, detail: 'Config revision missing in D1.' }],
    };
  }

  let parsedOk = false;
  let refsOk = true;
  let detail = '';
  let cfgObj: RemoteGameConfig | null = null;
  try {
    const validated = validateRemoteGameConfig(JSON.parse(cfgRow.config_json));
    if (validated.ok) {
      parsedOk = true;
      cfgObj = validated.config;
      detail = 'Config schema and numeric bounds valid.';
    } else {
      detail = validated.error;
    }
  } catch (err) {
    detail = err instanceof Error ? err.message : 'Invalid JSON config.';
  }
  checks.push({ name: 'config_schema', ok: parsedOk, detail });

  if (cfgObj) {
    for (const [keyField, expectedMode] of [
      [cfgObj.activeParkourMapKey, 'parkour'],
      [cfgObj.activeShooterMapKey, 'shooter'],
    ] as const) {
      if (keyField !== 'default') {
        const mRow = await env.DB
          .prepare(`SELECT id FROM content_maps WHERE map_key = ? AND mode = ? AND status = 'published' LIMIT 1`)
          .bind(keyField, expectedMode)
          .first<{ id: string }>();
        if (!mRow) {
          refsOk = false;
          checks.push({
            name: `map_ref_${expectedMode}`,
            ok: false,
            detail: `Referenced ${expectedMode} map "${keyField}" is not published yet.`,
          });
        } else {
          checks.push({
            name: `map_ref_${expectedMode}`,
            ok: true,
            detail: `Referenced ${expectedMode} map "${keyField}" is published.`,
          });
        }
      }
    }
  }

  const compatOk = cfgRow.min_client_version >= 1;
  checks.push({ name: 'compatibility', ok: compatOk, detail: `minClientVersion=${cfgRow.min_client_version}` });
  const ok = parsedOk && refsOk && compatOk;

  return {
    ok,
    contentType,
    contentId,
    displayName: `Config v${cfgRow.version}: ${cfgRow.note}`,
    version: cfgRow.version,
    minClientVersion: cfgRow.min_client_version,
    downloadStatus: 'N/A',
    sha256Verified: parsedOk,
    compatibilityOk: compatOk,
    mapLoadStatus: refsOk ? 'OK' : 'FAILED',
    assetValidationStatus: parsedOk ? 'OK' : 'FAILED',
    errorDetails: ok ? null : checks.filter((c) => !c.ok).map((c) => c.detail).join(' | '),
    checks,
  };
}

/**
 * Builds an owner-only preview manifest merging the active published manifest with
 * draft/preview/testing/approved items so the owner can test them inside the Android app
 * without exposing anything to regular players.
 */
export async function buildOwnerPreviewManifest(
  db: D1Database,
  clientVersionCode: number,
  options?: { focusType?: WorkflowContentType | null; focusId?: string | null; nowMs?: number }
): Promise<OwnerPreviewManifest> {
  const nowMs = options?.nowMs ?? Date.now();
  await syncAllLifecycleItems(db);

  const base = await getPublicContentManifest(db, clientVersionCode, nowMs);
  const mapsByKey = new Map<string, PublishedMapEntry>();
  for (const m of base.maps) mapsByKey.set(m.mapKey, m);
  const annsById = new Map<string, PublishedAnnouncementEntry>();
  for (const a of base.announcements) annsById.set(a.id, a);
  let previewConfig: RemoteGameConfig = { ...base.config };
  const previewItems: OwnerPreviewManifest['previewItems'] = [];
  const previewAssets: OwnerPreviewManifest['previewAssets'] = [];

  const rows = options?.focusType && options?.focusId
    ? await db
        .prepare(`SELECT * FROM content_lifecycle_items WHERE content_type = ? AND content_id = ?`)
        .bind(options.focusType, options.focusId)
        .all<LifecycleRow>()
    : await db
        .prepare(
          `SELECT * FROM content_lifecycle_items
           WHERE workflow_status IN ('PREVIEW_READY', 'TESTING', 'APPROVED')
              OR preview_enabled = 1
           ORDER BY updated_at DESC`
        )
        .all<LifecycleRow>();

  for (const row of rows.results) {
    if (row.content_type === 'map') {
      const m = await db
        .prepare(
          `SELECT id, map_key, version, mode, display_name_fa, display_name_en,
                  description_fa, description_en, schema_version, min_client_version,
                  asset_id, sha256, byte_size, created_at
           FROM content_maps WHERE id = ?`
        )
        .bind(row.content_id)
        .first<{
          id: string;
          map_key: string;
          version: number;
          mode: 'parkour' | 'shooter';
          display_name_fa: string;
          display_name_en: string;
          description_fa: string;
          description_en: string;
          schema_version: number;
          min_client_version: number;
          asset_id: string;
          sha256: string;
          byte_size: number;
          created_at: number;
        }>();
      if (!m) continue;
      if (m.min_client_version > clientVersionCode && !options?.focusId) continue;
      mapsByKey.set(m.map_key, {
        id: m.id,
        mapKey: m.map_key,
        version: m.version,
        mode: m.mode,
        displayNameFa: m.display_name_fa,
        displayNameEn: m.display_name_en,
        descriptionFa: m.description_fa,
        descriptionEn: m.description_en,
        schemaVersion: m.schema_version,
        minClientVersion: m.min_client_version,
        assetId: m.asset_id,
        downloadPath: `/content/preview/assets/${m.asset_id}`,
        fileSize: m.byte_size,
        sha256: m.sha256,
        publishedAt: m.created_at,
      });
      // When focusing a single map for in-game preview, automatically select it as active for its mode
      if (options?.focusType === 'map' && options?.focusId === m.id) {
        if (m.mode === 'parkour') previewConfig = { ...previewConfig, activeParkourMapKey: m.map_key };
        if (m.mode === 'shooter') previewConfig = { ...previewConfig, activeShooterMapKey: m.map_key };
      }
      previewItems.push({
        contentType: 'map',
        contentId: m.id,
        displayName: row.display_name,
        workflowStatus: row.workflow_status,
      });
    } else if (row.content_type === 'announcement') {
      const a = await db
        .prepare(
          `SELECT a.id, a.kind, a.title_fa, a.title_en, a.body_fa, a.body_en,
                  a.banner_asset_id, a.starts_at, a.ends_at, a.priority, a.min_client_version,
                  a.created_at, ca.sha256 AS banner_sha256, ca.byte_size AS banner_size
           FROM content_announcements a
           LEFT JOIN content_assets ca ON ca.id = a.banner_asset_id AND ca.deleted_at IS NULL
           WHERE a.id = ?`
        )
        .bind(row.content_id)
        .first<{
          id: string;
          kind: 'news' | 'update' | 'event';
          title_fa: string;
          title_en: string;
          body_fa: string;
          body_en: string;
          banner_asset_id: string | null;
          starts_at: number | null;
          ends_at: number | null;
          priority: number;
          min_client_version: number;
          created_at: number;
          banner_sha256: string | null;
          banner_size: number | null;
        }>();
      if (!a) continue;
      annsById.set(a.id, {
        id: a.id,
        kind: a.kind,
        titleFa: a.title_fa,
        titleEn: a.title_en,
        bodyFa: a.body_fa,
        bodyEn: a.body_en,
        bannerAssetId: a.banner_asset_id,
        bannerPath: a.banner_asset_id ? `/content/preview/assets/${a.banner_asset_id}` : null,
        bannerSha256: a.banner_sha256,
        bannerSize: a.banner_size,
        startsAt: a.starts_at,
        endsAt: a.ends_at,
        priority: a.priority,
        minClientVersion: a.min_client_version,
        publishedAt: a.created_at,
      });
      previewItems.push({
        contentType: 'announcement',
        contentId: a.id,
        displayName: row.display_name,
        workflowStatus: row.workflow_status,
      });
    } else if (row.content_type === 'config') {
      const ver = Number.parseInt(row.content_id, 10);
      const cfgRow = await db
        .prepare(`SELECT config_json FROM content_config_releases WHERE version = ?`)
        .bind(ver)
        .first<{ config_json: string }>();
      if (cfgRow) {
        try {
          const parsed = validateRemoteGameConfig(JSON.parse(cfgRow.config_json));
          if (parsed.ok) {
            previewConfig = parsed.config;
            previewItems.push({
              contentType: 'config',
              contentId: row.content_id,
              displayName: row.display_name,
              workflowStatus: row.workflow_status,
            });
          }
        } catch {
          // Ignore invalid draft config
        }
      }
    } else if (row.content_type === 'asset') {
      const ast = await db
        .prepare(
          `SELECT id, name, kind, mime_type, byte_size, sha256
           FROM content_assets WHERE id = ? AND deleted_at IS NULL`
        )
        .bind(row.content_id)
        .first<{
          id: string;
          name: string;
          kind: string;
          mime_type: string;
          byte_size: number;
          sha256: string;
        }>();
      if (ast) {
        previewAssets.push({
          id: ast.id,
          name: ast.name,
          kind: ast.kind,
          mimeType: ast.mime_type,
          fileSize: ast.byte_size,
          sha256: ast.sha256,
          downloadPath: `/content/preview/assets/${ast.id}`,
        });
        previewItems.push({
          contentType: 'asset',
          contentId: ast.id,
          displayName: row.display_name,
          workflowStatus: row.workflow_status,
        });
      }
    }
  }

  return {
    releaseVersion: base.releaseVersion,
    minClientVersion: base.minClientVersion,
    publishedAt: nowMs,
    config: previewConfig,
    maps: Array.from(mapsByKey.values()),
    announcements: Array.from(annsById.values()).sort((a, b) => b.priority - a.priority),
    isPreview: true,
    previewItems,
    previewAssets,
  };
}

/**
 * Validates and atomically publishes a single APPROVED content item into a new live release,
 * preserving the previous release snapshot for immediate rollback.
 */
export async function publishApprovedContentItem(
  env: Env,
  params: {
    contentType: WorkflowContentType;
    contentId: string;
    adminUserId: string;
    summary?: string;
    nowMs?: number;
  }
): Promise<
  | { ok: true; release: ReleaseManifestSnapshot; validation: ValidationCheckReport }
  | { ok: false; status: 400 | 404 | 409; error: string; validation?: ValidationCheckReport }
> {
  const nowMs = params.nowMs ?? Date.now();
  await syncAllLifecycleItems(env.DB);

  const row = await env.DB
    .prepare(`SELECT * FROM content_lifecycle_items WHERE content_type = ? AND content_id = ?`)
    .bind(params.contentType, params.contentId)
    .first<LifecycleRow>();

  if (!row) {
    return { ok: false, status: 404, error: 'Workflow item not found.' };
  }
  if (row.workflow_status !== 'APPROVED') {
    return {
      ok: false,
      status: 409,
      error: `Cannot publish item in status ${row.workflow_status}. Item must be tested and APPROVED by the owner first.`,
    };
  }

  const validation = await runContentValidationChecks(env, params.contentType, params.contentId);
  if (!validation.ok) {
    await env.DB
      .prepare(
        `UPDATE content_lifecycle_items
         SET test_status = 'FAILED', test_error = ?, download_status = ?,
             sha256_verified = ?, compatibility_ok = ?, map_load_status = ?,
             asset_validation_status = ?, updated_at = ?
         WHERE id = ?`
      )
      .bind(
        validation.errorDetails,
        validation.downloadStatus,
        validation.sha256Verified ? 1 : 0,
        validation.compatibilityOk ? 1 : 0,
        validation.mapLoadStatus,
        validation.assetValidationStatus,
        nowMs,
        row.id
      )
      .run();
    return {
      ok: false,
      status: 409,
      error: `Pre-publish validation failed: ${validation.errorDetails ?? 'Unknown error'}`,
      validation,
    };
  }

  // Build candidate next release snapshot before committing anything
  const maxRow = await env.DB
    .prepare(`SELECT COALESCE(MAX(release_version), 0) AS max_ver FROM content_releases`)
    .first<{ max_ver: number }>();
  const nextVersion = Number(maxRow?.max_ver ?? 0) + 1;

  const baseSnapshot = await buildCurrentLiveSnapshot(env.DB, nextVersion, nowMs);
  const candidateMaps = [...baseSnapshot.maps];
  const candidateAnns = [...baseSnapshot.announcements];
  let candidateConfig = { ...baseSnapshot.config };
  let candidateMinClient = baseSnapshot.minClientVersion;

  const batchStmts: D1PreparedStatement[] = [];
  let defaultSummary = `Published ${params.contentType}: ${row.display_name}`;

  if (params.contentType === 'map') {
    const m = await env.DB
      .prepare(
        `SELECT id, map_key, version, mode, display_name_fa, display_name_en,
                description_fa, description_en, schema_version, min_client_version,
                asset_id, sha256, byte_size
         FROM content_maps WHERE id = ?`
      )
      .bind(params.contentId)
      .first<{
        id: string;
        map_key: string;
        version: number;
        mode: 'parkour' | 'shooter';
        display_name_fa: string;
        display_name_en: string;
        description_fa: string;
        description_en: string;
        schema_version: number;
        min_client_version: number;
        asset_id: string;
        sha256: string;
        byte_size: number;
      }>();
    if (!m) return { ok: false, status: 404, error: 'Map not found.' };
    defaultSummary = `Published map ${m.map_key} v${m.version}`;

    // Replace previous published version of the same map_key
    const prevSameKey = candidateMaps.filter((x) => x.mapKey === m.map_key && x.id !== m.id);
    const filtered = candidateMaps.filter((x) => x.mapKey !== m.map_key);
    filtered.push({
      id: m.id,
      mapKey: m.map_key,
      version: m.version,
      mode: m.mode,
      displayNameFa: m.display_name_fa,
      displayNameEn: m.display_name_en,
      descriptionFa: m.description_fa,
      descriptionEn: m.description_en,
      schemaVersion: m.schema_version,
      minClientVersion: m.min_client_version,
      assetId: m.asset_id,
      downloadPath: `/content/assets/${m.asset_id}`,
      fileSize: m.byte_size,
      sha256: m.sha256,
      publishedAt: nowMs,
    });
    candidateMaps.length = 0;
    candidateMaps.push(...filtered);

    batchStmts.push(
      env.DB
        .prepare(`UPDATE content_maps SET status = 'unpublished' WHERE map_key = ? AND id != ? AND status = 'published'`)
        .bind(m.map_key, m.id),
      env.DB
        .prepare(`UPDATE content_maps SET status = 'published', published_at = ? WHERE id = ?`)
        .bind(nowMs, m.id)
    );
    for (const prev of prevSameKey) {
      batchStmts.push(
        env.DB
          .prepare(`UPDATE content_lifecycle_items SET workflow_status = 'UNPUBLISHED', updated_at = ? WHERE content_type = 'map' AND content_id = ?`)
          .bind(nowMs, prev.id)
      );
    }
  } else if (params.contentType === 'announcement') {
    const a = await env.DB
      .prepare(
        `SELECT a.id, a.kind, a.title_fa, a.title_en, a.body_fa, a.body_en,
                a.banner_asset_id, a.starts_at, a.ends_at, a.priority, a.min_client_version,
                ca.sha256 AS banner_sha256, ca.byte_size AS banner_size
         FROM content_announcements a
         LEFT JOIN content_assets ca ON ca.id = a.banner_asset_id AND ca.deleted_at IS NULL
         WHERE a.id = ?`
      )
      .bind(params.contentId)
      .first<{
        id: string;
        kind: 'news' | 'update' | 'event';
        title_fa: string;
        title_en: string;
        body_fa: string;
        body_en: string;
        banner_asset_id: string | null;
        starts_at: number | null;
        ends_at: number | null;
        priority: number;
        min_client_version: number;
        banner_sha256: string | null;
        banner_size: number | null;
      }>();
    if (!a) return { ok: false, status: 404, error: 'Announcement not found.' };
    defaultSummary = `Published ${a.kind}: ${a.title_en}`;

    const filtered = candidateAnns.filter((x) => x.id !== a.id);
    filtered.push({
      id: a.id,
      kind: a.kind,
      titleFa: a.title_fa,
      titleEn: a.title_en,
      bodyFa: a.body_fa,
      bodyEn: a.body_en,
      bannerAssetId: a.banner_asset_id,
      bannerPath: a.banner_asset_id ? `/content/assets/${a.banner_asset_id}` : null,
      bannerSha256: a.banner_sha256,
      bannerSize: a.banner_size,
      startsAt: a.starts_at,
      endsAt: a.ends_at,
      priority: a.priority,
      minClientVersion: a.min_client_version,
      publishedAt: nowMs,
    });
    filtered.sort((x, y) => y.priority - x.priority || y.publishedAt - x.publishedAt);
    candidateAnns.length = 0;
    candidateAnns.push(...filtered);

    batchStmts.push(
      env.DB
        .prepare(`UPDATE content_announcements SET status = 'published', published_at = ? WHERE id = ?`)
        .bind(nowMs, a.id)
    );
  } else if (params.contentType === 'config') {
    const ver = Number.parseInt(params.contentId, 10);
    const cfgRow = await env.DB
      .prepare(`SELECT version, config_json, note, min_client_version FROM content_config_releases WHERE version = ?`)
      .bind(ver)
      .first<{ version: number; config_json: string; note: string; min_client_version: number }>();
    if (!cfgRow) return { ok: false, status: 404, error: 'Config revision not found.' };
    const validatedCfg = validateRemoteGameConfig(JSON.parse(cfgRow.config_json));
    if (!validatedCfg.ok) {
      return { ok: false, status: 400, error: validatedCfg.error };
    }
    candidateConfig = validatedCfg.config;
    candidateMinClient = cfgRow.min_client_version;
    defaultSummary = `Published config v${cfgRow.version}: ${cfgRow.note}`;

    batchStmts.push(
      env.DB
        .prepare(`UPDATE content_config_releases SET status = 'published', published_at = ? WHERE version = ?`)
        .bind(nowMs, ver),
      env.DB
        .prepare(
          `INSERT INTO content_state (id, active_release_version, active_config_version, updated_at)
           VALUES (1, ?, ?, ?)
           ON CONFLICT(id) DO UPDATE SET active_config_version = excluded.active_config_version, updated_at = excluded.updated_at`
        )
        .bind(nextVersion, ver, nowMs)
    );
  } else {
    defaultSummary = `Published asset: ${row.display_name}`;
  }

  const finalSnapshot: ReleaseManifestSnapshot = {
    releaseVersion: nextVersion,
    minClientVersion: candidateMinClient,
    publishedAt: nowMs,
    config: candidateConfig,
    maps: candidateMaps,
    announcements: candidateAnns,
  };

  // Validate complete serialized manifest integrity before atomic commit
  let manifestJson = '';
  try {
    manifestJson = JSON.stringify(finalSnapshot);
    const check = JSON.parse(manifestJson) as ReleaseManifestSnapshot;
    if (!Array.isArray(check.maps) || !Array.isArray(check.announcements) || !check.config) {
      return { ok: false, status: 400, error: 'Complete release manifest failed structural validation.' };
    }
  } catch {
    return { ok: false, status: 400, error: 'Failed to serialize release manifest.' };
  }

  const finalSummary = sanitizeCmsText(params.summary, 200) || defaultSummary;

  batchStmts.push(
    env.DB
      .prepare(
        `INSERT INTO content_releases (id, release_version, summary, manifest_json, min_client_version, status, created_by, created_at)
         VALUES (?, ?, ?, ?, ?, 'published', ?, ?)`
      )
      .bind(crypto.randomUUID(), nextVersion, finalSummary, manifestJson, candidateMinClient, params.adminUserId, nowMs),
    env.DB
      .prepare(
        `INSERT INTO content_state (id, active_release_version, active_config_version, updated_at)
         VALUES (1, ?, (SELECT COALESCE(active_config_version, 0) FROM content_state WHERE id = 1), ?)
         ON CONFLICT(id) DO UPDATE SET active_release_version = excluded.active_release_version, updated_at = excluded.updated_at`
      )
      .bind(nextVersion, nowMs),
    env.DB
      .prepare(
        `UPDATE content_lifecycle_items
         SET workflow_status = 'PUBLISHED',
             preview_enabled = 0,
             download_status = ?,
             sha256_verified = ?,
             compatibility_ok = ?,
             map_load_status = ?,
             asset_validation_status = ?,
             published_at = ?,
             published_by = ?,
             published_release_version = ?,
             updated_at = ?
         WHERE id = ?`
      )
      .bind(
        validation.downloadStatus,
        validation.sha256Verified ? 1 : 0,
        validation.compatibilityOk ? 1 : 0,
        validation.mapLoadStatus,
        validation.assetValidationStatus,
        nowMs,
        params.adminUserId,
        nextVersion,
        nowMs,
        row.id
      )
  );

  // Atomically commit DB state + release snapshot + lifecycle update
  await env.DB.batch(batchStmts);

  return { ok: true, release: finalSnapshot, validation };
}

export async function markRollbackLifecycleStates(
  db: D1Database,
  params: {
    restoredMapIds: Set<string>;
    restoredAnnIds: Set<string>;
    newConfigVersion: number;
    newReleaseVersion: number;
    nowMs: number;
  }
): Promise<void> {
  await syncAllLifecycleItems(db);

  const pubItems = await db
    .prepare(
      `SELECT id, content_type, content_id FROM content_lifecycle_items WHERE workflow_status = 'PUBLISHED'`
    )
    .all<{ id: string; content_type: WorkflowContentType; content_id: string }>();

  const stmts: D1PreparedStatement[] = [];
  for (const item of pubItems.results) {
    if (item.content_type === 'map' && !params.restoredMapIds.has(item.content_id)) {
      stmts.push(
        db
          .prepare(`UPDATE content_lifecycle_items SET workflow_status = 'ROLLED_BACK', updated_at = ? WHERE id = ?`)
          .bind(params.nowMs, item.id)
      );
    } else if (item.content_type === 'announcement' && !params.restoredAnnIds.has(item.content_id)) {
      stmts.push(
        db
          .prepare(`UPDATE content_lifecycle_items SET workflow_status = 'ROLLED_BACK', updated_at = ? WHERE id = ?`)
          .bind(params.nowMs, item.id)
      );
    } else if (item.content_type === 'config' && item.content_id !== String(params.newConfigVersion)) {
      stmts.push(
        db
          .prepare(`UPDATE content_lifecycle_items SET workflow_status = 'ROLLED_BACK', updated_at = ? WHERE id = ?`)
          .bind(params.nowMs, item.id)
      );
    }
  }

  for (const mapId of params.restoredMapIds) {
    stmts.push(
      db
        .prepare(
          `UPDATE content_lifecycle_items
           SET workflow_status = 'PUBLISHED', published_release_version = ?, updated_at = ?
           WHERE content_type = 'map' AND content_id = ?`
        )
        .bind(params.newReleaseVersion, params.nowMs, mapId)
    );
  }
  for (const annId of params.restoredAnnIds) {
    stmts.push(
      db
        .prepare(
          `UPDATE content_lifecycle_items
           SET workflow_status = 'PUBLISHED', published_release_version = ?, updated_at = ?
           WHERE content_type = 'announcement' AND content_id = ?`
        )
        .bind(params.newReleaseVersion, params.nowMs, annId)
    );
  }

  // Also ensure the newly recorded rollback config revision exists in lifecycle as PUBLISHED
  const cfgId = lifecycleKey('config', String(params.newConfigVersion));
  stmts.push(
    db
      .prepare(
        `INSERT OR IGNORE INTO content_lifecycle_items (
           id, content_type, content_id, display_name, version, min_client_version,
           workflow_status, preview_enabled, test_status, download_status,
           sha256_verified, compatibility_ok, map_load_status, asset_validation_status,
           published_at, published_release_version, created_at, updated_at
         ) VALUES (?, 'config', ?, ?, ?, 1, 'PUBLISHED', 0, 'PASSED', 'N/A', 1, 1, 'OK', 'OK', ?, ?, ?, ?)`
      )
      .bind(
        cfgId,
        String(params.newConfigVersion),
        `Rollback Config v${params.newConfigVersion}`,
        params.newConfigVersion,
        params.nowMs,
        params.newReleaseVersion,
        params.nowMs,
        params.nowMs
      )
  );

  if (stmts.length > 0) {
    const chunkSize = 50;
    for (let i = 0; i < stmts.length; i += chunkSize) {
      await db.batch(stmts.slice(i, i + chunkSize));
    }
  }
}

export async function getActiveConfigVersionSafe(db: D1Database): Promise<number> {
  const cfg = await getActiveConfig(db);
  return cfg.version;
}
