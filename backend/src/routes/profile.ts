import { Hono } from 'hono';
import { requireAuth } from '../middleware/auth';
import { validateDisplayName } from '../security';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const ALLOWED_ACCENTS = new Set(['cyan', 'gold', 'emerald', 'crimson', 'violet']);
const profileRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

profileRoutes.get('/profile', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  const row = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, u.created_at,
              p.display_name, p.avatar_accent, p.bio, p.preferred_lang, p.updated_at,
              s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score,
              (SELECT MIN(pr.best_time_ms) FROM parkour_records pr WHERE pr.user_id = u.id) AS best_parkour_ms
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       JOIN player_stats s ON s.user_id = u.id
       WHERE u.id = ?`
    )
    .bind(authUser.sub)
    .first<{
      id: string;
      username: string;
      created_at: number;
      display_name: string;
      avatar_accent: string;
      bio: string;
      preferred_lang: string;
      updated_at: number;
      matches_played: number;
      wins: number;
      kills: number;
      deaths: number;
      headshots: number;
      total_score: number;
      best_parkour_ms: number | null;
    }>();

  if (!row) {
    return c.json({ error: 'Profile not found.' }, 404);
  }

  await recordUsageDelta(c.env.DB, { d1Reads: 4 });

  return c.json({
    profile: {
      userId: row.id,
      username: row.username,
      displayName: row.display_name,
      avatarAccent: row.avatar_accent,
      bio: row.bio,
      preferredLang: row.preferred_lang,
      createdAt: row.created_at,
      updatedAt: row.updated_at,
    },
    stats: {
      matchesPlayed: row.matches_played,
      wins: row.wins,
      kills: row.kills,
      deaths: row.deaths,
      headshots: row.headshots,
      totalScore: row.total_score,
      bestParkourMs: row.best_parkour_ms,
    },
  });
});

profileRoutes.put('/profile', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const current = await c.env.DB
    .prepare('SELECT display_name, avatar_accent, bio, preferred_lang FROM profiles WHERE user_id = ?')
    .bind(authUser.sub)
    .first<{
      display_name: string;
      avatar_accent: string;
      bio: string;
      preferred_lang: string;
    }>();

  if (!current) {
    return c.json({ error: 'Profile not found.' }, 404);
  }

  let displayName = current.display_name;
  if (body.displayName !== undefined) {
    const check = validateDisplayName(body.displayName);
    if (!check.ok) return c.json({ error: check.error }, 400);
    displayName = check.displayName;
  }

  let avatarAccent = current.avatar_accent;
  if (body.avatarAccent !== undefined) {
    if (typeof body.avatarAccent !== 'string' || !ALLOWED_ACCENTS.has(body.avatarAccent)) {
      return c.json({ error: 'Invalid avatar accent color.' }, 400);
    }
    avatarAccent = body.avatarAccent;
  }

  let bio = current.bio;
  if (body.bio !== undefined) {
    if (typeof body.bio !== 'string') {
      return c.json({ error: 'Bio must be a string.' }, 400);
    }
    const cleanBio = body.bio.replace(/[\u0000-\u001F\u007F]/g, '').trim();
    if (cleanBio.length > 160) {
      return c.json({ error: 'Bio must be 160 characters or fewer.' }, 400);
    }
    bio = cleanBio;
  }

  let preferredLang = current.preferred_lang;
  if (body.preferredLang !== undefined) {
    if (body.preferredLang !== 'fa' && body.preferredLang !== 'en') {
      return c.json({ error: 'preferredLang must be "fa" or "en".' }, 400);
    }
    preferredLang = body.preferredLang;
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `UPDATE profiles
       SET display_name = ?, avatar_accent = ?, bio = ?, preferred_lang = ?, updated_at = ?
       WHERE user_id = ?`
    )
    .bind(displayName, avatarAccent, bio, preferredLang, nowMs, authUser.sub)
    .run();

  await recordUsageDelta(c.env.DB, { d1Reads: 1, d1Writes: 1 }, nowMs);

  return c.json({
    profile: {
      userId: authUser.sub,
      username: authUser.username,
      displayName,
      avatarAccent,
      bio,
      preferredLang,
      updatedAt: nowMs,
    },
  });
});

profileRoutes.get('/stats/:userId', async (c) => {
  const userId = c.req.param('userId');
  if (!/^[0-9a-f-]{36}$/i.test(userId)) {
    return c.json({ error: 'Invalid user ID format.' }, 400);
  }

  const row = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, p.display_name, p.avatar_accent,
              s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score,
              (SELECT MIN(pr.best_time_ms) FROM parkour_records pr WHERE pr.user_id = u.id) AS best_parkour_ms
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       JOIN player_stats s ON s.user_id = u.id
       WHERE u.id = ?`
    )
    .bind(userId)
    .first<{
      id: string;
      username: string;
      display_name: string;
      avatar_accent: string;
      matches_played: number;
      wins: number;
      kills: number;
      deaths: number;
      headshots: number;
      total_score: number;
      best_parkour_ms: number | null;
    }>();

  if (!row) {
    return c.json({ error: 'Player not found.' }, 404);
  }

  await recordUsageDelta(c.env.DB, { d1Reads: 4 });

  return c.json({
    player: {
      userId: row.id,
      username: row.username,
      displayName: row.display_name,
      avatarAccent: row.avatar_accent,
    },
    stats: {
      matchesPlayed: row.matches_played,
      wins: row.wins,
      kills: row.kills,
      deaths: row.deaths,
      headshots: row.headshots,
      totalScore: row.total_score,
      bestParkourMs: row.best_parkour_ms,
    },
  });
});

export default profileRoutes;
