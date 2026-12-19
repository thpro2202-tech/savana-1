import assert from 'node:assert/strict';
import { type ChildProcess, execFile, execFileSync, spawn } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { promisify } from 'node:util';
import WebSocket from 'ws';

const execFileAsync = promisify(execFile);

const OFFICIAL_OWNER_EMAIL = 'thpro2202@gmail.com';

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

async function waitForHealth(baseUrl: string, timeoutMs = 30_000): Promise<void> {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(`${baseUrl}/health`);
      if (res.ok) return;
    } catch {
      // Worker still starting
    }
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error(`Timed out waiting for ${baseUrl}/health`);
}

function connectWs(
  url: string,
  token: string
): Promise<{ ws: WebSocket; messages: Array<Record<string, unknown>>; closedPromise: Promise<{ code: number; reason: string }> }> {
  return new Promise((resolve, reject) => {
    const messages: Array<Record<string, unknown>> = [];
    const ws = new WebSocket(url, {
      headers: { Authorization: `Bearer ${token}` },
    });
    const closedPromise = new Promise<{ code: number; reason: string }>((resClose) => {
      ws.once('close', (code, reasonBuf) => {
        resClose({ code, reason: reasonBuf.toString() });
      });
    });

    const timer = setTimeout(() => {
      ws.terminate();
      reject(new Error(`WebSocket connection timeout for ${url}`));
    }, 10_000);

    ws.on('message', (raw) => {
      try {
        messages.push(JSON.parse(raw.toString()) as Record<string, unknown>);
      } catch {
        // ignore non-json
      }
    });
    ws.once('open', () => {
      clearTimeout(timer);
      resolve({ ws, messages, closedPromise });
    });
    ws.once('error', (err) => {
      clearTimeout(timer);
      reject(err);
    });
  });
}

async function waitForMessage(
  messages: Array<Record<string, unknown>>,
  predicate: (m: Record<string, unknown>) => boolean,
  timeoutMs = 8_000
): Promise<Record<string, unknown>> {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const found = messages.find(predicate);
    if (found) return found;
    await new Promise((r) => setTimeout(r, 40));
  }
  throw new Error(`Timed out waiting for WS message. Got: ${JSON.stringify(messages)}`);
}

test('Exclusive owner admin access, RBAC, ban enforcement, room closure, moderation, and audit logs', async () => {
  const port = await getAvailablePort();
  const baseUrl = `http://127.0.0.1:${port}`;
  const wsBaseUrl = `ws://127.0.0.1:${port}`;
  const ephemeralSecret = crypto.randomBytes(32).toString('hex');
  // Ephemeral test-only password generated at runtime (never stores real owner credentials)
  const ephemeralOwnerPassword = `TestOwner_${crypto.randomBytes(6).toString('hex')}9`;
  const tempPersistDir = fs.mkdtempSync(path.join(os.tmpdir(), 'savanna-admin-test-'));

  let workerProc: ChildProcess | null = null;
  const logs: string[] = [];

  try {
    const wranglerBin = `${process.cwd()}/node_modules/.bin/wrangler`;
    const tsxBin = `${process.cwd()}/node_modules/.bin/tsx`;

    execFileSync(
      wranglerBin,
      ['d1', 'migrations', 'apply', 'savanna-strike-db', '--local', '--persist-to', tempPersistDir],
      {
        cwd: process.cwd(),
        env: { ...process.env, CI: 'true' },
        stdio: 'pipe',
      }
    );

    // Provisioning before owner registration MUST fail closed
    assert.throws(() => {
      execFileSync(
        tsxBin,
        ['scripts/provision-owner.ts', '--local', '--persist-to', tempPersistDir],
        {
          cwd: process.cwd(),
          env: { ...process.env, CI: 'true' },
          stdio: 'pipe',
        }
      );
    });

    workerProc = spawn(
      wranglerBin,
      [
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
      ],
      {
        cwd: process.cwd(),
        detached: true,
        stdio: ['ignore', 'pipe', 'pipe'],
      }
    );
    workerProc.stdout?.on('data', (chunk: Buffer) => logs.push(chunk.toString()));
    workerProc.stderr?.on('data', (chunk: Buffer) => logs.push(chunk.toString()));

    await waitForHealth(baseUrl);

    // Dashboard shell HTML, CSS, JS render cleanly with Persian RTL default + English LTR + strict CSP
    const htmlRes = await fetch(`${baseUrl}/admin`);
    assert.equal(htmlRes.status, 200);
    assert.match(htmlRes.headers.get('content-security-policy') ?? '', /script-src 'self'/);
    assert.equal(htmlRes.headers.get('x-frame-options'), 'DENY');
    const html = await htmlRes.text();
    assert.match(html, /<html lang="fa" dir="rtl">/);
    assert.match(html, /پنل مدیریت ساوانا استرایک/);

    const cssRes = await fetch(`${baseUrl}/admin/styles.css`);
    assert.equal(cssRes.status, 200);

    const jsRes = await fetch(`${baseUrl}/admin/app.js`);
    assert.equal(jsRes.status, 200);
    const jsText = await jsRes.text();
    assert.match(jsText, /dir: 'rtl'/);
    assert.match(jsText, /dir: 'ltr'/);
    assert.equal(jsText.includes('localStorage'), false);
    assert.equal(jsText.includes('sessionStorage'), false);
    assert.equal(jsText.includes('.innerHTML'), false);

    // Unauthenticated requests to /admin/api/* receive HTTP 401
    for (const endpoint of [
      '/admin/api/overview',
      '/admin/api/users',
      '/admin/api/rooms',
      '/admin/api/leaderboard',
      '/admin/api/usage',
      '/admin/api/audit-logs',
    ]) {
      const unauth = await fetch(`${baseUrl}${endpoint}`);
      assert.equal(unauth.status, 401, `${endpoint} should return 401 when unauthenticated`);
    }

    // Register normal players (attempting role escalation via payload must remain player)
    const suffix = crypto.randomBytes(3).toString('hex');
    const ownerUsername = `Owner_${suffix}`;
    const playerName = `Player_${suffix}`;
    const player2Name = `Player2_${suffix}`;

    const regOwnerCandidate = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: ownerUsername,
        email: OFFICIAL_OWNER_EMAIL,
        password: ephemeralOwnerPassword,
        displayName: 'مالک رسمی',
        role: 'admin',
        isOwner: true,
      }),
    });
    assert.equal(regOwnerCandidate.status, 201);
    const ownerCandidate = (await regOwnerCandidate.json()) as {
      token: string;
      user: { id: string; username: string; role: string; isOwner: boolean };
    };
    assert.equal(ownerCandidate.user.role, 'player');
    assert.equal(ownerCandidate.user.isOwner, false);

    // Even the unprovisioned owner email account is denied until server-side provisioning runs
    const preProvisionAdminRes = await fetch(`${baseUrl}/admin/api/overview`, {
      headers: { Authorization: `Bearer ${ownerCandidate.token}` },
    });
    assert.equal(preProvisionAdminRes.status, 403);

    // Register normal players (non-owner)
    const regP1 = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: playerName,
        email: `player1_${suffix}@example.com`,
        password: 'PlayerPass123',
        displayName: 'بازیکن اول',
        role: 'admin',
      }),
    });
    assert.equal(regP1.status, 201);
    const p1 = (await regP1.json()) as { token: string; user: { id: string; username: string; role: string; isOwner: boolean } };
    assert.equal(p1.user.role, 'player');
    assert.equal(p1.user.isOwner, false);

    // Another account cannot register with the official owner email
    const dupOwnerEmailRes = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: `Impostor_${suffix}`,
        email: OFFICIAL_OWNER_EMAIL.toUpperCase(),
        password: 'PlayerPass123',
      }),
    });
    assert.equal(dupOwnerEmailRes.status, 409);

    // Normal player cannot escalate privileges via PUT /profile
    const profileEscalation = await fetch(`${baseUrl}/profile`, {
      method: 'PUT',
      headers: {
        Authorization: `Bearer ${p1.token}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ displayName: 'بازیکن اول', role: 'admin', isOwner: true }),
    });
    assert.equal(profileEscalation.status, 200);

    // Normal player receives HTTP 403 on all admin APIs AND on GET /admin with Bearer token
    for (const endpoint of [
      '/admin',
      '/admin/api/overview',
      '/admin/api/users',
      '/admin/api/rooms',
      '/admin/api/matches',
      '/admin/api/leaderboard',
      '/admin/api/usage',
      '/admin/api/audit-logs',
    ]) {
      const denied = await fetch(`${baseUrl}${endpoint}`, {
        headers: { Authorization: `Bearer ${p1.token}` },
      });
      assert.equal(denied.status, 403, `Normal player must receive 403 on ${endpoint}`);
    }

    // Database trigger prevents ANY non-owner account from ever receiving role = 'admin'
    await assert.rejects(() =>
      execFileAsync(
        wranglerBin,
        [
          'd1',
          'execute',
          'savanna-strike-db',
          '--local',
          '--persist-to',
          tempPersistDir,
          '--command',
          `UPDATE users SET role = 'admin' WHERE id = '${p1.user.id}';`,
        ],
        {
          cwd: process.cwd(),
          env: { ...process.env, CI: 'true' },
        }
      )
    );

    const regP2 = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: player2Name,
        password: 'PlayerPass456',
        displayName: 'بازیکن دوم',
      }),
    });
    assert.equal(regP2.status, 201);
    const p2 = (await regP2.json()) as { token: string; user: { id: string; username: string } };

    // Submit suspicious parkour record for p1 to test leaderboard moderation
    const pkRes = await fetch(`${baseUrl}/parkour/record`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${p1.token}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ courseId: 'default', bestTimeMs: 1200, checkpointsCleared: 6 }),
    });
    assert.equal(pkRes.status, 200);

    // Run secure one-time server-side owner provisioning script (no password in source)
    const { stdout: provisionOut } = await execFileAsync(
      tsxBin,
      ['scripts/provision-owner.ts', '--local', '--persist-to', tempPersistDir],
      {
        cwd: process.cwd(),
        env: { ...process.env, CI: 'true' },
        encoding: 'utf8',
      }
    );
    const provisionParsed = JSON.parse(provisionOut) as { ok: boolean; ownerEmail: string; role: string };
    assert.equal(provisionParsed.ok, true);
    assert.equal(provisionParsed.ownerEmail, OFFICIAL_OWNER_EMAIL);
    assert.equal(provisionParsed.role, 'admin');

    // Ensure local Miniflare HTTP server is ready after external D1 file write
    await waitForHealth(baseUrl);

    // Owner logs in using normalized email (mixed case to test normalization)
    const ownerLoginRes = await fetch(`${baseUrl}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Connection: 'close' },
      body: JSON.stringify({
        email: OFFICIAL_OWNER_EMAIL.toUpperCase(),
        password: ephemeralOwnerPassword,
      }),
    });
    assert.equal(ownerLoginRes.status, 200);
    const ownerLogin = (await ownerLoginRes.json()) as {
      token: string;
      user: { id: string; email: string; role: string; isOwner: boolean };
    };
    assert.equal(ownerLogin.user.role, 'admin');
    assert.equal(ownerLogin.user.isOwner, true);
    const ownerToken = ownerLogin.token;

    // Owner accesses GET /admin with Bearer token and all /admin/api/* endpoints
    const ownerAdminHtmlRes = await fetch(`${baseUrl}/admin`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(ownerAdminHtmlRes.status, 200);

    const ovRes = await fetch(`${baseUrl}/admin/api/overview`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(ovRes.status, 200);
    const ovJson = (await ovRes.json()) as {
      overview: { totalUsers: number; adminUsers: number };
      serverHealth: { databaseConnected: boolean };
    };
    assert.equal(ovJson.overview.totalUsers, 3);
    assert.equal(ovJson.overview.adminUsers, 1);
    assert.equal(ovJson.serverHealth.databaseConnected, true);

    const usersRes = await fetch(`${baseUrl}/admin/api/users?q=${encodeURIComponent(playerName)}`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(usersRes.status, 200);
    const usersText = await usersRes.text();
    assert.equal(usersText.includes('password_hash'), false);
    assert.equal(usersText.includes('password_salt'), false);
    assert.equal(usersText.includes(ephemeralSecret), false);
    assert.equal(usersText.includes(ephemeralOwnerPassword), false);
    const usersJson = JSON.parse(usersText) as { users: Array<{ id: string; username: string }> };
    assert.equal(usersJson.users.length, 1);
    assert.equal(usersJson.users[0]?.id, p1.user.id);

    const userDetailRes = await fetch(`${baseUrl}/admin/api/users/${p1.user.id}`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(userDetailRes.status, 200);
    const userDetail = (await userDetailRes.json()) as {
      parkourRecords: Array<{ id: string; bestTimeMs: number }>;
    };
    assert.equal(userDetail.parkourRecords.length, 1);
    const pkRecordId = userDetail.parkourRecords[0]!.id;

    // Owner moderates suspicious parkour record
    const modPkRes = await fetch(`${baseUrl}/admin/api/leaderboard/parkour/${pkRecordId}/remove`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${ownerToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ reason: 'Impossible completion speed detected' }),
    });
    assert.equal(modPkRes.status, 200);

    // Owner cannot ban themselves
    const selfBanRes = await fetch(`${baseUrl}/admin/api/users/${ownerLogin.user.id}/ban`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${ownerToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ reason: 'Self ban test' }),
    });
    assert.equal(selfBanRes.status, 400);

    // Owner bans p1 -> active session, login, and room actions blocked; unban restores access
    const banRes = await fetch(`${baseUrl}/admin/api/users/${p1.user.id}/ban`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${ownerToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ reason: 'Using speed modification in arena' }),
    });
    assert.equal(banRes.status, 200);

    const bannedMeRes = await fetch(`${baseUrl}/auth/me`, {
      headers: { Authorization: `Bearer ${p1.token}` },
    });
    assert.notEqual(bannedMeRes.status, 200);

    const bannedLoginRes = await fetch(`${baseUrl}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: playerName, password: 'PlayerPass123' }),
    });
    assert.equal(bannedLoginRes.status, 403);
    const bannedLoginJson = (await bannedLoginRes.json()) as { banned: boolean; banReason: string };
    assert.equal(bannedLoginJson.banned, true);
    assert.match(bannedLoginJson.banReason, /speed modification/);

    const bannedCreateRoom = await fetch(`${baseUrl}/rooms`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${p1.token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ title: 'Blocked' }),
    });
    assert.notEqual(bannedCreateRoom.status, 201);

    const unbanRes = await fetch(`${baseUrl}/admin/api/users/${p1.user.id}/unban`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${ownerToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ reason: 'Appeal approved' }),
    });
    assert.equal(unbanRes.status, 200);

    const p1ReloginRes = await fetch(`${baseUrl}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: playerName, password: 'PlayerPass123' }),
    });
    assert.equal(p1ReloginRes.status, 200);
    const p1NewToken = ((await p1ReloginRes.json()) as { token: string }).token;

    // Owner inspects active multiplayer room & force-closes it
    const roomCreateRes = await fetch(`${baseUrl}/rooms`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${p1NewToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ title: 'اتاق تست مالک', mode: 'shooter', maxPlayers: 4 }),
    });
    assert.equal(roomCreateRes.status, 201);
    const createdRoom = (await roomCreateRes.json()) as { roomCode: string; wsPath: string };

    const c1 = await connectWs(`${wsBaseUrl}${createdRoom.wsPath}`, p1NewToken);
    await waitForMessage(c1.messages, (m) => m.type === 'welcome');
    const c2 = await connectWs(`${wsBaseUrl}${createdRoom.wsPath}`, p2.token);
    await waitForMessage(c2.messages, (m) => m.type === 'welcome');

    const adminRoomsRes = await fetch(`${baseUrl}/admin/api/rooms?status=active`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(adminRoomsRes.status, 200);
    const adminRooms = (await adminRoomsRes.json()) as {
      rooms: Array<{ roomCode: string; connectedSockets: number; players: Array<{ username: string }> }>;
    };
    const foundRoom = adminRooms.rooms.find((r) => r.roomCode === createdRoom.roomCode);
    assert.ok(foundRoom);
    assert.equal(foundRoom.connectedSockets, 2);
    assert.equal(foundRoom.players.length, 2);

    const closeRoomRes = await fetch(`${baseUrl}/admin/api/rooms/${createdRoom.roomCode}/close`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${ownerToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ reason: 'Maintenance shutdown' }),
    });
    assert.equal(closeRoomRes.status, 200);
    const closeJson = (await closeRoomRes.json()) as { closed: boolean; disconnectedSockets: number };
    assert.equal(closeJson.disconnectedSockets, 2);

    await waitForMessage(c1.messages, (m) => m.type === 'room_closed');
    const c1Closed = await c1.closedPromise;
    assert.equal(c1Closed.code, 4004);
    await c2.closedPromise;

    const joinClosedRes = await fetch(`${baseUrl}/rooms/${createdRoom.roomCode}/join`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${p2.token}` },
    });
    assert.equal(joinClosedRes.status, 404);

    // Owner checks leaderboard, matches, usage, and resets anomalous stats
    const lbAdminRes = await fetch(`${baseUrl}/admin/api/leaderboard`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(lbAdminRes.status, 200);
    const lbAdminJson = (await lbAdminRes.json()) as {
      shooterRankings: Array<{ userId: string }>;
      parkourRecords: Array<{ recordId: string }>;
    };
    assert.ok(lbAdminJson.shooterRankings.length >= 1);
    assert.equal(lbAdminJson.parkourRecords.length, 0);

    const matchesAdminRes = await fetch(`${baseUrl}/admin/api/matches`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(matchesAdminRes.status, 200);
    const matchesAdminJson = (await matchesAdminRes.json()) as { matches: unknown[] };
    assert.ok(Array.isArray(matchesAdminJson.matches));

    const usageAdminRes = await fetch(`${baseUrl}/admin/api/usage`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(usageAdminRes.status, 200);
    const usageAdminJson = (await usageAdminRes.json()) as {
      workerStatus: string;
      database: { connected: boolean };
      today: { counters: { doRequests: number } };
    };
    assert.equal(usageAdminJson.workerStatus, 'healthy');
    assert.equal(usageAdminJson.database.connected, true);
    assert.ok(usageAdminJson.today.counters.doRequests >= 1);

    const resetStatsRes = await fetch(`${baseUrl}/admin/api/leaderboard/stats/${p1.user.id}/reset`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${ownerToken}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ reason: 'Confirmed boosted match statistics' }),
    });
    assert.equal(resetStatsRes.status, 200);

    // Owner views audit logs recording every moderation action
    const auditRes = await fetch(`${baseUrl}/admin/api/audit-logs`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    });
    assert.equal(auditRes.status, 200);
    const auditJson = (await auditRes.json()) as {
      logs: Array<{ actionType: string; adminUsername: string; targetId: string; result: string }>;
    };
    const actionTypes = auditJson.logs.map((l) => l.actionType);
    assert.ok(actionTypes.includes('parkour_record_remove'));
    assert.ok(actionTypes.includes('user_ban'));
    assert.ok(actionTypes.includes('user_unban'));
    assert.ok(actionTypes.includes('room_close'));
    assert.ok(actionTypes.includes('player_stats_reset'));
    assert.ok(auditJson.logs.every((l) => l.adminUsername === ownerUsername && l.result === 'success'));
  } catch (err) {
    console.error('Worker logs on failure:\n', logs.join(''));
    throw err;
  } finally {
    if (workerProc && workerProc.pid) {
      workerProc.stdout?.destroy();
      workerProc.stderr?.destroy();
      try {
        process.kill(-workerProc.pid, 'SIGTERM');
      } catch {
        // ignore
      }
      await new Promise((r) => setTimeout(r, 300));
      try {
        process.kill(-workerProc.pid, 'SIGKILL');
      } catch {
        // ignore
      }
    }
    fs.rmSync(tempPersistDir, { recursive: true, force: true });
  }
});
