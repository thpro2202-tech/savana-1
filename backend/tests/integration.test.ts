import assert from 'node:assert/strict';
import { type ChildProcess, execFileSync, spawn } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import WebSocket from 'ws';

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
      // Worker still starting up
    }
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error(`Timed out waiting for ${baseUrl}/health`);
}

function connectWs(url: string, token: string): Promise<{ ws: WebSocket; messages: Array<Record<string, unknown>> }> {
  return new Promise((resolve, reject) => {
    const messages: Array<Record<string, unknown>> = [];
    const ws = new WebSocket(url, {
      headers: { Authorization: `Bearer ${token}` },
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
      resolve({ ws, messages });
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
  throw new Error(`Timed out waiting for expected WebSocket message. Received: ${JSON.stringify(messages)}`);
}

test('End-to-end backend HTTP, D1, and 2-client WebSocket Durable Object suite', async () => {
  const port = await getAvailablePort();
  const baseUrl = `http://127.0.0.1:${port}`;
  const wsBaseUrl = `ws://127.0.0.1:${port}`;
  const ephemeralSecret = crypto.randomBytes(32).toString('hex');
  const tempPersistDir = fs.mkdtempSync(path.join(os.tmpdir(), 'savanna-d1-test-'));

  let workerProc: ChildProcess | null = null;
  const logs: string[] = [];

  try {
    const wranglerBin = `${process.cwd()}/node_modules/.bin/wrangler`;
    execFileSync(
      wranglerBin,
      ['d1', 'migrations', 'apply', 'savanna-strike-db', '--local', '--persist-to', tempPersistDir],
      {
        cwd: process.cwd(),
        env: { ...process.env, CI: 'true' },
        stdio: 'pipe',
      }
    );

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

    // 1. Health check
    const healthRes = await fetch(`${baseUrl}/health`);
    assert.equal(healthRes.status, 200);
    const health = (await healthRes.json()) as {
      status: string;
      apiVersion: string;
      database: { connected: boolean };
      timestamp: string;
    };
    assert.equal(health.status, 'ok');
    assert.equal(health.database.connected, true);
    assert.ok(Date.parse(health.timestamp) > 0);

    // 2. Auth: register two unique users
    const suffix = crypto.randomBytes(3).toString('hex');
    const user1Name = `P1_${suffix}`;
    const user2Name = `P2_${suffix}`;

    const reg1Res = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: user1Name,
        password: 'Password123',
        displayName: 'آرش',
        preferredLang: 'fa',
      }),
    });
    assert.equal(reg1Res.status, 201);
    const reg1 = (await reg1Res.json()) as { token: string; user: { id: string; username: string } };
    assert.ok(reg1.token);

    // Duplicate registration blocked
    const dupRes = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: user1Name.toLowerCase(), password: 'Password123' }),
    });
    assert.equal(dupRes.status, 409);

    const reg2Res = await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        username: user2Name,
        password: 'Password456',
        displayName: 'کیان',
        preferredLang: 'fa',
      }),
    });
    assert.equal(reg2Res.status, 201);
    const reg2 = (await reg2Res.json()) as { token: string; user: { id: string; username: string } };

    // 3. Login rate limiting check on isolated IP + user
    const rateTestUser = `RL_${suffix}`;
    await fetch(`${baseUrl}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '198.51.100.77' },
      body: JSON.stringify({ username: rateTestUser, password: 'Password789' }),
    });
    for (let i = 0; i < 5; i++) {
      const badLogin = await fetch(`${baseUrl}/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '198.51.100.77' },
        body: JSON.stringify({ username: rateTestUser, password: 'WrongPassword1' }),
      });
      assert.equal(badLogin.status, 401);
    }
    const lockedLogin = await fetch(`${baseUrl}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '198.51.100.77' },
      body: JSON.stringify({ username: rateTestUser, password: 'Password789' }),
    });
    assert.equal(lockedLogin.status, 429);

    // 4. Logout & token revocation
    const logoutRes = await fetch(`${baseUrl}/auth/logout`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${reg1.token}` },
    });
    assert.equal(logoutRes.status, 200);

    const afterLogoutMe = await fetch(`${baseUrl}/auth/me`, {
      headers: { Authorization: `Bearer ${reg1.token}` },
    });
    assert.equal(afterLogoutMe.status, 401);

    // Re-login user1 from player1's IP
    const login1Res = await fetch(`${baseUrl}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '203.0.113.10' },
      body: JSON.stringify({ username: user1Name, password: 'Password123' }),
    });
    assert.equal(login1Res.status, 200);
    const login1 = (await login1Res.json()) as { token: string; user: { id: string } };
    const token1 = login1.token;
    const token2 = reg2.token;

    // 5. Profile GET / PUT
    const putProfileRes = await fetch(`${baseUrl}/profile`, {
      method: 'PUT',
      headers: {
        Authorization: `Bearer ${token1}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        displayName: 'آرش فرمانده',
        avatarAccent: 'gold',
        bio: 'قهرمان ساوانا',
        preferredLang: 'fa',
      }),
    });
    assert.equal(putProfileRes.status, 200);
    const updatedProfile = (await putProfileRes.json()) as { profile: { displayName: string; avatarAccent: string } };
    assert.equal(updatedProfile.profile.displayName, 'آرش فرمانده');
    assert.equal(updatedProfile.profile.avatarAccent, 'gold');

    // 6. Cloud Save PUT / GET
    const savePutRes = await fetch(`${baseUrl}/cloud-save`, {
      method: 'PUT',
      headers: {
        Authorization: `Bearer ${token1}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        saveVersion: 2,
        saveData: {
          tutorialCompleted: true,
          preferredDifficulty: 'HARD',
          sensitivity: 1.25,
        },
      }),
    });
    assert.equal(savePutRes.status, 200);

    const saveGetRes = await fetch(`${baseUrl}/cloud-save`, {
      headers: { Authorization: `Bearer ${token1}` },
    });
    assert.equal(saveGetRes.status, 200);
    const saveGet = (await saveGetRes.json()) as {
      hasSave: boolean;
      saveVersion: number;
      saveData: { tutorialCompleted: boolean; preferredDifficulty: string };
    };
    assert.equal(saveGet.hasSave, true);
    assert.equal(saveGet.saveVersion, 2);
    assert.equal(saveGet.saveData.preferredDifficulty, 'HARD');

    // 7. Parkour records & leaderboard
    const pk1 = await fetch(`${baseUrl}/parkour/record`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token1}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ courseId: 'default', bestTimeMs: 28_450, checkpointsCleared: 6 }),
    });
    assert.equal(pk1.status, 200);
    const pk1Json = (await pk1.json()) as { isNewPersonalBest: boolean };
    assert.equal(pk1Json.isNewPersonalBest, true);

    const pkSlower = await fetch(`${baseUrl}/parkour/record`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token1}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ courseId: 'default', bestTimeMs: 31_000, checkpointsCleared: 6 }),
    });
    const pkSlowerJson = (await pkSlower.json()) as { isNewPersonalBest: boolean; record: { bestTimeMs: number } };
    assert.equal(pkSlowerJson.isNewPersonalBest, false);
    assert.equal(pkSlowerJson.record.bestTimeMs, 28_450);

    const lbParkourRes = await fetch(`${baseUrl}/leaderboard?metric=parkour&courseId=default`);
    assert.equal(lbParkourRes.status, 200);
    const lbParkour = (await lbParkourRes.json()) as { entries: Array<{ userId: string; bestTimeMs: number }> };
    assert.ok(lbParkour.entries.some((e) => e.userId === reg1.user.id && e.bestTimeMs === 28_450));

    // 8. Multiplayer room create, list, join
    const createRoomRes = await fetch(`${baseUrl}/rooms`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token1}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        title: 'اتاق نبرد ۱',
        mode: 'shooter',
        maxPlayers: 4,
        targetKills: 5,
        matchDurationSec: 120,
      }),
    });
    assert.equal(createRoomRes.status, 201);
    const createdRoom = (await createRoomRes.json()) as { roomCode: string; wsPath: string };
    assert.match(createdRoom.roomCode, /^[A-HJ-NP-Z2-9]{6}$/);

    const listRoomsRes = await fetch(`${baseUrl}/rooms`);
    assert.equal(listRoomsRes.status, 200);
    const listed = (await listRoomsRes.json()) as { rooms: Array<{ roomCode: string }> };
    assert.ok(listed.rooms.some((r) => r.roomCode === createdRoom.roomCode));

    const joinRes = await fetch(`${baseUrl}/rooms/${createdRoom.roomCode}/join`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${token2}` },
    });
    assert.equal(joinRes.status, 200);

    // 9. Two real WebSocket clients connect, sync movement + anim, reconnect, eliminate, respawn, end match
    const c1 = await connectWs(`${wsBaseUrl}${createdRoom.wsPath}`, token1);
    await waitForMessage(c1.messages, (m) => m.type === 'welcome');

    const c2 = await connectWs(`${wsBaseUrl}${createdRoom.wsPath}`, token2);
    await waitForMessage(c2.messages, (m) => m.type === 'welcome');
    await waitForMessage(c1.messages, (m) => m.type === 'player_joined');

    // Ready + Start match
    c1.ws.send(JSON.stringify({ type: 'ready', ready: true }));
    c2.ws.send(JSON.stringify({ type: 'ready', ready: true }));
    c1.ws.send(JSON.stringify({ type: 'start_match' }));

    await waitForMessage(c1.messages, (m) => m.type === 'match_started');
    await waitForMessage(c2.messages, (m) => m.type === 'match_started');

    // Live movement & animation state sync
    c1.ws.send(
      JSON.stringify({
        type: 'move',
        x: 4.5,
        y: 0,
        z: -6.25,
        vx: 5.5,
        vy: 0,
        vz: -1.2,
        yawDeg: 90,
        pitchDeg: -4.5,
        animState: 'ads',
        isSliding: false,
        isAds: true,
        isGrounded: true,
        seq: 1,
        clientTs: Date.now(),
      })
    );
    const movedMsg = await waitForMessage(c2.messages, (m) => m.type === 'player_moved');
    const movePayload = movedMsg.move as { x: number; animState: string; isAds: boolean };
    assert.equal(movePayload.x, 4.5);
    assert.equal(movePayload.animState, 'ads');
    assert.equal(movePayload.isAds, true);

    // Shoot relay
    c1.ws.send(
      JSON.stringify({
        type: 'shoot',
        origin: { x: 4.5, y: 1.5, z: -6.25 },
        dir: { x: 0, y: 0, z: 1 },
      })
    );
    await waitForMessage(c2.messages, (m) => m.type === 'player_shot');

    // Disconnect client 2 and verify graceful reconnect
    c2.ws.close();
    await waitForMessage(c1.messages, (m) => m.type === 'player_disconnected');

    const c2Reconnected = await connectWs(`${wsBaseUrl}${createdRoom.wsPath}`, token2);
    const welcomeRe = await waitForMessage(c2Reconnected.messages, (m) => m.type === 'welcome');
    assert.equal((welcomeRe.you as { reconnected: boolean }).reconnected, true);
    await waitForMessage(c1.messages, (m) => m.type === 'player_reconnected');

    // Wait 1.1s for 1s spawn protection to expire, then test 1-shot elimination & 2s respawn
    await new Promise((r) => setTimeout(r, 1_150));
    c1.ws.send(
      JSON.stringify({
        type: 'hit_claim',
        targetUserId: reg2.user.id,
        headshot: true,
      })
    );

    const elimMsg = await waitForMessage(c2Reconnected.messages, (m) => m.type === 'player_eliminated');
    assert.equal(elimMsg.killerUserId, reg1.user.id);
    assert.equal(elimMsg.targetUserId, reg2.user.id);
    assert.equal(elimMsg.headshot, true);

    // Wait for 2s alarm-driven respawn
    const respawnMsg = await waitForMessage(
      c2Reconnected.messages,
      (m) => m.type === 'player_respawned',
      5_000
    );
    assert.equal(respawnMsg.userId, reg2.user.id);

    // Host ends match -> results persisted to D1
    c1.ws.send(JSON.stringify({ type: 'end_match' }));
    const ended1 = await waitForMessage(c1.messages, (m) => m.type === 'match_ended');
    await waitForMessage(c2Reconnected.messages, (m) => m.type === 'match_ended');
    assert.equal((ended1.report as { winnerUserId: string }).winnerUserId, reg1.user.id);

    c1.ws.close();
    c2Reconnected.ws.close();

    // 10. Verify persisted match history, leaderboard, and free-tier usage snapshot in D1
    const histRes = await fetch(`${baseUrl}/matches/history`, {
      headers: { Authorization: `Bearer ${token1}` },
    });
    assert.equal(histRes.status, 200);
    const hist = (await histRes.json()) as {
      matches: Array<{ roomCode: string; kills: number; headshots: number; won: boolean }>;
    };
    assert.equal(hist.matches.length, 1);
    assert.equal(hist.matches[0]?.roomCode, createdRoom.roomCode);
    assert.equal(hist.matches[0]?.kills, 1);
    assert.equal(hist.matches[0]?.headshots, 1);
    assert.equal(hist.matches[0]?.won, true);

    const lbKillsRes = await fetch(`${baseUrl}/leaderboard?metric=kills`);
    assert.equal(lbKillsRes.status, 200);
    const lbKills = (await lbKillsRes.json()) as { entries: Array<{ userId: string; kills: number }> };
    assert.ok(lbKills.entries.some((e) => e.userId === reg1.user.id && e.kills === 1));

    const usageRes = await fetch(`${baseUrl}/usage`);
    assert.equal(usageRes.status, 200);
    const usage = (await usageRes.json()) as {
      counters: { matchesCompleted: number; roomsCreated: number };
      freeTierLimits: { workerRequestsPerDay: number };
    };
    assert.ok(usage.counters.roomsCreated >= 1);
    assert.ok(usage.counters.matchesCompleted >= 1);
    assert.equal(usage.freeTierLimits.workerRequestsPerDay, 100_000);
  } finally {
    if (workerProc && workerProc.pid) {
      workerProc.stdout?.destroy();
      workerProc.stderr?.destroy();
      try {
        process.kill(-workerProc.pid, 'SIGTERM');
      } catch {
        // ignore if already exited
      }
      await new Promise((r) => setTimeout(r, 300));
      try {
        process.kill(-workerProc.pid, 'SIGKILL');
      } catch {
        // ignore if already exited
      }
    }
    fs.rmSync(tempPersistDir, { recursive: true, force: true });
    if (logs.length > 0 && process.env.DEBUG_WRANGLER_LOGS === '1') {
      console.log(logs.join(''));
    }
  }
});
