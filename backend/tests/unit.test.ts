import assert from 'node:assert/strict';
import test from 'node:test';
import {
  computeRateLimitState,
  generateRoomCode,
  hashPassword,
  isFiniteNumberInRange,
  isOfficialOwnerEmail,
  OFFICIAL_OWNER_EMAIL_NORM,
  signJwt,
  validateDisplayName,
  validateEmail,
  validatePassword,
  validateRoomCode,
  validateUsername,
  verifyJwt,
  verifyPassword,
} from '../src/security';

test('PBKDF2 password hashing uses unique salts and verifies accurately', async () => {
  const first = await hashPassword('StrongPass99');
  const second = await hashPassword('StrongPass99');

  assert.notEqual(first.saltB64, second.saltB64);
  assert.notEqual(first.hashB64, second.hashB64);
  assert.equal(await verifyPassword('StrongPass99', first.hashB64, first.saltB64), true);
  assert.equal(await verifyPassword('WrongPass99', first.hashB64, first.saltB64), false);
});

test('JWT signing verifies valid tokens and rejects tampering or expiration', async () => {
  const secret = 'test-secret-with-more-than-thirty-two-characters-12345';
  const now = 1_700_000_000_000;
  const { token } = await signJwt(
    { userId: 'user-1', username: 'AliReza', sessionVersion: 1, ttlSeconds: 60 },
    secret,
    now
  );

  const verified = await verifyJwt(token, secret, now + 10_000);
  assert.ok(verified);
  assert.equal(verified.sub, 'user-1');
  assert.equal(verified.username, 'AliReza');
  assert.equal(verified.sv, 1);

  const expired = await verifyJwt(token, secret, now + 61_000);
  assert.equal(expired, null);

  const tampered = `${token.slice(0, -4)}AAAA`;
  assert.equal(await verifyJwt(tampered, secret, now + 10_000), null);
});

test('Input validators enforce username, email, password, display name, and room code rules', () => {
  assert.equal(validateUsername('ab').ok, false);
  assert.equal(validateUsername('-badname').ok, false);
  assert.deepEqual(validateUsername('Kian_FPS01'), {
    ok: true,
    username: 'Kian_FPS01',
    normalized: 'kian_fps01',
  });

  assert.equal(validateEmail('not-an-email').ok, false);
  assert.deepEqual(validateEmail('  THPRO2202@GMAIL.COM '), {
    ok: true,
    email: 'THPRO2202@GMAIL.COM',
    normalized: 'thpro2202@gmail.com',
  });
  assert.equal(isOfficialOwnerEmail(OFFICIAL_OWNER_EMAIL_NORM), true);
  assert.equal(isOfficialOwnerEmail('THPRO2202@gmail.com'), true);
  assert.equal(isOfficialOwnerEmail('other@gmail.com'), false);
  assert.equal(isOfficialOwnerEmail(null), false);

  assert.equal(validatePassword('short1').ok, false);
  assert.equal(validatePassword('onlyletters').ok, false);
  assert.equal(validatePassword('ValidPass123').ok, true);

  assert.equal(validateDisplayName('A').ok, false);
  assert.equal(validateDisplayName('  Sina Strike  ').ok, true);

  const code = generateRoomCode();
  assert.equal(validateRoomCode(code.toLowerCase()), code);
  assert.equal(validateRoomCode('0O1IXX'), null);
});

test('Rate limiter locks after 5 failures and resets after window expires', () => {
  const now = 1_700_000_000_000;
  const initial = computeRateLimitState(null, now);
  assert.equal(initial.locked, false);
  assert.equal(initial.currentCount, 0);

  const locked = computeRateLimitState(
    { failed_count: 5, window_start: now - 30_000, locked_until: now + 120_000 },
    now
  );
  assert.equal(locked.locked, true);
  assert.equal(locked.retryAfterSeconds, 120);

  const expiredWindow = computeRateLimitState(
    { failed_count: 4, window_start: now - 16 * 60_000, locked_until: 0 },
    now
  );
  assert.equal(expiredWindow.locked, false);
  assert.equal(expiredWindow.currentCount, 0);
});

test('Coordinate validation rejects NaN, Infinity, and out-of-arena values', () => {
  assert.equal(isFiniteNumberInRange(12.5, -250, 250), true);
  assert.equal(isFiniteNumberInRange(Number.NaN, -250, 250), false);
  assert.equal(isFiniteNumberInRange(Number.POSITIVE_INFINITY, -250, 250), false);
  assert.equal(isFiniteNumberInRange(999, -250, 250), false);
});
