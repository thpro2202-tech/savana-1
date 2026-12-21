import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import {
  BACKEND_ROOT,
  execLocalCliAsync,
  execLocalCliSync,
  resolveLocalCliEntry,
} from '../scripts/local-cli';
import {
  calculateBase64EncodedBytes,
  CMS_D1_APPROX_ROW_LIMIT_BYTES,
  CMS_MAX_D1_BASE64_BYTES,
  CMS_MAX_D1_RAW_ASSET_BYTES,
  CMS_MAX_D1_TOTAL_ENCODED_BYTES,
  CmsPayloadTooLargeError,
  storeCmsAsset,
} from '../src/cms';
import type { Env } from '../src/types';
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

test('Local CLI helper resolves local JS entries, handles spaces in paths, and captures stdout/stderr on failure', async () => {
  const wranglerEntry = resolveLocalCliEntry('wrangler');
  const tsxEntry = resolveLocalCliEntry('tsx');

  assert.equal(wranglerEntry.startsWith(path.join(BACKEND_ROOT, 'node_modules')), true);
  assert.equal(wranglerEntry.endsWith(path.join('wrangler', 'bin', 'wrangler.js')), true);
  assert.equal(tsxEntry.startsWith(path.join(BACKEND_ROOT, 'node_modules')), true);
  assert.equal(tsxEntry.endsWith(path.join('tsx', 'dist', 'cli.mjs')), true);
  assert.equal(fs.existsSync(wranglerEntry), true);
  assert.equal(fs.existsSync(tsxEntry), true);

  // Verify paths containing spaces + stdout/stderr capture when subprocess fails
  const spacedDir = fs.mkdtempSync(path.join(os.tmpdir(), 'savana strike spaces-'));
  const scriptWithSpaces = path.join(spacedDir, 'fail script.ts');
  fs.writeFileSync(
    scriptWithSpaces,
    "console.log('SPACED_OUT:' + process.argv[1]); console.error('SPACED_ERR'); process.exit(7);\n",
    'utf8'
  );

  try {
    assert.throws(
      () => execLocalCliSync('tsx', [scriptWithSpaces]),
      (err: Error & { stdout?: string; stderr?: string; status?: number | null }) => {
        assert.equal(err.status, 7);
        assert.match(err.stdout ?? '', /SPACED_OUT:/);
        assert.match(err.stderr ?? '', /SPACED_ERR/);
        assert.match(err.message, /SPACED_OUT:/);
        assert.match(err.message, /SPACED_ERR/);
        return true;
      }
    );

    await assert.rejects(
      () => execLocalCliAsync('tsx', [scriptWithSpaces]),
      (err: Error & { stdout?: string; stderr?: string }) => {
        assert.match(err.stdout ?? '', /SPACED_OUT:/);
        assert.match(err.stderr ?? '', /SPACED_ERR/);
        assert.match(err.message, /SPACED_OUT:/);
        assert.match(err.message, /SPACED_ERR/);
        return true;
      }
    );
  } finally {
    fs.rmSync(spacedDir, { recursive: true, force: true, maxRetries: 5, retryDelay: 100 });
  }
});

test('CMS storeCmsAsset enforces conservative D1 Base64 per-row limit, aggregate encoded cap, and routes larger assets to R2', async () => {
  assert.equal(CMS_D1_APPROX_ROW_LIMIT_BYTES, 2_000_000);
  assert.ok(CMS_MAX_D1_BASE64_BYTES <= 1_048_576);
  assert.equal(calculateBase64EncodedBytes(CMS_MAX_D1_RAW_ASSET_BYTES), CMS_MAX_D1_BASE64_BYTES);
  assert.ok(calculateBase64EncodedBytes(CMS_MAX_D1_RAW_ASSET_BYTES + 1) > CMS_MAX_D1_BASE64_BYTES);

  const insertedAssets: Array<{ id: string; backend: string }> = [];
  const insertedBlobs = new Map<string, string>();
  const r2Objects = new Map<string, Uint8Array>();

  const makeMockDb = (existingEncodedBytes = 0) =>
    ({
      prepare: (sql: string) => ({
        bind: (...args: unknown[]) => ({
          run: async () => {
            if (sql.includes('INSERT INTO content_assets')) {
              insertedAssets.push({ id: String(args[0]), backend: sql.includes("'r2'") ? 'r2' : 'd1' });
            } else if (sql.includes('INSERT INTO content_asset_blobs')) {
              insertedBlobs.set(String(args[0]), String(args[1]));
            }
            return { success: true, meta: {} };
          },
          first: async () => ({ total_encoded_bytes: existingEncodedBytes }),
        }),
        first: async () => ({ total_encoded_bytes: existingEncodedBytes }),
      }),
    }) as unknown as D1Database;

  const mockR2 = {
    put: async (key: string, value: Uint8Array) => {
      r2Objects.set(key, value);
    },
  } as unknown as R2Bucket;

  // 1) Exact D1 Base64 boundary (750,000 raw -> 1,000,000 encoded) succeeds
  const maxD1Bytes = new Uint8Array(CMS_MAX_D1_RAW_ASSET_BYTES);
  maxD1Bytes[0] = 0x89;
  const okD1 = await storeCmsAsset({ DB: makeMockDb(0) } as Env, {
    id: 'asset_exact_max',
    name: 'exact-max.png',
    kind: 'banner_image',
    mimeType: 'image/png',
    bytes: maxD1Bytes,
    sha256: 'a'.repeat(64),
    createdBy: 'owner_1',
    nowMs: 1_000,
  });
  assert.equal(okD1.storageBackend, 'd1');
  assert.equal(insertedBlobs.get('asset_exact_max')?.length, CMS_MAX_D1_BASE64_BYTES);

  // 2) 1 byte over D1 raw limit (encoded 1,000,004 > 1,000,000) is rejected with CmsPayloadTooLargeError
  const overD1Bytes = new Uint8Array(CMS_MAX_D1_RAW_ASSET_BYTES + 1);
  await assert.rejects(
    () =>
      storeCmsAsset({ DB: makeMockDb(0) } as Env, {
        id: 'asset_too_big_d1',
        name: 'too-big.png',
        kind: 'banner_image',
        mimeType: 'image/png',
        bytes: overD1Bytes,
        sha256: 'b'.repeat(64),
        createdBy: 'owner_1',
        nowMs: 2_000,
      }),
    (err: unknown) => {
      assert.ok(err instanceof CmsPayloadTooLargeError);
      assert.equal(err.details.limitBackend, 'd1');
      assert.equal(err.details.r2Required, true);
      assert.equal(err.details.actualEncodedBytes, calculateBase64EncodedBytes(CMS_MAX_D1_RAW_ASSET_BYTES + 1));
      return true;
    }
  );
  assert.equal(insertedBlobs.has('asset_too_big_d1'), false);

  // 3) Aggregate encoded D1 cap rejects writes that would overflow CMS_MAX_D1_TOTAL_ENCODED_BYTES
  const smallBytes = new Uint8Array(300);
  await assert.rejects(
    () =>
      storeCmsAsset({ DB: makeMockDb(CMS_MAX_D1_TOTAL_ENCODED_BYTES - 100) } as Env, {
        id: 'asset_agg_overflow',
        name: 'overflow.png',
        kind: 'icon',
        mimeType: 'image/png',
        bytes: smallBytes,
        sha256: 'c'.repeat(64),
        createdBy: 'owner_1',
        nowMs: 3_000,
      }),
    (err: unknown) => {
      assert.ok(err instanceof CmsPayloadTooLargeError);
      assert.equal(err.details.limitBackend, 'd1');
      assert.equal(err.details.maxEncodedBytes, CMS_MAX_D1_TOTAL_ENCODED_BYTES);
      return true;
    }
  );

  // 4) With optional R2 bound, larger supported assets (> 750 KB raw) store directly in R2 without D1 blob rows
  const largerR2Bytes = new Uint8Array(1_200_000);
  const okR2 = await storeCmsAsset({ DB: makeMockDb(0), R2_ASSETS: mockR2 } as Env, {
    id: 'asset_r2_large',
    name: 'large-banner.png',
    kind: 'banner_image',
    mimeType: 'image/png',
    bytes: largerR2Bytes,
    sha256: 'd'.repeat(64),
    createdBy: 'owner_1',
    nowMs: 4_000,
  });
  assert.equal(okR2.storageBackend, 'r2');
  assert.ok(okR2.r2Key && r2Objects.has(okR2.r2Key));
  assert.equal(insertedBlobs.has('asset_r2_large'), false);
});

