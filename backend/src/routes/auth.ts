import { Hono } from 'hono';
import { requireAuth } from '../middleware/auth';
import {
  checkLoginRateLimit,
  clearLoginRateLimit,
  getJwtSecret,
  hashClientIp,
  hashPassword,
  isOfficialOwnerEmail,
  recordFailedLoginAttempt,
  signJwt,
  validateDisplayName,
  validateEmail,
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

  let email: string | null = null;
  let emailNorm: string | null = null;
  if (body.email !== undefined && body.email !== null && String(body.email).trim() !== '') {
    const emailCheck = validateEmail(body.email);
    if (!emailCheck.ok) {
      return c.json({ error: emailCheck.error }, 400);
    }
    email = emailCheck.email;
    emailNorm = emailCheck.normalized;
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

  const existing = emailNorm
    ? await c.env.DB
        .prepare('SELECT id, username_norm, email_norm FROM users WHERE username_norm = ? OR email_norm = ?')
        .bind(userCheck.normalized, emailNorm)
        .first<{ id: string; username_norm: string; email_norm: string | null }>()
    : await c.env.DB
        .prepare('SELECT id, username_norm, email_norm FROM users WHERE username_norm = ?')
        .bind(userCheck.normalized)
        .first<{ id: string; username_norm: string; email_norm: string | null }>();

  if (existing) {
    if (emailNorm && existing.email_norm === emailNorm) {
      return c.json({ error: 'Email is already registered.' }, 409);
    }
    return c.json({ error: 'Username is already taken.' }, 409);
  }

  const nowMs = Date.now();
  const userId = crypto.randomUUID();
  const { hashB64, saltB64 } = await hashPassword(passCheck.password);

  // Public registration ALWAYS enforces role = 'player' (never accepts role from request body)
  await c.env.DB.batch([
    c.env.DB
      .prepare(
        `INSERT INTO users (id, username, username_norm, email, email_norm, password_hash, password_salt, role, session_version, created_at, last_login_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, 'player', 1, ?, ?)`
      )
      .bind(userId, userCheck.username, userCheck.normalized, email, emailNorm, hashB64, saltB64, nowMs, nowMs),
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
        email,
        displayName,
        preferredLang,
        avatarAccent: 'cyan',
        role: 'player',
        isOwner: false,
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

  const rawIdentifier =
    typeof body.email === 'string' && body.email.trim().length > 0
      ? body.email
      : typeof body.identifier === 'string' && body.identifier.trim().length > 0
        ? body.identifier
        : body.username;

  if (typeof rawIdentifier !== 'string' || typeof body.password !== 'string' || body.password.length === 0) {
    return c.json({ error: 'Invalid credentials.' }, 400);
  }

  const trimmedIdentifier = rawIdentifier.trim();
  const usingEmail = trimmedIdentifier.includes('@');

  let normalizedLookup = '';
  if (usingEmail) {
    const emailCheck = validateEmail(trimmedIdentifier);
    if (!emailCheck.ok) {
      return c.json({ error: 'Invalid username or password.' }, 400);
    }
    normalizedLookup = emailCheck.normalized;
  } else {
    const userCheck = validateUsername(trimmedIdentifier);
    if (!userCheck.ok) {
      return c.json({ error: 'Invalid username or password.' }, 400);
    }
    normalizedLookup = userCheck.normalized;
  }

  const clientIp =
    c.req.header('CF-Connecting-IP') ??
    c.req.header('X-Forwarded-For')?.split(',')[0]?.trim() ??
    'unknown';
  const ipHash = await hashClientIp(clientIp);
  const rateKeys = [`pair:${ipHash}:${normalizedLookup}`];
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
      `SELECT u.id, u.username, u.email, u.email_norm, u.password_hash, u.password_salt, u.session_version,
              u.role, u.is_banned, u.ban_reason,
              p.display_name, p.avatar_accent, p.preferred_lang
       FROM users u
       JOIN profiles p ON p.user_id = u.id
       WHERE ${usingEmail ? 'u.email_norm = ?' : 'u.username_norm = ?'}`
    )
    .bind(normalizedLookup)
    .first<{
      id: string;
      username: string;
      email: string | null;
      email_norm: string | null;
      password_hash: string;
      password_salt: string;
      session_version: number;
      role: string;
      is_banned: number;
      ban_reason: string | null;
      display_name: string;
      avatar_accent: string;
      preferred_lang: string;
    }>();

  if (!userRow) {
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

  if (userRow.is_banned === 1) {
    await clearLoginRateLimit(c.env.DB, rateKeys);
    await recordUsageDelta(c.env.DB, { authOps: 1, d1Reads: 3, d1Writes: 1 }, nowMs);
    return c.json(
      {
        error: 'Account is suspended.',
        banned: true,
        banReason: userRow.ban_reason ?? null,
      },
      403
    );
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

  const isOwner = userRow.role === 'admin' && isOfficialOwnerEmail(userRow.email_norm);

  return c.json({
    token,
    expiresAt: payload.exp * 1000,
    user: {
      id: userRow.id,
      username: userRow.username,
      email: userRow.email,
      displayName: userRow.display_name,
      preferredLang: userRow.preferred_lang,
      avatarAccent: userRow.avatar_accent,
      role: isOwner ? 'admin' : 'player',
      isOwner,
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
      `SELECT u.id, u.username, u.email, u.email_norm, u.role, u.created_at, u.last_login_at,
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
      email: string | null;
      email_norm: string | null;
      role: string;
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

  const isOwner = row.role === 'admin' && isOfficialOwnerEmail(row.email_norm);

  return c.json({
    user: {
      id: row.id,
      username: row.username,
      email: row.email,
      role: isOwner ? 'admin' : 'player',
      isOwner,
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
