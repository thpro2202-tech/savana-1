import { Hono } from 'hono';
import { getPublicContentManifest, readCmsAssetBytes } from '../cms';
import {
  buildOwnerPreviewManifest,
  getPublishedAssetIds,
  isValidWorkflowType,
} from '../cmsWorkflow';
import { requireAdmin, requireAuth } from '../middleware/auth';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const contentRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

// Public manifest: returns ONLY the currently active published release filtered by clientVersion.
contentRoutes.get('/content/manifest', async (c) => {
  const rawVer = Number.parseInt(c.req.query('clientVersion') ?? '1', 10);
  const clientVersion = Number.isFinite(rawVer) && rawVer >= 1 ? Math.min(rawVer, 999999) : 1;
  const nowMs = Date.now();

  const manifest = await getPublicContentManifest(c.env.DB, clientVersion, nowMs);
  const activeEventSignature = manifest.announcements.map((a) => `${a.id}:${a.publishedAt}`).join(',');
  const etag = `"v${manifest.releaseVersion}-c${clientVersion}-${activeEventSignature.length}"`;

  await recordUsageDelta(c.env.DB, { httpRequests: 1, d1Reads: 2 }, nowMs);

  const ifNoneMatch = c.req.header('If-None-Match');
  if (ifNoneMatch && ifNoneMatch === etag) {
    c.header('ETag', etag);
    c.header('Cache-Control', 'public, max-age=30');
    return c.body(null, 304);
  }

  c.header('ETag', etag);
  c.header('Cache-Control', 'public, max-age=30');
  return c.json(manifest);
});

// Public asset download: strictly limited to assets referenced by the active published release.
// Draft, preview, testing, and unapproved assets return 404 to regular/unauthenticated callers.
contentRoutes.get('/content/assets/:id', async (c) => {
  const assetId = c.req.param('id').trim();
  if (!assetId || assetId.length > 64 || !/^[a-zA-Z0-9_-]+$/.test(assetId)) {
    return c.json({ error: 'Invalid asset identifier.' }, 400);
  }

  const publishedIds = await getPublishedAssetIds(c.env.DB);
  if (!publishedIds.has(assetId)) {
    return c.json({ error: 'Asset not found.' }, 404);
  }

  const asset = await readCmsAssetBytes(c.env, assetId);
  if (!asset) {
    return c.json({ error: 'Asset not found.' }, 404);
  }

  const etag = `"sha256-${asset.sha256}"`;
  await recordUsageDelta(c.env.DB, { httpRequests: 1, d1Reads: 3 });

  const ifNoneMatch = c.req.header('If-None-Match');
  if (ifNoneMatch && ifNoneMatch === etag) {
    c.header('ETag', etag);
    c.header('Cache-Control', 'public, max-age=86400');
    return c.body(null, 304);
  }

  c.header('Content-Type', asset.mimeType);
  c.header('Content-Length', String(asset.byteSize));
  c.header('ETag', etag);
  c.header('X-Asset-Sha256', asset.sha256);
  c.header('X-Content-Type-Options', 'nosniff');
  c.header('Content-Disposition', 'inline');
  c.header('Cache-Control', 'public, max-age=86400');
  return c.body(asset.bytes.slice().buffer, 200);
});

// Owner-only private preview manifest (for testing drafts inside the Android game)
contentRoutes.get('/content/preview/manifest', requireAuth, requireAdmin, async (c) => {
  const rawVer = Number.parseInt(c.req.query('clientVersion') ?? '1', 10);
  const clientVersion = Number.isFinite(rawVer) && rawVer >= 1 ? Math.min(rawVer, 999999) : 1;
  const rawType = c.req.query('type')?.trim() ?? '';
  const focusType = rawType && isValidWorkflowType(rawType) ? rawType : null;
  const focusId = c.req.query('id')?.trim() || null;

  const previewManifest = await buildOwnerPreviewManifest(c.env.DB, clientVersion, {
    focusType,
    focusId,
  });

  await recordUsageDelta(c.env.DB, { httpRequests: 1, d1Reads: 4 });
  c.header('Cache-Control', 'private, no-store');
  return c.json(previewManifest);
});

// Owner-only private preview asset download (serves draft/preview/testing/approved assets)
contentRoutes.get('/content/preview/assets/:id', requireAuth, requireAdmin, async (c) => {
  const assetId = (c.req.param('id') ?? '').trim();
  if (!assetId || assetId.length > 64 || !/^[a-zA-Z0-9_-]+$/.test(assetId)) {
    return c.json({ error: 'Invalid asset identifier.' }, 400);
  }

  const asset = await readCmsAssetBytes(c.env, assetId);
  if (!asset) {
    return c.json({ error: 'Asset not found.' }, 404);
  }

  await recordUsageDelta(c.env.DB, { httpRequests: 1, d1Reads: 2 });
  c.header('Content-Type', asset.mimeType);
  c.header('Content-Length', String(asset.byteSize));
  c.header('X-Asset-Sha256', asset.sha256);
  c.header('X-Content-Type-Options', 'nosniff');
  c.header('Content-Disposition', 'inline');
  c.header('Cache-Control', 'private, no-store');
  return c.body(asset.bytes.slice().buffer, 200);
});

export default contentRoutes;
