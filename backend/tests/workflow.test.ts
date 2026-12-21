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
      // Starting up
    }
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error(`Timed out waiting for ${baseUrl}/health.\n${logs?.join('') ?? ''}`);
}

test('Owner-Approved Live Update Workflow: draft isolation, private preview, testing gate, approval, confirmed publish, rollback, RBAC, and audit logs', async () => {
  const port = await getAvailablePort();
  const baseUrl = `http://127.0.0.1:${port}`;
  const ephemeralSecret = crypto.randomBytes(32).toString('hex');
  const ephemeralOwnerPassword = `OwnerWf_${crypto.randomBytes(6).toString('hex')}9`;
  const tempPersistDir = fs.mkdtempSync(path.join(os.tmpdir(), 'savanna-wf-test-'));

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

    const suffix = crypto.randomBytes(3).toString('hex');
    const regPlayer = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: `WfPlayer_${suffix}`,
        email: `wfplayer_${suffix}@example.com`,
        password: 'PlayerPassword123',
        displayName: 'Player',
      }),
    });
    assert.equal(regPlayer.status, 201);
    const playerAuth = (await regPlayer.json()) as { token: string };

    const regOwner = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: `WfOwner_${suffix}`,
        email: OFFICIAL_OWNER_EMAIL,
        password: ephemeralOwnerPassword,
        displayName: 'Owner',
      }),
    });
    assert.equal(regOwner.status, 201);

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
    const ownerAuth = (await ownerLoginRes.json()) as { token: string };

    const ownerHeaders = {
      Authorization: `Bearer ${ownerAuth.token}`,
      'Content-Type': 'application/json',
    };
    const playerHeaders = {
      Authorization: `Bearer ${playerAuth.token}`,
      'Content-Type': 'application/json',
    };

    // 1. Direct publishing on upload is strictly rejected (400)
    const parkourBundle = {
      schemaVersion: 1,
      mapKey: 'wf_ridge',
      mode: 'parkour',
      halfW: 32,
      halfL: 38,
      playerSpawn: { x: 0, y: 1.5, z: 16, yawDeg: 0 },
      hasVoidFall: true,
      voidFallY: -4,
      includeGroundZero: false,
      groundPlanes: [],
      boxes: [
        { minX: -4, minY: 0, minZ: 10, maxX: 4, maxY: 1.2, maxZ: 22, texId: 'ARENA_FLOOR' },
        { minX: -4, minY: 1.2, minZ: -14, maxX: 4, maxY: 2.4, maxZ: -2, texId: 'ROOF_DECK' },
      ],
      ramps: [
        { minX: -2, maxX: 2, minZ: -2, maxZ: 10, startY: 1.2, endY: 2.4, axis: 'Z-', texId: 'HAZARD_SLIDE' },
      ],
      checkpoints: [
        { index: 0, label: 'START', section: 'BEGINNER', x: 0, y: 1.2, z: 16, isFinish: false },
        { index: 1, label: 'END', section: 'MASTER', x: 0, y: 2.4, z: -8, isFinish: true },
      ],
    };

    const rejectAutoPublishMap = await fetch(`${baseUrl}/admin/api/content/maps`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        mapKey: 'wf_ridge',
        displayNameFa: 'مسیر آزمایشی',
        displayNameEn: 'WF Ridge',
        minClientVersion: 1,
        publish: true,
        mapData: parkourBundle,
      }),
    });
    assert.equal(rejectAutoPublishMap.status, 400);

    const rejectAutoPublishAnn = await fetch(`${baseUrl}/admin/api/content/announcements`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        kind: 'news',
        titleFa: 'خبر تست',
        titleEn: 'Test News',
        bodyFa: 'متن تست',
        bodyEn: 'Body text',
        publish: true,
      }),
    });
    assert.equal(rejectAutoPublishAnn.status, 400);

    const rejectAutoPublishCfg = await fetch(`${baseUrl}/admin/api/content/config`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        publish: true,
        config: { pistolMagSize: 16 },
      }),
    });
    assert.equal(rejectAutoPublishCfg.status, 400);

    // 2. Upload draft banner + draft map + draft announcement (all remain invisible to public)
    const bannerRes = await fetch(`${baseUrl}/admin/api/content/assets`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        name: 'draft-banner',
        kind: 'banner_image',
        dataBase64: VALID_1X1_PNG_BASE64,
      }),
    });
    assert.equal(bannerRes.status, 201);
    const banner = (await bannerRes.json()) as { asset: { id: string; sha256: string } };

    const mapRes = await fetch(`${baseUrl}/admin/api/content/maps`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        mapKey: 'wf_ridge',
        displayNameFa: 'مسیر پیش‌نویس',
        displayNameEn: 'WF Ridge Draft',
        descriptionFa: 'تست خصوصی',
        descriptionEn: 'Private test map',
        minClientVersion: 1,
        mapData: parkourBundle,
      }),
    });
    assert.equal(mapRes.status, 201);
    const mapBody = (await mapRes.json()) as { map: { id: string; assetId: string; status: string }; release: null };
    assert.equal(mapBody.map.status, 'draft');
    assert.equal(mapBody.release, null);

    // Edit draft metadata while in DRAFT state
    const editDraftRes = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/draft`, {
      method: 'PUT',
      headers: ownerHeaders,
      body: JSON.stringify({
        displayNameEn: 'WF Ridge Edited',
        displayNameFa: 'مسیر ویرایش‌شده',
      }),
    });
    assert.equal(editDraftRes.status, 200);

    // Draft invisible to regular players in public manifest & public asset endpoint
    const publicManifest1 = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=1`)).json()) as {
      maps: unknown[];
      announcements: unknown[];
    };
    assert.equal(publicManifest1.maps.length, 0);
    assert.equal(publicManifest1.announcements.length, 0);
    assert.equal((await fetch(`${baseUrl}/content/assets/${mapBody.map.assetId}`)).status, 404);
    assert.equal((await fetch(`${baseUrl}/content/assets/${banner.asset.id}`)).status, 404);

    // 3. Preview endpoint RBAC: 401 unauth, 403 normal player, 200 owner
    assert.equal((await fetch(`${baseUrl}/content/preview/manifest?clientVersion=1`)).status, 401);
    assert.equal(
      (await fetch(`${baseUrl}/content/preview/manifest?clientVersion=1`, { headers: playerHeaders })).status,
      403
    );
    assert.equal((await fetch(`${baseUrl}/content/preview/assets/${mapBody.map.assetId}`)).status, 401);
    assert.equal(
      (await fetch(`${baseUrl}/content/preview/assets/${mapBody.map.assetId}`, { headers: playerHeaders })).status,
      403
    );

    const ownerPreviewRes = await fetch(
      `${baseUrl}/content/preview/manifest?clientVersion=1&type=map&id=${encodeURIComponent(mapBody.map.id)}`,
      { headers: ownerHeaders }
    );
    assert.equal(ownerPreviewRes.status, 200);
    assert.equal(ownerPreviewRes.headers.get('cache-control'), 'private, no-store');
    const ownerPreviewManifest = (await ownerPreviewRes.json()) as {
      isPreview: boolean;
      maps: Array<{ mapKey: string; displayNameEn: string }>;
    };
    assert.equal(ownerPreviewManifest.isPreview, true);
    assert.ok(ownerPreviewManifest.maps.some((m) => m.mapKey === 'wf_ridge' && m.displayNameEn === 'WF Ridge Edited'));

    const ownerPreviewAsset = await fetch(`${baseUrl}/content/preview/assets/${mapBody.map.assetId}`, {
      headers: ownerHeaders,
    });
    assert.equal(ownerPreviewAsset.status, 200);

    // Normal player gets 403 on all workflow mutation endpoints
    for (const [method, ep, body] of [
      ['POST', `/admin/api/content/workflow/map/${mapBody.map.id}/preview`, undefined],
      ['POST', `/admin/api/content/workflow/map/${mapBody.map.id}/start-testing`, undefined],
      ['POST', `/admin/api/content/workflow/map/${mapBody.map.id}/complete-testing`, { result: 'PASSED' }],
      ['POST', `/admin/api/content/workflow/map/${mapBody.map.id}/approve`, {}],
      ['POST', `/admin/api/content/workflow/map/${mapBody.map.id}/reject`, { reason: 'no auth' }],
      ['POST', `/admin/api/content/workflow/map/${mapBody.map.id}/publish`, { confirmPublish: true }],
    ] as const) {
      const res = await fetch(`${baseUrl}${ep}`, {
        method,
        headers: playerHeaders,
        body: body ? JSON.stringify(body) : undefined,
      });
      assert.equal(res.status, 403, `Normal player must receive 403 on ${ep}`);
    }

    // 4. Lifecycle gates: cannot approve or publish directly from DRAFT / PREVIEW_READY
    const premApprove = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/approve`, {
      method: 'POST',
      headers: ownerHeaders,
    });
    assert.equal(premApprove.status, 409);

    const premPublish = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/publish`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ confirmPublish: true }),
    });
    assert.equal(premPublish.status, 409);

    // Move to PREVIEW_READY -> TESTING -> complete PASSED (must NOT auto-approve!)
    const prevStep = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/preview`, {
      method: 'POST',
      headers: ownerHeaders,
    });
    assert.equal(prevStep.status, 200);
    assert.equal(((await prevStep.json()) as { item: { workflowStatus: string } }).item.workflowStatus, 'PREVIEW_READY');

    const defaultOwnerPreview = (await (await fetch(`${baseUrl}/content/preview/manifest?clientVersion=1`, {
      headers: ownerHeaders,
    })).json()) as { isPreview: boolean; maps: Array<{ mapKey: string }> };
    assert.equal(defaultOwnerPreview.isPreview, true);
    assert.ok(defaultOwnerPreview.maps.some((m) => m.mapKey === 'wf_ridge'));

    const startTest = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/start-testing`, {
      method: 'POST',
      headers: ownerHeaders,
    });
    assert.equal(startTest.status, 200);
    const startTestBody = (await startTest.json()) as {
      item: { workflowStatus: string; testStatus: string };
      report: { ok: boolean; sha256Verified: boolean; mapLoadStatus: string };
    };
    assert.equal(startTestBody.item.workflowStatus, 'TESTING');
    assert.equal(startTestBody.item.testStatus, 'IN_PROGRESS');
    assert.equal(startTestBody.report.ok, true);
    assert.equal(startTestBody.report.sha256Verified, true);
    assert.equal(startTestBody.report.mapLoadStatus, 'OK');

    const completeTest = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/complete-testing`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ result: 'PASSED', notes: 'Walked full course' }),
    });
    assert.equal(completeTest.status, 200);
    const completeBody = (await completeTest.json()) as {
      item: { workflowStatus: string; testStatus: string };
    };
    assert.equal(completeBody.item.workflowStatus, 'TESTING', 'Completing tests must NOT auto-approve');
    assert.equal(completeBody.item.testStatus, 'PASSED');

    // Test reject -> return to DRAFT, then re-test -> PASSED -> approve
    const rejectStep = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/reject`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ reason: 'Check ramp slope once more' }),
    });
    assert.equal(rejectStep.status, 200);
    assert.equal(((await rejectStep.json()) as { item: { workflowStatus: string; testStatus: string } }).item.workflowStatus, 'DRAFT');

    await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/start-testing`, { method: 'POST', headers: ownerHeaders });
    await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/complete-testing`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ result: 'PASSED' }),
    });

    // Approve (must NOT publish!)
    const approveStep = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/approve`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ note: 'Approved for release' }),
    });
    assert.equal(approveStep.status, 200);
    const approveBody = (await approveStep.json()) as { item: { workflowStatus: string }; published: boolean };
    assert.equal(approveBody.item.workflowStatus, 'APPROVED');
    assert.equal(approveBody.published, false);

    // Still hidden from public manifest until explicit publish confirmation!
    const publicBeforePublish = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=1`)).json()) as {
      maps: unknown[];
    };
    assert.equal(publicBeforePublish.maps.length, 0);

    // 5. Publish requires explicit confirmPublish: true
    const noConfirmPublish = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/publish`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ confirmPublish: false }),
    });
    assert.equal(noConfirmPublish.status, 400);

    const publishMapRes = await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}/publish`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ confirmPublish: true, summary: 'Publish WF Ridge v1' }),
    });
    assert.equal(publishMapRes.status, 200);
    const publishMapBody = (await publishMapRes.json()) as {
      release: { releaseVersion: number };
      item: { workflowStatus: string };
    };
    assert.equal(publishMapBody.item.workflowStatus, 'PUBLISHED');
    const releaseV1 = publishMapBody.release.releaseVersion;

    // 6. Published content is now visible to compatible clients & asset downloadable publicly
    const publicAfterV1 = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=1`)).json()) as {
      releaseVersion: number;
      maps: Array<{ mapKey: string }>;
    };
    assert.equal(publicAfterV1.releaseVersion, releaseV1);
    assert.ok(publicAfterV1.maps.some((m) => m.mapKey === 'wf_ridge'));
    assert.equal((await fetch(`${baseUrl}/content/assets/${mapBody.map.assetId}`)).status, 200);

    // Publish a v2 announcement requiring minClientVersion = 3
    const annRes = await fetch(`${baseUrl}/admin/api/content/announcements`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({
        kind: 'update',
        titleFa: 'نسخه ۳',
        titleEn: 'Client v3 Notice',
        bodyFa: 'برای نسخه ۳',
        bodyEn: 'For client v3+',
        minClientVersion: 3,
      }),
    });
    assert.equal(annRes.status, 201);
    const annId = ((await annRes.json()) as { announcement: { id: string } }).announcement.id;
    await fetch(`${baseUrl}/admin/api/content/workflow/announcement/${annId}/start-testing`, { method: 'POST', headers: ownerHeaders });
    await fetch(`${baseUrl}/admin/api/content/workflow/announcement/${annId}/complete-testing`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ result: 'PASSED' }),
    });
    await fetch(`${baseUrl}/admin/api/content/workflow/announcement/${annId}/approve`, { method: 'POST', headers: ownerHeaders });
    const pubAnnRes = await fetch(`${baseUrl}/admin/api/content/workflow/announcement/${annId}/publish`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ confirmPublish: true, summary: 'Publish v3 notice' }),
    });
    assert.equal(pubAnnRes.status, 200);

    const mClient1 = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=1`)).json()) as { announcements: unknown[] };
    const mClient3 = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=3`)).json()) as { announcements: unknown[] };
    assert.equal(mClient1.announcements.length, 0);
    assert.equal(mClient3.announcements.length, 1);

    // 7. Rollback restores previous releaseV1, keeps history & assets, updates lifecycle states
    const rollbackRes = await fetch(`${baseUrl}/admin/api/content/releases/${releaseV1}/rollback`, {
      method: 'POST',
      headers: ownerHeaders,
      body: JSON.stringify({ reason: 'Rollback v3 notice cleanly' }),
    });
    assert.equal(rollbackRes.status, 200);

    const annAfterRb = (await (await fetch(`${baseUrl}/admin/api/content/workflow/announcement/${annId}`, {
      headers: ownerHeaders,
    })).json()) as { item: { workflowStatus: string } };
    assert.equal(annAfterRb.item.workflowStatus, 'ROLLED_BACK');

    const mapAfterRb = (await (await fetch(`${baseUrl}/admin/api/content/workflow/map/${mapBody.map.id}`, {
      headers: ownerHeaders,
    })).json()) as { item: { workflowStatus: string } };
    assert.equal(mapAfterRb.item.workflowStatus, 'PUBLISHED');

    // Previously published map asset is preserved and still downloadable
    assert.equal((await fetch(`${baseUrl}/content/assets/${mapBody.map.assetId}`)).status, 200);
    const mClient3AfterRb = (await (await fetch(`${baseUrl}/content/manifest?clientVersion=3`)).json()) as {
      announcements: unknown[];
      maps: Array<{ mapKey: string }>;
    };
    assert.equal(mClient3AfterRb.announcements.length, 0);
    assert.ok(mClient3AfterRb.maps.some((m) => m.mapKey === 'wf_ridge'));

    // Release history preserved (v1, v2, rollback v3)
    const releasesBody = (await (await fetch(`${baseUrl}/admin/api/content/releases`, {
      headers: ownerHeaders,
    })).json()) as { releases: unknown[] };
    assert.ok(releasesBody.releases.length >= 3);

    // 8. Verify complete audit trail
    const auditBody = (await (await fetch(`${baseUrl}/admin/api/audit-logs?limit=100`, {
      headers: ownerHeaders,
    })).json()) as { logs: Array<{ actionType: string }> };
    const actions = new Set(auditBody.logs.map((l) => l.actionType));
    for (const expected of [
      'cms_draft_edit',
      'cms_update_preview',
      'cms_update_test_start',
      'cms_update_test_complete',
      'cms_update_reject',
      'cms_update_approve',
      'cms_update_publish',
      'cms_release_rollback',
    ]) {
      assert.ok(actions.has(expected), `Audit log must include ${expected}`);
    }
  } finally {
    await terminateChildProcessTree(workerProc);
    fs.rmSync(tempPersistDir, { recursive: true, force: true });
  }
});
