import type { Context, Next } from 'hono';
import {
  checkAndConsumeAdminRateLimit,
  getJwtSecret,
  hashClientIp,
  isOfficialOwnerEmail,
  verifyJwt,
} from '../security';
import type { AppVariables, AuthTokenPayload, Env, UserRole } from '../types';

export type BearerAuthResult =
  | {
      ok: true;
      payload: AuthTokenPayload;
      role: UserRole;
      emailNorm: string | null;
      isOwner: boolean;
    }
  | { ok: false; reason: 'invalid' | 'banned'; banReason?: string | null };

export async function authenticateUserToken(
  token: string,
  env: Env
): Promise<BearerAuthResult> {
  const secret = getJwtSecret(env);
  const payload = await verifyJwt(token, secret);
  if (!payload) return { ok: false, reason: 'invalid' };

  const userRow = await env.DB
    .prepare('SELECT session_version, role, email_norm, is_banned, ban_reason FROM users WHERE id = ?')
    .bind(payload.sub)
    .first<{
      session_version: number;
      role: string;
      email_norm: string | null;
      is_banned: number;
      ban_reason: string | null;
    }>();

  if (!userRow || userRow.session_version !== payload.sv) {
    return { ok: false, reason: 'invalid' };
  }

  const revoked = await env.DB
    .prepare('SELECT jti FROM revoked_tokens WHERE jti = ?')
    .bind(payload.jti)
    .first<{ jti: string }>();

  if (revoked) {
    return { ok: false, reason: 'invalid' };
  }

  if (userRow.is_banned === 1) {
    return {
      ok: false,
      reason: 'banned',
      banReason: userRow.ban_reason ?? null,
    };
  }

  const isOwner = userRow.role === 'admin' && isOfficialOwnerEmail(userRow.email_norm);
  const effectiveRole: UserRole = isOwner ? 'admin' : 'player';

  return {
    ok: true,
    payload,
    role: effectiveRole,
    emailNorm: userRow.email_norm,
    isOwner,
  };
}

export async function authenticateBearerToken(
  token: string,
  env: Env
): Promise<AuthTokenPayload | null> {
  const result = await authenticateUserToken(token, env);
  return result.ok ? result.payload : null;
}

export function extractBearerToken(authHeader: string | undefined): string | null {
  if (!authHeader) return null;
  const match = /^Bearer\s+([A-Za-z0-9\-_]+\.[A-Za-z0-9\-_]+\.[A-Za-z0-9\-_]+)$/.exec(
    authHeader.trim()
  );
  return match?.[1] ?? null;
}

export async function requireAuth(
  c: Context<{ Bindings: Env; Variables: AppVariables }>,
  next: Next
): Promise<Response | void> {
  const token = extractBearerToken(c.req.header('Authorization'));
  if (!token) {
    return c.json({ error: 'Authentication required.' }, 401);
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

  c.set('authUser', authResult.payload);
  c.set('authRole', authResult.role);
  c.set('authEmailNorm', authResult.emailNorm);
  c.set('isOwner', authResult.isOwner);
  await next();
}

export async function requireAdmin(
  c: Context<{ Bindings: Env; Variables: AppVariables }>,
  next: Next
): Promise<Response | void> {
  const role = c.get('authRole');
  const isOwner = c.get('isOwner');
  const emailNorm = c.get('authEmailNorm');

  // Fail closed: ONLY the verified official owner with provisioned admin role is permitted
  if (role !== 'admin' || !isOwner || !isOfficialOwnerEmail(emailNorm)) {
    return c.json(
      { error: 'Forbidden: exclusive owner administrator access required.' },
      403
    );
  }
  await next();
}

export async function rateLimitAdminApi(
  c: Context<{ Bindings: Env; Variables: AppVariables }>,
  next: Next
): Promise<Response | void> {
  const authUser = c.get('authUser');
  const clientIp =
    c.req.header('CF-Connecting-IP') ??
    c.req.header('X-Forwarded-For')?.split(',')[0]?.trim() ??
    'unknown';
  const ipHash = await hashClientIp(clientIp);
  const key = `admin_rl:${authUser.sub}:${ipHash}`;

  const decision = await checkAndConsumeAdminRateLimit(c.env.DB, key, 180, 60_000);
  if (!decision.allowed) {
    c.header('Retry-After', String(decision.retryAfterSeconds));
    return c.json(
      {
        error: 'Too many admin requests. Please slow down.',
        retryAfterSeconds: decision.retryAfterSeconds,
      },
      429
    );
  }

  await next();
}
