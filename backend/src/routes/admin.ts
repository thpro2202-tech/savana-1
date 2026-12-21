import { Hono } from 'hono';
import { rateLimitAdminApi, requireAdmin, requireAuth } from '../middleware/auth';
import { isOfficialOwnerEmail, validateRoomCode } from '../security';
import type { AppVariables, Env } from '../types';
import { getFreeTierUsageSnapshot, recordUsageDelta } from '../usage';
import adminContentRoutes from './adminContent';

const adminRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

adminRoutes.use('*', requireAuth, requireAdmin, rateLimitAdminApi);
adminRoutes.route('/content', adminContentRoutes);

function sanitizeText(raw: unknown, maxLen: number): string {
  if (typeof raw !== 'string') return '';
  return raw.replace(/[\u0000-\u001F\u007F]/g, '').trim().slice(0, maxLen);
}

async function writeAuditLog(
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

adminRoutes.get('/overview', async (c) => {
  const nowMs = Date.now();
  const activeCutoff = nowMs - 15 * 60 * 1000;
  const staleRoomCutoff = nowMs - 2 * 60 * 60 * 1000;

  const dbStart = Date.now();
  const healthRow = await c.env.DB.prepare('SELECT 1 AS ok').first<{ ok: number }>();
  const d1LatencyMs = Date.now() - dbStart;

  const [
    userCounts,
    recentOnlineUsers,
    roomAgg,
    matchCountRow,
    killSumRow,
    recentUsersRows,
    usageSnapshot,
  ] = await Promise.all([
    c.env.DB
      .prepare(
        `SELECT COUNT(*) AS total_users,
                SUM(CASE WHEN is_banned = 1 THEN 1 ELSE 0 END) AS banned_users,
                SUM(CASE WHEN role = 'admin' THEN 1 ELSE 0 END) AS admin_users
         FROM users`
      )
      .first<{ total_users: number; banned_users: number | null; admin_users: number | null }>(),
    c.env.DB
      .prepare('SELECT COUNT(*) AS cnt FROM users WHERE is_banned = 0 AND last_login_at >= ?')
      .bind(activeCutoff)
      .first<{ cnt: number }>(),
    c.env.DB
      .prepare(
        `SELECT COUNT(*) AS active_rooms,
                COALESCE(SUM(current_players), 0) AS players_in_rooms
         FROM active_rooms
         WHERE status IN ('waiting', 'in_progress') AND updated_at >= ?`
      )
      .bind(staleRoomCutoff)
      .first<{ active_rooms: number; players_in_rooms: number | null }>(),
    c.env.DB.prepare('SELECT COUNT(*) AS cnt FROM match_history').first<{ cnt: number }>(),
    c.env.DB
      .prepare('SELECT COALESCE(SUM(kills), 0) AS total_kills FROM player_stats')
      .first<{ total_kills: number | null }>(),
    c.env.DB
      .prepare(
        `SELECT u.id, u.username, u.role, u.is_banned, u.created_at, u.last_login_at,
                p.display_name
         FROM users u
         JOIN profiles p ON p.user_id = u.id
         ORDER BY u.created_at DESC
         LIMIT 8`
      )
      .all<{
        id: string;
        username: string;
        role: string;
        is_banned: number;
        created_at: number;
        last_login_at: number | null;
        display_name: string;
      }>(),
    getFreeTierUsageSnapshot(c.env.DB, nowMs),
  ]);

  await recordUsageDelta(c.env.DB, { d1Reads: 16 }, nowMs);

  const playersInRooms = Number(roomAgg?.players_in_rooms ?? 0);
  const recentActive = Number(recentOnlineUsers?.cnt ?? 0);

  return c.json({
    overview: {
      totalUsers: Number(userCounts?.total_users ?? 0),
      bannedUsers: Number(userCounts?.banned_users ?? 0),
      adminUsers: Number(userCounts?.admin_users ?? 0),
      onlineActivePlayers: Math.max(playersInRooms, recentActive),
      playersInRooms,
      activeRooms: Number(roomAgg?.active_rooms ?? 0),
      totalCompletedMatches: Number(matchCountRow?.cnt ?? 0),
      totalEliminations: Number(killSumRow?.total_kills ?? 0),
    },
    recentRegistrations: recentUsersRows.results.map((r) => ({
      id: r.id,
      username: r.username,
      displayName: r.display_name,
      role: r.role === 'admin' ? 'admin' : 'player',
      isBanned: r.is_banned === 1,
      createdAt: r.created_at,
      lastLoginAt: r.last_login_at,
    })),
    serverHealth: {
      status: healthRow?.ok === 1 ? 'ok' : 'degraded',
      apiVersion: c.env.API_VERSION ?? '1.0.0',
      environment: c.env.ENVIRONMENT ?? 'development',
      databaseConnected: healthRow?.ok === 1,
      d1LatencyMs,
      timestamp: new Date(nowMs).toISOString(),
    },
    usage: usageSnapshot,
  });
});

adminRoutes.get('/users', async (c) => {
  const query = sanitizeText(c.req.query('q'), 40).toLowerCase();
  const status = c.req.query('status') ?? 'all';
  const rawLimit = Number.parseInt(c.req.query('limit') ?? '25', 10);
  const rawOffset = Number.parseInt(c.req.query('offset') ?? '0', 10);
  const limit = Number.isFinite(rawLimit) ? Math.min(Math.max(rawLimit, 1), 50) : 25;
  const offset = Number.isFinite(rawOffset) ? Math.max(rawOffset, 0) : 0;

  const whereParts: string[] = [];
  const bindings: unknown[] = [];

  if (query.length > 0) {
    const likePattern = `%${query}%`;
    whereParts.push('(u.username_norm LIKE ? OR COALESCE(u.email_norm, \'\') LIKE ? OR LOWER(p.display_name) LIKE ?)');
    bindings.push(likePattern, likePattern, likePattern);
  }

  if (status === 'banned') {
    whereParts.push('u.is_banned = 1');
  } else if (status === 'active') {
    whereParts.push('u.is_banned = 0');
  } else if (status === 'admins') {
    whereParts.push("u.role = 'admin'");
  }

  const whereClause = whereParts.length > 0 ? `WHERE ${whereParts.join(' AND ')}` : '';

  const totalRow = await c.env.DB
    .prepare(
      `SELECT COUNT(*) AS cnt
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       ${whereClause}`
    )
    .bind(...bindings)
    .first<{ cnt: number }>();

  const rows = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, u.email, u.email_norm, u.role, u.is_banned, u.ban_reason, u.banned_at,
              u.created_at, u.last_login_at,
              p.display_name, p.preferred_lang, p.avatar_accent,
              s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       JOIN player_stats s ON s.user_id = u.id
       ${whereClause}
       ORDER BY u.created_at DESC
       LIMIT ? OFFSET ?`
    )
    .bind(...bindings, limit, offset)
    .all<{
      id: string;
      username: string;
      email: string | null;
      email_norm: string | null;
      role: string;
      is_banned: number;
      ban_reason: string | null;
      banned_at: number | null;
      created_at: number;
      last_login_at: number | null;
      display_name: string;
      preferred_lang: string;
      avatar_accent: string;
      matches_played: number;
      wins: number;
      kills: number;
      deaths: number;
      headshots: number;
      total_score: number;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 2 });

  return c.json({
    total: Number(totalRow?.cnt ?? 0),
    limit,
    offset,
    users: rows.results.map((r) => {
      const isOwner = r.role === 'admin' && isOfficialOwnerEmail(r.email_norm);
      return {
        id: r.id,
        username: r.username,
        email: r.email,
        displayName: r.display_name,
        preferredLang: r.preferred_lang,
        avatarAccent: r.avatar_accent,
        role: isOwner ? 'admin' : 'player',
        isOwner,
        isBanned: r.is_banned === 1,
        banReason: r.ban_reason,
        bannedAt: r.banned_at,
        createdAt: r.created_at,
        lastLoginAt: r.last_login_at,
        stats: {
          matchesPlayed: r.matches_played,
          wins: r.wins,
          kills: r.kills,
          deaths: r.deaths,
          headshots: r.headshots,
          totalScore: r.total_score,
        },
      };
    }),
  });
});

adminRoutes.get('/users/:id', async (c) => {
  const userId = c.req.param('id').trim();
  if (!userId || userId.length > 64) {
    return c.json({ error: 'Invalid user ID.' }, 400);
  }

  const userRow = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, u.email, u.email_norm, u.role, u.is_banned, u.ban_reason, u.banned_at, u.banned_by,
              u.created_at, u.last_login_at,
              p.display_name, p.avatar_accent, p.bio, p.preferred_lang,
              s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score,
              cs.save_version, cs.updated_at AS cloud_save_updated_at
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       JOIN player_stats s ON s.user_id = u.id
       LEFT JOIN cloud_saves cs ON cs.user_id = u.id
       WHERE u.id = ?`
    )
    .bind(userId)
    .first<{
      id: string;
      username: string;
      email: string | null;
      email_norm: string | null;
      role: string;
      is_banned: number;
      ban_reason: string | null;
      banned_at: number | null;
      banned_by: string | null;
      created_at: number;
      last_login_at: number | null;
      display_name: string;
      avatar_accent: string;
      bio: string;
      preferred_lang: string;
      matches_played: number;
      wins: number;
      kills: number;
      deaths: number;
      headshots: number;
      total_score: number;
      save_version: number | null;
      cloud_save_updated_at: number | null;
    }>();

  if (!userRow) {
    return c.json({ error: 'User not found.' }, 404);
  }

  const [parkourRows, matchRows] = await Promise.all([
    c.env.DB
      .prepare(
        `SELECT id, course_id, best_time_ms, checkpoints_cleared, achieved_at, updated_at
         FROM parkour_records
         WHERE user_id = ?
         ORDER BY best_time_ms ASC`
      )
      .bind(userId)
      .all<{
        id: string;
        course_id: string;
        best_time_ms: number;
        checkpoints_cleared: number;
        achieved_at: number;
        updated_at: number;
      }>(),
    c.env.DB
      .prepare(
        `SELECT mh.id, mh.room_code, mh.mode, mh.ended_at, mh.duration_ms, mh.winner_user_id,
                mp.kills, mp.deaths, mp.headshots, mp.score, mp.placement
         FROM match_players mp
         JOIN match_history mh ON mh.id = mp.match_id
         WHERE mp.user_id = ?
         ORDER BY mh.ended_at DESC
         LIMIT 15`
      )
      .bind(userId)
      .all<{
        id: string;
        room_code: string;
        mode: string;
        ended_at: number;
        duration_ms: number;
        winner_user_id: string | null;
        kills: number;
        deaths: number;
        headshots: number;
        score: number;
        placement: number;
      }>(),
  ]);

  await recordUsageDelta(c.env.DB, {
    d1Reads: 3 + parkourRows.results.length + matchRows.results.length,
  });

  const isOwner = userRow.role === 'admin' && isOfficialOwnerEmail(userRow.email_norm);

  return c.json({
    user: {
      id: userRow.id,
      username: userRow.username,
      email: userRow.email,
      displayName: userRow.display_name,
      avatarAccent: userRow.avatar_accent,
      bio: userRow.bio,
      preferredLang: userRow.preferred_lang,
      role: isOwner ? 'admin' : 'player',
      isOwner,
      isBanned: userRow.is_banned === 1,
      banReason: userRow.ban_reason,
      bannedAt: userRow.banned_at,
      bannedBy: userRow.banned_by,
      createdAt: userRow.created_at,
      lastLoginAt: userRow.last_login_at,
      hasCloudSave: userRow.save_version !== null,
      cloudSaveVersion: userRow.save_version,
      cloudSaveUpdatedAt: userRow.cloud_save_updated_at,
    },
    stats: {
      matchesPlayed: userRow.matches_played,
      wins: userRow.wins,
      kills: userRow.kills,
      deaths: userRow.deaths,
      headshots: userRow.headshots,
      totalScore: userRow.total_score,
    },
    parkourRecords: parkourRows.results.map((p) => ({
      id: p.id,
      courseId: p.course_id,
      bestTimeMs: p.best_time_ms,
      checkpointsCleared: p.checkpoints_cleared,
      achievedAt: p.achieved_at,
      updatedAt: p.updated_at,
    })),
    recentMatches: matchRows.results.map((m) => ({
      matchId: m.id,
      roomCode: m.room_code,
      mode: m.mode,
      endedAt: m.ended_at,
      durationMs: m.duration_ms,
      won: m.winner_user_id === userId,
      kills: m.kills,
      deaths: m.deaths,
      headshots: m.headshots,
      score: m.score,
      placement: m.placement,
    })),
  });
});

adminRoutes.post('/users/:id/ban', async (c) => {
  const authUser = c.get('authUser');
  const targetId = c.req.param('id').trim();
  if (!targetId) {
    return c.json({ error: 'User ID is required.' }, 400);
  }

  let body: Record<string, unknown> = {};
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeText(body.reason, 280);
  if (reason.length < 3) {
    return c.json({ error: 'Ban reason must be at least 3 characters.' }, 400);
  }

  if (targetId === authUser.sub) {
    return c.json({ error: 'Administrators cannot ban their own account.' }, 400);
  }

  const target = await c.env.DB
    .prepare('SELECT id, username, email_norm, role, is_banned FROM users WHERE id = ?')
    .bind(targetId)
    .first<{ id: string; username: string; email_norm: string | null; role: string; is_banned: number }>();

  if (!target) {
    return c.json({ error: 'User not found.' }, 404);
  }

  if (target.role === 'admin' || isOfficialOwnerEmail(target.email_norm)) {
    await writeAuditLog(c.env.DB, {
      adminUserId: authUser.sub,
      adminUsername: authUser.username,
      actionType: 'user_ban',
      targetType: 'user',
      targetId: target.id,
      reason,
      details: { targetUsername: target.username, rejected: 'target_is_owner_admin' },
      result: 'rejected',
    });
    return c.json({ error: 'Cannot ban the official owner account.' }, 403);
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE users
       SET is_banned = 1,
           ban_reason = ?,
           banned_at = ?,
           banned_by = ?,
           session_version = session_version + 1
       WHERE id = ?`
    )
    .bind(reason, nowMs, authUser.sub, target.id)
    .run();

  await writeAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'user_ban',
    targetType: 'user',
    targetId: target.id,
    reason,
    details: { targetUsername: target.username, previouslyBanned: target.is_banned === 1 },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 2 }, nowMs);

  return c.json({
    ok: true,
    user: {
      id: target.id,
      username: target.username,
      isBanned: true,
      banReason: reason,
      bannedAt: nowMs,
    },
  });
});

adminRoutes.post('/users/:id/unban', async (c) => {
  const authUser = c.get('authUser');
  const targetId = c.req.param('id').trim();
  if (!targetId) {
    return c.json({ error: 'User ID is required.' }, 400);
  }

  let body: Record<string, unknown> = {};
  try {
    const text = await c.req.text();
    if (text.trim().length > 0) {
      body = JSON.parse(text) as Record<string, unknown>;
    }
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeText(body.reason, 280) || 'Suspension lifted by administrator.';
  const target = await c.env.DB
    .prepare('SELECT id, username, is_banned FROM users WHERE id = ?')
    .bind(targetId)
    .first<{ id: string; username: string; is_banned: number }>();

  if (!target) {
    return c.json({ error: 'User not found.' }, 404);
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE users
       SET is_banned = 0,
           ban_reason = NULL,
           banned_at = NULL,
           banned_by = NULL
       WHERE id = ?`
    )
    .bind(target.id)
    .run();

  await writeAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'user_unban',
    targetType: 'user',
    targetId: target.id,
    reason,
    details: { targetUsername: target.username, previouslyBanned: target.is_banned === 1 },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 2 }, nowMs);

  return c.json({
    ok: true,
    user: {
      id: target.id,
      username: target.username,
      isBanned: false,
    },
  });
});

adminRoutes.get('/rooms', async (c) => {
  const statusFilter = c.req.query('status') ?? 'all';
  const whereClause =
    statusFilter === 'active'
      ? "WHERE ar.status IN ('waiting', 'in_progress')"
      : '';

  const rows = await c.env.DB
    .prepare(
      `SELECT ar.room_code, ar.host_user_id, ar.title, ar.mode, ar.max_players,
              ar.current_players, ar.status, ar.is_public, ar.created_at, ar.updated_at,
              u.username AS host_username, p.display_name AS host_display_name
       FROM active_rooms ar
       JOIN users u ON u.id = ar.host_user_id
       JOIN profiles p ON p.user_id = ar.host_user_id
       ${whereClause}
       ORDER BY ar.updated_at DESC
       LIMIT 35`
    )
    .all<{
      room_code: string;
      host_user_id: string;
      title: string;
      mode: string;
      max_players: number;
      current_players: number;
      status: string;
      is_public: number;
      created_at: number;
      updated_at: number;
      host_username: string;
      host_display_name: string;
    }>();

  let doInspected = 0;
  const rooms = await Promise.all(
    rows.results.map(async (r) => {
      let liveState: {
        initialized: boolean;
        connectedSockets: number;
        players: Array<{
          userId: string;
          username: string;
          displayName: string;
          slotIndex: number;
          connected: boolean;
          ready: boolean;
          alive: boolean;
          kills: number;
          deaths: number;
          score: number;
        }>;
      } | null = null;

      if (r.status === 'waiting' || r.status === 'in_progress') {
        try {
          doInspected += 1;
          const doId = c.env.GAME_ROOMS.idFromName(r.room_code);
          const stub = c.env.GAME_ROOMS.get(doId);
          const stateRes = await stub.fetch('https://room.internal/internal/state');
          if (stateRes.ok) {
            liveState = await stateRes.json();
          }
        } catch {
          liveState = null;
        }
      }

      return {
        roomCode: r.room_code,
        hostUserId: r.host_user_id,
        hostUsername: r.host_username,
        hostDisplayName: r.host_display_name,
        title: r.title,
        mode: r.mode,
        maxPlayers: r.max_players,
        currentPlayers: liveState?.initialized ? liveState.players.length : r.current_players,
        connectedSockets: liveState?.connectedSockets ?? 0,
        status: r.status,
        isPublic: r.is_public === 1,
        createdAt: r.created_at,
        updatedAt: r.updated_at,
        players: liveState?.players ?? [],
      };
    })
  );

  await recordUsageDelta(c.env.DB, {
    d1Reads: rows.results.length + 1,
    doRequests: doInspected,
  });

  return c.json({ rooms });
});

adminRoutes.post('/rooms/:code/close', async (c) => {
  const authUser = c.get('authUser');
  const roomCode = validateRoomCode(c.req.param('code'));
  if (!roomCode) {
    return c.json({ error: 'Invalid room code format.' }, 400);
  }

  let body: Record<string, unknown> = {};
  try {
    const text = await c.req.text();
    if (text.trim().length > 0) {
      body = JSON.parse(text) as Record<string, unknown>;
    }
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeText(body.reason, 180) || 'Room closed by administrator.';
  const roomRow = await c.env.DB
    .prepare('SELECT room_code, title, status FROM active_rooms WHERE room_code = ?')
    .bind(roomCode)
    .first<{ room_code: string; title: string; status: string }>();

  if (!roomRow) {
    return c.json({ error: 'Room not found.' }, 404);
  }

  const nowMs = Date.now();
  const doId = c.env.GAME_ROOMS.idFromName(roomCode);
  const stub = c.env.GAME_ROOMS.get(doId);
  const closeRes = await stub.fetch('https://room.internal/internal/close', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ reason }),
  });

  let disconnectedSockets = 0;
  if (closeRes.ok) {
    const closeJson = await closeRes.json<{ disconnectedSockets?: number }>();
    disconnectedSockets = closeJson.disconnectedSockets ?? 0;
  }

  await c.env.DB
    .prepare('UPDATE active_rooms SET status = ?, current_players = 0, updated_at = ? WHERE room_code = ?')
    .bind('closed', nowMs, roomCode)
    .run();

  await writeAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'room_close',
    targetType: 'room',
    targetId: roomCode,
    reason,
    details: {
      roomTitle: roomRow.title,
      previousStatus: roomRow.status,
      disconnectedSockets,
    },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(
    c.env.DB,
    { d1Reads: 1, d1Writes: 2, doRequests: 1 },
    nowMs
  );

  return c.json({
    ok: true,
    roomCode,
    status: 'closed',
    disconnectedSockets,
  });
});

adminRoutes.get('/matches', async (c) => {
  const rawLimit = Number.parseInt(c.req.query('limit') ?? '20', 10);
  const limit = Number.isFinite(rawLimit) ? Math.min(Math.max(rawLimit, 1), 40) : 20;

  const matchRows = await c.env.DB
    .prepare(
      `SELECT mh.id, mh.room_code, mh.mode, mh.started_at, mh.ended_at, mh.duration_ms,
              mh.winner_user_id, mh.player_count,
              wu.username AS winner_username, wp.display_name AS winner_display_name
       FROM match_history mh
       LEFT JOIN users wu ON wu.id = mh.winner_user_id
       LEFT JOIN profiles wp ON wp.user_id = mh.winner_user_id
       ORDER BY mh.ended_at DESC
       LIMIT ?`
    )
    .bind(limit)
    .all<{
      id: string;
      room_code: string;
      mode: string;
      started_at: number;
      ended_at: number;
      duration_ms: number;
      winner_user_id: string | null;
      player_count: number;
      winner_username: string | null;
      winner_display_name: string | null;
    }>();

  const matches = await Promise.all(
    matchRows.results.map(async (m) => {
      const players = await c.env.DB
        .prepare(
          `SELECT mp.user_id, u.username, p.display_name, mp.kills, mp.deaths, mp.headshots, mp.score, mp.placement
           FROM match_players mp
           JOIN users u ON u.id = mp.user_id
           JOIN profiles p ON p.user_id = mp.user_id
           WHERE mp.match_id = ?
           ORDER BY mp.placement ASC`
        )
        .bind(m.id)
        .all<{
          user_id: string;
          username: string;
          display_name: string;
          kills: number;
          deaths: number;
          headshots: number;
          score: number;
          placement: number;
        }>();

      return {
        matchId: m.id,
        roomCode: m.room_code,
        mode: m.mode,
        startedAt: m.started_at,
        endedAt: m.ended_at,
        durationMs: m.duration_ms,
        playerCount: m.player_count,
        winnerUserId: m.winner_user_id,
        winnerUsername: m.winner_username,
        winnerDisplayName: m.winner_display_name,
        players: players.results.map((pl) => ({
          userId: pl.user_id,
          username: pl.username,
          displayName: pl.display_name,
          kills: pl.kills,
          deaths: pl.deaths,
          headshots: pl.headshots,
          score: pl.score,
          placement: pl.placement,
        })),
      };
    })
  );

  await recordUsageDelta(c.env.DB, { d1Reads: matchRows.results.length * 4 + 1 });

  return c.json({ matches });
});

adminRoutes.get('/leaderboard', async (c) => {
  const [shooterRows, parkourRows, recentMatchesRows] = await Promise.all([
    c.env.DB
      .prepare(
        `SELECT s.user_id, u.username, u.is_banned, p.display_name,
                s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
         FROM player_stats s
         JOIN users u ON u.id = s.user_id
         JOIN profiles p ON p.user_id = s.user_id
         ORDER BY s.kills DESC, s.wins DESC, s.total_score DESC
         LIMIT 25`
      )
      .all<{
        user_id: string;
        username: string;
        is_banned: number;
        display_name: string;
        matches_played: number;
        wins: number;
        kills: number;
        deaths: number;
        headshots: number;
        total_score: number;
      }>(),
    c.env.DB
      .prepare(
        `SELECT pr.id, pr.user_id, u.username, u.is_banned, p.display_name,
                pr.course_id, pr.best_time_ms, pr.checkpoints_cleared, pr.achieved_at
         FROM parkour_records pr
         JOIN users u ON u.id = pr.user_id
         JOIN profiles p ON p.user_id = pr.user_id
         ORDER BY pr.best_time_ms ASC
         LIMIT 25`
      )
      .all<{
        id: string;
        user_id: string;
        username: string;
        is_banned: number;
        display_name: string;
        course_id: string;
        best_time_ms: number;
        checkpoints_cleared: number;
        achieved_at: number;
      }>(),
    c.env.DB
      .prepare(
        `SELECT mh.id, mh.room_code, mh.mode, mh.ended_at, mh.duration_ms, mh.player_count,
                wu.username AS winner_username, wp.display_name AS winner_display_name
         FROM match_history mh
         LEFT JOIN users wu ON wu.id = mh.winner_user_id
         LEFT JOIN profiles wp ON wp.user_id = mh.winner_user_id
         ORDER BY mh.ended_at DESC
         LIMIT 15`
      )
      .all<{
        id: string;
        room_code: string;
        mode: string;
        ended_at: number;
        duration_ms: number;
        player_count: number;
        winner_username: string | null;
        winner_display_name: string | null;
      }>(),
  ]);

  await recordUsageDelta(c.env.DB, {
    d1Reads: shooterRows.results.length + parkourRows.results.length + recentMatchesRows.results.length + 3,
  });

  return c.json({
    shooterRankings: shooterRows.results.map((r, idx) => ({
      rank: idx + 1,
      userId: r.user_id,
      username: r.username,
      displayName: r.display_name,
      isBanned: r.is_banned === 1,
      matchesPlayed: r.matches_played,
      wins: r.wins,
      kills: r.kills,
      deaths: r.deaths,
      headshots: r.headshots,
      totalScore: r.total_score,
    })),
    parkourRecords: parkourRows.results.map((r, idx) => ({
      rank: idx + 1,
      recordId: r.id,
      userId: r.user_id,
      username: r.username,
      displayName: r.display_name,
      isBanned: r.is_banned === 1,
      courseId: r.course_id,
      bestTimeMs: r.best_time_ms,
      checkpointsCleared: r.checkpoints_cleared,
      achievedAt: r.achieved_at,
    })),
    recentMatches: recentMatchesRows.results.map((m) => ({
      matchId: m.id,
      roomCode: m.room_code,
      mode: m.mode,
      endedAt: m.ended_at,
      durationMs: m.duration_ms,
      playerCount: m.player_count,
      winnerUsername: m.winner_username,
      winnerDisplayName: m.winner_display_name,
    })),
  });
});

adminRoutes.post('/leaderboard/parkour/:recordId/remove', async (c) => {
  const authUser = c.get('authUser');
  const recordId = c.req.param('recordId').trim();
  if (!recordId) {
    return c.json({ error: 'Record ID is required.' }, 400);
  }

  let body: Record<string, unknown> = {};
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeText(body.reason, 240);
  if (reason.length < 3) {
    return c.json({ error: 'Moderation reason must be at least 3 characters.' }, 400);
  }

  const existing = await c.env.DB
    .prepare(
      `SELECT pr.id, pr.user_id, pr.course_id, pr.best_time_ms, u.username
       FROM parkour_records pr
       JOIN users u ON u.id = pr.user_id
       WHERE pr.id = ?`
    )
    .bind(recordId)
    .first<{
      id: string;
      user_id: string;
      course_id: string;
      best_time_ms: number;
      username: string;
    }>();

  if (!existing) {
    return c.json({ error: 'Parkour record not found.' }, 404);
  }

  const nowMs = Date.now();
  await c.env.DB.prepare('DELETE FROM parkour_records WHERE id = ?').bind(recordId).run();

  await writeAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'parkour_record_remove',
    targetType: 'parkour_record',
    targetId: existing.id,
    reason,
    details: {
      userId: existing.user_id,
      username: existing.username,
      courseId: existing.course_id,
      removedBestTimeMs: existing.best_time_ms,
    },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 2 }, nowMs);

  return c.json({ ok: true, removedRecordId: existing.id });
});

adminRoutes.post('/leaderboard/stats/:userId/reset', async (c) => {
  const authUser = c.get('authUser');
  const targetUserId = c.req.param('userId').trim();
  if (!targetUserId) {
    return c.json({ error: 'User ID is required.' }, 400);
  }

  let body: Record<string, unknown> = {};
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const reason = sanitizeText(body.reason, 240);
  if (reason.length < 3) {
    return c.json({ error: 'Moderation reason must be at least 3 characters.' }, 400);
  }

  const existing = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
       FROM users u
       JOIN player_stats s ON s.user_id = u.id
       WHERE u.id = ?`
    )
    .bind(targetUserId)
    .first<{
      id: string;
      username: string;
      matches_played: number;
      wins: number;
      kills: number;
      deaths: number;
      headshots: number;
      total_score: number;
    }>();

  if (!existing) {
    return c.json({ error: 'Player stats not found.' }, 404);
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE player_stats
       SET matches_played = 0, wins = 0, kills = 0, deaths = 0, headshots = 0, total_score = 0, updated_at = ?
       WHERE user_id = ?`
    )
    .bind(nowMs, targetUserId)
    .run();

  await writeAuditLog(c.env.DB, {
    adminUserId: authUser.sub,
    adminUsername: authUser.username,
    actionType: 'player_stats_reset',
    targetType: 'user',
    targetId: existing.id,
    reason,
    details: {
      username: existing.username,
      previousStats: {
        matchesPlayed: existing.matches_played,
        wins: existing.wins,
        kills: existing.kills,
        deaths: existing.deaths,
        headshots: existing.headshots,
        totalScore: existing.total_score,
      },
    },
    result: 'success',
    nowMs,
  });

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 2 }, nowMs);

  return c.json({ ok: true, userId: existing.id });
});

adminRoutes.get('/usage', async (c) => {
  const nowMs = Date.now();
  const dbStart = Date.now();
  let dbConnected = false;
  try {
    const row = await c.env.DB.prepare('SELECT 1 AS ok').first<{ ok: number }>();
    dbConnected = row?.ok === 1;
  } catch {
    dbConnected = false;
  }
  const d1LatencyMs = Date.now() - dbStart;

  const [usage, recentDaysRows] = await Promise.all([
    getFreeTierUsageSnapshot(c.env.DB, nowMs),
    c.env.DB
      .prepare(
        `SELECT day_key, http_requests, auth_ops, d1_reads, d1_writes, rooms_created, matches_completed, api_errors, do_requests
         FROM usage_counters
         ORDER BY day_key DESC
         LIMIT 7`
      )
      .all<{
        day_key: string;
        http_requests: number;
        auth_ops: number;
        d1_reads: number;
        d1_writes: number;
        rooms_created: number;
        matches_completed: number;
        api_errors: number;
        do_requests: number;
      }>(),
  ]);

  return c.json({
    workerStatus: dbConnected ? 'healthy' : 'degraded',
    apiVersion: c.env.API_VERSION ?? '1.0.0',
    environment: c.env.ENVIRONMENT ?? 'development',
    database: {
      connected: dbConnected,
      latencyMs: d1LatencyMs,
    },
    today: usage,
    recentDays: recentDaysRows.results.map((d) => ({
      dayKey: d.day_key,
      httpRequests: d.http_requests,
      authOps: d.auth_ops,
      d1Reads: d.d1_reads,
      d1Writes: d.d1_writes,
      roomsCreated: d.rooms_created,
      matchesCompleted: d.matches_completed,
      apiErrors: d.api_errors,
      doRequests: d.do_requests,
    })),
  });
});

adminRoutes.get('/audit-logs', async (c) => {
  const actionType = sanitizeText(c.req.query('actionType'), 40);
  const rawLimit = Number.parseInt(c.req.query('limit') ?? '40', 10);
  const rawOffset = Number.parseInt(c.req.query('offset') ?? '0', 10);
  const limit = Number.isFinite(rawLimit) ? Math.min(Math.max(rawLimit, 1), 100) : 40;
  const offset = Number.isFinite(rawOffset) ? Math.max(rawOffset, 0) : 0;

  const whereClause = actionType ? 'WHERE action_type = ?' : '';
  const bindings: unknown[] = actionType ? [actionType] : [];

  const totalRow = await c.env.DB
    .prepare(`SELECT COUNT(*) AS cnt FROM admin_audit_logs ${whereClause}`)
    .bind(...bindings)
    .first<{ cnt: number }>();

  const rows = await c.env.DB
    .prepare(
      `SELECT id, admin_user_id, admin_username, action_type, target_type, target_id,
              reason, details_json, result, created_at
       FROM admin_audit_logs
       ${whereClause}
       ORDER BY created_at DESC
       LIMIT ? OFFSET ?`
    )
    .bind(...bindings, limit, offset)
    .all<{
      id: string;
      admin_user_id: string;
      admin_username: string;
      action_type: string;
      target_type: string;
      target_id: string;
      reason: string | null;
      details_json: string | null;
      result: string;
      created_at: number;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 2 });

  return c.json({
    total: Number(totalRow?.cnt ?? 0),
    limit,
    offset,
    logs: rows.results.map((l) => {
      let details: Record<string, unknown> | null = null;
      if (l.details_json) {
        try {
          details = JSON.parse(l.details_json) as Record<string, unknown>;
        } catch {
          details = null;
        }
      }
      return {
        id: l.id,
        adminUserId: l.admin_user_id,
        adminUsername: l.admin_username,
        actionType: l.action_type,
        targetType: l.target_type,
        targetId: l.target_id,
        reason: l.reason,
        details,
        result: l.result,
        createdAt: l.created_at,
      };
    }),
  });
});

export default adminRoutes;
