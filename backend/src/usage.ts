import type { FreeTierUsageSnapshot } from './types';

// Cloudflare Free Tier daily baseline quotas (informational guardrails)
const FREE_TIER_LIMITS = {
  workerRequestsPerDay: 100_000,
  d1RowsReadPerDay: 5_000_000,
  d1RowsWrittenPerDay: 100_000,
  doRequestsPerDay: 100_000,
  note: 'Cloudflare Workers Free Tier daily limits (WebSocket messages inside hibernated DO are kept in memory/DO SQLite; no gameplay movement is written to D1).',
};

export function getUtcDayKey(nowMs: number = Date.now()): string {
  return new Date(nowMs).toISOString().slice(0, 10);
}

export async function recordUsageDelta(
  db: D1Database,
  delta: {
    httpRequests?: number;
    authOps?: number;
    d1Reads?: number;
    d1Writes?: number;
    roomsCreated?: number;
    matchesCompleted?: number;
  },
  nowMs: number = Date.now()
): Promise<void> {
  const dayKey = getUtcDayKey(nowMs);
  await db
    .prepare(
      `INSERT INTO usage_counters (
         day_key, http_requests, auth_ops, d1_reads, d1_writes, rooms_created, matches_completed, updated_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(day_key) DO UPDATE SET
         http_requests = http_requests + excluded.http_requests,
         auth_ops = auth_ops + excluded.auth_ops,
         d1_reads = d1_reads + excluded.d1_reads,
         d1_writes = d1_writes + excluded.d1_writes,
         rooms_created = rooms_created + excluded.rooms_created,
         matches_completed = matches_completed + excluded.matches_completed,
         updated_at = excluded.updated_at`
    )
    .bind(
      dayKey,
      delta.httpRequests ?? 0,
      delta.authOps ?? 0,
      delta.d1Reads ?? 0,
      delta.d1Writes ?? 0,
      delta.roomsCreated ?? 0,
      delta.matchesCompleted ?? 0,
      nowMs
    )
    .run();
}

export async function getFreeTierUsageSnapshot(
  db: D1Database,
  nowMs: number = Date.now()
): Promise<FreeTierUsageSnapshot> {
  const dayKey = getUtcDayKey(nowMs);
  const row = await db
    .prepare(
      `SELECT http_requests, auth_ops, d1_reads, d1_writes, rooms_created, matches_completed
       FROM usage_counters WHERE day_key = ?`
    )
    .bind(dayKey)
    .first<{
      http_requests: number;
      auth_ops: number;
      d1_reads: number;
      d1_writes: number;
      rooms_created: number;
      matches_completed: number;
    }>();

  const counters = {
    httpRequests: row?.http_requests ?? 0,
    authOps: row?.auth_ops ?? 0,
    d1Reads: row?.d1_reads ?? 0,
    d1Writes: row?.d1_writes ?? 0,
    roomsCreated: row?.rooms_created ?? 0,
    matchesCompleted: row?.matches_completed ?? 0,
  };

  return {
    dayKey,
    counters,
    freeTierLimits: FREE_TIER_LIMITS,
    estimatedUtilizationPct: {
      workerRequests: Number(
        ((counters.httpRequests / FREE_TIER_LIMITS.workerRequestsPerDay) * 100).toFixed(4)
      ),
      d1Reads: Number(
        ((counters.d1Reads / FREE_TIER_LIMITS.d1RowsReadPerDay) * 100).toFixed(4)
      ),
      d1Writes: Number(
        ((counters.d1Writes / FREE_TIER_LIMITS.d1RowsWrittenPerDay) * 100).toFixed(4)
      ),
    },
  };
}
