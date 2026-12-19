import { Hono } from 'hono';
import { requireAuth } from '../middleware/auth';
import type { AppVariables, Env } from '../types';
import { recordUsageDelta } from '../usage';

const MAX_CLOUD_SAVE_BYTES = 65_536;
const cloudSaveRoutes = new Hono<{ Bindings: Env; Variables: AppVariables }>();

cloudSaveRoutes.get('/cloud-save', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  const row = await c.env.DB
    .prepare('SELECT save_json, save_version, updated_at FROM cloud_saves WHERE user_id = ?')
    .bind(authUser.sub)
    .first<{ save_json: string; save_version: number; updated_at: number }>();

  await recordUsageDelta(c.env.DB, { d1Reads: 1 });

  if (!row) {
    return c.json({
      hasSave: false,
      saveVersion: 0,
      saveData: null,
      updatedAt: null,
    });
  }

  let parsed: unknown = null;
  try {
    parsed = JSON.parse(row.save_json);
  } catch {
    parsed = null;
  }

  return c.json({
    hasSave: true,
    saveVersion: row.save_version,
    saveData: parsed,
    updatedAt: row.updated_at,
  });
});

cloudSaveRoutes.put('/cloud-save', requireAuth, async (c) => {
  const authUser = c.get('authUser');
  let body: Record<string, unknown>;
  try {
    body = await c.req.json<Record<string, unknown>>();
  } catch {
    return c.json({ error: 'Invalid JSON request body.' }, 400);
  }

  const saveVersion = typeof body.saveVersion === 'number' && Number.isInteger(body.saveVersion)
    ? body.saveVersion
    : 1;
  if (saveVersion < 1 || saveVersion > 1_000_000) {
    return c.json({ error: 'saveVersion must be a positive integer.' }, 400);
  }

  const saveData = body.saveData;
  if (!saveData || typeof saveData !== 'object' || Array.isArray(saveData)) {
    return c.json({ error: 'saveData must be a JSON object.' }, 400);
  }

  const serialized = JSON.stringify(saveData);
  const byteLength = new TextEncoder().encode(serialized).length;
  if (byteLength > MAX_CLOUD_SAVE_BYTES) {
    return c.json({ error: 'Cloud save exceeds 64 KB limit.' }, 413);
  }

  const nowMs = Date.now();
  await c.env.DB
    .prepare(
      `INSERT INTO cloud_saves (user_id, save_json, save_version, updated_at)
       VALUES (?, ?, ?, ?)
       ON CONFLICT(user_id) DO UPDATE SET
         save_json = excluded.save_json,
         save_version = excluded.save_version,
         updated_at = excluded.updated_at`
    )
    .bind(authUser.sub, serialized, saveVersion, nowMs)
    .run();

  await recordUsageDelta(c.env.DB, { d1Writes: 1 }, nowMs);

  return c.json({
    saved: true,
    saveVersion,
    byteLength,
    updatedAt: nowMs,
  });
});

export default cloudSaveRoutes;
