import { Hono } from 'hono';
import {
  CMS_MAX_MAP_BYTES,
  readCmsAssetBytes,
  sanitizeCmsText,
  sha256Hex,
  storeCmsAsset,
  validateRemoteGameConfig,
  validateSavannaMapBundle,
} from '../cms';
import {
  buildOwnerPreviewManifest,
  getWorkflowItem,
  isValidWorkflowType,
  listWorkflowItems,
  publishApprovedContentItem,
  runContentValidationChecks,
  syncAllLifecycleItems,
  type WorkflowStatus,
} from '../cmsWorkflow';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const workflowRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

const VALID_WORKFLOW_STATUSES = new Set<WorkflowStatus>([
  'DRAFT',
  'PREVIEW_READY',
  'TESTING',
  'APPROVED',
  'PUBLISHED',
  'UNPUBLISHED',
  'ROLLED_BACK',
]);

async function writeWorkflowAudit(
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

// List all workflow items (optionally filtered by workflow status)
workflowRoutes.get('/workflow', async (c) => {
  const rawStatus = c.req.query('status')?.trim().toUpperCase() ?? '';
  const statusFilter =
    rawStatus && VALID_WORKFLOW_STATUSES.has(rawStatus as WorkflowStatus)
      ? (rawStatus as WorkflowStatus)
      : null;

  const items = await listWorkflowItems(c.env.DB, statusFilter);
  const allForCounts = statusFilter ? await listWorkflowItems(c.env.DB, null) : items;

  const counts: Record<string, number> = {
    DRAFT: 0,
    PREVIEW_READY: 0,
    TESTING: 0,
    APPROVED: 0,
    PUBLISHED: 0,
    UNPUBLISHED: 0,
    ROLLED_BACK: 0,
  };
  for (const it of allForCounts) {
    counts[it.workflowStatus] = (counts[it.workflowStatus] ?? 0) + 1;
  }

  await recordUsageDelta(c.env.DB, { d1Reads: allForCounts.length + 2 });
  return c.json({ items, counts });
});

// Owner-only preview manifest inside /admin/api/content/preview/manifest
workflowRoutes.get('/preview/manifest', async (c) => {
  const rawVer = Number.parseInt(c.req.query('clientVersion') ?? '1', 10);
  const clientVersion = Number.isFinite(rawVer) && rawVer >= 1 ? Math.min(rawVer, 999999) : 1;
  const rawType = c.req.query('type')?.trim() ?? '';
  const focusType = rawType && isValidWorkflowType(rawType) ? rawType : null;
  const focusId = c.req.query('id')?.trim() || null;

  const manifest = await buildOwnerPreviewManifest(c.env.DB, clientVersion, { focusType, focusId });
  c.header('Cache-Control', 'private, no-store');
  await recordUsageDelta(c.env.DB, { d1Reads: 4 });
  return c.json(manifest);
});

// Owner-only preview asset download inside /admin/api/content/preview/assets/:id
workflowRoutes.get('/preview/assets/:id', async (c) => {
  const assetId = c.req.param('id').trim();
  if (!assetId || assetId.length > 64 || !/^[a-zA-Z0-9_-]+$/.test(assetId)) {
    return c.json({ error: 'Invalid asset identifier.' }, 400);
  }
  const asset = await readCmsAssetBytes(c.env, assetId);
  if (!asset) return c.json({ error: 'Asset not found.' }, 404);
  c.header('Content-Type', asset.mimeType);
  c.header('Content-Length', String(asset.byteSize));
  c.header('X-Asset-Sha256', asset.sha256);
  c.header('X-Content-Type-Options', 'nosniff');
  c.header('Content-Disposition', 'inline');
  c.header('Cache-Control', 'private, no-store');
  return c.body(asset.bytes.slice().buffer, 200);
});

// Get single item + latest validation report
workflowRoutes.get('/workflow/:type/:id', async (c) => {
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  await syncAllLifecycleItems(c.env.DB);
  const item = await getWorkflowItem(c.env.DB, rawType, id);
  if (!item) return c.json({ error: 'Workflow item not found.' }, 404);
  return c.json({ item });
});

// Open Preview (DRAFT / TESTING / PREVIEW_READY -> PREVIEW_READY, never publishes)
workflowRoutes.post('/workflow/:type/:id/preview', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);

  if (existing.workflowStatus === 'PUBLISHED') {
    return c.json({ error: 'Published items are already live. Return to draft or create a new version to preview changes.' }, 409);
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET workflow_status = 'PREVIEW_READY', preview_enabled = 1, updated_at = ?
       WHERE id = ?`
    )
    .bind(nowMs, existing.id)
    .run();

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_preview',
    targetType: `content_${rawType}`,
    targetId: id,
    reason: `Opened private preview for ${existing.displayName}`,
    details: { contentType: rawType, previousStatus: existing.workflowStatus },
    result: 'success',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  const previewManifest =
    rawType === 'asset'
      ? null
      : await buildOwnerPreviewManifest(c.env.DB, 1, { focusType: rawType, focusId: id, nowMs });

  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 2 }, nowMs);
  return c.json({ ok: true, item: updated, previewManifest });
});

// Start Testing (DRAFT / PREVIEW_READY / TESTING -> TESTING, runs initial validation checks, never auto-approves)
workflowRoutes.post('/workflow/:type/:id/start-testing', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);
  if (existing.workflowStatus === 'PUBLISHED') {
    return c.json({ error: 'Published item cannot re-enter testing without returning to draft.' }, 409);
  }

  const nowMs = Date.now();
  const report = await runContentValidationChecks(c.env, rawType, id);

  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET workflow_status = 'TESTING',
           preview_enabled = 1,
           test_status = 'IN_PROGRESS',
           download_status = ?,
           sha256_verified = ?,
           compatibility_ok = ?,
           map_load_status = ?,
           asset_validation_status = ?,
           test_error = ?,
           tested_at = ?,
           tested_by = ?,
           approved_at = NULL,
           approved_by = NULL,
           updated_at = ?
       WHERE id = ?`
    )
    .bind(
      report.downloadStatus,
      report.sha256Verified ? 1 : 0,
      report.compatibilityOk ? 1 : 0,
      report.mapLoadStatus,
      report.assetValidationStatus,
      report.errorDetails,
      nowMs,
      authUser.username,
      nowMs,
      existing.id
    )
    .run();

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_test_start',
    targetType: `content_${rawType}`,
    targetId: id,
    reason: `Started testing ${existing.displayName}`,
    details: { checksOk: report.ok, sha256Verified: report.sha256Verified, mapLoadStatus: report.mapLoadStatus },
    result: 'success',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 2 }, nowMs);
  return c.json({ ok: true, item: updated, report });
});

// Mark Testing Complete (records PASSED or FAILED, NEVER auto-approves or publishes!)
workflowRoutes.post('/workflow/:type/:id/complete-testing', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim()) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);
  if (existing.workflowStatus !== 'TESTING') {
    return c.json({ error: `Item must be in TESTING state (current: ${existing.workflowStatus}).` }, 409);
  }

  const report = await runContentValidationChecks(c.env, rawType, id);
  const requestedResult = body.result === 'FAILED' ? 'FAILED' : 'PASSED';
  const finalResult: 'PASSED' | 'FAILED' = report.ok && requestedResult === 'PASSED' ? 'PASSED' : 'FAILED';
  const testNotes = sanitizeCmsText(body.notes, 300) || null;
  const errorText =
    finalResult === 'FAILED'
      ? report.errorDetails || sanitizeCmsText(body.errorDetails, 260) || 'Marked failed by owner during testing.'
      : null;

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET test_status = ?,
           download_status = ?,
           sha256_verified = ?,
           compatibility_ok = ?,
           map_load_status = ?,
           asset_validation_status = ?,
           test_error = ?,
           test_notes = ?,
           tested_at = ?,
           tested_by = ?,
           updated_at = ?
       WHERE id = ?`
    )
    .bind(
      finalResult,
      report.downloadStatus,
      report.sha256Verified ? 1 : 0,
      report.compatibilityOk ? 1 : 0,
      report.mapLoadStatus,
      report.assetValidationStatus,
      errorText,
      testNotes,
      nowMs,
      authUser.username,
      nowMs,
      existing.id
    )
    .run();

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_test_complete',
    targetType: `content_${rawType}`,
    targetId: id,
    reason: `Testing completed (${finalResult}) for ${existing.displayName}`,
    details: { result: finalResult, errorText, checksOk: report.ok },
    result: finalResult === 'PASSED' ? 'success' : 'rejected',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 2 }, nowMs);
  return c.json({ ok: true, item: updated, report });
});

// Return to Draft (from PREVIEW_READY, TESTING, APPROVED, UNPUBLISHED, ROLLED_BACK)
workflowRoutes.post('/workflow/:type/:id/return-to-draft', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim()) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);
  if (existing.workflowStatus === 'PUBLISHED') {
    return c.json({ error: 'Unpublish the item before returning it to DRAFT.' }, 409);
  }

  const nowMs = Date.now();
  const reason = sanitizeCmsText(body.reason, 220) || 'Returned to draft by owner';
  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET workflow_status = 'DRAFT',
           preview_enabled = 0,
           test_status = 'NOT_STARTED',
           test_error = NULL,
           approved_at = NULL,
           approved_by = NULL,
           updated_at = ?
       WHERE id = ?`
    )
    .bind(nowMs, existing.id)
    .run();

  if (rawType === 'map') {
    await c.env.DB.prepare(`UPDATE content_maps SET status = 'draft' WHERE id = ? AND status != 'published'`).bind(id).run();
  } else if (rawType === 'announcement') {
    await c.env.DB.prepare(`UPDATE content_announcements SET status = 'draft' WHERE id = ? AND status != 'published'`).bind(id).run();
  } else if (rawType === 'config') {
    const ver = Number.parseInt(id, 10);
    if (Number.isFinite(ver)) {
      await c.env.DB.prepare(`UPDATE content_config_releases SET status = 'draft' WHERE version = ? AND status != 'published'`).bind(ver).run();
    }
  }

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_return_draft',
    targetType: `content_${rawType}`,
    targetId: id,
    reason,
    details: { previousStatus: existing.workflowStatus },
    result: 'success',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  await recordUsageDelta(c.env.DB, { d1Reads: 2, d1Writes: 3 }, nowMs);
  return c.json({ ok: true, item: updated });
});

// Owner Approval (TESTING with PASSED -> APPROVED). NEVER publishes!
workflowRoutes.post('/workflow/:type/:id/approve', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim()) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);
  if (existing.workflowStatus !== 'TESTING' || existing.testStatus !== 'PASSED') {
    return c.json(
      {
        error: `Only items with workflowStatus=TESTING and testStatus=PASSED can be approved (current: ${existing.workflowStatus} / ${existing.testStatus}).`,
      },
      409
    );
  }

  // Re-verify technical integrity before recording owner approval
  const report = await runContentValidationChecks(c.env, rawType, id);
  if (!report.ok) {
    return c.json({ error: `Cannot approve failing content: ${report.errorDetails ?? 'validation failed'}`, report }, 409);
  }

  const nowMs = Date.now();
  const note = sanitizeCmsText(body.note, 200) || `Approved ${existing.displayName} for publishing`;
  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET workflow_status = 'APPROVED',
           approved_at = ?,
           approved_by = ?,
           rejected_reason = NULL,
           download_status = ?,
           sha256_verified = ?,
           compatibility_ok = ?,
           map_load_status = ?,
           asset_validation_status = ?,
           updated_at = ?
       WHERE id = ?`
    )
    .bind(
      nowMs,
      authUser.username,
      report.downloadStatus,
      report.sha256Verified ? 1 : 0,
      report.compatibilityOk ? 1 : 0,
      report.mapLoadStatus,
      report.assetValidationStatus,
      nowMs,
      existing.id
    )
    .run();

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_approve',
    targetType: `content_${rawType}`,
    targetId: id,
    reason: note,
    details: { contentType: rawType, version: existing.version, published: false },
    result: 'success',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  await recordUsageDelta(c.env.DB, { d1Reads: 3, d1Writes: 2 }, nowMs);
  return c.json({ ok: true, item: updated, published: false });
});

// Reject Update (TESTING / APPROVED / PREVIEW_READY -> DRAFT with recorded rejection reason)
workflowRoutes.post('/workflow/:type/:id/reject', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim()) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeCmsText(body.reason, 220);
  if (reason.length < 3) {
    return c.json({ error: 'Rejection reason (min 3 chars) is required.' }, 400);
  }

  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);
  if (existing.workflowStatus === 'PUBLISHED') {
    return c.json({ error: 'Cannot reject an already published item. Unpublish or rollback instead.' }, 409);
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET workflow_status = 'DRAFT',
           preview_enabled = 0,
           test_status = 'FAILED',
           test_error = ?,
           rejected_reason = ?,
           approved_at = NULL,
           approved_by = NULL,
           updated_at = ?
       WHERE id = ?`
    )
    .bind(reason, reason, nowMs, existing.id)
    .run();

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_reject',
    targetType: `content_${rawType}`,
    targetId: id,
    reason,
    details: { previousStatus: existing.workflowStatus },
    result: 'rejected',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  await recordUsageDelta(c.env.DB, { d1Reads: 2, d1Writes: 2 }, nowMs);
  return c.json({ ok: true, item: updated });
});

// Edit Draft (metadata / JSON / config) while in DRAFT state; resets prior test & approval flags
workflowRoutes.put('/workflow/:type/:id/draft', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  await syncAllLifecycleItems(c.env.DB);
  const existing = await getWorkflowItem(c.env.DB, rawType, id);
  if (!existing) return c.json({ error: 'Workflow item not found.' }, 404);
  if (existing.workflowStatus !== 'DRAFT') {
    return c.json({ error: 'Return item to DRAFT before editing it.' }, 409);
  }

  const nowMs = Date.now();
  let newDisplayName = existing.displayName;
  let newMinClient = existing.minClientVersion;

  if (rawType === 'map') {
    const m = await c.env.DB
      .prepare(`SELECT id, map_key, version, display_name_fa, display_name_en, description_fa, description_en, min_client_version, asset_id FROM content_maps WHERE id = ?`)
      .bind(id)
      .first<{
        id: string;
        map_key: string;
        version: number;
        display_name_fa: string;
        display_name_en: string;
        description_fa: string;
        description_en: string;
        min_client_version: number;
        asset_id: string;
      }>();
    if (!m) return c.json({ error: 'Map not found.' }, 404);

    const nameFa = sanitizeCmsText(body.displayNameFa, 60) || m.display_name_fa;
    const nameEn = sanitizeCmsText(body.displayNameEn, 60) || m.display_name_en;
    const descFa = body.descriptionFa !== undefined ? sanitizeCmsText(body.descriptionFa, 240) : m.description_fa;
    const descEn = body.descriptionEn !== undefined ? sanitizeCmsText(body.descriptionEn, 240) : m.description_en;
    const minVer = typeof body.minClientVersion === 'number' && Number.isInteger(body.minClientVersion)
      ? Math.max(1, body.minClientVersion)
      : m.min_client_version;

    let assetId = m.asset_id;
    let sha256Update: string | null = null;
    let byteSizeUpdate: number | null = null;
    if (typeof body.mapJsonText === 'string' && body.mapJsonText.trim()) {
      if (new TextEncoder().encode(body.mapJsonText).byteLength > CMS_MAX_MAP_BYTES) {
        return c.json({ error: `Map JSON exceeds ${CMS_MAX_MAP_BYTES} bytes.` }, 400);
      }
      let parsed: unknown;
      try {
        parsed = JSON.parse(body.mapJsonText);
      } catch {
        return c.json({ error: 'Invalid map JSON.' }, 400);
      }
      const validated = validateSavannaMapBundle(parsed);
      if (!validated.ok) return c.json({ error: validated.error }, 400);
      if (validated.mapKey !== m.map_key) {
        return c.json({ error: `Edited bundle mapKey must remain "${m.map_key}".` }, 400);
      }
      const bytes = new TextEncoder().encode(validated.normalizedJson);
      sha256Update = await sha256Hex(bytes);
      byteSizeUpdate = bytes.byteLength;
      assetId = crypto.randomUUID().replace(/-/g, '');
      await storeCmsAsset(c.env, {
        id: assetId,
        name: `${m.map_key}-v${m.version}-edit.json`,
        kind: 'map_bundle',
        mimeType: 'application/json; charset=utf-8',
        bytes,
        sha256: sha256Update,
        createdBy: authUser.sub,
        nowMs,
      });
    }

    await c.env.DB
      .prepare(
        `UPDATE content_maps
         SET display_name_fa = ?, display_name_en = ?, description_fa = ?, description_en = ?,
             min_client_version = ?, asset_id = ?,
             sha256 = COALESCE(?, sha256), byte_size = COALESCE(?, byte_size)
         WHERE id = ?`
      )
      .bind(nameFa, nameEn, descFa, descEn, minVer, assetId, sha256Update, byteSizeUpdate, id)
      .run();
    newDisplayName = `${nameEn} (${m.map_key})`;
    newMinClient = minVer;
  } else if (rawType === 'announcement') {
    const a = await c.env.DB
      .prepare(`SELECT id, title_fa, title_en, body_fa, body_en, priority, min_client_version FROM content_announcements WHERE id = ?`)
      .bind(id)
      .first<{
        id: string;
        title_fa: string;
        title_en: string;
        body_fa: string;
        body_en: string;
        priority: number;
        min_client_version: number;
      }>();
    if (!a) return c.json({ error: 'Announcement not found.' }, 404);
    const titleFa = sanitizeCmsText(body.titleFa, 90) || a.title_fa;
    const titleEn = sanitizeCmsText(body.titleEn, 90) || a.title_en;
    const bodyFa = sanitizeCmsText(body.bodyFa, 500) || a.body_fa;
    const bodyEn = sanitizeCmsText(body.bodyEn, 500) || a.body_en;
    const prio = typeof body.priority === 'number' && Number.isInteger(body.priority)
      ? Math.min(100, Math.max(-100, body.priority))
      : a.priority;
    const minVer = typeof body.minClientVersion === 'number' && Number.isInteger(body.minClientVersion)
      ? Math.max(1, body.minClientVersion)
      : a.min_client_version;

    await c.env.DB
      .prepare(
        `UPDATE content_announcements
         SET title_fa = ?, title_en = ?, body_fa = ?, body_en = ?, priority = ?, min_client_version = ?
         WHERE id = ?`
      )
      .bind(titleFa, titleEn, bodyFa, bodyEn, prio, minVer, id)
      .run();
    newDisplayName = titleEn;
    newMinClient = minVer;
  } else if (rawType === 'config') {
    const ver = Number.parseInt(id, 10);
    const cfgRow = await c.env.DB
      .prepare(`SELECT version, note, min_client_version FROM content_config_releases WHERE version = ?`)
      .bind(ver)
      .first<{ version: number; note: string; min_client_version: number }>();
    if (!cfgRow) return c.json({ error: 'Config draft not found.' }, 404);
    const validated = validateRemoteGameConfig(body.config ?? body);
    if (!validated.ok) return c.json({ error: validated.error }, 400);
    const note = sanitizeCmsText(body.note, 180) || cfgRow.note;
    const minVer = typeof body.minClientVersion === 'number' && Number.isInteger(body.minClientVersion)
      ? Math.max(1, body.minClientVersion)
      : cfgRow.min_client_version;
    await c.env.DB
      .prepare(`UPDATE content_config_releases SET config_json = ?, note = ?, min_client_version = ? WHERE version = ?`)
      .bind(JSON.stringify(validated.config), note, minVer, ver)
      .run();
    newDisplayName = `Config v${ver}: ${note}`;
    newMinClient = minVer;
  } else {
    const name = sanitizeCmsText(body.name, 80);
    if (name.length < 2) return c.json({ error: 'Asset name must be at least 2 characters.' }, 400);
    await c.env.DB.prepare(`UPDATE content_assets SET name = ? WHERE id = ? AND deleted_at IS NULL`).bind(name, id).run();
    newDisplayName = name;
  }

  await c.env.DB
    .prepare(
      `UPDATE content_lifecycle_items
       SET display_name = ?, min_client_version = ?, test_status = 'NOT_STARTED',
           sha256_verified = 0, compatibility_ok = 0, test_error = NULL,
           approved_at = NULL, approved_by = NULL, updated_at = ?
       WHERE id = ?`
    )
    .bind(newDisplayName, newMinClient, nowMs, existing.id)
    .run();

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_draft_edit',
    targetType: `content_${rawType}`,
    targetId: id,
    reason: `Edited draft ${newDisplayName}`,
    result: 'success',
    nowMs,
  });

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  return c.json({ ok: true, item: updated });
});

// Explicit Publish (APPROVED + confirmPublish === true -> validates everything -> atomic release commit)
workflowRoutes.post('/workflow/:type/:id/publish', async (c) => {
  const authUser = c.get('authUser');
  const rawType = c.req.param('type').trim();
  const id = c.req.param('id').trim();
  if (!isValidWorkflowType(rawType) || !id) {
    return c.json({ error: 'Invalid content type or id.' }, 400);
  }
  let body: Record<string, unknown> = {};
  try {
    const raw = await c.req.text();
    if (raw.trim()) body = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  if (body.confirmPublish !== true) {
    return c.json(
      { error: 'Explicit owner confirmation (confirmPublish: true) is required before publishing.' },
      400
    );
  }

  const nowMs = Date.now();
  const result = await publishApprovedContentItem(c.env, {
    contentType: rawType,
    contentId: id,
    adminUserId: authUser.sub,
    summary: sanitizeCmsText(body.summary, 180) || undefined,
    nowMs,
  });

  if (!result.ok) {
    await writeWorkflowAudit(c.env.DB, {
      adminUserId: authUser.sub,
      adminUsername: authUser.username,
      actionType: 'cms_update_publish',
      targetType: `content_${rawType}`,
      targetId: id,
      reason: result.error,
      result: 'rejected',
      nowMs,
    });
    return c.json({ error: result.error, validation: result.validation }, result.status);
  }

  await writeWorkflowAudit(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'cms_update_publish',
    targetType: `content_${rawType}`,
    targetId: id,
    reason: sanitizeCmsText(body.summary, 180) || `Published ${rawType} ${id}`,
    details: { releaseVersion: result.release.releaseVersion, sha256Verified: result.validation.sha256Verified },
    result: 'success',
    nowMs,
  });

  if (rawType === 'map' || rawType === 'announcement' || rawType === 'config') {
    await writeWorkflowAudit(c.env.DB, {
      adminUserId: authUser.sub,
      adminUsername: authUser.username,
      actionType: `cms_${rawType}_publish`,
      targetType: `content_${rawType}`,
      targetId: id,
      reason: sanitizeCmsText(body.summary, 180) || `Published ${rawType} ${id}`,
      details: { releaseVersion: result.release.releaseVersion },
      result: 'success',
      nowMs,
    });
  }

  const updated = await getWorkflowItem(c.env.DB, rawType, id);
  await recordUsageDelta(c.env.DB, { d1Reads: 5, d1Writes: 6 }, nowMs);
  return c.json({ ok: true, item: updated, release: result.release, validation: result.validation });
});

export default workflowRoutes;
