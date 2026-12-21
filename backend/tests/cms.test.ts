import assert from 'node:assert/strict';
import { type ChildProcess } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import {
  execLocalCliAsync,
  execLocalCliSync,
  spawnLocalCli,
  terminateChildProcessTree,
} from '../scripts/local-cli';

const OFFICIAL_OWNER_EMAIL = 'thpro2202@gmail.com';

// Minimal valid 1x1 PNG binary (magic header + IHDR + IDAT + IEND)
const VALID_1X1_PNG_BASE64 =
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';

function getAvailablePort(): Promise<number> {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.unref();
    server.on('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      if (!addr || typeof addr === 'string') {
        server.close(() => reject(new Error('Failed to resolve ephemeral port')));
        return;
      }
      const port = addr.port;
      server.close((err) => (err ? reject(err) : resolve(port)));
    });
  });
}

async function waitForHealth(
  baseUrl: string,
  timeoutMs = 30_000,
  workerProc?: ChildProcess,
  logs?: string[]
): Promise<void> {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (workerProc && (workerProc.exitCode !== null || workerProc.signalCode !== null)) {
      throw new Error(
        `wrangler dev exited prematurely (code=${workerProc.exitCode}, signal=${workerProc.signalCode}).\n${logs?.join('') ?? ''}`
      );
    }
    try {
      const res = await fetch(`${baseUrl}/health`);
      if (res.ok) return;
    } catch {
      // Worker still starting
    }
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error(`Timed out waiting for ${baseUrl}/health.\n${logs?.join('') ?? ''}`);
}

async function promoteThroughWorkflow(
  baseUrl: string,
  ownerHeaders: Record<string, string>,
  type: 'map' | 'announcement' | 'config' | 'asset',
  id: string,
  summary?: string
): Promise<{ release?: { releaseVersion: number } }> {
  const p = await fetch(`${baseUrl}/admin/api/content/workflow/${type}/${id}/preview`, {
    method: 'POST',
    headers: ownerHeaders,
  });
  assert.equal(p.status, 200, `preview failed for ${type}/${id}`);

  const s = await fetch(`${baseUrl}/admin/api/content/workflow/${type}/${id}/start-testing`, {
    method: 'POST',
    headers: ownerHeaders,
  });
  assert.equal(s.status, 200, `start-testing failed for ${type}/${id}`);

  const ct = await fetch(`${baseUrl}/admin/api/content/workflow/${type}/${id}/complete-testing`, {
    method: 'POST',
    headers: ownerHeaders,
    body: JSON.stringify({ result: 'PASSED', notes: 'Verified in CMS test' }),
  });
  assert.equal(ct.status, 200, `complete-testing failed for ${type}/${id}`);

  const ap = await fetch(`${baseUrl}/admin/api/content/workflow/${type}/${id}/approve`, {
    method: 'POST',
    headers: ownerHeaders,
    body: JSON.stringify({ note: 'Owner approved in CMS test' }),
  });
  assert.equal(ap.status, 200, `approve failed for ${type}/${id}`);

  const pub = await fetch(`${baseUrl}/admin/api/content/workflow/${type}/${id}/publish`, {
    method: 'POST',
    headers: ownerHeaders,
    body: JSON.stringify({ confirmPublish: true, summary: summary ?? `Publish ${type} ${id}` }),
  });
  assert.equal(pub.status, 200, `publish failed for ${type}/${id}`);
  return (await pub.json()) as { release?: { releaseVersion: number } };
}

test('CMS Live Ops: owner-only RBAC, assets, savanna_map_v1 maps, scheduled events, config, manifest caching, and rollback', async () => {
  const port = await getAvailablePort();
  const baseUrl = `http://127.0.0.1:${port}`;
  const ephemeralSecret = crypto.randomBytes(32).toString('hex');
  const ephemeralOwnerPassword = `TestOwnerCms_${crypto.randomBytes(6).toString('hex')}9`;
  const tempPersistDir = fs.mkdtempSync(path.join(os.tmpdir(), 'savanna-cms-test-'));

  let workerProc: ChildProcess | null = null;
  const logs: string[] = [];

  try {
    execLocalCliSync('wrangler', [
      'd1',
      'migrations',
      'apply',
      'savanna-strike-db',
      '--local',
      '--persist-to',
      tempPersistDir,
    ]);

    workerProc = spawnLocalCli('wrangler', [
      'dev',
      '--local',
      '--port',
      String(port),
      '--ip',
      '127.0.0.1',
      '--persist-to',
      tempPersistDir,
      '--var',
      `JWT_SECRET:${ephemeralSecret}`,
    ]);
    workerProc.stdout?.on('data', (chunk: Buffer) => logs.push(chunk.toString()));
    workerProc.stderr?.on('data', (chunk: Buffer) => logs.push(chunk.toString()));

    await waitForHealth(baseUrl, 30_000, workerProc, logs);

    // 1. Unauthenticated access to CMS admin endpoints must return 401
    for (const ep of [
      '/admin/api/content/summary',
      '/admin/api/content/assets',
      '/admin/api/content/maps',
      '/admin/api/content/announcements',
      '/admin/api/content/config',
      '/admin/api/content/releases',
    ]) {
      const unauth = await fetch(`${baseUrl}${ep}`);
      assert.equal(unauth.status, 401, `${ep} must reject unauthenticated requests with 401`);
    }

    // Register normal player and official owner candidate
    const suffix = crypto.randomBytes(3).toString('hex');
    const regPlayer = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: `CmsPlayer_${suffix}`,
        email: `cmsplayer_${suffix}@example.com`,
        password: 'PlayerPassword123',
        displayName: 'بازیکن عادی',
      }),
    });
    assert.equal(regPlayer.status, 201);
    const playerAuth = (await regPlayer.json()) as { token: string };

    const regOwner = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: `CmsOwner_${suffix}`,
        email: OFFICIAL_OWNER_EMAIL,
        password: ephemeralOwnerPassword,
        displayName: 'مالک رسمی',
      }),
    });
    assert.equal(regOwner.status, 201);

    // Normal player receives 403 on all owner-only CMS endpoints
    for (const ep of [
      '/admin/api/content/summary',
      '/admin/api/content/assets',
      '/admin/api/content/maps',
      '/admin/api/content/announcements',
      '/admin/api/content/config',
      '/admin/api/content/releases',
    ]) {
      const forbidden = await fetch(`${baseUrl}${ep}`, {
        headers: { Authorization: `Bearer ${playerAuth.token}` },
      });
      assert.equal(forbidden.status, 403, `Normal player must receive 403 on ${ep}`);
    }

    // Provision official owner in D1 and log in
    await execLocalCliAsync('tsx', [
      'scripts/provision-owner.ts',
      '--local',
      '--persist-to',
      tempPersistDir,
    ]);
    await waitForHealth(baseUrl, 30_000, workerProc, logs);

    const ownerLoginRes = await fetch(`${baseUrl}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: OFFICIAL_OWNER_EMAIL,
        password: ephemeralOwnerPassword,
      }),
    });
    assert.equal(ownerLoginRes.status, 200);
    const ownerAuth = (await ownerLoginRes.json()) as { token: string; user: { isOwner: boolean; role: string } };
    assert.equal(ownerAuth.user.isOwner, true);
    assert.equal(ownerAuth.user.role, 'admin');

    const ownerHeaders = {
      Authorization: `Bearer ${ownerAuth.token}`,
      'Content-Type': 'application/json',
    };

    // 2. Check initial CMS summary & public manifest
    const summaryRes = await fetch(`${baseUrl}/admin/api/content/summary`, {
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(summaryRes.status, 200);
    const summaryBody = (await summaryRes.json()) as {
      storage: {
        activeBackend: string;
        d1CapBytes: number;
        d1EncodedCapBytes: number;
        d1MaxRowBytes: number;
        d1MaxBase64Bytes: number;
        d1MaxRawAssetBytes: number;
        d1UsedEncodedBytes: number;
        note: string;
      };
      activeReleaseVersion: number;
    };
    assert.equal(summaryBody.storage.activeBackend, 'd1');
    assert.equal(summaryBody.storage.d1MaxRowBytes, 2_000_000);
    assert.equal(summaryBody.storage.d1MaxBase64Bytes, 1_000_000);
    assert.equal(summaryBody.storage.d1MaxRawAssetBytes, 750_000);
    assert.equal(summaryBody.storage.d1EncodedCapBytes, 10 * 1024 * 1024);
    assert.equal(summaryBody.storage.d1CapBytes, 10 * 1024 * 1024);
    assert.equal(summaryBody.storage.note.includes('20 MB'), false);
    assert.match(summaryBody.storage.note, /1,000,000/);

    const initialManifestRes = await fetch(`${baseUrl}/content/manifest?clientVersion=1`);
    assert.equal(initialManifestRes.status, 200);
    const initialManifest = (await initialManifestRes.json()) as {
      releaseVersion: number;
      config: { activeParkourMapKey: string; pistolMagSize: number };
      maps: unknown[];
      announcements: unknown[];
    };
    assert.equal(initialManifest.config.activeParkourMapKey, 'default');
    assert.equal(initialManifest.config.pistolMagSize, 15);

    // 3. Asset upload validation: reject fake PNG text, accept real PNG binary, verify ETag + SHA-256 + 304 + delete
    const fakePngRes = await fetch(`${baseUrl}/admin/api/content/assets`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        name: 'spoofed-banner',
        kind: 'banner_image',
        dataBase64: Buffer.from('<script>alert(1)</script>').toString('base64'),
      }),
    });
    assert.equal(fakePngRes.status, 400);

    const uploadBannerRes = await fetch(`${baseUrl}/admin/api/content/assets`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        name: 'event-banner-1',
        kind: 'banner_image',
        dataBase64: `data:image/png;base64,${VALID_1X1_PNG_BASE64}`,
      }),
    });
    assert.equal(uploadBannerRes.status, 201);
    const bannerUpload = (await uploadBannerRes.json()) as {
      asset: { id: string; sha256: string; mimeType: string; byteSize: number; downloadPath: string };
    };
    assert.equal(bannerUpload.asset.mimeType, 'image/png');
    assert.equal(bannerUpload.asset.sha256.length, 64);

    // Upload a sacrificial unused asset and delete it cleanly
    const unusedAssetRes = await fetch(`${baseUrl}/admin/api/content/assets`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        name: 'unused-icon',
        kind: 'icon',
        dataBase64: VALID_1X1_PNG_BASE64,
      }),
    });
    assert.equal(unusedAssetRes.status, 201);
    const unusedAsset = (await unusedAssetRes.json()) as { asset: { id: string } };
    const delUnusedRes = await fetch(`${baseUrl}/admin/api/content/assets/${unusedAsset.asset.id}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(delUnusedRes.status, 200);

    // Oversized upload without R2 MUST be rejected safely with HTTP 413 (checks encoded Base64 size)
    const pngHeader = Buffer.from(VALID_1X1_PNG_BASE64, 'base64');
    const oversizedPng = Buffer.alloc(750_001);
    pngHeader.copy(oversizedPng, 0);
    const oversizedRes = await fetch(`${baseUrl}/admin/api/content/assets`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        name: 'oversized-banner',
        kind: 'banner_image',
        dataBase64: oversizedPng.toString('base64'),
      }),
    });
    assert.equal(oversizedRes.status, 413);
    const oversizedErr = (await oversizedRes.json()) as {
      limitBackend: string;
      maxEncodedBytes: number;
      r2Required: boolean;
    };
    assert.equal(oversizedErr.limitBackend, 'd1');
    assert.equal(oversizedErr.maxEncodedBytes, 1_000_000);
    assert.equal(oversizedErr.r2Required, true);

    // Exact conservative D1 boundary upload (750,000 raw -> 1,000,000 Base64 bytes) succeeds & preserves SHA-256
    const maxSafePng = Buffer.alloc(750_000);
    pngHeader.copy(maxSafePng, 0);
    const maxSafeSha = crypto.createHash('sha256').update(maxSafePng).digest('hex');
    const maxSafeRes = await fetch(`${baseUrl}/admin/api/content/assets`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        name: 'max-safe-d1-banner',
        kind: 'banner_image',
        dataBase64: maxSafePng.toString('base64'),
      }),
    });
    assert.equal(maxSafeRes.status, 201);
    const maxSafeBody = (await maxSafeRes.json()) as {
      asset: { id: string; sha256: string; storageBackend: string; byteSize: number; downloadPath: string };
    };
    assert.equal(maxSafeBody.asset.storageBackend, 'd1');
    assert.equal(maxSafeBody.asset.byteSize, 750_000);
    assert.equal(maxSafeBody.asset.sha256, maxSafeSha);

    // Unpublished assets must NOT be served from the public endpoint, only via owner preview
    const publicBlockedMaxSafe = await fetch(`${baseUrl}${maxSafeBody.asset.downloadPath}`);
    assert.equal(publicBlockedMaxSafe.status, 404);

    const maxSafeDl = await fetch(`${baseUrl}/content/preview/assets/${maxSafeBody.asset.id}`, {
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(maxSafeDl.status, 200);
    const maxSafeDlBytes = new Uint8Array(await maxSafeDl.arrayBuffer());
    assert.equal(crypto.createHash('sha256').update(maxSafeDlBytes).digest('hex'), maxSafeSha);

    // Clean up max-safe asset so remaining tests keep tidy state
    const delMaxSafeRes = await fetch(`${baseUrl}/admin/api/content/assets/${maxSafeBody.asset.id}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(delMaxSafeRes.status, 200);

    // Draft banner asset must also be blocked on public endpoint until linked to a published announcement
    const bannerPublicBeforePublish = await fetch(`${baseUrl}${bannerUpload.asset.downloadPath}`);
    assert.equal(bannerPublicBeforePublish.status, 404);

    // Owner preview serves draft banner with nosniff + SHA-256
    const bannerPreviewFetch = await fetch(`${baseUrl}/content/preview/assets/${bannerUpload.asset.id}`, {
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(bannerPreviewFetch.status, 200);
    assert.equal(bannerPreviewFetch.headers.get('x-content-type-options'), 'nosniff');
    assert.equal(bannerPreviewFetch.headers.get('x-asset-sha256'), bannerUpload.asset.sha256);
    const previewBytes = new Uint8Array(await bannerPreviewFetch.arrayBuffer());
    assert.equal(crypto.createHash('sha256').update(previewBytes).digest('hex'), bannerUpload.asset.sha256);

    // 4. Maps validation & publishing
    const invalidMapRes = await fetch(`${baseUrl}/admin/api/content/maps`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        displayNameFa: 'نقشه خراب',
        displayNameEn: 'Broken Map',
        mapData: {
          schemaVersion: 99,
          mapKey: 'broken_map',
          mode: 'parkour',
          halfW: 30,
          halfL: 30,
          playerSpawn: { x: 0, y: 1, z: 0 },
          boxes: [{ minX: -2, minY: 0, minZ: -2, maxX: 2, maxY: 1, maxZ: 2, texId: 'CUSTOM_BAD' }],
          checkpoints: [{ index: 0, label: 'END', x: 0, y: 1, z: -10, isFinish: true }],
        },
      }),
    });
    assert.equal(invalidMapRes.status, 400);

    const validParkourBundle = {
      schemaVersion: 1,
      mapKey: 'neon_sprint',
      mode: 'parkour',
      halfW: 34,
      halfL: 42,
      playerSpawn: { x: 0, y: 1.5, z: 18, yawDeg: 0 },
      hasVoidFall: true,
      voidFallY: -4.0,
      includeGroundZero: false,
      groundPlanes: [],
      boxes: [
        { minX: -4, minY: 0, minZ: 12, maxX: 4, maxY: 1.2, maxZ: 24, texId: 'ARENA_FLOOR', uvScale: 0.35 },
        { minX: -3, minY: 0.8, minZ: 0, maxX: 3, maxY: 2.0, maxZ: 8, texId: 'ROOF_DECK', uvScale: 0.32 },
        { minX: -4, minY: 1.6, minZ: -18, maxX: 4, maxY: 2.8, maxZ: -6, texId: 'ACCENT_ORANGE', uvScale: 0.32 },
      ],
      ramps: [
        { minX: -2, maxX: 2, minZ: -6, maxZ: 0, startY: 2.0, endY: 2.8, axis: 'Z-', texId: 'HAZARD_SLIDE' },
      ],
      checkpoints: [
        { index: 0, label: 'START', section: 'BEGINNER', x: 0, y: 1.2, z: 18, isFinish: false },
        { index: 1, label: 'FINISH', section: 'MASTER', x: 0, y: 2.8, z: -12, isFinish: true },
      ],
    };

    const createParkourRes = await fetch(`${baseUrl}/admin/api/content/maps`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        mapKey: 'neon_sprint',
        displayNameFa: 'دوی نئون',
        displayNameEn: 'Neon Sprint',
        descriptionFa: 'مسیر سرعتی پارکور',
        descriptionEn: 'Fast parkour sprint course',
        minClientVersion: 1,
        mapData: validParkourBundle,
      }),
    });
    assert.equal(createParkourRes.status, 201);
    const createdParkour = (await createParkourRes.json()) as {
      map: { id: string; mapKey: string; assetId: string; sha256: string; status: string };
      release: null;
    };
    assert.equal(createdParkour.map.status, 'draft');
    assert.equal(createdParkour.map.mapKey, 'neon_sprint');
    await promoteThroughWorkflow(baseUrl, ownerHeaders, 'map', createdParkour.map.id, 'Publish neon_sprint');

    // Cannot delete an asset currently referenced by a published map
    const blockedDeleteRes = await fetch(`${baseUrl}/admin/api/content/assets/${createdParkour.map.assetId}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(blockedDeleteRes.status, 409);

    // Also publish a shooter map with navGraph & targets
    const validShooterBundle = {
      schemaVersion: 1,
      mapKey: 'desert_yard',
      mode: 'shooter',
      halfW: 26,
      halfL: 26,
      playerSpawn: { x: 0, y: 0, z: 18, yawDeg: 0 },
      hasVoidFall: false,
      includeGroundZero: true,
      groundPlanes: [
        { minX: -26, minZ: -26, maxX: 26, maxZ: 26, y: 0, texId: 'ARENA_FLOOR', uvScale: 0.25 },
      ],
      boxes: [
        { minX: -5, minY: 0, minZ: -5, maxX: 5, maxY: 2.2, maxZ: -3, texId: 'WALL_CONCRETE' },
      ],
      targets: [{ id: 1, x: 0, y: 1.5, z: -12, facingYawDeg: 0 }],
      ammoPads: [{ x: 6, y: 0.05, z: 8 }],
      navGraph: {
        nodes: [
          { x: -8, y: 0, z: -8, zone: 'nw' },
          { x: 8, y: 0, z: -8, zone: 'ne' },
          { x: 0, y: 0, z: 4, zone: 'mid' },
        ],
        edges: [
          { from: 0, to: 1, move: 'RUN' },
          { from: 1, to: 2, move: 'RUN' },
          { from: 2, to: 0, move: 'RUN' },
        ],
        enemySpawnNodes: [0, 1],
      },
    };

    const createShooterRes = await fetch(`${baseUrl}/admin/api/content/maps`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        mapKey: 'desert_yard',
        displayNameFa: 'حیاط صحرا',
        displayNameEn: 'Desert Yard',
        descriptionFa: 'میدان نبرد تاکتیکی',
        descriptionEn: 'Tactical combat arena',
        minClientVersion: 1,
        mapData: validShooterBundle,
      }),
    });
    assert.equal(createShooterRes.status, 201);
    const createdShooter = (await createShooterRes.json()) as { map: { id: string } };
    await promoteThroughWorkflow(baseUrl, ownerHeaders, 'map', createdShooter.map.id, 'Publish desert_yard');

    // 5. Announcements & time-windowed events + minClientVersion gating
    const now = Date.now();
    // Active event (visible after workflow approval & publish)
    const activeEventRes = await fetch(`${baseUrl}/admin/api/content/announcements`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        kind: 'event',
        titleFa: 'رویداد شبانه',
        titleEn: 'Night Raid Event',
        bodyFa: 'رویداد فعال تا فردا',
        bodyEn: 'Active event until tomorrow',
        bannerAssetId: bannerUpload.asset.id,
        startsAt: now - 60_000,
        endsAt: now + 3_600_000,
        priority: 10,
        minClientVersion: 1,
      }),
    });
    assert.equal(activeEventRes.status, 201);
    const activeEvent = (await activeEventRes.json()) as { announcement: { id: string } };
    await promoteThroughWorkflow(baseUrl, ownerHeaders, 'announcement', activeEvent.announcement.id, 'Publish Night Raid Event');

    // Once linked to a published announcement, the banner asset IS served publicly with ETag + 304
    const assetFetch = await fetch(`${baseUrl}${bannerUpload.asset.downloadPath}`);
    assert.equal(assetFetch.status, 200);
    assert.equal(assetFetch.headers.get('x-content-type-options'), 'nosniff');
    assert.equal(assetFetch.headers.get('x-asset-sha256'), bannerUpload.asset.sha256);
    const etag = assetFetch.headers.get('etag');
    assert.ok(etag);
    const fetchedBytes = new Uint8Array(await assetFetch.arrayBuffer());
    assert.equal(crypto.createHash('sha256').update(fetchedBytes).digest('hex'), bannerUpload.asset.sha256);
    const notModifiedFetch = await fetch(`${baseUrl}${bannerUpload.asset.downloadPath}`, {
      headers: { 'If-None-Match': etag },
    });
    assert.equal(notModifiedFetch.status, 304);

    // Expired event (must be excluded from public manifest even when published)
    const expiredEventRes = await fetch(`${baseUrl}/admin/api/content/announcements`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        kind: 'event',
        titleFa: 'رویداد منقضی',
        titleEn: 'Expired Event',
        bodyFa: 'تمام شده',
        bodyEn: 'Already ended',
        startsAt: now - 7_200_000,
        endsAt: now - 60_000,
        priority: 50,
        minClientVersion: 1,
      }),
    });
    assert.equal(expiredEventRes.status, 201);
    const expiredEvent = (await expiredEventRes.json()) as { announcement: { id: string } };
    await promoteThroughWorkflow(baseUrl, ownerHeaders, 'announcement', expiredEvent.announcement.id, 'Publish Expired Event');

    // Higher minClientVersion news item (only visible to clientVersion >= 2)
    const v2NewsRes = await fetch(`${baseUrl}/admin/api/content/announcements`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        kind: 'update',
        titleFa: 'به‌روزرسانی نسخه ۲',
        titleEn: 'Version 2 Update',
        bodyFa: 'ویژه کلاینت جدید',
        bodyEn: 'Only for newer clients',
        priority: 5,
        minClientVersion: 2,
      }),
    });
    assert.equal(v2NewsRes.status, 201);
    const v2News = (await v2NewsRes.json()) as { announcement: { id: string } };
    await promoteThroughWorkflow(baseUrl, ownerHeaders, 'announcement', v2News.announcement.id, 'Publish v2 Update');

    // 6. Remote Config validation & update
    // Reject unpublished map reference
    const badCfgRes = await fetch(`${baseUrl}/admin/api/content/config`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        config: {
          activeParkourMapKey: 'non_existent_map',
        },
      }),
    });
    assert.equal(badCfgRes.status, 400);

    // Valid remote config referencing published parkour & shooter maps
    const cfgRes = await fetch(`${baseUrl}/admin/api/content/config`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        note: 'Activate Neon Sprint & Desert Yard',
        config: {
          pistolFireIntervalSec: 0.16,
          pistolMagSize: 18,
          pistolReloadTimeSec: 1.4,
          playerMoveSpeedMult: 1.1,
          playerJumpMult: 1.05,
          enemyReactionMult: 0.9,
          enemySpreadMult: 0.95,
          activeParkourMapKey: 'neon_sprint',
          activeShooterMapKey: 'desert_yard',
          maintenanceNoticeFa: 'پیشنمایش فعال است',
          maintenanceNoticeEn: 'Live Ops Event Active',
        },
      }),
    });
    assert.equal(cfgRes.status, 201);
    const cfgBody = (await cfgRes.json()) as {
      ok: boolean;
      configVersion: number;
      status: string;
    };
    assert.equal(cfgBody.ok, true);
    assert.equal(cfgBody.status, 'draft');
    const publishedCfg = await promoteThroughWorkflow(
      baseUrl,
      ownerHeaders,
      'config',
      String(cfgBody.configVersion),
      'Activate Neon Sprint & Desert Yard'
    );
    const releaseBeforeUnpublish = publishedCfg.release!.releaseVersion;

    // 7. Public manifest verification for clientVersion=1 vs clientVersion=2
    const mV1Res = await fetch(`${baseUrl}/content/manifest?clientVersion=1`);
    assert.equal(mV1Res.status, 200);
    const mV1 = (await mV1Res.json()) as {
      releaseVersion: number;
      config: { activeParkourMapKey: string; activeShooterMapKey: string; pistolMagSize: number };
      maps: Array<{ mapKey: string; sha256: string }>;
      announcements: Array<{ titleEn: string; bannerSha256: string | null }>;
    };
    assert.equal(mV1.releaseVersion, releaseBeforeUnpublish);
    assert.equal(mV1.config.activeParkourMapKey, 'neon_sprint');
    assert.equal(mV1.config.activeShooterMapKey, 'desert_yard');
    assert.equal(mV1.config.pistolMagSize, 18);
    assert.equal(mV1.maps.length, 2);
    assert.equal(mV1.announcements.length, 1);
    assert.equal(mV1.announcements[0]?.titleEn, 'Night Raid Event');
    assert.equal(mV1.announcements[0]?.bannerSha256, bannerUpload.asset.sha256);

    const mV2Res = await fetch(`${baseUrl}/content/manifest?clientVersion=2`);
    assert.equal(mV2Res.status, 200);
    const mV2 = (await mV2Res.json()) as {
      announcements: Array<{ titleEn: string }>;
    };
    assert.equal(mV2.announcements.length, 2);

    // 8. Unpublish map & change config, then rollback to releaseBeforeUnpublish
    const unpubRes = await fetch(`${baseUrl}/admin/api/content/maps/${createdParkour.map.id}/status`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ status: 'unpublished', reason: 'Testing unpublish before rollback' }),
    });
    assert.equal(unpubRes.status, 200);

    const defaultCfgRes = await fetch(`${baseUrl}/admin/api/content/config`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        note: 'Reset to default temporary',
        config: {
          pistolMagSize: 12,
          activeParkourMapKey: 'default',
          activeShooterMapKey: 'default',
        },
      }),
    });
    assert.equal(defaultCfgRes.status, 201);
    const defaultCfgBody = (await defaultCfgRes.json()) as { configVersion: number };
    await promoteThroughWorkflow(
      baseUrl,
      ownerHeaders,
      'config',
      String(defaultCfgBody.configVersion),
      'Reset to default temporary'
    );

    const releasesListRes = await fetch(`${baseUrl}/admin/api/content/releases`, {
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(releasesListRes.status, 200);
    const releasesList = (await releasesListRes.json()) as {
      activeReleaseVersion: number;
      releases: Array<{ releaseVersion: number; isActive: boolean }>;
    };
    assert.ok(releasesList.activeReleaseVersion > releaseBeforeUnpublish);

    // Rollback to releaseBeforeUnpublish
    const rollbackRes = await fetch(
      `${baseUrl}/admin/api/content/releases/${releaseBeforeUnpublish}/rollback`,
      {
        method: 'POST',
        headers: ownerHeaders,
        body: JSON.stringify({ reason: 'Restore neon_sprint & event release' }),
      }
    );
    assert.equal(rollbackRes.status, 200);
    const rollbackBody = (await rollbackRes.json()) as {
      ok: boolean;
      restoredFromVersion: number;
      release: { releaseVersion: number; config: { activeParkourMapKey: string; pistolMagSize: number } };
    };
    assert.equal(rollbackBody.ok, true);
    assert.equal(rollbackBody.restoredFromVersion, releaseBeforeUnpublish);
    assert.ok(rollbackBody.release.releaseVersion > releasesList.activeReleaseVersion);
    assert.equal(rollbackBody.release.config.activeParkourMapKey, 'neon_sprint');
    assert.equal(rollbackBody.release.config.pistolMagSize, 18);

    // Public manifest confirms rollback restored published maps & config
    const afterRollbackManifest = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=1`)).json()) as {
      releaseVersion: number;
      config: { activeParkourMapKey: string; pistolMagSize: number };
      maps: Array<{ mapKey: string }>;
    };
    assert.equal(afterRollbackManifest.releaseVersion, rollbackBody.release.releaseVersion);
    assert.equal(afterRollbackManifest.config.activeParkourMapKey, 'neon_sprint');
    assert.equal(afterRollbackManifest.config.pistolMagSize, 18);
    assert.ok(afterRollbackManifest.maps.some((m) => m.mapKey === 'neon_sprint'));

    // 9. Verify CMS actions are recorded in admin_audit_logs
    const auditRes = await fetch(`${baseUrl}/admin/api/audit-logs?limit=100`, {
      headers: { Authorization: `Bearer ${ownerAuth.token}` },
    });
    assert.equal(auditRes.status, 200);
    const auditBody = (await auditRes.json()) as {
      logs: Array<{ actionType: string }>;
    };
    const actionSet = new Set(auditBody.logs.map((l) => l.actionType));
    assert.ok(actionSet.has('cms_asset_upload'));
    assert.ok(actionSet.has('cms_asset_delete'));
    assert.ok(actionSet.has('cms_map_publish'));
    assert.ok(actionSet.has('cms_announcement_publish'));
    assert.ok(actionSet.has('cms_config_publish'));
    assert.ok(actionSet.has('cms_release_rollback'));
  } finally {
    await terminateChildProcessTree(workerProc);
    fs.rmSync(tempPersistDir, { recursive: true, force: true });
  }
});
