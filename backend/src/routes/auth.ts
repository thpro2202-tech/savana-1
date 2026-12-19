import { Hono } from 'hono';
import { requireAuth } from '../middleware/auth';
import {
  checkLoginRateLimit,
  clearLoginRateLimit,
  getJwtSecret,
  hashClientIp,
  hashPassword,
  recordFailedLoginAttempt,
  signJwt,
  validateDisplayName,
  validatePassword,
  validateUsername,
  verifyPassword,
} from '../security';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const authRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

authRoutes.post('/register', async (c) => {
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const userCheck = validateUsername(body.username);
  if (!userCheck.ok) {
    return c.json({ error: userCheck.error }, 400);
  }

  const passCheck = validatePassword(body.password);
  if (!passCheck.ok) {
    return c.json({ error: passCheck.error }, 400);
  }

  let displayName = userCheck.username;
  if (body.displayName !== undefined) {
    const dnCheck = validateDisplayName(body.displayName);
    if (!dnCheck.ok) {
      return c.json({ error: dnCheck.error }, 400);
    }
    displayName = dnCheck.displayName;
  }

  const preferredLang = body.preferredLang === 'en' ? 'en' : 'fa';

  const existing = await c.env.DB
    .prepare('SELECT id FROM users WHERE username_norm = ?')
    .bind(userCheck.normalized)
    .first<{ id: string }>();

  if (existing) {
    return c.json({ error: 'Username is already taken.' }, 409);
  }

  const nowMs = Date.now();
  const userId = crypto.randomUUID();
  const { hashB64, saltB64 } = await hashPassword(passCheck.password);

  await c.env.DB.batch([
    c.env.DB
      .prepare(
        `INSERT INTO users (id, username, username_norm, password_hash, password_salt, session_version, created_at, last_login_at)
         VALUES (?, ?, ?, ?, ?, 1, ?, ?)`
      )
      .bind(userId, userCheck.username, userCheck.normalized, hashB64, saltB64, nowMs, nowMs),
    c.env.DB
      .prepare(
        `INSERT INTO profiles (user_id, display_name, avatar_accent, bio, preferred_lang, created_at, updated_at)
         VALUES (?, ?, 'cyan', '', ?, ?, ?)`
      )
      .bind(userId, displayName, preferredLang, nowMs, nowMs),
    c.env.DB
      .prepare(
        `INSERT INTO player_stats (user_id, matches_played, wins, kills, deaths, headshots, total_score, updated_at)
         VALUES (?, 0, 0, 0, 0, 0, 0, ?)`
      )
      .bind(userId, nowMs),
  ]);

  await recordUsageDelta(c.env.DB, { authOps: 1, d1Reads: 1, d1Writes: 3 }, nowMs);

  const secret = getJwtSecret(c.env);
  const { token, payload } = await signJwt(
    { userId, username: userCheck.username, sessionVersion: 1 },
    secret,
    nowMs
  );

  return c.json(
    {
      token,
      expiresAt: payload.exp * 1000,
      user: {
        id: userId,
        username: userCheck.username,
        displayName,
        preferredLang,
        avatarAccent: 'cyan',
      },
    },
    201
  );
});

authRoutes.post('/login', async (c) => {
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const userCheck = validateUsername(body.username);
  if (!userCheck.ok || typeof body.password !== 'string' || body.password.length === 0) {
    return c.json({ error: 'Invalid username or password.' }, 400);
  }

  const clientIp =
    c.req.header('CF-Connecting-IP') ??
    c.req.header('X-Forwarded-For')?.split(',')[0]?.trim() ??
    'unknown';
  const ipHash = await hashClientIp(clientIp);
  const rateKeys = [`pair:${ipHash}:${userCheck.normalized}`];
  const nowMs = Date.now();

  const rateDecision = await checkLoginRateLimit(c.env.DB, rateKeys, nowMs);
  if (!rateDecision.allowed) {
    c.header('Retry-After', String(rateDecision.retryAfterSeconds));
    return c.json(
      {
        error: 'Too many failed login attempts. Please wait before trying again.',
        retryAfterSeconds: rateDecision.retryAfterSeconds,
      },
      429
    );
  }

  const userRow = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, u.password_hash, u.password_salt, u.session_version,
              p.display_name, p.avatar_accent, p.preferred_lang
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       WHERE u.username_norm = ?`
    )
    .bind(userCheck.normalized)
    .first<{
      id: string;
      username: string;
      password_hash: string;
      password_salt: string;
      session_version: number;
      display_name: string;
      avatar_accent: string;
      preferred_lang: string;
    }>();

  if (!userRow) {
    // Perform dummy PBKDF2 work to reduce user-enumeration timing discrepancy
    await hashPassword(body.password);
    await recordFailedLoginAttempt(c.env.DB, rateKeys, nowMs);
    await recordUsageDelta(c.env.DB, { authOps: 1, d1Reads: 3, d1Writes: 2 }, nowMs);
    return c.json({ error: 'Invalid username or password.' }, 401);
  }

  const passwordValid = await verifyPassword(
    body.password,
    userRow.password_hash,
    userRow.password_salt
  );
  if (!passwordValid) {
    await recordFailedLoginAttempt(c.env.DB, rateKeys, nowMs);
    await recordUsageDelta(c.env.DB, { authOps: 1, d1Reads: 3, d1Writes: 2 }, nowMs);
    return c.json({ error: 'Invalid username or password.' }, 401);
  }

  await clearLoginRateLimit(c.env.DB, rateKeys);
  await c.env.DB
    .prepare('UPDATE users SET last_login_at = ? WHERE id = ?')
    .bind(nowMs, userRow.id)
    .run();
  await recordUsageDelta(c.env.DB, { authOps: 1, d1Reads: 3, d1Writes: 3 }, nowMs);

  const secret = getJwtSecret(c.env);
  const { token, payload } = await signJwt(
    {
      userId: userRow.id,
      username: userRow.username,
      sessionVersion: userRow.session_version,
    },
    secret,
    nowMs
  );

  return c.json({
    token,
    expiresAt: payload.exp * 1000,
    user: {
      id: userRow.id,
      username: userRow.username,
      displayName: userRow.display_name,
      preferredLang: userRow.preferred_lang,
      avatarAccent: userRow.avatar_accent,
    },
  });
});

authRoutes.post('/logout', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  const nowMs = Date.now();
  const nowSec = Math.floor(nowMs / 1000);

  await c.env.DB.batch([
    c.env.DB
      .prepare(
        `INSERT OR IGNORE INTO revoked_tokens (jti, user_id, expires_at, revoked_at)
         VALUES (?, ?, ?, ?)`
      )
      .bind(authUser.jti, authUser.sub, authUser.exp, nowMs),
    c.env.DB
      .prepare('DELETE FROM revoked_tokens WHERE expires_at < ?')
      .bind(nowSec),
  ]);

  await recordUsageDelta(c.env.DB, { authOps: 1, d1Writes: 1 }, nowMs);
  return c.json({ loggedOut: true });
});

authRoutes.get('/me', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  const row = await c.env.DB
    .prepare(
      `SELECT u.id, u.username, u.created_at, u.last_login_at,
              p.display_name, p.avatar_accent, p.bio, p.preferred_lang,
              s.matches_played, s.wins, s.kills, s.deaths, s.headshots, s.total_score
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
    }>();

  if (!row) {
    return c.json({ error: 'Account not found.' }, 404);
  }

  await recordUsageDelta(c.env.DB, { d1Reads: 3 });

  return c.json({
    user: {
      id: row.id,
      username: row.username,
      displayName: row.display_name,
      avatarAccent: row.avatar_accent,
      bio: row.bio,
      preferredLang: row.preferred_lang,
      createdAt: row.created_at,
      lastLoginAt: row.last_login_at,
    },
    stats: {
      matchesPlayed: row.matches_played,
      wins: row.wins,
      kills: row.kills,
      deaths: row.deaths,
      headshots: row.headshots,
      totalScore: row.total_score,
    },
  });
});

export default authRoutes;
