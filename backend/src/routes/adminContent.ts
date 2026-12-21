import { Hono } from 'hono';
import {
  base64ToBytes,
  calculateBase64EncodedBytes,
  CMS_D1_APPROX_ROW_LIMIT_BYTES,
  CMS_MAX_D1_BASE64_BYTES,
  CMS_MAX_D1_RAW_ASSET_BYTES,
  CMS_MAX_D1_TOTAL_ENCODED_BYTES,
  CMS_MAX_IMAGE_BYTES,
  CMS_MAX_MAP_BYTES,
  CMS_MAX_R2_IMAGE_BYTES,
  CmsPayloadTooLargeError,
  detectImageMimeFromMagic,
  getActiveConfig,
  publishLiveRelease,
  rollbackLiveRelease,
  sanitizeCmsText,
  sanitizeKeySlug,
  sha256Hex,
  storeCmsAsset,
  utf8ByteLength,
  validateRemoteGameConfig,
  validateSavannaMapBundle,
} from '../cms';
import {
  ensureLifecycleRow,
  publishApprovedContentItem,
  syncAllLifecycleItems,
} from '../cmsWorkflow';
import workflowRoutes from './adminContentWorkflow';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const adminContentRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();
adminContentRoutes.route('/', workflowRoutes);

async function writeCmsAuditLog(
  db: D1Database,
  params: {
    adminUserId: string;
    adminUsername: string;
    actionType: string;
    targetType: string;
    targetId: string;
    reason?: string | null;
    details?: Record<string, unknown>;
    result: 'success' | 'rejected';
    nowMs?: number;
  }
): Promise<void> {
  const createdAt = params.nowMs ?? Date.now();
  await db
    .prepare(
      `INSERT INTO admin_audit_logs (
         id, admin_user_id, admin_username, action_type, target_type, target_id, reason, details_json, result, created_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .bind(
      crypto.randomUUID(),
      params.adminUserId,
      params.adminUsername,
      params.actionType,
      params.targetType,
      params.targetId,
      params.reason ?? null,
      params.details ? JSON.stringify(params.details) : null,
      params.result,
      createdAt
    )
    .run();
}

function parsePositiveInt(raw: unknown, fallback: number, min = 1, max = 999999): number {
  if (typeof raw !== 'number' || !Number.isInteger(raw)) return fallback;
  return Math.min(max, Math.max(min, raw));
}

// ---- CMS Overview & Storage Evaluation ----
adminContentRoutes.get('/summary', async (c) => {
  const [stateRow, d1StorageRow, d1EncodedRow, r2StorageRow, countsRow] = await Promise.all([
    c.env.DB.prepare(`SELECT active_release_version, active_config_version, updated_at FROM content_state WHERE id = 1`)
      .first<{ active_release_version: number; active_config_version: number; updated_at: number }>(),
    c.env.DB.prepare(`SELECT COUNT(*) AS cnt, COALESCE(SUM(byte_size), 0) AS bytes FROM content_assets WHERE storage_backend = 'd1' AND deleted_at IS NULL`)
      .first<{ cnt: number; bytes: number }>(),
    c.env.DB.prepare(`SELECT COALESCE(SUM(LENGTH(data_base64)), 0) AS encoded_bytes FROM content_asset_blobs`)
      .first<{ encoded_bytes: number }>(),
    c.env.DB.prepare(`SELECT COUNT(*) AS cnt, COALESCE(SUM(byte_size), 0) AS bytes FROM content_assets WHERE storage_backend = 'r2' AND deleted_at IS NULL`)
      .first<{ cnt: number; bytes: number }>(),
    c.env.DB.prepare(
      `SELECT
         (SELECT COUNT(*) FROM content_maps WHERE status = 'published') AS published_maps,
         (SELECT COUNT(*) FROM content_announcements WHERE status = 'published') AS published_announcements,
         (SELECT COUNT(*) FROM content_releases) AS total_releases`
    ).first<{ published_maps: number; published_announcements: number; total_releases: number }>(),
  ]);

  const activeConfig = await getActiveConfig(c.env.DB);
  const r2Bound = Boolean(c.env.R2_ASSETS);
  await recordUsageDelta(c.env.DB, { d1Reads: 7 });

  return c.json({
    activeReleaseVersion: Number(stateRow?.active_release_version ?? 0),
    activeConfigVersion: activeConfig.version,
    publishedMaps: Number(countsRow?.published_maps ?? 0),
    publishedAnnouncements: Number(countsRow?.published_announcements ?? 0),
    totalReleases: Number(countsRow?.total_releases ?? 0),
    storage: {
      r2Bound,
      activeBackend: r2Bound ? 'r2' : 'd1',
      d1AssetCount: Number(d1StorageRow?.cnt ?? 0),
      d1UsedBytes: Number(d1StorageRow?.bytes ?? 0),
      d1UsedEncodedBytes: Number(d1EncodedRow?.encoded_bytes ?? 0),
      d1CapBytes: CMS_MAX_D1_TOTAL_ENCODED_BYTES,
      d1EncodedCapBytes: CMS_MAX_D1_TOTAL_ENCODED_BYTES,
      d1MaxRowBytes: CMS_D1_APPROX_ROW_LIMIT_BYTES,
      d1MaxBase64Bytes: CMS_MAX_D1_BASE64_BYTES,
      d1MaxRawAssetBytes: CMS_MAX_D1_RAW_ASSET_BYTES,
      maxImageBytes: r2Bound ? CMS_MAX_R2_IMAGE_BYTES : CMS_MAX_IMAGE_BYTES,
      maxMapBytes: CMS_MAX_MAP_BYTES,
      r2MaxImageBytes: CMS_MAX_R2_IMAGE_BYTES,
      r2AssetCount: Number(r2StorageRow?.cnt ?? 0),
      r2UsedBytes: Number(r2StorageRow?.bytes ?? 0),
      r2FreeTierStorageBytes: 10 * 1024 * 1024 * 1024,
      note: r2Bound
        ? `R2 bucket R2_ASSETS is bound (up to ${Math.round(CMS_MAX_R2_IMAGE_BYTES / (1024 * 1024))} MiB binary images without D1 Base64 row limits).`
        : `D1 fallback mode: per-row Base64 <= ${CMS_MAX_D1_BASE64_BYTES.toLocaleString('en-US')} bytes (~${Math.floor(CMS_MAX_D1_RAW_ASSET_BYTES / 1000)} KB raw, safely below D1's ~2 MB row limit) and aggregate encoded cap ${Math.round(CMS_MAX_D1_TOTAL_ENCODED_BYTES / (1024 * 1024))} MiB. Bind optional R2_ASSETS for larger assets.`,
    },
  });
});

// ---- Assets (upload & list) ----
adminContentRoutes.get('/assets', async (c) => {
  const rows = await c.env.DB
    .prepare(
      `SELECT id, name, kind, mime_type, byte_size, sha256, storage_backend, created_at
       FROM content_assets
       WHERE deleted_at IS NULL
       ORDER BY created_at DESC
       LIMIT 60`
    )
    .all<{
      id: string;
      name: string;
      kind: string;
      mime_type: string;
      byte_size: number;
      sha256: string;
      storage_backend: string;
      created_at: number;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 1 });

  return c.json({
    assets: rows.results.map((a) => ({
      id: a.id,
      name: a.name,
      kind: a.kind,
      mimeType: a.mime_type,
      byteSize: a.byte_size,
      sha256: a.sha256,
      storageBackend: a.storage_backend,
      downloadPath: `/content/assets/${a.id}`,
      createdAt: a.created_at,
    })),
  });
});

adminContentRoutes.post('/assets', async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const kind = body.kind;
  if (kind !== 'map_bundle' && kind !== 'banner_image' && kind !== 'icon') {
    return c.json({ error: 'kind must be "map_bundle", "banner_image", or "icon".' }, 400);
  }
  const name = sanitizeCmsText(body.name, 80);
  if (name.length < 2) {
    return c.json({ error: 'Asset name must be at least 2 characters.' }, 400);
  }

  const nowMs = Date.now();
  const assetId = crypto.randomUUID().replace(/-/g, '');
  let bytes: Uint8Array;
  let mimeType: string;

  if (kind === 'map_bundle') {
    let mapObj: unknown;
    if (typeof body.jsonText === 'string') {
      if (new TextEncoder().encode(body.jsonText).byteLength > CMS_MAX_MAP_BYTES) {
        return c.json({ error: `Map JSON exceeds ${CMS_MAX_MAP_BYTES} bytes limit.` }, 400);
      }
      try {
        mapObj = JSON.parse(body.jsonText);
      } catch {
        return c.json({ error: 'Invalid map bundle JSON.' }, 400);
      }
    } else if (body.mapData && typeof body.mapData === 'object') {
      mapObj = body.mapData;
    } else {
      return c.json({ error: 'map_bundle requires jsonText or mapData.' }, 400);
    }

    const validated = validateSavannaMapBundle(mapObj);
    if (!validated.ok) {
      return c.json({ error: validated.error }, 400);
    }
    bytes = new TextEncoder().encode(validated.normalizedJson);
    mimeType = 'application/json; charset=utf-8';
  } else {
    const r2Bound = Boolean(c.env.R2_ASSETS);
    const maxRawBytes = r2Bound ? CMS_MAX_R2_IMAGE_BYTES : CMS_MAX_D1_RAW_ASSET_BYTES;
    const maxEncodedBytes = r2Bound ? calculateBase64EncodedBytes(CMS_MAX_R2_IMAGE_BYTES) : CMS_MAX_D1_BASE64_BYTES;

    const rawB64 = typeof body.dataBase64 === 'string' ? body.dataBase64.trim() : '';
    if (!rawB64) {
      return c.json({ error: 'Image asset requires dataBase64.' }, 400);
    }
    const commaIdx = rawB64.indexOf(',');
    const pureB64 = rawB64.startsWith('data:') && commaIdx !== -1 ? rawB64.slice(commaIdx + 1) : rawB64;

    // Fast pre-strip bound to reject blatantly huge strings before regex allocation
    if (pureB64.length > maxEncodedBytes + 16_384) {
      return c.json(
        {
          error: r2Bound
            ? `Image Base64 payload exceeds R2 upload limit (${maxEncodedBytes} encoded bytes / ${maxRawBytes} raw bytes).`
            : `Image Base64 payload exceeds conservative D1 per-row limit (${maxEncodedBytes} encoded bytes / ${maxRawBytes} raw bytes, safely below D1's ~2 MB row limit). Enable optional R2 storage for larger assets.`,
          limitBackend: r2Bound ? 'r2' : 'd1',
          maxRawBytes,
          maxEncodedBytes,
          r2Required: !r2Bound,
        },
        413
      );
    }

    const compactB64 = pureB64.replace(/\s+/g, '');
    const encodedBytes = utf8ByteLength(compactB64);
    if (encodedBytes === 0) {
      return c.json({ error: 'Image asset requires non-empty dataBase64.' }, 400);
    }
    if (encodedBytes > maxEncodedBytes) {
      return c.json(
        {
          error: r2Bound
            ? `Image Base64 size (${encodedBytes} bytes) exceeds R2 upload limit (${maxEncodedBytes} encoded bytes / ${maxRawBytes} raw bytes).`
            : `Image Base64 size (${encodedBytes} bytes) exceeds conservative D1 per-row limit (${maxEncodedBytes} encoded bytes / ${maxRawBytes} raw bytes, safely below D1's ~2 MB row limit). Enable optional R2 storage for larger assets.`,
          limitBackend: r2Bound ? 'r2' : 'd1',
          maxRawBytes,
          maxEncodedBytes,
          actualEncodedBytes: encodedBytes,
          r2Required: !r2Bound,
        },
        413
      );
    }

    try {
      bytes = base64ToBytes(compactB64);
    } catch {
      return c.json({ error: 'Invalid base64 image encoding.' }, 400);
    }
    if (bytes.byteLength === 0 || bytes.byteLength > maxRawBytes) {
      return c.json(
        {
          error: r2Bound
            ? `Image size must be 1..${maxRawBytes} bytes for R2 storage.`
            : `Image size must be 1..${maxRawBytes} bytes for D1 storage (encoded Base64 must stay <= ${maxEncodedBytes} bytes). Enable optional R2 storage for larger assets.`,
          limitBackend: r2Bound ? 'r2' : 'd1',
          maxRawBytes,
          maxEncodedBytes,
          actualRawBytes: bytes.byteLength,
          r2Required: !r2Bound && bytes.byteLength > CMS_MAX_D1_RAW_ASSET_BYTES,
        },
        bytes.byteLength === 0 ? 400 : 413
      );
    }
    const detectedMime = detectImageMimeFromMagic(bytes);
    if (!detectedMime) {
      return c.json({ error: 'Unsupported image format. Only valid PNG, JPEG, or WEBP binaries are allowed.' }, 400);
    }
    mimeType = detectedMime;
  }

  const sha256 = await sha256Hex(bytes);
  let stored: { storageBackend: 'd1' | 'r2'; r2Key: string | null };
  try {
    stored = await storeCmsAsset(c.env, {
      id: assetId,
      name,
      kind,
      mimeType,
      bytes,
      sha256,
      createdBy: authUser.sub,
      nowMs,
    });
  } catch (err) {
    if (err instanceof CmsPayloadTooLargeError) {
      return c.json({ error: err.message, ...err.details }, 413);
    }
    return c.json({ error: err instanceof Error ? err.message : 'Asset storage failed.' }, 400);
  }

  await ensureLifecycleRow(c.env.DB, {
    contentType: 'asset',
    contentId: assetId,
    displayName: name,
    version: 1,
    minClientVersion: 1,
    workflowStatus: 'DRAFT',
    nowMs,
  });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_asset_upload',
    targetType: 'content_asset',
    targetId: assetId,
    reason: `Uploaded ${kind} (${name}) as DRAFT`,
    details: { kind, mimeType, byteSize: bytes.byteLength, sha256, storageBackend: stored.storageBackend, workflowStatus: 'DRAFT' },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 3 }, nowMs);

  return c.json(
    {
      asset: {
        id: assetId,
        name,
        kind,
        mimeType,
        byteSize: bytes.byteLength,
        sha256,
        storageBackend: stored.storageBackend,
        downloadPath: `/content/assets/${assetId}`,
        createdAt: nowMs,
      },
    },
    201
  );
});

adminContentRoutes.delete('/assets/:id', async (c) => {
  const authUser = c.get('authUser');
  const assetId = c.req.param('id').trim();
  if (!assetId) return c.json({ error: 'Asset ID required.' }, 400);

  const inUseMap = await c.env.DB
    .prepare(`SELECT id FROM content_maps WHERE asset_id = ? AND status = 'published' LIMIT 1`)
    .bind(assetId)
    .first<{ id: string }>();
  if (inUseMap) {
    return c.json({ error: 'Cannot delete asset currently referenced by a published map.' }, 409);
  }
  const inUseAnn = await c.env.DB
    .prepare(`SELECT id FROM content_announcements WHERE banner_asset_id = ? AND status = 'published' LIMIT 1`)
    .bind(assetId)
    .first<{ id: string }>();
  if (inUseAnn) {
    return c.json({ error: 'Cannot delete asset currently referenced by a published announcement.' }, 409);
  }

  const row = await c.env.DB
    .prepare(`SELECT id, name, storage_backend, r2_key FROM content_assets WHERE id = ? AND deleted_at IS NULL`)
    .bind(assetId)
    .first<{ id: string; name: string; storage_backend: string; r2_key: string | null }>();
  if (!row) return c.json({ error: 'Asset not found.' }, 404);

  const nowMs = Date.now();
  if (row.storage_backend === 'r2' && row.r2_key && c.env.R2_ASSETS) {
    await c.env.R2_ASSETS.delete(row.r2_key);
  } else {
    await c.env.DB.prepare(`DELETE FROM content_asset_blobs WHERE asset_id = ?`).bind(assetId).run();
  }
  await c.env.DB.prepare(`UPDATE content_assets SET deleted_at = ? WHERE id = ?`).bind(nowMs, assetId).run();
  await c.env.DB.prepare(`DELETE FROM content_lifecycle_items WHERE content_type = 'asset' AND content_id = ?`).bind(assetId).run();

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_asset_delete',
    targetType: 'content_asset',
    targetId: assetId,
    reason: `Deleted unused asset ${row.name}`,
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 2, d1Writes: 3 }, nowMs);
  return c.json({ ok: true, id: assetId });
});

// ---- Maps (list, create/upload version, publish/unpublish) ----
adminContentRoutes.get('/maps', async (c) => {
  const rows = await c.env.DB
    .prepare(
      `SELECT id, map_key, version, mode, display_name_fa, display_name_en,
              description_fa, description_en, schema_version, min_client_version,
              asset_id, sha256, byte_size, status, created_at, published_at
       FROM content_maps
       ORDER BY created_at DESC
       LIMIT 60`
    )
    .all<{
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
      status: 'draft' | 'published' | 'unpublished';
      created_at: number;
      published_at: number | null;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 1 });

  return c.json({
    maps: rows.results.map((m) => ({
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
      sha256: m.sha256,
      fileSize: m.byte_size,
      status: m.status,
      createdAt: m.created_at,
      publishedAt: m.published_at,
    })),
  });
});

adminContentRoutes.post('/maps', async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const displayNameFa = sanitizeCmsText(body.displayNameFa, 60);
  const displayNameEn = sanitizeCmsText(body.displayNameEn, 60);
  const descriptionFa = sanitizeCmsText(body.descriptionFa, 240);
  const descriptionEn = sanitizeCmsText(body.descriptionEn, 240);
  if (displayNameFa.length < 2 || displayNameEn.length < 2) {
    return c.json({ error: 'Both Persian and English map display names are required (min 2 chars).' }, 400);
  }

  const minClientVersion = parsePositiveInt(body.minClientVersion, 1, 1, 999999);
  if (body.publish === true) {
    return c.json(
      { error: 'Direct publishing on upload is disabled. Save as DRAFT, preview, test, approve, and explicitly confirm publication.' },
      400
    );
  }

  let mapObj: unknown;
  if (typeof body.mapJsonText === 'string') {
    if (new TextEncoder().encode(body.mapJsonText).byteLength > CMS_MAX_MAP_BYTES) {
      return c.json({ error: `Map JSON exceeds ${CMS_MAX_MAP_BYTES} bytes limit.` }, 400);
    }
    try {
      mapObj = JSON.parse(body.mapJsonText);
    } catch {
      return c.json({ error: 'Invalid mapJsonText JSON syntax.' }, 400);
    }
  } else if (body.mapData && typeof body.mapData === 'object') {
    mapObj = body.mapData;
  } else {
    return c.json({ error: 'mapData or mapJsonText is required.' }, 400);
  }

  const validated = validateSavannaMapBundle(mapObj);
  if (!validated.ok) {
    return c.json({ error: validated.error }, 400);
  }

  const mapKey = sanitizeKeySlug(body.mapKey) ?? validated.mapKey;
  if (mapKey !== validated.mapKey) {
    return c.json({ error: `mapKey (${mapKey}) must match bundle mapKey (${validated.mapKey}).` }, 400);
  }

  const nowMs = Date.now();
  const bytes = new TextEncoder().encode(validated.normalizedJson);
  const sha256 = await sha256Hex(bytes);
  const assetId = crypto.randomUUID().replace(/-/g, '');
  const mapId = crypto.randomUUID().replace(/-/g, '');

  const maxVerRow = await c.env.DB
    .prepare(`SELECT COALESCE(MAX(version), 0) AS max_ver FROM content_maps WHERE map_key = ?`)
    .bind(mapKey)
    .first<{ max_ver: number }>();
  const nextVersion = Number(maxVerRow?.max_ver ?? 0) + 1;

  try {
    await storeCmsAsset(c.env, {
      id: assetId,
      name: `${mapKey}-v${nextVersion}.json`,
      kind: 'map_bundle',
      mimeType: 'application/json; charset=utf-8',
      bytes,
      sha256,
      createdBy: authUser.sub,
      nowMs,
    });
  } catch (err) {
    if (err instanceof CmsPayloadTooLargeError) {
      return c.json({ error: err.message, ...err.details }, 413);
    }
    return c.json({ error: err instanceof Error ? err.message : 'Failed to store map asset.' }, 400);
  }

  const status = 'draft';
  await c.env.DB
    .prepare(
      `INSERT INTO content_maps (
         id, map_key, version, mode, display_name_fa, display_name_en,
         description_fa, description_en, schema_version, min_client_version,
         asset_id, sha256, byte_size, status, created_by, created_at, published_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?, ?, ?, ?, NULL)`
    )
    .bind(
      mapId,
      mapKey,
      nextVersion,
      validated.mode,
      displayNameFa,
      displayNameEn,
      descriptionFa,
      descriptionEn,
      minClientVersion,
      assetId,
      sha256,
      bytes.byteLength,
      status,
      authUser.sub,
      nowMs
    )
    .run();

  await ensureLifecycleRow(c.env.DB, {
    contentType: 'map',
    contentId: mapId,
    displayName: `${displayNameEn} (${mapKey})`,
    version: nextVersion,
    minClientVersion,
    workflowStatus: 'DRAFT',
    nowMs,
  });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_map_create',
    targetType: 'content_map',
    targetId: mapId,
    reason: `Created draft ${mapKey} v${nextVersion}`,
    details: { mapKey, version: nextVersion, mode: validated.mode, sha256, byteSize: bytes.byteLength, minClientVersion, workflowStatus: 'DRAFT' },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 5 }, nowMs);

  return c.json(
    {
      map: {
        id: mapId,
        mapKey,
        version: nextVersion,
        mode: validated.mode,
        displayNameFa,
        displayNameEn,
        descriptionFa,
        descriptionEn,
        schemaVersion: 1,
        minClientVersion,
        assetId,
        downloadPath: `/content/assets/${assetId}`,
        sha256,
        fileSize: bytes.byteLength,
        status,
        createdAt: nowMs,
        publishedAt: null,
      },
      release: null,
    },
    201
  );
});

adminContentRoutes.post('/maps/:id/status', async (c) => {
  const authUser = c.get('authUser');
  const mapId = c.req.param('id').trim();
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const nextStatus = body.status;
  if (nextStatus !== 'published' && nextStatus !== 'unpublished') {
    return c.json({ error: 'status must be "published" or "unpublished".' }, 400);
  }

  const existing = await c.env.DB
    .prepare(`SELECT id, map_key, version, mode, status FROM content_maps WHERE id = ?`)
    .bind(mapId)
    .first<{ id: string; map_key: string; version: number; mode: string; status: string }>();
  if (!existing) {
    return c.json({ error: 'Map version not found.' }, 404);
  }

  const nowMs = Date.now();
  await syncAllLifecycleItems(c.env.DB);

  if (nextStatus === 'published') {
    if (body.confirmPublish !== true) {
      return c.json(
        { error: 'Explicit owner confirmation (confirmPublish: true) is required to publish a map.' },
        400
      );
    }
    const pubRes = await publishApprovedContentItem(c.env, {
      contentType: 'map',
      contentId: existing.id,
      adminUserId: authUser.sub,
      summary: sanitizeCmsText(body.reason, 180) || `Published map ${existing.map_key} v${existing.version}`,
      nowMs,
    });
    if (!pubRes.ok) {
      return c.json({ error: pubRes.error, validation: pubRes.validation }, pubRes.status);
    }
    await writeCmsAuditLog(c.env.DB, {
      adminUserId: authUser.sub,
      adminUsername: authUser.username,
      actionType: 'cms_map_publish',
      targetType: 'content_map',
      targetId: existing.id,
      reason: sanitizeCmsText(body.reason, 180) || `published ${existing.map_key} v${existing.version}`,
      details: { mapKey: existing.map_key, version: existing.version, releaseVersion: pubRes.release.releaseVersion },
      result: 'success',
      nowMs,
    });
    await recordUsageDelta(c.env.DB, { d1Reads: 4, d1Writes: 6 }, nowMs);
    return c.json({ ok: true, id: existing.id, status: nextStatus, release: pubRes.release });
  }

  await c.env.DB
    .prepare(`UPDATE content_maps SET status = 'unpublished' WHERE id = ?`)
    .bind(existing.id)
    .run();
  await c.env.DB
    .prepare(`UPDATE content_lifecycle_items SET workflow_status = 'UNPUBLISHED', updated_at = ? WHERE content_type = 'map' AND content_id = ?`)
    .bind(nowMs, existing.id)
    .run();

  const releaseSnapshot = await publishLiveRelease(c.env.DB, {
    createdBy: authUser.sub,
    summary: `Unpublished map ${existing.map_key} v${existing.version}`,
    nowMs,
  });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_map_unpublish',
    targetType: 'content_map',
    targetId: existing.id,
    reason: sanitizeCmsText(body.reason, 180) || `unpublished ${existing.map_key} v${existing.version}`,
    details: { mapKey: existing.map_key, version: existing.version, releaseVersion: releaseSnapshot.releaseVersion },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 5 }, nowMs);
  return c.json({ ok: true, id: existing.id, status: nextStatus, release: releaseSnapshot });
});

// ---- Announcements & Temporary Events ----
adminContentRoutes.get('/announcements', async (c) => {
  const rows = await c.env.DB
    .prepare(
      `SELECT id, kind, title_fa, title_en, body_fa, body_en, banner_asset_id,
              starts_at, ends_at, priority, min_client_version, status, created_at, published_at
       FROM content_announcements
       ORDER BY priority DESC, created_at DESC
       LIMIT 60`
    )
    .all<{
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
      status: 'draft' | 'published' | 'unpublished';
      created_at: number;
      published_at: number | null;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 1 });

  return c.json({
    announcements: rows.results.map((a) => ({
      id: a.id,
      kind: a.kind,
      titleFa: a.title_fa,
      titleEn: a.title_en,
      bodyFa: a.body_fa,
      bodyEn: a.body_en,
      bannerAssetId: a.banner_asset_id,
      bannerPath: a.banner_asset_id ? `/content/assets/${a.banner_asset_id}` : null,
      startsAt: a.starts_at,
      endsAt: a.ends_at,
      priority: a.priority,
      minClientVersion: a.min_client_version,
      status: a.status,
      createdAt: a.created_at,
      publishedAt: a.published_at,
    })),
  });
});

adminContentRoutes.post('/announcements', async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const kind = body.kind;
  if (kind !== 'news' && kind !== 'update' && kind !== 'event') {
    return c.json({ error: 'kind must be "news", "update", or "event".' }, 400);
  }

  const titleFa = sanitizeCmsText(body.titleFa, 90);
  const titleEn = sanitizeCmsText(body.titleEn, 90);
  const bodyFa = sanitizeCmsText(body.bodyFa, 500);
  const bodyEn = sanitizeCmsText(body.bodyEn, 500);
  if (titleFa.length < 2 || titleEn.length < 2 || bodyFa.length < 2 || bodyEn.length < 2) {
    return c.json({ error: 'Persian and English titles and bodies are required.' }, 400);
  }

  let bannerAssetId: string | null = null;
  if (typeof body.bannerAssetId === 'string' && body.bannerAssetId.trim().length > 0) {
    bannerAssetId = body.bannerAssetId.trim();
    const assetRow = await c.env.DB
      .prepare(`SELECT id, kind FROM content_assets WHERE id = ? AND deleted_at IS NULL`)
      .bind(bannerAssetId)
      .first<{ id: string; kind: string }>();
    if (!assetRow || (assetRow.kind !== 'banner_image' && assetRow.kind !== 'icon')) {
      return c.json({ error: 'Invalid bannerAssetId: must reference a valid image asset.' }, 400);
    }
  }

  const startsAt = typeof body.startsAt === 'number' && Number.isFinite(body.startsAt) ? Math.floor(body.startsAt) : null;
  const endsAt = typeof body.endsAt === 'number' && Number.isFinite(body.endsAt) ? Math.floor(body.endsAt) : null;
  if (startsAt !== null && endsAt !== null && endsAt <= startsAt) {
    return c.json({ error: 'endsAt must be greater than startsAt.' }, 400);
  }

  const priority =
    typeof body.priority === 'number' && Number.isInteger(body.priority)
      ? Math.min(100, Math.max(-100, body.priority))
      : 0;
  const minClientVersion = parsePositiveInt(body.minClientVersion, 1, 1, 999999);
  if (body.publish === true) {
    return c.json(
      { error: 'Direct publishing on upload is disabled. Save as DRAFT, preview, test, approve, and explicitly confirm publication.' },
      400
    );
  }

  const nowMs = Date.now();
  const id = crypto.randomUUID().replace(/-/g, '');
  const status = 'draft';

  await c.env.DB
    .prepare(
      `INSERT INTO content_announcements (
         id, kind, title_fa, title_en, body_fa, body_en, banner_asset_id,
         starts_at, ends_at, priority, min_client_version, status, created_by, created_at, published_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL)`
    )
    .bind(
      id,
      kind,
      titleFa,
      titleEn,
      bodyFa,
      bodyEn,
      bannerAssetId,
      startsAt,
      endsAt,
      priority,
      minClientVersion,
      status,
      authUser.sub,
      nowMs
    )
    .run();

  await ensureLifecycleRow(c.env.DB, {
    contentType: 'announcement',
    contentId: id,
    displayName: titleEn,
    version: 1,
    minClientVersion,
    workflowStatus: 'DRAFT',
    nowMs,
  });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_announcement_create',
    targetType: 'content_announcement',
    targetId: id,
    reason: `Draft ${kind}: ${titleEn}`,
    details: { kind, startsAt, endsAt, priority, minClientVersion, bannerAssetId, workflowStatus: 'DRAFT' },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 3 }, nowMs);

  return c.json(
    {
      announcement: {
        id,
        kind,
        titleFa,
        titleEn,
        bodyFa,
        bodyEn,
        bannerAssetId,
        bannerPath: bannerAssetId ? `/content/assets/${bannerAssetId}` : null,
        startsAt,
        endsAt,
        priority,
        minClientVersion,
        status,
        createdAt: nowMs,
        publishedAt: null,
      },
      release: null,
    },
    201
  );
});

adminContentRoutes.post('/announcements/:id/status', async (c) => {
  const authUser = c.get('authUser');
  const annId = c.req.param('id').trim();
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const nextStatus = body.status;
  if (nextStatus !== 'published' && nextStatus !== 'unpublished') {
    return c.json({ error: 'status must be "published" or "unpublished".' }, 400);
  }

  const existing = await c.env.DB
    .prepare(`SELECT id, kind, title_en FROM content_announcements WHERE id = ?`)
    .bind(annId)
    .first<{ id: string; kind: string; title_en: string }>();
  if (!existing) {
    return c.json({ error: 'Announcement not found.' }, 404);
  }

  const nowMs = Date.now();
  await syncAllLifecycleItems(c.env.DB);

  if (nextStatus === 'published') {
    if (body.confirmPublish !== true) {
      return c.json(
        { error: 'Explicit owner confirmation (confirmPublish: true) is required to publish an announcement.' },
        400
      );
    }
    const pubRes = await publishApprovedContentItem(c.env, {
      contentType: 'announcement',
      contentId: existing.id,
      adminUserId: authUser.sub,
      summary: sanitizeCmsText(body.reason, 180) || `Published ${existing.kind}: ${existing.title_en}`,
      nowMs,
    });
    if (!pubRes.ok) {
      return c.json({ error: pubRes.error, validation: pubRes.validation }, pubRes.status);
    }
    await writeCmsAuditLog(c.env.DB, {
      adminUserId: authUser.sub,
      adminUsername: authUser.username,
      actionType: 'cms_announcement_publish',
      targetType: 'content_announcement',
      targetId: existing.id,
      reason: sanitizeCmsText(body.reason, 180) || `published ${existing.title_en}`,
      details: { releaseVersion: pubRes.release.releaseVersion },
      result: 'success',
      nowMs,
    });
    await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 5 }, nowMs);
    return c.json({ ok: true, id: existing.id, status: nextStatus, release: pubRes.release });
  }

  await c.env.DB
    .prepare(`UPDATE content_announcements SET status = 'unpublished' WHERE id = ?`)
    .bind(existing.id)
    .run();
  await c.env.DB
    .prepare(`UPDATE content_lifecycle_items SET workflow_status = 'UNPUBLISHED', updated_at = ? WHERE content_type = 'announcement' AND content_id = ?`)
    .bind(nowMs, existing.id)
    .run();

  const releaseSnapshot = await publishLiveRelease(c.env.DB, {
    createdBy: authUser.sub,
    summary: `Unpublished ${existing.kind}: ${existing.title_en}`,
    nowMs,
  });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_announcement_unpublish',
    targetType: 'content_announcement',
    targetId: existing.id,
    reason: sanitizeCmsText(body.reason, 180) || `unpublished ${existing.title_en}`,
    details: { releaseVersion: releaseSnapshot.releaseVersion },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 2, d1Writes: 5 }, nowMs);
  return c.json({ ok: true, id: existing.id, status: nextStatus, release: releaseSnapshot });
});

// ---- Remote Game Config ----
adminContentRoutes.get('/config', async (c) => {
  const [active, history] = await Promise.all([
    getActiveConfig(c.env.DB),
    c.env.DB
      .prepare(
        `SELECT version, config_json, note, min_client_version, status, created_at, published_at
         FROM content_config_releases
         ORDER BY version DESC
         LIMIT 20`
      )
      .all<{
        version: number;
        config_json: string;
        note: string;
        min_client_version: number;
        status: string;
        created_at: number;
        published_at: number | null;
      }>(),
  ]);

  await recordUsageDelta(c.env.DB, { d1Reads: history.results.length + 2 });

  return c.json({
    activeVersion: active.version,
    minClientVersion: active.minClientVersion,
    config: active.config,
    revisions: history.results.map((r) => ({
      version: r.version,
      config: JSON.parse(r.config_json) as Record<string, unknown>,
      note: r.note,
      minClientVersion: r.min_client_version,
      status: r.status,
      createdAt: r.created_at,
      publishedAt: r.published_at,
    })),
  });
});

adminContentRoutes.post('/config', async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const validated = validateRemoteGameConfig(body.config ?? body);
  if (!validated.ok) {
    return c.json({ error: validated.error }, 400);
  }

  const minClientVersion = parsePositiveInt(body.minClientVersion, 1, 1, 999999);
  const note = sanitizeCmsText(body.note, 180) || 'Updated live game configuration';
  const nowMs = Date.now();

  // Verify referenced active map keys actually exist & are published if not "default"
  for (const [keyField, expectedMode] of [
    [validated.config.activeParkourMapKey, 'parkour'],
    [validated.config.activeShooterMapKey, 'shooter'],
  ] as const) {
    if (keyField !== 'default') {
      const mRow = await c.env.DB
        .prepare(`SELECT id FROM content_maps WHERE map_key = ? AND mode = ? AND status = 'published' LIMIT 1`)
        .bind(keyField, expectedMode)
        .first<{ id: string }>();
      if (!mRow) {
        return c.json(
          { error: `Referenced ${expectedMode} map "${keyField}" must be published before setting it active.` },
          400
        );
      }
    }
  }

  if (body.publish === true) {
    return c.json(
      { error: 'Direct publishing of remote config is disabled. Save as DRAFT, preview, test, approve, and explicitly confirm publication.' },
      400
    );
  }

  const insertRes = await c.env.DB
    .prepare(
      `INSERT INTO content_config_releases (config_json, note, min_client_version, status, created_by, created_at, published_at)
       VALUES (?, ?, ?, 'draft', ?, ?, NULL)`
    )
    .bind(JSON.stringify(validated.config), note, minClientVersion, authUser.sub, nowMs)
    .run();
  const configVersion = Number(insertRes.meta.last_row_id ?? 1);

  await ensureLifecycleRow(c.env.DB, {
    contentType: 'config',
    contentId: String(configVersion),
    displayName: `Config v${configVersion}: ${note}`,
    version: configVersion,
    minClientVersion,
    workflowStatus: 'DRAFT',
    nowMs,
  });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_config_create_draft',
    targetType: 'content_config',
    targetId: String(configVersion),
    reason: note,
    details: { config: validated.config, minClientVersion, workflowStatus: 'DRAFT' },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 2, d1Writes: 3 }, nowMs);

  return c.json({
    ok: true,
    configVersion,
    status: 'draft',
    workflowStatus: 'DRAFT',
    config: validated.config,
    release: null,
  }, 201);
});

// ---- Release History & Rollback ----
adminContentRoutes.get('/releases', async (c) => {
  const [stateRow, rows] = await Promise.all([
    c.env.DB.prepare(`SELECT active_release_version FROM content_state WHERE id = 1`)
      .first<{ active_release_version: number }>(),
    c.env.DB
      .prepare(
        `SELECT r.id, r.release_version, r.summary, r.manifest_json, r.min_client_version,
                r.status, r.created_at, u.username AS created_by_username
         FROM content_releases r
         JOIN users u ON u.id = r.created_by
         ORDER BY r.release_version DESC
         LIMIT 35`
      )
      .all<{
        id: string;
        release_version: number;
        summary: string;
        manifest_json: string;
        min_client_version: number;
        status: string;
        created_at: number;
        created_by_username: string;
      }>(),
  ]);

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 2 });

  const activeVer = Number(stateRow?.active_release_version ?? 0);
  return c.json({
    activeReleaseVersion: activeVer,
    releases: rows.results.map((r) => {
      let parsed: { maps?: unknown[]; announcements?: unknown[] } = {};
      try {
        parsed = JSON.parse(r.manifest_json) as { maps?: unknown[]; announcements?: unknown[] };
      } catch {
        parsed = {};
      }
      return {
        id: r.id,
        releaseVersion: r.release_version,
        summary: r.summary,
        minClientVersion: r.min_client_version,
        status: r.status,
        isActive: r.release_version === activeVer,
        mapsCount: Array.isArray(parsed.maps) ? parsed.maps.length : 0,
        announcementsCount: Array.isArray(parsed.announcements) ? parsed.announcements.length : 0,
        createdByUsername: r.created_by_username,
        createdAt: r.created_at,
      };
    }),
  });
});

adminContentRoutes.post('/releases/publish', async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim().length > 0) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }
  if (body.confirmPublish !== true) {
    return c.json(
      { error: 'Explicit owner confirmation (confirmPublish: true) is required to publish a release snapshot.' },
      400
    );
  }
  const summary = sanitizeCmsText(body.summary, 180) || 'Manual live content release snapshot';
  const nowMs = Date.now();
  const snapshot = await publishLiveRelease(c.env.DB, { createdBy: authUser.sub, summary, nowMs });

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_release_publish',
    targetType: 'content_release',
    targetId: String(snapshot.releaseVersion),
    reason: summary,
    details: { releaseVersion: snapshot.releaseVersion, maps: snapshot.maps.length, announcements: snapshot.announcements.length },
    result: 'success',
    nowMs,
  });
  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 3 }, nowMs);
  return c.json({ ok: true, release: snapshot }, 201);
});

adminContentRoutes.post('/releases/:version/rollback', async (c) => {
  const authUser = c.get('authUser');
  const targetVersion = Number.parseInt(c.req.param('version'), 10);
  if (!Number.isFinite(targetVersion) || targetVersion < 1) {
    return c.json({ error: 'Valid release version integer is required.' }, 400);
  }

  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim().length > 0) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeCmsText(body.reason, 200);
  if (reason.length < 3) {
    return c.json({ error: 'Rollback reason (min 3 chars) is required.' }, 400);
  }

  const nowMs = Date.now();
  const res = await rollbackLiveRelease(c.env.DB, {
    targetReleaseVersion: targetVersion,
    createdBy: authUser.sub,
    reason,
    nowMs,
  });
  if (!res) {
    return c.json({ error: `Release v${targetVersion} not found.` }, 404);
  }

  await writeCmsAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_release_rollback',
    targetType: 'content_release',
    targetId: String(targetVersion),
    reason,
    details: { restoredFromVersion: targetVersion, newActiveReleaseVersion: res.newReleaseVersion },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 4, d1Writes: 8 }, nowMs);
  return c.json({ ok: true, restoredFromVersion: targetVersion, release: res.restored });
});

export default adminContentRoutes;
