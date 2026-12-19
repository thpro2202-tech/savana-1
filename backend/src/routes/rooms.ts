import { Hono } from 'hono';
import { authenticateUserToken, extractBearerToken, requireAuth } from '../middleware/auth';
import { generateRoomCode, validateGameMode, validateRoomCode } from '../security';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const roomRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();
const STALE_ROOM_MS = 2 * 60 * 60 * 1000;

roomRoutes.get('/rooms', async (c) => {
  const cutoff = Date.now() - STALE_ROOM_MS;
  const rows = await c.env.DB
    .prepare(
      `SELECT ar.room_code, ar.title, ar.mode, ar.max_players, ar.current_players, ar.status,
              ar.created_at, ar.updated_at, u.username AS host_username, p.display_name AS host_display_name
       FROM active_rooms ar
       JOIN users u ON u.id = ar.host_user_id
       JOIN profiles p ON p.user_id = ar.host_user_id
       WHERE ar.is_public = 1
         AND ar.status IN ('waiting', 'in_progress')
         AND ar.updated_at >= ?
       ORDER BY ar.updated_at DESC
       LIMIT 30`
    )
    .bind(cutoff)
    .all<{
      room_code: string;
      title: string;
      mode: string;
      max_players: number;
      current_players: number;
      status: string;
      created_at: number;
      updated_at: number;
      host_username: string;
      host_display_name: string;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 1 });

  return c.json({
    rooms: rows.results.map((r) => ({
      roomCode: r.room_code,
      title: r.title,
      mode: r.mode,
      maxPlayers: r.max_players,
      currentPlayers: r.current_players,
      status: r.status,
      hostUsername: r.host_username,
      hostDisplayName: r.host_display_name,
      createdAt: r.created_at,
      updatedAt: r.updated_at,
    })),
  });
});

roomRoutes.post('/rooms', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown> = {};
  try {
    const text = await c.req.text();
    if (text.trim().length > 0) {
      body = JSON.parse(text) as Record<string, unknown>;
    }
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const mode = body.mode === undefined ? 'shooter' : validateGameMode(body.mode);
  if (!mode) {
    return c.json({ error: 'mode must be "shooter" or "parkour".' }, 400);
  }

  const maxPlayers =
    body.maxPlayers === undefined
      ? 4
      : typeof body.maxPlayers === 'number' && Number.isInteger(body.maxPlayers) && body.maxPlayers >= 2 && body.maxPlayers <= 4
        ? body.maxPlayers
        : null;
  if (maxPlayers === null) {
    return c.json({ error: 'maxPlayers must be an integer between 2 and 4.' }, 400);
  }

  const targetKills =
    body.targetKills === undefined
      ? 10
      : typeof body.targetKills === 'number' && Number.isInteger(body.targetKills) && body.targetKills >= 3 && body.targetKills <= 30
        ? body.targetKills
        : null;
  if (targetKills === null) {
    return c.json({ error: 'targetKills must be an integer between 3 and 30.' }, 400);
  }

  const matchDurationSec =
    body.matchDurationSec === undefined
      ? 180
      : typeof body.matchDurationSec === 'number' && Number.isInteger(body.matchDurationSec) && body.matchDurationSec >= 30 && body.matchDurationSec <= 600
        ? body.matchDurationSec
        : null;
  if (matchDurationSec === null) {
    return c.json({ error: 'matchDurationSec must be an integer between 30 and 600.' }, 400);
  }

  const rawTitle = typeof body.title === 'string'
    ? body.title.replace(/[\u0000-\u001F\u007F]/g, '').trim()
    : `${authUser.username}'s Room`;
  const title = rawTitle.length >= 2 && rawTitle.length <= 40 ? rawTitle : `${authUser.username}'s Room`;
  const isPublic = body.isPublic === false ? 0 : 1;

  let roomCode = '';
  for (let attempt = 0; attempt < 6; attempt++) {
    const candidate = generateRoomCode();
    const exists = await c.env.DB
      .prepare('SELECT room_code FROM active_rooms WHERE room_code = ?')
      .bind(candidate)
      .first<{ room_code: string }>();
    if (!exists) {
      roomCode = candidate;
      break;
    }
  }
  if (!roomCode) {
    return c.json({ error: 'Unable to allocate unique room code. Please retry.' }, 503);
  }

  const nowMs = Date.now();
  const doId = c.env.GAME_ROOMS.idFromName(roomCode);
  const stub = c.env.GAME_ROOMS.get(doId);

  const initRes = await stub.fetch('https://room.internal/internal/init', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      roomCode,
      hostUserId: authUser.sub,
      title,
      mode,
      maxPlayers,
      targetKills,
      matchDurationMs: matchDurationSec * 1000,
      createdAt: nowMs,
    }),
  });

  if (!initRes.ok) {
    return c.json({ error: 'Failed to initialize multiplayer room.' }, 500);
  }

  await c.env.DB
    .prepare(
      `INSERT INTO active_rooms (
         room_code, host_user_id, title, mode, max_players, current_players, status, is_public, created_at, updated_at
       ) VALUES (?, ?, ?, ?, ?, 0, 'waiting', ?, ?, ?)`
    )
    .bind(roomCode, authUser.sub, title, mode, maxPlayers, isPublic, nowMs, nowMs)
    .run();

  await recordUsageDelta(
    c.env.DB,
    { d1Reads: 1, d1Writes: 1, roomsCreated: 1, doRequests: 1 },
    nowMs
  );

  return c.json(
    {
      roomCode,
      wsPath: `/rooms/${roomCode}/ws`,
      room: {
        roomCode,
        hostUserId: authUser.sub,
        title,
        mode,
        maxPlayers,
        currentPlayers: 0,
        status: 'waiting',
        isPublic: isPublic === 1,
        targetKills,
        matchDurationSec,
        createdAt: nowMs,
      },
    },
    201
  );
});

roomRoutes.post('/rooms/:code/join', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  const roomCode = validateRoomCode(c.req.param('code'));
  if (!roomCode) {
    return c.json({ error: 'Invalid room code format.' }, 400);
  }

  const roomRow = await c.env.DB
    .prepare('SELECT room_code, title, mode, max_players, status FROM active_rooms WHERE room_code = ?')
    .bind(roomCode)
    .first<{
      room_code: string;
      title: string;
      mode: string;
      max_players: number;
      status: string;
    }>();

  if (!roomRow || roomRow.status === 'closed') {
    return c.json({ error: 'Room not found.' }, 404);
  }

  const doId = c.env.GAME_ROOMS.idFromName(roomCode);
  const stub = c.env.GAME_ROOMS.get(doId);
  const checkRes = await stub.fetch('https://room.internal/internal/check-join', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ userId: authUser.sub }),
  });

  const checkBody = await checkRes.json<{
    canJoin: boolean;
    reason?: string;
    currentPlayers: number;
    maxPlayers: number;
    status: string;
  }>();

  await recordUsageDelta(c.env.DB, { d1Reads: 1, doRequests: 1 });

  if (!checkRes.ok || !checkBody.canJoin) {
    return c.json({ error: checkBody.reason ?? 'Cannot join room.' }, 409);
  }

  return c.json({
    roomCode,
    wsPath: `/rooms/${roomCode}/ws`,
    room: {
      roomCode,
      title: roomRow.title,
      mode: roomRow.mode,
      maxPlayers: checkBody.maxPlayers,
      currentPlayers: checkBody.currentPlayers,
      status: checkBody.status,
    },
  });
});

roomRoutes.get('/rooms/:code/ws', async (c) => {
  const upgradeHeader = c.req.header('Upgrade');
  if (!upgradeHeader || upgradeHeader.toLowerCase() !== 'websocket') {
    return c.json({ error: 'Expected WebSocket upgrade.' }, 426);
  }

  const roomCode = validateRoomCode(c.req.param('code'));
  if (!roomCode) {
    return c.json({ error: 'Invalid room code format.' }, 400);
  }

  const token =
    extractBearerToken(c.req.header('Authorization')) ??
    (typeof c.req.query('token') === 'string' ? c.req.query('token')! : null);
  if (!token) {
    return c.json({ error: 'Authentication token required.' }, 401);
  }

  const authResult = await authenticateUserToken(token, c.env);
  if (!authResult.ok) {
    if (authResult.reason === 'banned') {
      return c.json(
        {
          error: 'Account is suspended.',
          banned: true,
          banReason: authResult.banReason ?? null,
        },
        403
      );
    }
    return c.json({ error: 'Invalid or expired session token.' }, 401);
  }
  const authUser = authResult.payload;

  const roomRow = await c.env.DB
    .prepare('SELECT room_code, status FROM active_rooms WHERE room_code = ?')
    .bind(roomCode)
    .first<{ room_code: string; status: string }>();
  if (!roomRow || roomRow.status === 'closed') {
    return c.json({ error: 'Room not found.' }, 404);
  }

  const profileRow = await c.env.DB
    .prepare('SELECT display_name FROM profiles WHERE user_id = ?')
    .bind(authUser.sub)
    .first<{ display_name: string }>();

  const displayName = profileRow?.display_name ?? authUser.username;

  await recordUsageDelta(c.env.DB, { d1Reads: 3, doRequests: 1 });

  const doId = c.env.GAME_ROOMS.idFromName(roomCode);
  const stub = c.env.GAME_ROOMS.get(doId);

  const forwardHeaders = new Headers(c.req.raw.headers);
  forwardHeaders.set('x-room-user-id', authUser.sub);
  forwardHeaders.set('x-room-username', authUser.username);
  forwardHeaders.set('x-room-display-name', encodeURIComponent(displayName));

  const forwardReq = new Request(`https://room.internal/ws`, {
    method: 'GET',
    headers: forwardHeaders,
  });

  return stub.fetch(forwardReq);
});

export default roomRoutes;
