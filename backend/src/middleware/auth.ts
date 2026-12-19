import type { Context, Next } from 'hono';
import { getJwtSecret, verifyJwt } from '../security';
import type { AppVariables, AuthTokenPayload, Env } from '../types';

export async function authenticateBearerToken(
  token: string,
  env: Env
): Promise<AuthTokenPayload | null> {
  const secret = getJwtSecret(env);
  const payload = await verifyJwt(token, secret);
  if (!payload) return null;

  const userRow = await env.DB
    .prepare('SELECT session_version FROM users WHERE id = ?')
    .bind(payload.sub)
    .first<{ session_version: number }>();

  if (!userRow || userRow.session_version !== payload.sv) {
    return null;
  }

  const revoked = await env.DB
    .prepare('SELECT jti FROM revoked_tokens WHERE jti = ?')
    .bind(payload.jti)
    .first<{ jti: string }>();

  if (revoked) {
    return null;
  }

  return payload;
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

  const payload = await authenticateBearerToken(token, c.env);
  if (!payload) {
    return c.json({ error: 'Invalid or expired session token.' }, 401);
  }

  c.set('authUser', payload);
  await next();
}
