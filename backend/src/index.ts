import { Hono } from 'hono';
import adminUiRoutes from './admin/dashboardHtml';
import { GameRoomDO } from './durable/GameRoomDO';
import adminRoutes from './routes/admin';
import authRoutes from './routes/auth';
import cloudSaveRoutes from './routes/cloudSave';
import contentRoutes from './routes/content';
import leaderboardRoutes from './routes/leaderboard';
import profileRoutes from './routes/profile';
import roomRoutes from './routes/rooms';
import type { AppVariables, Env } from './types';
import { getFreeTierUsageSnapshot, recordUsageDelta } from './usage';

const app = new Hono<{ Bindings: Env; Variables: AppVariables }>();

// Security headers & explicit origin handling (no wildcard CORS on authenticated APIs)
app.use('*', async (c, next) => {
  const origin = c.req.header('Origin');
  const allowedList = (c.env.ALLOWED_ORIGINS ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  if (origin && allowedList.includes(origin)) {
    c.header('Access-Control-Allow-Origin', origin);
    c.header('Vary', 'Origin');
    c.header('Access-Control-Allow-Headers', 'Authorization, Content-Type');
    c.header('Access-Control-Allow-Methods', 'GET, POST, PUT, DELETE, OPTIONS');
  }

  if (c.req.method === 'OPTIONS') {
    return c.body(null, 204);
  }

  await next();

  c.header('X-Content-Type-Options', 'nosniff');
  c.header('X-Frame-Options', 'DENY');
  if (!c.res.headers.has('Cache-Control')) {
    c.header('Cache-Control', 'no-store');
  }
});

app.get('/health', async (c) => {
  const started = Date.now();
  const apiVersion = c.env.API_VERSION ?? '1.0.0';
  const environment = c.env.ENVIRONMENT ?? 'development';

  try {
    const row = await c.env.DB.prepare('SELECT 1 AS ok').first<{ ok: number }>();
    const latencyMs = Date.now() - started;
    if (row?.ok !== 1) {
      return c.json(
        {
          status: 'degraded',
          apiVersion,
          environment,
          database: { connected: false, latencyMs },
          timestamp: new Date().toISOString(),
        },
        503
      );
    }

    await recordUsageDelta(c.env.DB, { httpRequests: 1, d1Reads: 1 });

    return c.json({
      status: 'ok',
      apiVersion,
      environment,
      database: {
        connected: true,
        latencyMs,
      },
      timestamp: new Date().toISOString(),
    });
  } catch (err) {
    return c.json(
      {
        status: 'error',
        apiVersion,
        environment,
        database: {
          connected: false,
          error: err instanceof Error ? err.message : 'Database connection error',
        },
        timestamp: new Date().toISOString(),
      },
      503
    );
  }
});

app.get('/usage', async (c) => {
  const snapshot = await getFreeTierUsageSnapshot(c.env.DB);
  return c.json(snapshot);
});

app.route('/auth', authRoutes);
app.route('/admin/api', adminRoutes);
app.route('/', adminUiRoutes);
app.route('/', profileRoutes);
app.route('/', cloudSaveRoutes);
app.route('/', leaderboardRoutes);
app.route('/', roomRoutes);
app.route('/', contentRoutes);

app.notFound((c) => c.json({ error: 'Endpoint not found.' }, 404));

app.onError(async (err, c) => {
  console.error('Unhandled backend error:', err);
  try {
    await recordUsageDelta(c.env.DB, { apiErrors: 1 });
  } catch {
    // Ignore secondary telemetry write failure
  }
  return c.json({ error: 'Internal server error.' }, 500);
});

export { GameRoomDO };
export default app;
