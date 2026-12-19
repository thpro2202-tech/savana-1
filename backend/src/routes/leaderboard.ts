import { Hono } from 'hono';
import { requireAuth } from '../middleware/auth';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const leaderboardRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

function parseLimit(raw: string | undefined, defaultLimit = 50, maxLimit = 100): number {
  const n = Number(raw);
  if (!Number.isFinite(n) || !Number.isInteger(n)) return defaultLimit;
  return Math.max(1, Math.min(maxLimit, n));
}

function sanitizeCourseId(raw: string | undefined): string {
  if (!raw) return 'default';
  const cleaned = raw.trim().toLowerCase();
  return /^[a-z0-9_-]{1,32}$/.test(cleaned) ? cleaned : 'default';
}

leaderboardRoutes.get('/leaderboard', async (c) => {
  const metric = c.req.query('metric') ?? 'kills';
  const limit = parseLimit(c.req.query('limit'));
  const courseId = sanitizeCourseId(c.req.query('courseId'));

  if (metric === 'parkour') {
    const result = await c.env.DB
      .prepare(
        `SELECT pr.user_id, u.username, p.display_name, p.avatar_accent,
                pr.course_id, pr.best_time_ms, pr.checkpoints_cleared, pr.achieved_at
         FROM parkour_records pr
         JOIN users u ON u.id = pr.user_id
         JOIN profiles p ON p.user_id = pr.user_id
         WHERE pr.course_id = ?
         ORDER BY pr.best_time_ms ASC, pr.achieved_at ASC
         LIMIT ?`
      )
      .bind(courseId, limit)
      .all<{
        user_id: string;
        username: string;
        display_name: string;
        avatar_accent: string;
        course_id: string;
        best_time_ms: number;
        checkpoints_cleared: number;
        achieved_at: number;
      }>();

    await recordUsageDelta(c.env.DB, { d1Reads: result.results.length + 1 });

    return c.json({
      metric: 'parkour',
      courseId,
      entries: result.results.map((r, idx) => ({
        rank: idx + 1,
        userId: r.user_id,
        username: r.username,
        displayName: r.display_name,
        avatarAccent: r.avatar_accent,
        bestTimeMs: r.best_time_ms,
        checkpointsCleared: r.checkpoints_cleared,
        achievedAt: r.achieved_at,
      })),
    });
  }

  let sql: string;
  let normalizedMetric: 'kills' | 'wins' | 'score';
  switch (metric) {
    case 'wins':
      normalizedMetric = 'wins';
      sql = `SELECT s.user_id, u.username, p.display_name, p.avatar_accent,
                    s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
             FROM player_stats s
             JOIN users u ON u.id = s.user_id
             JOIN profiles p ON p.user_id = s.user_id
             ORDER BY s.wins DESC, s.kills DESC
             LIMIT ?`;
      break;
    case 'score':
      normalizedMetric = 'score';
      sql = `SELECT s.user_id, u.username, p.display_name, p.avatar_accent,
                    s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
             FROM player_stats s
             JOIN users u ON u.id = s.user_id
             JOIN profiles p ON p.user_id = s.user_id
             ORDER BY s.total_score DESC, s.kills DESC
             LIMIT ?`;
      break;
    case 'kills':
    default:
      normalizedMetric = 'kills';
      sql = `SELECT s.user_id, u.username, p.display_name, p.avatar_accent,
                    s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
             FROM player_stats s
             JOIN users u ON u.id = s.user_id
             JOIN profiles p ON p.user_id = s.user_id
             ORDER BY s.kills DESC, s.wins DESC
             LIMIT ?`;
      break;
  }

  const result = await c.env.DB
    .prepare(sql)
    .bind(limit)
    .all<{
      user_id: string;
      username: string;
      display_name: string;
      avatar_accent: string;
      matches_played: number;
      wins: number;
      kills: number;
      deaths: number;
      headshots: number;
      total_score: number;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: result.results.length + 1 });

  return c.json({
    metric: normalizedMetric,
    entries: result.results.map((r, idx) => ({
      rank: idx + 1,
      userId: r.user_id,
      username: r.username,
      displayName: r.display_name,
      avatarAccent: r.avatar_accent,
      matchesPlayed: r.matches_played,
      wins: r.wins,
      kills: r.kills,
      deaths: r.deaths,
      headshots: r.headshots,
      totalScore: r.total_score,
    })),
  });
});

leaderboardRoutes.get('/leaderboard/parkour', async (c) => {
  const courseId = sanitizeCourseId(c.req.query('courseId'));
  const limit = parseLimit(c.req.query('limit'));
  const result = await c.env.DB
    .prepare(
      `SELECT pr.user_id, u.username, p.display_name, p.avatar_accent,
              pr.course_id, pr.best_time_ms, pr.checkpoints_cleared, pr.achieved_at
       FROM parkour_records pr
       JOIN users u ON u.id = pr.user_id
       JOIN profiles p ON p.user_id = pr.user_id
       WHERE pr.course_id = ?
       ORDER BY pr.best_time_ms ASC, pr.achieved_at ASC
       LIMIT ?`
    )
    .bind(courseId, limit)
    .all<{
      user_id: string;
      username: string;
      display_name: string;
      avatar_accent: string;
      course_id: string;
      best_time_ms: number;
      checkpoints_cleared: number;
      achieved_at: number;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: result.results.length + 1 });

  return c.json({
    metric: 'parkour',
    courseId,
    entries: result.results.map((r, idx) => ({
      rank: idx + 1,
      userId: r.user_id,
      username: r.username,
      displayName: r.display_name,
      avatarAccent: r.avatar_accent,
      bestTimeMs: r.best_time_ms,
      checkpointsCleared: r.checkpoints_cleared,
      achievedAt: r.achieved_at,
    })),
  });
});

leaderboardRoutes.post('/parkour/record', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const courseId = sanitizeCourseId(typeof body.courseId === 'string' ? body.courseId : 'default');
  const timeMs = body.bestTimeMs;
  if (typeof timeMs !== 'number' || !Number.isInteger(timeMs) || timeMs < 1_000 || timeMs > 3_600_000) {
    return c.json({ error: 'bestTimeMs must be an integer between 1000 and 3600000.' }, 400);
  }

  const checkpointsCleared =
    typeof body.checkpointsCleared === 'number' &&
    Number.isInteger(body.checkpointsCleared) &&
    body.checkpointsCleared >= 0 &&
    body.checkpointsCleared <= 100
      ? body.checkpointsCleared
      : 0;

  const nowMs = Date.now();
  const existing = await c.env.DB
    .prepare('SELECT id, best_time_ms, checkpoints_cleared, achieved_at FROM parkour_records WHERE user_id = ? AND course_id = ?')
    .bind(authUser.sub, courseId)
    .first<{ id: string; best_time_ms: number; checkpoints_cleared: number; achieved_at: number }>();

  let isNewPersonalBest = false;
  let storedTimeMs = timeMs;
  let storedCheckpoints = checkpointsCleared;
  let achievedAt = nowMs;

  if (!existing) {
    isNewPersonalBest = true;
    await c.env.DB
      .prepare(
        `INSERT INTO parkour_records (id, user_id, course_id, best_time_ms, checkpoints_cleared, achieved_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)`
      )
      .bind(crypto.randomUUID(), authUser.sub, courseId, timeMs, checkpointsCleared, nowMs, nowMs)
      .run();
  } else if (timeMs < existing.best_time_ms) {
    isNewPersonalBest = true;
    await c.env.DB
      .prepare(
        `UPDATE parkour_records
         SET best_time_ms = ?, checkpoints_cleared = ?, achieved_at = ?, updated_at = ?
         WHERE id = ?`
      )
      .bind(timeMs, checkpointsCleared, nowMs, nowMs, existing.id)
      .run();
  } else {
    storedTimeMs = existing.best_time_ms;
    storedCheckpoints = existing.checkpoints_cleared;
    achievedAt = existing.achieved_at;
  }

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: isNewPersonalBest ? 1 : 0 }, nowMs);

  return c.json({
    isNewPersonalBest,
    record: {
      courseId,
      bestTimeMs: storedTimeMs,
      checkpointsCleared: storedCheckpoints,
      achievedAt,
    },
  });
});

leaderboardRoutes.get('/matches/history', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  const limit = parseLimit(c.req.query('limit'), 20, 50);

  const rows = await c.env.DB
    .prepare(
      `SELECT mh.id AS match_id, mh.room_code, mh.mode, mh.started_at, mh.ended_at,
              mh.duration_ms, mh.winner_user_id, mh.player_count,
              mp.kills, mp.deaths, mp.headshots, mp.score, mp.placement
       FROM match_players mp
       JOIN match_history mh ON mh.id = mp.match_id
       WHERE mp.user_id = ?
       ORDER BY mh.ended_at DESC
       LIMIT ?`
    )
    .bind(authUser.sub, limit)
    .all<{
      match_id: string;
      room_code: string;
      mode: string;
      started_at: number;
      ended_at: number;
      duration_ms: number;
      winner_user_id: string | null;
      player_count: number;
      kills: number;
      deaths: number;
      headshots: number;
      score: number;
      placement: number;
    }>();

  await recordUsageDelta(c.env.DB, { d1Reads: rows.results.length + 1 });

  return c.json({
    matches: rows.results.map((r) => ({
      matchId: r.match_id,
      roomCode: r.room_code,
      mode: r.mode,
      startedAt: r.started_at,
      endedAt: r.ended_at,
      durationMs: r.duration_ms,
      winnerUserId: r.winner_user_id,
      won: r.winner_user_id === authUser.sub,
      playerCount: r.player_count,
      kills: r.kills,
      deaths: r.deaths,
      headshots: r.headshots,
      score: r.score,
      placement: r.placement,
    })),
  });
});

export default leaderboardRoutes;
