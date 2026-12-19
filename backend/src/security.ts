import type { AuthTokenPayload, Env, GameMode } from './types';

const PBKDF2_ITERATIONS = 100_000;
const SALT_BYTES = 16;
const HASH_BITS = 256;
const TOKEN_TTL_SECONDS = 7 * 24 * 60 * 60; // 7 days
const RATE_LIMIT_WINDOW_MS = 15 * 60 * 1000; // 15 minutes
const RATE_LIMIT_MAX_FAILURES = 5;
const RATE_LIMIT_LOCK_MS = 15 * 60 * 1000; // 15 minutes

const EPHEMERAL_SECRET_KEY = '__SAVANNA_DEV_JWT_SECRET__';

function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]!);
  }
  return btoa(binary);
}

function base64ToBytes(b64: string): Uint8Array {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function bytesToBase64Url(bytes: Uint8Array): string {
  return bytesToBase64(bytes).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}

function base64UrlToBytes(b64url: string): Uint8Array {
  const padded = b64url.replace(/-/g, '+').replace(/_/g, '/') +
    '='.repeat((4 - (b64url.length % 4)) % 4);
  return base64ToBytes(padded);
}

function textToBytes(text: string): Uint8Array {
  return new TextEncoder().encode(text);
}

export function constantTimeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i]! ^ b[i]!;
  }
  return diff === 0;
}

export function getJwtSecret(env: Pick<Env, 'JWT_SECRET' | 'ENVIRONMENT'>): string {
  const configured = env.JWT_SECRET?.trim();
  if (configured && configured.length >= 32) {
    return configured;
  }
  if (env.ENVIRONMENT === 'production') {
    throw new Error('JWT_SECRET must be configured with at least 32 characters in production.');
  }
  const g = globalThis as Record<string, unknown>;
  const existing = g[EPHEMERAL_SECRET_KEY];
  if (typeof existing === 'string' && existing.length >= 32) {
    return existing;
  }
  const random = new Uint8Array(32);
  crypto.getRandomValues(random);
  const generated = bytesToBase64Url(random);
  g[EPHEMERAL_SECRET_KEY] = generated;
  return generated;
}

export async function hashPassword(
  password: string,
  providedSaltB64?: string
): Promise<{ hashB64: string; saltB64: string }> {
  const saltBytes = providedSaltB64
    ? base64ToBytes(providedSaltB64)
    : crypto.getRandomValues(new Uint8Array(SALT_BYTES));

  const keyMaterial = await crypto.subtle.importKey(
    'raw',
    textToBytes(password),
    { name: 'PBKDF2' },
    false,
    ['deriveBits']
  );

  const derived = await crypto.subtle.deriveBits(
    {
      name: 'PBKDF2',
      salt: saltBytes,
      iterations: PBKDF2_ITERATIONS,
      hash: 'SHA-256',
    },
    keyMaterial,
    HASH_BITS
  );

  return {
    hashB64: bytesToBase64(new Uint8Array(derived)),
    saltB64: bytesToBase64(saltBytes),
  };
}

export async function verifyPassword(
  password: string,
  expectedHashB64: string,
  saltB64: string
): Promise<boolean> {
  try {
    const computed = await hashPassword(password, saltB64);
    return constantTimeEqual(
      base64ToBytes(computed.hashB64),
      base64ToBytes(expectedHashB64)
    );
  } catch {
    return false;
  }
}

async function importHmacKey(secret: string): Promise<CryptoKey> {
  return crypto.subtle.importKey(
    'raw',
    textToBytes(secret),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign', 'verify']
  );
}

export async function signJwt(
  params: { userId: string; username: string; sessionVersion: number; ttlSeconds?: number },
  secret: string,
  nowMs: number = Date.now()
): Promise<{ token: string; payload: AuthTokenPayload }> {
  const iat = Math.floor(nowMs / 1000);
  const exp = iat + (params.ttlSeconds ?? TOKEN_TTL_SECONDS);
  const payload: AuthTokenPayload = {
    sub: params.userId,
    username: params.username,
    sv: params.sessionVersion,
    jti: crypto.randomUUID(),
    iat,
    exp,
  };

  const headerSegment = bytesToBase64Url(textToBytes(JSON.stringify({ alg: 'HS256', typ: 'JWT' })));
  const payloadSegment = bytesToBase64Url(textToBytes(JSON.stringify(payload)));
  const signingInput = `${headerSegment}.${payloadSegment}`;

  const key = await importHmacKey(secret);
  const sigBuffer = await crypto.subtle.sign('HMAC', key, textToBytes(signingInput));
  const sigSegment = bytesToBase64Url(new Uint8Array(sigBuffer));

  return {
    token: `${signingInput}.${sigSegment}`,
    payload,
  };
}

export async function verifyJwt(
  token: string,
  secret: string,
  nowMs: number = Date.now()
): Promise<AuthTokenPayload | null> {
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  const [headerSeg, payloadSeg, sigSeg] = parts;
  if (!headerSeg || !payloadSeg || !sigSeg) return null;

  try {
    const headerJson = new TextDecoder().decode(base64UrlToBytes(headerSeg));
    const header = JSON.parse(headerJson) as { alg?: string; typ?: string };
    if (header.alg !== 'HS256' || header.typ !== 'JWT') return null;

    const key = await importHmacKey(secret);
    const sigBytes = base64UrlToBytes(sigSeg);
    const validSig = await crypto.subtle.verify(
      'HMAC',
      key,
      sigBytes,
      textToBytes(`${headerSeg}.${payloadSeg}`)
    );
    if (!validSig) return null;

    const payloadJson = new TextDecoder().decode(base64UrlToBytes(payloadSeg));
    const payload = JSON.parse(payloadJson) as Partial<AuthTokenPayload>;
    if (
      typeof payload.sub !== 'string' ||
      typeof payload.username !== 'string' ||
      typeof payload.sv !== 'number' ||
      typeof payload.jti !== 'string' ||
      typeof payload.iat !== 'number' ||
      typeof payload.exp !== 'number'
    ) {
      return null;
    }

    const nowSec = Math.floor(nowMs / 1000);
    if (payload.exp <= nowSec) {
      return null;
    }
    return payload as AuthTokenPayload;
  } catch {
    return null;
  }
}

export function validateUsername(
  raw: unknown
): { ok: true; username: string; normalized: string } | { ok: false; error: string } {
  if (typeof raw !== 'string') {
    return { ok: false, error: 'Username is required.' };
  }
  const trimmed = raw.trim();
  if (trimmed.length < 3 || trimmed.length > 24) {
    return { ok: false, error: 'Username must be between 3 and 24 characters.' };
  }
  if (!/^[A-Za-z0-9][A-Za-z0-9_-]{1,22}[A-Za-z0-9]$/.test(trimmed)) {
    return {
      ok: false,
      error: 'Username may contain letters, numbers, underscores, and hyphens (no leading/trailing symbol).',
    };
  }
  return { ok: true, username: trimmed, normalized: trimmed.toLowerCase() };
}

export function validatePassword(
  raw: unknown
): { ok: true; password: string } | { ok: false; error: string } {
  if (typeof raw !== 'string') {
    return { ok: false, error: 'Password is required.' };
  }
  if (raw.length < 8 || raw.length > 128) {
    return { ok: false, error: 'Password must be between 8 and 128 characters.' };
  }
  if (!/[A-Za-z]/.test(raw) || !/[0-9]/.test(raw)) {
    return { ok: false, error: 'Password must include at least one letter and one number.' };
  }
  return { ok: true, password: raw };
}

export function validateDisplayName(
  raw: unknown
): { ok: true; displayName: string } | { ok: false; error: string } {
  if (typeof raw !== 'string') {
    return { ok: false, error: 'Display name must be a string.' };
  }
  const cleaned = raw.replace(/[\u0000-\u001F\u007F]/g, '').trim();
  if (cleaned.length < 2 || cleaned.length > 32) {
    return { ok: false, error: 'Display name must be between 2 and 32 characters.' };
  }
  return { ok: true, displayName: cleaned };
}

export const OFFICIAL_OWNER_EMAIL_NORM = 'thpro2202@gmail.com';

export function isOfficialOwnerEmail(emailNorm: string | null | undefined): boolean {
  return typeof emailNorm === 'string' && emailNorm.trim().toLowerCase() === OFFICIAL_OWNER_EMAIL_NORM;
}

export function validateEmail(
  raw: unknown
): { ok: true; email: string; normalized: string } | { ok: false; error: string } {
  if (typeof raw !== 'string') {
    return { ok: false, error: 'Email must be a string.' };
  }
  const cleaned = raw.replace(/[\u0000-\u001F\u007F]/g, '').trim();
  if (cleaned.length < 5 || cleaned.length > 254) {
    return { ok: false, error: 'Email must be between 5 and 254 characters.' };
  }
  if (!/^[^\s@<>]+@[^\s@<>]+\.[^\s@<>]{2,}$/.test(cleaned)) {
    return { ok: false, error: 'Invalid email format.' };
  }
  return {
    ok: true,
    email: cleaned,
    normalized: cleaned.toLowerCase(),
  };
}

export function validateRoomCode(raw: unknown): string | null {
  if (typeof raw !== 'string') return null;
  const upper = raw.trim().toUpperCase();
  return /^[A-HJ-NP-Z2-9]{6}$/.test(upper) ? upper : null;
}

export function generateRoomCode(): string {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const rand = crypto.getRandomValues(new Uint8Array(6));
  let code = '';
  for (let i = 0; i < 6; i++) {
    code += alphabet[rand[i]! % alphabet.length]!;
  }
  return code;
}

export function validateGameMode(raw: unknown): GameMode | null {
  if (raw === 'shooter' || raw === 'parkour') return raw;
  return null;
}

export function isFiniteNumberInRange(val: unknown, min: number, max: number): val is number {
  return typeof val === 'number' && Number.isFinite(val) && val >= min && val <= max;
}

export async function hashClientIp(ip: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', textToBytes(ip));
  return bytesToBase64Url(new Uint8Array(digest)).slice(0, 24);
}

export interface RateLimitDecision {
  allowed: boolean;
  retryAfterSeconds: number;
}

export function computeRateLimitState(
  existing: { failed_count: number; window_start: number; locked_until: number } | null,
  nowMs: number
): { locked: boolean; retryAfterSeconds: number; nextWindowStart: number; currentCount: number } {
  if (!existing) {
    return { locked: false, retryAfterSeconds: 0, nextWindowStart: nowMs, currentCount: 0 };
  }
  if (existing.locked_until > nowMs) {
    return {
      locked: true,
      retryAfterSeconds: Math.max(1, Math.ceil((existing.locked_until - nowMs) / 1000)),
      nextWindowStart: existing.window_start,
      currentCount: existing.failed_count,
    };
  }
  if (nowMs - existing.window_start > RATE_LIMIT_WINDOW_MS) {
    return { locked: false, retryAfterSeconds: 0, nextWindowStart: nowMs, currentCount: 0 };
  }
  return {
    locked: false,
    retryAfterSeconds: 0,
    nextWindowStart: existing.window_start,
    currentCount: existing.failed_count,
  };
}

export async function checkLoginRateLimit(
  db: D1Database,
  keys: string[],
  nowMs: number = Date.now()
): Promise<RateLimitDecision> {
  for (const key of keys) {
    const row = await db
      .prepare('SELECT failed_count, window_start, locked_until FROM login_attempts WHERE attempt_key = ?')
      .bind(key)
      .first<{ failed_count: number; window_start: number; locked_until: number }>();
    const state = computeRateLimitState(row ?? null, nowMs);
    if (state.locked) {
      return { allowed: false, retryAfterSeconds: state.retryAfterSeconds };
    }
  }
  return { allowed: true, retryAfterSeconds: 0 };
}

export async function recordFailedLoginAttempt(
  db: D1Database,
  keys: string[],
  nowMs: number = Date.now()
): Promise<void> {
  for (const key of keys) {
    const row = await db
      .prepare('SELECT failed_count, window_start, locked_until FROM login_attempts WHERE attempt_key = ?')
      .bind(key)
      .first<{ failed_count: number; window_start: number; locked_until: number }>();

    const state = computeRateLimitState(row ?? null, nowMs);
    const nextCount = state.currentCount + 1;
    const lockedUntil = nextCount >= RATE_LIMIT_MAX_FAILURES ? nowMs + RATE_LIMIT_LOCK_MS : 0;

    await db
      .prepare(
        `INSERT INTO login_attempts (attempt_key, failed_count, window_start, locked_until, updated_at)
         VALUES (?, ?, ?, ?, ?)
         ON CONFLICT(attempt_key) DO UPDATE SET
           failed_count = excluded.failed_count,
           window_start = excluded.window_start,
           locked_until = excluded.locked_until,
           updated_at = excluded.updated_at`
      )
      .bind(key, nextCount, state.nextWindowStart, lockedUntil, nowMs)
      .run();
  }
}

export async function clearLoginRateLimit(db: D1Database, keys: string[]): Promise<void> {
  for (const key of keys) {
    await db.prepare('DELETE FROM login_attempts WHERE attempt_key = ?').bind(key).run();
  }
}

export async function checkAndConsumeAdminRateLimit(
  db: D1Database,
  key: string,
  maxRequests: number = 120,
  windowMs: number = 60_000,
  nowMs: number = Date.now()
): Promise<RateLimitDecision> {
  const row = await db
    .prepare('SELECT failed_count, window_start, locked_until FROM login_attempts WHERE attempt_key = ?')
    .bind(key)
    .first<{ failed_count: number; window_start: number; locked_until: number }>();

  const inWindow = row && nowMs - row.window_start < windowMs;
  const currentCount = inWindow ? row.failed_count : 0;
  const windowStart = inWindow ? row.window_start : nowMs;

  if (row && row.locked_until > nowMs) {
    return {
      allowed: false,
      retryAfterSeconds: Math.max(1, Math.ceil((row.locked_until - nowMs) / 1000)),
    };
  }

  const nextCount = currentCount + 1;
  const lockedUntil = nextCount > maxRequests ? windowStart + windowMs : 0;

  await db
    .prepare(
      `INSERT INTO login_attempts (attempt_key, failed_count, window_start, locked_until, updated_at)
       VALUES (?, ?, ?, ?, ?)
       ON CONFLICT(attempt_key) DO UPDATE SET
         failed_count = excluded.failed_count,
         window_start = excluded.window_start,
         locked_until = excluded.locked_until,
         updated_at = excluded.updated_at`
    )
    .bind(key, nextCount, windowStart, lockedUntil, nowMs)
    .run();

  if (lockedUntil > nowMs) {
    return {
      allowed: false,
      retryAfterSeconds: Math.max(1, Math.ceil((lockedUntil - nowMs) / 1000)),
    };
  }

  return { allowed: true, retryAfterSeconds: 0 };
}
