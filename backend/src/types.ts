export interface Env {
  DB: D1Database;
  GAME_ROOMS: DurableObjectNamespace;
  R2_ASSETS?: R2Bucket;
  JWT_SECRET?: string;
  ALLOWED_ORIGINS?: string;
  API_VERSION?: string;
  ENVIRONMENT?: string;
}

export type UserRole = 'player' | 'admin';

export interface AuthTokenPayload {
  sub: string;
  username: string;
  sv: number;
  jti: string;
  iat: number;
  exp: number;
}

export interface AppVariables {
  authUser: AuthTokenPayload;
  authRole: UserRole;
  authEmailNorm: string | null;
  isOwner: boolean;
}

export type GameMode = 'shooter' | 'parkour';
export type RoomStatus = 'waiting' | 'in_progress' | 'finished' | 'closed';

export type CharacterAnimState =
  | 'idle'
  | 'run'
  | 'jump'
  | 'slide'
  | 'shoot'
  | 'ads'
  | 'dead';

export interface PlayerMoveSnapshot {
  x: number;
  y: number;
  z: number;
  vx: number;
  vy: number;
  vz: number;
  yawDeg: number;
  pitchDeg: number;
  animState: CharacterAnimState;
  isSliding: boolean;
  isAds: boolean;
  isGrounded: boolean;
  seq: number;
  clientTs: number;
}

export interface RoomPlayerState {
  userId: string;
  username: string;
  displayName: string;
  slotIndex: number;
  connected: boolean;
  ready: boolean;
  alive: boolean;
  spawnProtectedUntil: number;
  respawnAt: number;
  kills: number;
  deaths: number;
  headshots: number;
  score: number;
  lastMove: PlayerMoveSnapshot;
  joinedAt: number;
  lastSeenAt: number;
  disconnectedAt: number | null;
}

export interface RoomMetadata {
  roomCode: string;
  hostUserId: string;
  title: string;
  mode: GameMode;
  maxPlayers: number;
  status: RoomStatus;
  matchId: string | null;
  startedAt: number | null;
  targetKills: number;
  matchDurationMs: number;
  createdAt: number;
}

export interface SocketAttachment {
  userId: string;
  username: string;
  displayName: string;
  slotIndex: number;
}

export interface FreeTierUsageSnapshot {
  dayKey: string;
  counters: {
    httpRequests: number;
    authOps: number;
    d1Reads: number;
    d1Writes: number;
    roomsCreated: number;
    matchesCompleted: number;
    apiErrors: number;
    doRequests: number;
  };
  freeTierLimits: {
    workerRequestsPerDay: number;
    d1RowsReadPerDay: number;
    d1RowsWrittenPerDay: number;
    doRequestsPerDay: number;
    note: string;
  };
  estimatedUtilizationPct: {
    workerRequests: number;
    d1Reads: number;
    d1Writes: number;
    doRequests: number;
  };
  quotaWarnings: Array<{
    resource: 'workerRequests' | 'd1Reads' | 'd1Writes' | 'doRequests';
    level: 'warning' | 'critical';
    pct: number;
  }>;
}

export interface FinalMatchPlayerResult {
  userId: string;
  username: string;
  displayName: string;
  kills: number;
  deaths: number;
  headshots: number;
  score: number;
  placement: number;
}

export interface FinalMatchReport {
  matchId: string;
  roomCode: string;
  mode: GameMode;
  startedAt: number;
  endedAt: number;
  durationMs: number;
  winnerUserId: string | null;
  players: FinalMatchPlayerResult[];
}
