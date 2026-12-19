import { DurableObject } from 'cloudflare:workers';
import { isFiniteNumberInRange } from '../security';
import type {
  CharacterAnimState,
  Env,
  FinalMatchPlayerResult,
  FinalMatchReport,
  GameMode,
  PlayerMoveSnapshot,
  RoomMetadata,
  RoomPlayerState,
  SocketAttachment,
} from '../types';
import { recordUsageDelta } from '../usage';

const RESPAWN_DELAY_MS = 2_000;
const SPAWN_PROTECTION_MS = 1_000;
const RECONNECT_GRACE_MS = 20_000;

const VALID_ANIM_STATES = new Set<CharacterAnimState>([
  'idle',
  'run',
  'jump',
  'slide',
  'shoot',
  'ads',
  'dead',
]);

const SPAWN_POINTS: ReadonlyArray<{ x: number; y: number; z: number; yawDeg: number }> = [
  { x: -18, y: 0, z: -18, yawDeg: 45 },
  { x: 18, y: 0, z: 18, yawDeg: 225 },
  { x: -18, y: 0, z: 18, yawDeg: 135 },
  { x: 18, y: 0, z: -18, yawDeg: 315 },
];

function createSpawnSnapshot(slotIndex: number, nowMs: number): PlayerMoveSnapshot {
  const spawn = SPAWN_POINTS[slotIndex % SPAWN_POINTS.length]!;
  return {
    x: spawn.x,
    y: spawn.y,
    z: spawn.z,
    vx: 0,
    vy: 0,
    vz: 0,
    yawDeg: spawn.yawDeg,
    pitchDeg: 0,
    animState: 'idle',
    isSliding: false,
    isAds: false,
    isGrounded: true,
    seq: 0,
    clientTs: nowMs,
  };
}

export class GameRoomDO extends DurableObject<Env> {
  private loaded = false;
  private meta: RoomMetadata | null = null;
  private players: Map<string, RoomPlayerState> = new Map();

  private async ensureLoaded(): Promise<void> {
    if (this.loaded) return;
    const storedMeta = await this.ctx.storage.get<RoomMetadata>('meta');
    const storedPlayers = await this.ctx.storage.get<Record<string, RoomPlayerState>>('players');
    this.meta = storedMeta ?? null;
    this.players = new Map(Object.entries(storedPlayers ?? {}));
    this.loaded = true;
  }

  private async persistState(): Promise<void> {
    if (!this.meta) return;
    const obj: Record<string, RoomPlayerState> = {};
    for (const [k, v] of this.players.entries()) {
      obj[k] = v;
    }
    await this.ctx.storage.put({
      meta: this.meta,
      players: obj,
    });
  }

  private async syncRoomDirectoryToD1(): Promise<void> {
    if (!this.meta) return;
    const nowMs = Date.now();
    await this.env.DB
      .prepare('UPDATE active_rooms SET current_players = ?, status = ?, updated_at = ? WHERE room_code = ?')
      .bind(this.players.size, this.meta.status, nowMs, this.meta.roomCode)
      .run();
  }

  private nextFreeSlot(): number {
    const used = new Set<number>();
    for (const p of this.players.values()) {
      used.add(p.slotIndex);
    }
    for (let i = 0; i < (this.meta?.maxPlayers ?? 4); i++) {
      if (!used.has(i)) return i;
    }
    return 0;
  }

  private serializePlayers(): Array<{
    userId: string;
    username: string;
    displayName: string;
    slotIndex: number;
    connected: boolean;
    ready: boolean;
    alive: boolean;
    kills: number;
    deaths: number;
    headshots: number;
    score: number;
    lastMove: PlayerMoveSnapshot;
  }> {
    return Array.from(this.players.values())
      .sort((a, b) => a.slotIndex - b.slotIndex)
      .map((p) => ({
        userId: p.userId,
        username: p.username,
        displayName: p.displayName,
        slotIndex: p.slotIndex,
        connected: p.connected,
        ready: p.ready,
        alive: p.alive,
        kills: p.kills,
        deaths: p.deaths,
        headshots: p.headshots,
        score: p.score,
        lastMove: p.lastMove,
      }));
  }

  private buildRoomSnapshot(): Record<string, unknown> {
    return {
      type: 'room_state',
      room: this.meta,
      players: this.serializePlayers(),
      serverTs: Date.now(),
    };
  }

  private broadcast(payload: unknown, excludeUserId?: string): void {
    const encoded = JSON.stringify(payload);
    const sockets = this.ctx.getWebSockets();
    for (const ws of sockets) {
      const att = ws.deserializeAttachment() as SocketAttachment | null;
      if (excludeUserId && att?.userId === excludeUserId) continue;
      try {
        ws.send(encoded);
      } catch {
        // Ignore stale socket errors; webSocketClose/webSocketError handles cleanup
      }
    }
  }

  private sendToSocket(ws: WebSocket, payload: unknown): void {
    try {
      ws.send(JSON.stringify(payload));
    } catch {
      // Ignore closed socket
    }
  }

  private async scheduleNextAlarm(): Promise<void> {
    if (!this.meta) return;
    let nextAlarmAt: number | null = null;

    if (this.meta.status === 'in_progress' && this.meta.startedAt !== null) {
      nextAlarmAt = this.meta.startedAt + this.meta.matchDurationMs;
    }

    for (const p of this.players.values()) {
      if (this.meta.status === 'in_progress' && !p.alive && p.respawnAt > 0) {
        if (nextAlarmAt === null || p.respawnAt < nextAlarmAt) {
          nextAlarmAt = p.respawnAt;
        }
      }
      if (!p.connected && p.disconnectedAt !== null) {
        const expireAt = p.disconnectedAt + RECONNECT_GRACE_MS;
        if (nextAlarmAt === null || expireAt < nextAlarmAt) {
          nextAlarmAt = expireAt;
        }
      }
    }

    if (nextAlarmAt !== null) {
      await this.ctx.storage.setAlarm(Math.max(Date.now() + 50, nextAlarmAt));
    }
  }

  override async fetch(request: Request): Promise<Response> {
    await this.ensureLoaded();
    const url = new URL(request.url);

    if (request.method === 'POST' && url.pathname === '/internal/init') {
      const body = await request.json<{
        roomCode: string;
        hostUserId: string;
        title: string;
        mode: GameMode;
        maxPlayers: number;
        targetKills: number;
        matchDurationMs: number;
        createdAt: number;
      }>();

      this.meta = {
        roomCode: body.roomCode,
        hostUserId: body.hostUserId,
        title: body.title,
        mode: body.mode,
        maxPlayers: body.maxPlayers,
        status: 'waiting',
        matchId: null,
        startedAt: null,
        targetKills: body.targetKills,
        matchDurationMs: body.matchDurationMs,
        createdAt: body.createdAt,
      };
      this.players.clear();
      await this.persistState();
      return Response.json({ ok: true, room: this.meta });
    }

    if (request.method === 'POST' && url.pathname === '/internal/check-join') {
      if (!this.meta || this.meta.status === 'closed') {
        return Response.json(
          { canJoin: false, reason: 'Room is closed.', currentPlayers: 0, maxPlayers: 4, status: 'closed' },
          { status: 404 }
        );
      }
      const body = await request.json<{ userId: string }>();
      const alreadyIn = this.players.has(body.userId);
      const isFull = !alreadyIn && this.players.size >= this.meta.maxPlayers;
      const canJoin =
        alreadyIn ||
        (!isFull && (this.meta.status === 'waiting' || this.meta.status === 'in_progress'));

      return Response.json({
        canJoin,
        reason: isFull
          ? 'Room is full.'
          : !canJoin
            ? 'Room is no longer accepting players.'
            : undefined,
        currentPlayers: this.players.size,
        maxPlayers: this.meta.maxPlayers,
        status: this.meta.status,
      });
    }

    if (request.method === 'GET' && url.pathname === '/internal/state') {
      if (!this.meta) {
        return Response.json({
          initialized: false,
          room: null,
          players: [],
          connectedSockets: this.ctx.getWebSockets().length,
        });
      }
      return Response.json({
        initialized: true,
        room: this.meta,
        players: this.serializePlayers().map((p) => ({
          userId: p.userId,
          username: p.username,
          displayName: p.displayName,
          slotIndex: p.slotIndex,
          connected: p.connected,
          ready: p.ready,
          alive: p.alive,
          kills: p.kills,
          deaths: p.deaths,
          headshots: p.headshots,
          score: p.score,
        })),
        connectedSockets: this.ctx.getWebSockets().length,
      });
    }

    if (request.method === 'POST' && url.pathname === '/internal/close') {
      let reason = 'Room closed by administrator.';
      try {
        const body = await request.json<{ reason?: string }>();
        if (typeof body.reason === 'string' && body.reason.trim().length > 0) {
          reason = body.reason.trim().slice(0, 120);
        }
      } catch {
        // Optional body
      }

      const sockets = this.ctx.getWebSockets();
      const disconnectedSockets = sockets.length;
      const nowMs = Date.now();

      this.broadcast({
        type: 'room_closed',
        reason,
        byAdmin: true,
        serverTs: nowMs,
      });

      for (const ws of sockets) {
        try {
          ws.close(4004, reason);
        } catch {
          // Ignore already closed socket
        }
      }

      await this.ctx.storage.deleteAlarm();

      if (this.meta) {
        this.meta.status = 'closed';
        for (const p of this.players.values()) {
          p.connected = false;
          p.disconnectedAt = nowMs;
        }
        await this.persistState();
        await this.env.DB
          .prepare('UPDATE active_rooms SET status = ?, current_players = 0, updated_at = ? WHERE room_code = ?')
          .bind('closed', nowMs, this.meta.roomCode)
          .run();
      }

      return Response.json({
        ok: true,
        closed: true,
        disconnectedSockets,
      });
    }

    if (url.pathname === '/ws') {
      if (!this.meta || this.meta.status === 'closed') {
        return new Response('Room not found or closed', { status: 404 });
      }
      const userId = request.headers.get('x-room-user-id');
      const username = request.headers.get('x-room-username');
      const encodedDisplayName = request.headers.get('x-room-display-name');
      if (!userId || !username) {
        return new Response('Missing authenticated user context', { status: 401 });
      }
      const displayName = encodedDisplayName ? decodeURIComponent(encodedDisplayName) : username;

      const existingPlayer = this.players.get(userId);
      if (!existingPlayer && this.players.size >= this.meta.maxPlayers) {
        return new Response('Room is full', { status: 409 });
      }

      const pair = new WebSocketPair();
      const [client, server] = Object.values(pair) as [WebSocket, WebSocket];
      const nowMs = Date.now();

      // Close any previous socket belonging to the same userId (reconnect/replace)
      for (const existingWs of this.ctx.getWebSockets(userId)) {
        try {
          existingWs.close(4001, 'Replaced by new connection');
        } catch {
          // ignore
        }
      }

      let player: RoomPlayerState;
      let isReconnect = false;

      if (existingPlayer) {
        isReconnect = true;
        existingPlayer.connected = true;
        existingPlayer.disconnectedAt = null;
        existingPlayer.lastSeenAt = nowMs;
        existingPlayer.displayName = displayName;
        player = existingPlayer;
      } else {
        const slotIndex = this.nextFreeSlot();
        player = {
          userId,
          username,
          displayName,
          slotIndex,
          connected: true,
          ready: false,
          alive: true,
          spawnProtectedUntil: nowMs + SPAWN_PROTECTION_MS,
          respawnAt: 0,
          kills: 0,
          deaths: 0,
          headshots: 0,
          score: 0,
          lastMove: createSpawnSnapshot(slotIndex, nowMs),
          joinedAt: nowMs,
          lastSeenAt: nowMs,
          disconnectedAt: null,
        };
        this.players.set(userId, player);
      }

      const attachment: SocketAttachment = {
        userId,
        username,
        displayName,
        slotIndex: player.slotIndex,
      };
      this.ctx.acceptWebSocket(server, [userId]);
      server.serializeAttachment(attachment);

      await this.persistState();
      await this.syncRoomDirectoryToD1();
      await this.scheduleNextAlarm();

      this.sendToSocket(server, {
        type: 'welcome',
        you: {
          userId,
          username,
          displayName,
          slotIndex: player.slotIndex,
          reconnected: isReconnect,
        },
        room: this.meta,
        players: this.serializePlayers(),
        serverTs: nowMs,
      });

      this.broadcast(
        {
          type: isReconnect ? 'player_reconnected' : 'player_joined',
          player: {
            userId: player.userId,
            username: player.username,
            displayName: player.displayName,
            slotIndex: player.slotIndex,
            connected: player.connected,
            ready: player.ready,
            alive: player.alive,
            lastMove: player.lastMove,
          },
          serverTs: nowMs,
        },
        userId
      );

      return new Response(null, { status: 101, webSocket: client });
    }

    return new Response('Not found', { status: 404 });
  }

  override async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    await this.ensureLoaded();
    if (!this.meta || this.meta.status === 'closed') {
      ws.close(4004, 'Room closed');
      return;
    }

    const attachment = ws.deserializeAttachment() as SocketAttachment | null;
    if (!attachment) {
      ws.close(4002, 'Unauthenticated socket');
      return;
    }

    const player = this.players.get(attachment.userId);
    if (!player) {
      ws.close(4003, 'Player not in room');
      return;
    }

    if (typeof message !== 'string') {
      this.sendToSocket(ws, { type: 'error', error: 'Binary frames are not supported.' });
      return;
    }
    if (message.length > 4096) {
      this.sendToSocket(ws, { type: 'error', error: 'Message too large.' });
      return;
    }

    let data: Record<string, unknown>;
    try {
      data = JSON.parse(message) as Record<string, unknown>;
    } catch {
      this.sendToSocket(ws, { type: 'error', error: 'Malformed JSON.' });
      return;
    }

    const nowMs = Date.now();
    player.lastSeenAt = nowMs;
    const msgType = data.type;

    if (msgType === 'ping') {
      this.sendToSocket(ws, {
        type: 'pong',
        clientTs: typeof data.clientTs === 'number' ? data.clientTs : null,
        serverTs: nowMs,
      });
      return;
    }

    if (msgType === 'ready') {
      player.ready = Boolean(data.ready);
      await this.persistState();
      this.broadcast({
        type: 'player_ready',
        userId: player.userId,
        ready: player.ready,
        serverTs: nowMs,
      });
      return;
    }

    if (msgType === 'start_match') {
      if (player.userId !== this.meta.hostUserId) {
        this.sendToSocket(ws, { type: 'error', error: 'Only room host can start the match.' });
        return;
      }
      if (this.meta.status === 'in_progress') {
        this.sendToSocket(ws, { type: 'error', error: 'Match already in progress.' });
        return;
      }
      const connectedCount = Array.from(this.players.values()).filter((p) => p.connected).length;
      if (connectedCount < 2) {
        this.sendToSocket(ws, {
          type: 'error',
          error: 'At least 2 connected players are required to start a multiplayer match.',
        });
        return;
      }

      this.meta.status = 'in_progress';
      this.meta.matchId = crypto.randomUUID();
      this.meta.startedAt = nowMs;

      for (const p of this.players.values()) {
        p.alive = true;
        p.respawnAt = 0;
        p.spawnProtectedUntil = nowMs + SPAWN_PROTECTION_MS;
        p.kills = 0;
        p.deaths = 0;
        p.headshots = 0;
        p.score = 0;
        p.lastMove = createSpawnSnapshot(p.slotIndex, nowMs);
      }

      await this.persistState();
      await this.syncRoomDirectoryToD1();
      await this.scheduleNextAlarm();

      this.broadcast({
        type: 'match_started',
        matchId: this.meta.matchId,
        room: this.meta,
        players: this.serializePlayers(),
        serverTs: nowMs,
      });
      return;
    }

    if (msgType === 'move') {
      if (
        !isFiniteNumberInRange(data.x, -250, 250) ||
        !isFiniteNumberInRange(data.y, -20, 120) ||
        !isFiniteNumberInRange(data.z, -250, 250) ||
        !isFiniteNumberInRange(data.vx, -100, 100) ||
        !isFiniteNumberInRange(data.vy, -100, 100) ||
        !isFiniteNumberInRange(data.vz, -100, 100) ||
        !isFiniteNumberInRange(data.yawDeg, -3600, 3600) ||
        !isFiniteNumberInRange(data.pitchDeg, -95, 95)
      ) {
        this.sendToSocket(ws, { type: 'error', error: 'Invalid movement coordinates.' });
        return;
      }

      const animState: CharacterAnimState =
        typeof data.animState === 'string' && VALID_ANIM_STATES.has(data.animState as CharacterAnimState)
          ? (data.animState as CharacterAnimState)
          : 'idle';

      const seq =
        typeof data.seq === 'number' && Number.isInteger(data.seq) && data.seq >= 0
          ? data.seq
          : player.lastMove.seq + 1;

      const snapshot: PlayerMoveSnapshot = {
        x: data.x,
        y: data.y,
        z: data.z,
        vx: data.vx,
        vy: data.vy,
        vz: data.vz,
        yawDeg: ((data.yawDeg % 360) + 360) % 360,
        pitchDeg: data.pitchDeg,
        animState: player.alive ? animState : 'dead',
        isSliding: Boolean(data.isSliding),
        isAds: Boolean(data.isAds),
        isGrounded: data.isGrounded === undefined ? true : Boolean(data.isGrounded),
        seq,
        clientTs: typeof data.clientTs === 'number' ? data.clientTs : nowMs,
      };

      // Update in memory only: NEVER write continuous gameplay movement to D1
      player.lastMove = snapshot;

      this.broadcast(
        {
          type: 'player_moved',
          userId: player.userId,
          move: snapshot,
          serverTs: nowMs,
        },
        player.userId
      );
      return;
    }

    if (msgType === 'shoot') {
      if (this.meta.status !== 'in_progress' || !player.alive) {
        return;
      }
      this.broadcast(
        {
          type: 'player_shot',
          userId: player.userId,
          origin: data.origin ?? { x: player.lastMove.x, y: player.lastMove.y + 1.5, z: player.lastMove.z },
          dir: data.dir ?? null,
          shotId: typeof data.shotId === 'string' ? data.shotId : crypto.randomUUID(),
          serverTs: nowMs,
        },
        player.userId
      );
      return;
    }

    if (msgType === 'hit_claim') {
      if (this.meta.status !== 'in_progress') {
        return;
      }
      const targetUserId = typeof data.targetUserId === 'string' ? data.targetUserId : null;
      if (!targetUserId || targetUserId === player.userId) {
        return;
      }
      const target = this.players.get(targetUserId);
      if (!target || !player.alive || !target.alive || nowMs < target.spawnProtectedUntil) {
        return;
      }

      const headshot = Boolean(data.headshot);
      target.alive = false;
      target.respawnAt = nowMs + RESPAWN_DELAY_MS;
      target.deaths += 1;
      target.lastMove = {
        ...target.lastMove,
        animState: 'dead',
      };

      player.kills += 1;
      if (headshot) player.headshots += 1;
      player.score += headshot ? 150 : 100;

      await this.persistState();
      await this.scheduleNextAlarm();

      this.broadcast({
        type: 'player_eliminated',
        killerUserId: player.userId,
        targetUserId: target.userId,
        headshot,
        respawnAt: target.respawnAt,
        players: this.serializePlayers(),
        serverTs: nowMs,
      });

      if (player.kills >= this.meta.targetKills) {
        await this.finishMatch('target_kills_reached', nowMs);
      }
      return;
    }

    if (msgType === 'end_match') {
      if (player.userId !== this.meta.hostUserId) {
        this.sendToSocket(ws, { type: 'error', error: 'Only room host can end the match.' });
        return;
      }
      if (this.meta.status === 'in_progress') {
        await this.finishMatch('host_ended', nowMs);
      }
      return;
    }

    if (msgType === 'leave') {
      await this.removePlayerAndNotify(player.userId, 'left');
      ws.close(1000, 'Left room');
      return;
    }

    this.sendToSocket(ws, { type: 'error', error: 'Unknown message type.' });
  }

  override async webSocketClose(ws: WebSocket, code: number): Promise<void> {
    await this.ensureLoaded();
    const attachment = ws.deserializeAttachment() as SocketAttachment | null;
    if (!attachment) return;
    // Code 4001 means superseded by a newer reconnect socket for the same user
    if (code === 4001) return;
    await this.handleSocketDisconnect(attachment.userId);
  }

  override async webSocketError(ws: WebSocket): Promise<void> {
    await this.ensureLoaded();
    const attachment = ws.deserializeAttachment() as SocketAttachment | null;
    if (!attachment) return;
    await this.handleSocketDisconnect(attachment.userId);
  }

  private async handleSocketDisconnect(userId: string): Promise<void> {
    if (!this.meta) return;
    const player = this.players.get(userId);
    if (!player) return;

    // Verify no newer live socket exists for this user
    const activeSockets = this.ctx.getWebSockets(userId);
    const hasAnotherLive = activeSockets.some((s) => s.readyState === WebSocket.OPEN);
    if (hasAnotherLive) return;

    const nowMs = Date.now();
    player.connected = false;
    player.disconnectedAt = nowMs;

    await this.persistState();
    await this.scheduleNextAlarm();

    this.broadcast({
      type: 'player_disconnected',
      userId: player.userId,
      graceMs: RECONNECT_GRACE_MS,
      serverTs: nowMs,
    });
  }

  private async removePlayerAndNotify(userId: string, reason: string): Promise<void> {
    if (!this.meta) return;
    const existed = this.players.delete(userId);
    if (!existed) return;

    if (this.meta.hostUserId === userId && this.players.size > 0) {
      const nextHost = Array.from(this.players.values()).sort((a, b) => a.joinedAt - b.joinedAt)[0]!;
      this.meta.hostUserId = nextHost.userId;
    }

    if (this.players.size === 0 && this.meta.status !== 'in_progress') {
      this.meta.status = 'closed';
    }

    await this.persistState();
    await this.syncRoomDirectoryToD1();

    this.broadcast({
      type: 'player_left',
      userId,
      reason,
      newHostUserId: this.meta.hostUserId,
      players: this.serializePlayers(),
      serverTs: Date.now(),
    });
  }

  override async alarm(): Promise<void> {
    await this.ensureLoaded();
    if (!this.meta) return;
    const nowMs = Date.now();
    let changed = false;

    // 1. Respawn players whose 2-second respawn timer has elapsed
    if (this.meta.status === 'in_progress') {
      for (const p of this.players.values()) {
        if (!p.alive && p.respawnAt > 0 && nowMs >= p.respawnAt) {
          p.alive = true;
          p.respawnAt = 0;
          p.spawnProtectedUntil = nowMs + SPAWN_PROTECTION_MS;
          p.lastMove = createSpawnSnapshot(p.slotIndex, nowMs);
          changed = true;
          this.broadcast({
            type: 'player_respawned',
            userId: p.userId,
            move: p.lastMove,
            spawnProtectedUntil: p.spawnProtectedUntil,
            serverTs: nowMs,
          });
        }
      }
    }

    // 2. Evict disconnected players whose reconnect grace period expired
    for (const p of Array.from(this.players.values())) {
      if (!p.connected && p.disconnectedAt !== null && nowMs - p.disconnectedAt >= RECONNECT_GRACE_MS) {
        await this.removePlayerAndNotify(p.userId, 'disconnect_timeout');
        changed = true;
      }
    }

    // 3. End match if match duration elapsed
    if (
      this.meta.status === 'in_progress' &&
      this.meta.startedAt !== null &&
      nowMs >= this.meta.startedAt + this.meta.matchDurationMs
    ) {
      await this.finishMatch('time_expired', nowMs);
      return;
    }

    if (changed) {
      await this.persistState();
    }
    await this.scheduleNextAlarm();
  }

  private async finishMatch(reason: string, nowMs: number): Promise<void> {
    if (!this.meta || this.meta.status !== 'in_progress') return;

    const matchId = this.meta.matchId ?? crypto.randomUUID();
    const startedAt = this.meta.startedAt ?? nowMs;
    const durationMs = Math.max(0, nowMs - startedAt);

    const sorted = Array.from(this.players.values()).sort((a, b) => {
      if (b.kills !== a.kills) return b.kills - a.kills;
      if (a.deaths !== b.deaths) return a.deaths - b.deaths;
      return b.score - a.score;
    });

    const results: FinalMatchPlayerResult[] = sorted.map((p, idx) => ({
      userId: p.userId,
      username: p.username,
      displayName: p.displayName,
      kills: p.kills,
      deaths: p.deaths,
      headshots: p.headshots,
      score: p.score,
      placement: idx + 1,
    }));

    const winnerUserId = results[0]?.userId ?? null;
    this.meta.status = 'finished';

    await this.persistState();

    // Persist match history & player stats ONCE at match end
    const statements: D1PreparedStatement[] = [
      this.env.DB
        .prepare(
          `INSERT INTO match_history (id, room_code, mode, started_at, ended_at, duration_ms, winner_user_id, player_count)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
        )
        .bind(
          matchId,
          this.meta.roomCode,
          this.meta.mode,
          startedAt,
          nowMs,
          durationMs,
          winnerUserId,
          results.length
        ),
      this.env.DB
        .prepare('UPDATE active_rooms SET status = ?, current_players = ?, updated_at = ? WHERE room_code = ?')
        .bind('finished', this.players.size, nowMs, this.meta.roomCode),
    ];

    for (const r of results) {
      const wonInt = r.userId === winnerUserId ? 1 : 0;
      statements.push(
        this.env.DB
          .prepare(
            `INSERT INTO match_players (id, match_id, user_id, kills, deaths, headshots, score, placement, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
          )
          .bind(
            crypto.randomUUID(),
            matchId,
            r.userId,
            r.kills,
            r.deaths,
            r.headshots,
            r.score,
            r.placement,
            nowMs
          )
      );
      statements.push(
        this.env.DB
          .prepare(
            `UPDATE player_stats
             SET matches_played = matches_played + 1,
                 wins = wins + ?,
                 kills = kills + ?,
                 deaths = deaths + ?,
                 headshots = headshots + ?,
                 total_score = total_score + ?,
                 updated_at = ?
             WHERE user_id = ?`
          )
          .bind(wonInt, r.kills, r.deaths, r.headshots, r.score, nowMs, r.userId)
      );
    }

    await this.env.DB.batch(statements);
    await recordUsageDelta(
      this.env.DB,
      { d1Writes: 2 + results.length * 2, matchesCompleted: 1 },
      nowMs
    );

    const report: FinalMatchReport = {
      matchId,
      roomCode: this.meta.roomCode,
      mode: this.meta.mode,
      startedAt,
      endedAt: nowMs,
      durationMs,
      winnerUserId,
      players: results,
    };

    this.broadcast({
      type: 'match_ended',
      reason,
      report,
      roomState: this.buildRoomSnapshot(),
      serverTs: nowMs,
    });
  }
}
