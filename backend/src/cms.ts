import type { Env } from './types';

export const CMS_MAP_SCHEMA_VERSION = 1;
export const CMS_MAX_MAP_BYTES = 512 * 1024; // 512 KiB raw JSON (~699,052 Base64 bytes)

// Cloudflare D1 has a ~2 MB (2,000,000 byte) max string/BLOB/row size.
// Keep per-row Base64 asset blobs conservatively at <= 1,000,000 UTF-8 bytes (~50% headroom for row framing).
export const CMS_D1_APPROX_ROW_LIMIT_BYTES = 2_000_000;
export const CMS_MAX_D1_BASE64_BYTES = 1_000_000;
export const CMS_MAX_D1_RAW_ASSET_BYTES = Math.floor(CMS_MAX_D1_BASE64_BYTES / 4) * 3; // 750,000 bytes (~732.4 KiB)
export const CMS_MAX_D1_TOTAL_ENCODED_BYTES = 10 * 1024 * 1024; // 10 MiB aggregate encoded Base64 guardrail across all D1 rows

// Limits per image asset depending on active storage backend
export const CMS_MAX_IMAGE_BYTES = CMS_MAX_D1_RAW_ASSET_BYTES; // 750,000 bytes when stored in D1 (Base64 <= 1,000,000 B)
export const CMS_MAX_R2_IMAGE_BYTES = 2 * 1024 * 1024; // 2 MiB binary when optional R2_ASSETS bucket is bound

export class CmsPayloadTooLargeError extends Error {
  constructor(
    message: string,
    public readonly details: {
      limitBackend: 'd1' | 'r2';
      maxRawBytes: number;
      maxEncodedBytes?: number;
      actualRawBytes: number;
      actualEncodedBytes?: number;
      r2Required: boolean;
    }
  ) {
    super(message);
    this.name = 'CmsPayloadTooLargeError';
  }
}

const utf8Encoder = new TextEncoder();

export function utf8ByteLength(value: string): number {
  return utf8Encoder.encode(value).byteLength;
}

export function calculateBase64EncodedBytes(rawByteLength: number): number {
  if (rawByteLength <= 0) return 0;
  return Math.ceil(rawByteLength / 3) * 4;
}

export const ALLOWED_TEX_IDS = new Set([
  'WHITE',
  'ARENA_FLOOR',
  'WALL_CONCRETE',
  'ROOF_DECK',
  'ACCENT_ORANGE',
  'HAZARD_SLIDE',
  'STEEL_DARK',
]);

export const ALLOWED_RAMP_AXES = new Set(['X+', 'X-', 'Z+', 'Z-']);
export const ALLOWED_NAV_MOVES = new Set(['RUN', 'JUMP', 'SLIDE', 'DROP']);

export interface RemoteGameConfig {
  pistolFireIntervalSec: number;
  pistolMagSize: number;
  pistolReloadTimeSec: number;
  playerMoveSpeedMult: number;
  playerJumpMult: number;
  enemyReactionMult: number;
  enemySpreadMult: number;
  activeParkourMapKey: string;
  activeShooterMapKey: string;
  maintenanceNoticeFa: string;
  maintenanceNoticeEn: string;
}

export const DEFAULT_REMOTE_GAME_CONFIG: RemoteGameConfig = {
  pistolFireIntervalSec: 0.175,
  pistolMagSize: 15,
  pistolReloadTimeSec: 1.55,
  playerMoveSpeedMult: 1.0,
  playerJumpMult: 1.0,
  enemyReactionMult: 1.0,
  enemySpreadMult: 1.0,
  activeParkourMapKey: 'default',
  activeShooterMapKey: 'default',
  maintenanceNoticeFa: '',
  maintenanceNoticeEn: '',
};

export interface PublishedMapEntry {
  id: string;
  mapKey: string;
  version: number;
  mode: 'parkour' | 'shooter';
  displayNameFa: string;
  displayNameEn: string;
  descriptionFa: string;
  descriptionEn: string;
  schemaVersion: number;
  minClientVersion: number;
  assetId: string;
  downloadPath: string;
  fileSize: number;
  sha256: string;
  publishedAt: number;
}

export interface PublishedAnnouncementEntry {
  id: string;
  kind: 'news' | 'update' | 'event';
  titleFa: string;
  titleEn: string;
  bodyFa: string;
  bodyEn: string;
  bannerAssetId: string | null;
  bannerPath: string | null;
  bannerSha256: string | null;
  bannerSize: number | null;
  startsAt: number | null;
  endsAt: number | null;
  priority: number;
  minClientVersion: number;
  publishedAt: number;
}

export interface ReleaseManifestSnapshot {
  releaseVersion: number;
  minClientVersion: number;
  publishedAt: number;
  config: RemoteGameConfig;
  maps: PublishedMapEntry[];
  announcements: PublishedAnnouncementEntry[];
}

export function sanitizeCmsText(raw: unknown, maxLen: number): string {
  if (typeof raw !== 'string') return '';
  return raw.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, '').trim().slice(0, maxLen);
}

export function sanitizeKeySlug(raw: unknown): string | null {
  if (typeof raw !== 'string') return null;
  const cleaned = raw.trim().toLowerCase();
  if (!/^[a-z0-9_-]{2,32}$/.test(cleaned)) return null;
  return cleaned;
}

function isFiniteNum(v: unknown, min = -200, max = 200): v is number {
  return typeof v === 'number' && Number.isFinite(v) && v >= min && v <= max;
}

export async function sha256Hex(bytes: Uint8Array): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  const chunkSize = 0x8000;
  for (let i = 0; i < bytes.length; i += chunkSize) {
    const slice = bytes.subarray(i, i + chunkSize);
    binary += String.fromCharCode(...slice);
  }
  return btoa(binary);
}

export function base64ToBytes(b64: string): Uint8Array {
  const cleaned = b64.replace(/\s+/g, '');
  const binary = atob(cleaned);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

export function detectImageMimeFromMagic(bytes: Uint8Array): 'image/png' | 'image/jpeg' | 'image/webp' | null {
  if (
    bytes.length >= 8 &&
    bytes[0] === 0x89 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x4e &&
    bytes[3] === 0x47 &&
    bytes[4] === 0x0d &&
    bytes[5] === 0x0a &&
    bytes[6] === 0x1a &&
    bytes[7] === 0x0a
  ) {
    return 'image/png';
  }
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
    return 'image/jpeg';
  }
  if (
    bytes.length >= 12 &&
    bytes[0] === 0x52 && // R
    bytes[1] === 0x49 && // I
    bytes[2] === 0x46 && // F
    bytes[3] === 0x46 && // F
    bytes[8] === 0x57 && // W
    bytes[9] === 0x45 && // E
    bytes[10] === 0x42 && // B
    bytes[11] === 0x50 // P
  ) {
    return 'image/webp';
  }
  return null;
}

export function validateSavannaMapBundle(rawObj: unknown): { ok: true; normalizedJson: string; mapKey: string; mode: 'parkour' | 'shooter' } | { ok: false; error: string } {
  if (!rawObj || typeof rawObj !== 'object' || Array.isArray(rawObj)) {
    return { ok: false, error: 'Map bundle must be a JSON object.' };
  }
  const obj = rawObj as Record<string, unknown>;
  if (obj.schemaVersion !== CMS_MAP_SCHEMA_VERSION) {
    return { ok: false, error: `Unsupported map schemaVersion. Only schemaVersion=${CMS_MAP_SCHEMA_VERSION} is supported.` };
  }

  const mapKey = sanitizeKeySlug(obj.mapKey);
  if (!mapKey || mapKey === 'default') {
    return { ok: false, error: 'mapKey must be 2..32 lowercase alphanumeric/underscore/dash characters and not "default".' };
  }

  if (obj.mode !== 'parkour' && obj.mode !== 'shooter') {
    return { ok: false, error: 'mode must be "parkour" or "shooter".' };
  }
  const mode = obj.mode;

  if (!isFiniteNum(obj.halfW, 14, 90) || !isFiniteNum(obj.halfL, 14, 90)) {
    return { ok: false, error: 'halfW and halfL must be finite numbers between 14 and 90.' };
  }

  const spawn = obj.playerSpawn as Record<string, unknown> | undefined;
  if (
    !spawn ||
    typeof spawn !== 'object' ||
    !isFiniteNum(spawn.x, -obj.halfW + 1, obj.halfW - 1) ||
    !isFiniteNum(spawn.y, -20, 40) ||
    !isFiniteNum(spawn.z, -obj.halfL + 1, obj.halfL - 1)
  ) {
    return { ok: false, error: 'playerSpawn {x, y, z} must be finite and inside map bounds.' };
  }
  const spawnYaw = isFiniteNum(spawn.yawDeg, -360, 360) ? spawn.yawDeg : 0;

  const hasVoidFall = typeof obj.hasVoidFall === 'boolean' ? obj.hasVoidFall : mode === 'parkour';
  const voidFallY = isFiniteNum(obj.voidFallY, -60, 20) ? obj.voidFallY : -3.8;
  const includeGroundZero = typeof obj.includeGroundZero === 'boolean' ? obj.includeGroundZero : mode === 'shooter';

  const groundPlanesRaw = Array.isArray(obj.groundPlanes) ? obj.groundPlanes : [];
  if (groundPlanesRaw.length > 100) {
    return { ok: false, error: 'groundPlanes exceeds max cap (100).' };
  }
  const groundPlanes = [];
  for (let i = 0; i < groundPlanesRaw.length; i++) {
    const gp = groundPlanesRaw[i] as Record<string, unknown>;
    if (!gp || typeof gp !== 'object') return { ok: false, error: `Invalid groundPlane at index ${i}.` };
    if (
      !isFiniteNum(gp.minX) ||
      !isFiniteNum(gp.maxX) ||
      !isFiniteNum(gp.minZ) ||
      !isFiniteNum(gp.maxZ) ||
      !isFiniteNum(gp.y, -50, 80) ||
      gp.minX >= gp.maxX ||
      gp.minZ >= gp.maxZ
    ) {
      return { ok: false, error: `Invalid groundPlane coordinates at index ${i}.` };
    }
    const texId = typeof gp.texId === 'string' && ALLOWED_TEX_IDS.has(gp.texId) ? gp.texId : 'ARENA_FLOOR';
    const uvScale = isFiniteNum(gp.uvScale, 0.02, 8) ? gp.uvScale : 0.25;
    groundPlanes.push({ minX: gp.minX, minZ: gp.minZ, maxX: gp.maxX, maxZ: gp.maxZ, y: gp.y, texId, uvScale });
  }

  const boxesRaw = Array.isArray(obj.boxes) ? obj.boxes : [];
  if (boxesRaw.length === 0 || boxesRaw.length > 600) {
    return { ok: false, error: 'boxes must contain between 1 and 600 axis-aligned blocks.' };
  }
  const boxes = [];
  for (let i = 0; i < boxesRaw.length; i++) {
    const bx = boxesRaw[i] as Record<string, unknown>;
    if (!bx || typeof bx !== 'object') return { ok: false, error: `Invalid box at index ${i}.` };
    if (
      !isFiniteNum(bx.minX) ||
      !isFiniteNum(bx.maxX) ||
      !isFiniteNum(bx.minY, -80, 120) ||
      !isFiniteNum(bx.maxY, -80, 120) ||
      !isFiniteNum(bx.minZ) ||
      !isFiniteNum(bx.maxZ) ||
      bx.minX >= bx.maxX ||
      bx.minY >= bx.maxY ||
      bx.minZ >= bx.maxZ
    ) {
      return { ok: false, error: `Invalid box bounds at index ${i}.` };
    }
    const texId = typeof bx.texId === 'string' && ALLOWED_TEX_IDS.has(bx.texId) ? bx.texId : 'ROOF_DECK';
    const uvScale = isFiniteNum(bx.uvScale, 0.02, 8) ? bx.uvScale : 0.32;
    const blocksPlayer = typeof bx.blocksPlayer === 'boolean' ? bx.blocksPlayer : true;
    const blocksBullets = typeof bx.blocksBullets === 'boolean' ? bx.blocksBullets : true;
    const decorative = typeof bx.decorative === 'boolean' ? bx.decorative : false;
    let tint: [number, number, number] = [1, 1, 1];
    if (Array.isArray(bx.tint) && bx.tint.length === 3 && bx.tint.every((n) => isFiniteNum(n, 0, 1))) {
      tint = [bx.tint[0] as number, bx.tint[1] as number, bx.tint[2] as number];
    }
    boxes.push({
      minX: bx.minX,
      minY: bx.minY,
      minZ: bx.minZ,
      maxX: bx.maxX,
      maxY: bx.maxY,
      maxZ: bx.maxZ,
      texId,
      uvScale,
      blocksPlayer,
      blocksBullets,
      decorative,
      tint,
    });
  }

  const rampsRaw = Array.isArray(obj.ramps) ? obj.ramps : [];
  if (rampsRaw.length > 80) {
    return { ok: false, error: 'ramps exceeds max cap (80).' };
  }
  const ramps = [];
  for (let i = 0; i < rampsRaw.length; i++) {
    const rp = rampsRaw[i] as Record<string, unknown>;
    if (!rp || typeof rp !== 'object') return { ok: false, error: `Invalid ramp at index ${i}.` };
    if (
      !isFiniteNum(rp.minX) ||
      !isFiniteNum(rp.maxX) ||
      !isFiniteNum(rp.minZ) ||
      !isFiniteNum(rp.maxZ) ||
      !isFiniteNum(rp.startY, -40, 80) ||
      !isFiniteNum(rp.endY, -40, 80) ||
      rp.minX >= rp.maxX ||
      rp.minZ >= rp.maxZ ||
      typeof rp.axis !== 'string' ||
      !ALLOWED_RAMP_AXES.has(rp.axis)
    ) {
      return { ok: false, error: `Invalid ramp definition at index ${i}.` };
    }
    const texId = typeof rp.texId === 'string' && ALLOWED_TEX_IDS.has(rp.texId) ? rp.texId : 'ACCENT_ORANGE';
    const uvScale = isFiniteNum(rp.uvScale, 0.02, 8) ? rp.uvScale : 0.35;
    ramps.push({
      minX: rp.minX,
      maxX: rp.maxX,
      minZ: rp.minZ,
      maxZ: rp.maxZ,
      startY: rp.startY,
      endY: rp.endY,
      axis: rp.axis,
      texId,
      uvScale,
    });
  }

  const checkpointsRaw = Array.isArray(obj.checkpoints) ? obj.checkpoints : [];
  if (checkpointsRaw.length > 32) {
    return { ok: false, error: 'checkpoints exceeds max cap (32).' };
  }
  const checkpoints = [];
  for (let i = 0; i < checkpointsRaw.length; i++) {
    const cp = checkpointsRaw[i] as Record<string, unknown>;
    if (
      !cp ||
      typeof cp !== 'object' ||
      !isFiniteNum(cp.x) ||
      !isFiniteNum(cp.y, -40, 80) ||
      !isFiniteNum(cp.z)
    ) {
      return { ok: false, error: `Invalid checkpoint at index ${i}.` };
    }
    checkpoints.push({
      index: typeof cp.index === 'number' && Number.isInteger(cp.index) ? cp.index : i,
      label: sanitizeCmsText(cp.label, 24) || (cp.isFinish ? 'FINISH' : `CP ${i + 1}`),
      section: sanitizeCmsText(cp.section, 24) || 'BEGINNER',
      x: cp.x,
      y: cp.y,
      z: cp.z,
      respawnYawDeg: isFiniteNum(cp.respawnYawDeg, -360, 360) ? cp.respawnYawDeg : 0,
      halfSizeX: isFiniteNum(cp.halfSizeX, 0.8, 12) ? cp.halfSizeX : 2.6,
      halfSizeZ: isFiniteNum(cp.halfSizeZ, 0.8, 12) ? cp.halfSizeZ : 2.6,
      isFinish: cp.isFinish === true,
    });
  }
  if (mode === 'parkour' && !checkpoints.some((c) => c.isFinish)) {
    return { ok: false, error: 'Parkour maps require at least one checkpoint with isFinish=true.' };
  }

  const targetsRaw = Array.isArray(obj.targets) ? obj.targets : [];
  if (targetsRaw.length > 64) {
    return { ok: false, error: 'targets exceeds max cap (64).' };
  }
  const targets = [];
  for (let i = 0; i < targetsRaw.length; i++) {
    const tg = targetsRaw[i] as Record<string, unknown>;
    if (!tg || typeof tg !== 'object' || !isFiniteNum(tg.x) || !isFiniteNum(tg.y, -40, 80) || !isFiniteNum(tg.z)) {
      return { ok: false, error: `Invalid target at index ${i}.` };
    }
    targets.push({
      id: typeof tg.id === 'number' && Number.isInteger(tg.id) ? tg.id : i,
      x: tg.x,
      y: tg.y,
      z: tg.z,
      facingYawDeg: isFiniteNum(tg.facingYawDeg, -360, 360) ? tg.facingYawDeg : 0,
    });
  }

  const ammoPadsRaw = Array.isArray(obj.ammoPads) ? obj.ammoPads : [];
  if (ammoPadsRaw.length > 16) {
    return { ok: false, error: 'ammoPads exceeds max cap (16).' };
  }
  const ammoPads = [];
  for (let i = 0; i < ammoPadsRaw.length; i++) {
    const ap = ammoPadsRaw[i] as Record<string, unknown>;
    if (!ap || typeof ap !== 'object' || !isFiniteNum(ap.x) || !isFiniteNum(ap.y, -40, 80) || !isFiniteNum(ap.z)) {
      return { ok: false, error: `Invalid ammoPad at index ${i}.` };
    }
    ammoPads.push({ x: ap.x, y: ap.y, z: ap.z });
  }

  let navGraph: {
    nodes: Array<{ x: number; y: number; z: number; zone: string }>;
    edges: Array<{ from: number; to: number; move: string; weightMult: number; jumpPeakExtraY: number }>;
    enemySpawnNodes: number[];
  } | null = null;

  if (obj.navGraph && typeof obj.navGraph === 'object') {
    const ng = obj.navGraph as Record<string, unknown>;
    const nodesRaw = Array.isArray(ng.nodes) ? ng.nodes : [];
    const edgesRaw = Array.isArray(ng.edges) ? ng.edges : [];
    const spawnsRaw = Array.isArray(ng.enemySpawnNodes) ? ng.enemySpawnNodes : [];
    if (nodesRaw.length === 0 || nodesRaw.length > 128) {
      return { ok: false, error: 'navGraph.nodes must contain 1..128 nodes.' };
    }
    if (edgesRaw.length > 512) {
      return { ok: false, error: 'navGraph.edges exceeds max cap (512).' };
    }
    const nodes = nodesRaw.map((nr, idx) => {
      const r = nr as Record<string, unknown>;
      if (!r || !isFiniteNum(r.x) || !isFiniteNum(r.y, -40, 80) || !isFiniteNum(r.z)) {
        throw new Error(`Invalid navGraph node at index ${idx}.`);
      }
      return { x: r.x, y: r.y, z: r.z, zone: sanitizeCmsText(r.zone, 32) || `node_${idx}` };
    });
    const edges = edgesRaw.map((er, idx) => {
      const e = er as Record<string, unknown>;
      if (
        !e ||
        typeof e.from !== 'number' ||
        typeof e.to !== 'number' ||
        !Number.isInteger(e.from) ||
        !Number.isInteger(e.to) ||
        e.from < 0 ||
        e.from >= nodes.length ||
        e.to < 0 ||
        e.to >= nodes.length
      ) {
        throw new Error(`Invalid navGraph edge indices at index ${idx}.`);
      }
      const move = typeof e.move === 'string' && ALLOWED_NAV_MOVES.has(e.move) ? e.move : 'RUN';
      const weightMult = isFiniteNum(e.weightMult, 0.2, 5) ? e.weightMult : 1.0;
      const jumpPeakExtraY = isFiniteNum(e.jumpPeakExtraY, 0, 5) ? e.jumpPeakExtraY : 0;
      return { from: e.from, to: e.to, move, weightMult, jumpPeakExtraY };
    });
    const enemySpawnNodes = spawnsRaw.filter(
      (n): n is number => typeof n === 'number' && Number.isInteger(n) && n >= 0 && n < nodes.length
    );
    navGraph = {
      nodes,
      edges,
      enemySpawnNodes: enemySpawnNodes.length > 0 ? enemySpawnNodes : [0],
    };
  }

  const normalized = {
    schemaVersion: CMS_MAP_SCHEMA_VERSION,
    mapKey,
    mode,
    halfW: obj.halfW,
    halfL: obj.halfL,
    playerSpawn: { x: spawn.x, y: spawn.y, z: spawn.z, yawDeg: spawnYaw },
    hasVoidFall,
    voidFallY,
    includeGroundZero,
    groundPlanes,
    boxes,
    ramps,
    checkpoints,
    targets,
    ammoPads,
    navGraph,
  };

  const normalizedJson = JSON.stringify(normalized);
  if (new TextEncoder().encode(normalizedJson).byteLength > CMS_MAX_MAP_BYTES) {
    return { ok: false, error: `Normalized map JSON exceeds ${CMS_MAX_MAP_BYTES} bytes limit.` };
  }

  return { ok: true, normalizedJson, mapKey, mode };
}

export function validateRemoteGameConfig(
  raw: unknown
): { ok: true; config: RemoteGameConfig } | { ok: false; error: string } {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    return { ok: false, error: 'Config payload must be a JSON object.' };
  }
  const obj = raw as Record<string, unknown>;

  const fireInt =
    obj.pistolFireIntervalSec === undefined
      ? DEFAULT_REMOTE_GAME_CONFIG.pistolFireIntervalSec
      : obj.pistolFireIntervalSec;
  if (typeof fireInt !== 'number' || !Number.isFinite(fireInt) || fireInt < 0.1 || fireInt > 0.4) {
    return { ok: false, error: 'pistolFireIntervalSec must be between 0.10 and 0.40.' };
  }

  const magSize =
    obj.pistolMagSize === undefined ? DEFAULT_REMOTE_GAME_CONFIG.pistolMagSize : obj.pistolMagSize;
  if (typeof magSize !== 'number' || !Number.isInteger(magSize) || magSize < 8 || magSize > 24) {
    return { ok: false, error: 'pistolMagSize must be an integer between 8 and 24.' };
  }

  const reloadTime =
    obj.pistolReloadTimeSec === undefined
      ? DEFAULT_REMOTE_GAME_CONFIG.pistolReloadTimeSec
      : obj.pistolReloadTimeSec;
  if (typeof reloadTime !== 'number' || !Number.isFinite(reloadTime) || reloadTime < 0.9 || reloadTime > 2.5) {
    return { ok: false, error: 'pistolReloadTimeSec must be between 0.90 and 2.50.' };
  }

  const moveMult =
    obj.playerMoveSpeedMult === undefined
      ? DEFAULT_REMOTE_GAME_CONFIG.playerMoveSpeedMult
      : obj.playerMoveSpeedMult;
  if (typeof moveMult !== 'number' || !Number.isFinite(moveMult) || moveMult < 0.8 || moveMult > 1.35) {
    return { ok: false, error: 'playerMoveSpeedMult must be between 0.80 and 1.35.' };
  }

  const jumpMult =
    obj.playerJumpMult === undefined ? DEFAULT_REMOTE_GAME_CONFIG.playerJumpMult : obj.playerJumpMult;
  if (typeof jumpMult !== 'number' || !Number.isFinite(jumpMult) || jumpMult < 0.85 || jumpMult > 1.25) {
    return { ok: false, error: 'playerJumpMult must be between 0.85 and 1.25.' };
  }

  const reactionMult =
    obj.enemyReactionMult === undefined
      ? DEFAULT_REMOTE_GAME_CONFIG.enemyReactionMult
      : obj.enemyReactionMult;
  if (typeof reactionMult !== 'number' || !Number.isFinite(reactionMult) || reactionMult < 0.7 || reactionMult > 1.5) {
    return { ok: false, error: 'enemyReactionMult must be between 0.70 and 1.50.' };
  }

  const spreadMult =
    obj.enemySpreadMult === undefined ? DEFAULT_REMOTE_GAME_CONFIG.enemySpreadMult : obj.enemySpreadMult;
  if (typeof spreadMult !== 'number' || !Number.isFinite(spreadMult) || spreadMult < 0.6 || spreadMult > 1.6) {
    return { ok: false, error: 'enemySpreadMult must be between 0.60 and 1.60.' };
  }

  const activeParkourMapKey =
    obj.activeParkourMapKey === undefined || obj.activeParkourMapKey === ''
      ? 'default'
      : sanitizeKeySlug(obj.activeParkourMapKey);
  if (!activeParkourMapKey) {
    return { ok: false, error: 'activeParkourMapKey must be "default" or a valid mapKey slug.' };
  }

  const activeShooterMapKey =
    obj.activeShooterMapKey === undefined || obj.activeShooterMapKey === ''
      ? 'default'
      : sanitizeKeySlug(obj.activeShooterMapKey);
  if (!activeShooterMapKey) {
    return { ok: false, error: 'activeShooterMapKey must be "default" or a valid mapKey slug.' };
  }

  return {
    ok: true,
    config: {
      pistolFireIntervalSec: Number(fireInt.toFixed(3)),
      pistolMagSize: magSize,
      pistolReloadTimeSec: Number(reloadTime.toFixed(3)),
      playerMoveSpeedMult: Number(moveMult.toFixed(3)),
      playerJumpMult: Number(jumpMult.toFixed(3)),
      enemyReactionMult: Number(reactionMult.toFixed(3)),
      enemySpreadMult: Number(spreadMult.toFixed(3)),
      activeParkourMapKey,
      activeShooterMapKey,
      maintenanceNoticeFa: sanitizeCmsText(obj.maintenanceNoticeFa, 160),
      maintenanceNoticeEn: sanitizeCmsText(obj.maintenanceNoticeEn, 160),
    },
  };
}

export async function storeCmsAsset(
  env: Env,
  params: {
    id: string;
    name: string;
    kind: 'map_bundle' | 'banner_image' | 'icon';
    mimeType: string;
    bytes: Uint8Array;
    sha256: string;
    createdBy: string;
    nowMs: number;
  }
): Promise<{ storageBackend: 'd1' | 'r2'; r2Key: string | null }> {
  if (env.R2_ASSETS) {
    const r2Key = `cms/${params.kind}/${params.id}`;
    await env.R2_ASSETS.put(r2Key, params.bytes, {
      httpMetadata: {
        contentType: params.mimeType,
        cacheControl: 'public, max-age=86400',
      },
      customMetadata: {
        sha256: params.sha256,
        kind: params.kind,
      },
    });
    await env.DB
      .prepare(
        `INSERT INTO content_assets (id, name, kind, mime_type, byte_size, sha256, storage_backend, r2_key, created_by, created_at)
         VALUES (?, ?, ?, ?, ?, ?, 'r2', ?, ?, ?)`
      )
      .bind(params.id, params.name, params.kind, params.mimeType, params.bytes.byteLength, params.sha256, r2Key, params.createdBy, params.nowMs)
      .run();
    return { storageBackend: 'r2', r2Key };
  }

  // Enforce per-row D1 Base64 size limit and aggregate encoded cap when R2 is not bound.
  const b64 = bytesToBase64(params.bytes);
  const encodedByteLength = utf8ByteLength(b64);
  if (encodedByteLength > CMS_MAX_D1_BASE64_BYTES) {
    throw new CmsPayloadTooLargeError(
      `Asset Base64 size (${encodedByteLength} bytes) exceeds conservative D1 per-row limit (${CMS_MAX_D1_BASE64_BYTES} bytes, safely below D1's ~2 MB row limit). Enable optional R2 storage for larger assets.`,
      {
        limitBackend: 'd1',
        maxRawBytes: CMS_MAX_D1_RAW_ASSET_BYTES,
        maxEncodedBytes: CMS_MAX_D1_BASE64_BYTES,
        actualRawBytes: params.bytes.byteLength,
        actualEncodedBytes: encodedByteLength,
        r2Required: true,
      }
    );
  }

  const usageRow = await env.DB
    .prepare(`SELECT COALESCE(SUM(LENGTH(data_base64)), 0) AS total_encoded_bytes FROM content_asset_blobs`)
    .first<{ total_encoded_bytes: number }>();
  if (Number(usageRow?.total_encoded_bytes ?? 0) + encodedByteLength > CMS_MAX_D1_TOTAL_ENCODED_BYTES) {
    throw new CmsPayloadTooLargeError(
      `Aggregate D1 CMS Base64 storage cap (${CMS_MAX_D1_TOTAL_ENCODED_BYTES} bytes) reached. Enable optional R2 bucket or remove unused assets.`,
      {
        limitBackend: 'd1',
        maxRawBytes: CMS_MAX_D1_RAW_ASSET_BYTES,
        maxEncodedBytes: CMS_MAX_D1_TOTAL_ENCODED_BYTES,
        actualRawBytes: params.bytes.byteLength,
        actualEncodedBytes: encodedByteLength,
        r2Required: true,
      }
    );
  }

  await env.DB
    .prepare(
      `INSERT INTO content_assets (id, name, kind, mime_type, byte_size, sha256, storage_backend, r2_key, created_by, created_at)
       VALUES (?, ?, ?, ?, ?, ?, 'd1', NULL, ?, ?)`
    )
    .bind(params.id, params.name, params.kind, params.mimeType, params.bytes.byteLength, params.sha256, params.createdBy, params.nowMs)
    .run();

  await env.DB
    .prepare(`INSERT INTO content_asset_blobs (asset_id, data_base64, created_at) VALUES (?, ?, ?)`)
    .bind(params.id, b64, params.nowMs)
    .run();

  return { storageBackend: 'd1', r2Key: null };
}

export async function readCmsAssetBytes(
  env: Env,
  assetId: string
): Promise<{ bytes: Uint8Array; mimeType: string; sha256: string; byteSize: number; name: string } | null> {
  const row = await env.DB
    .prepare(
      `SELECT id, name, mime_type, byte_size, sha256, storage_backend, r2_key
       FROM content_assets
       WHERE id = ? AND deleted_at IS NULL`
    )
    .bind(assetId)
    .first<{
      id: string;
      name: string;
      mime_type: string;
      byte_size: number;
      sha256: string;
      storage_backend: 'd1' | 'r2';
      r2_key: string | null;
    }>();
  if (!row) return null;

  if (row.storage_backend === 'r2' && row.r2_key && env.R2_ASSETS) {
    const obj = await env.R2_ASSETS.get(row.r2_key);
    if (!obj) return null;
    const buf = await obj.arrayBuffer();
    return {
      bytes: new Uint8Array(buf),
      mimeType: row.mime_type,
      sha256: row.sha256,
      byteSize: row.byte_size,
      name: row.name,
    };
  }

  const blob = await env.DB
    .prepare(`SELECT data_base64 FROM content_asset_blobs WHERE asset_id = ?`)
    .bind(row.id)
    .first<{ data_base64: string }>();
  if (!blob) return null;

  return {
    bytes: base64ToBytes(blob.data_base64),
    mimeType: row.mime_type,
    sha256: row.sha256,
    byteSize: row.byte_size,
    name: row.name,
  };
}

export async function getActiveConfig(db: D1Database): Promise<{ version: number; config: RemoteGameConfig; minClientVersion: number }> {
  const state = await db
    .prepare(`SELECT active_config_version FROM content_state WHERE id = 1`)
    .first<{ active_config_version: number }>();

  const ver = Number(state?.active_config_version ?? 0);
  if (ver > 0) {
    const row = await db
      .prepare(`SELECT version, config_json, min_client_version FROM content_config_releases WHERE version = ?`)
      .bind(ver)
      .first<{ version: number; config_json: string; min_client_version: number }>();
    if (row) {
      try {
        const parsed = validateRemoteGameConfig(JSON.parse(row.config_json));
        if (parsed.ok) {
          return { version: row.version, config: parsed.config, minClientVersion: row.min_client_version };
        }
      } catch {
        // Fallback to safe defaults
      }
    }
  }
  return { version: 0, config: { ...DEFAULT_REMOTE_GAME_CONFIG }, minClientVersion: 1 };
}

export async function buildCurrentLiveSnapshot(
  db: D1Database,
  releaseVersion: number,
  nowMs: number = Date.now()
): Promise<ReleaseManifestSnapshot> {
  const [cfgState, mapRows, annRows] = await Promise.all([
    getActiveConfig(db),
    db
      .prepare(
        `SELECT id, map_key, version, mode, display_name_fa, display_name_en,
                description_fa, description_en, schema_version, min_client_version,
                asset_id, sha256, byte_size, published_at, created_at
         FROM content_maps
         WHERE status = 'published'
         ORDER BY mode ASC, published_at DESC, version DESC`
      )
      .all<{
        id: string;
        map_key: string;
        version: number;
        mode: 'parkour' | 'shooter';
        display_name_fa: string;
        display_name_en: string;
        description_fa: string;
        description_en: string;
        schema_version: number;
        min_client_version: number;
        asset_id: string;
        sha256: string;
        byte_size: number;
        published_at: number | null;
        created_at: number;
      }>(),
    db
      .prepare(
        `SELECT a.id, a.kind, a.title_fa, a.title_en, a.body_fa, a.body_en,
                a.banner_asset_id, a.starts_at, a.ends_at, a.priority, a.min_client_version,
                a.published_at, a.created_at,
                ca.sha256 AS banner_sha256, ca.byte_size AS banner_size
         FROM content_announcements a
         LEFT JOIN content_assets ca ON ca.id = a.banner_asset_id AND ca.deleted_at IS NULL
         WHERE a.status = 'published'
         ORDER BY a.priority DESC, a.published_at DESC`
      )
      .all<{
        id: string;
        kind: 'news' | 'update' | 'event';
        title_fa: string;
        title_en: string;
        body_fa: string;
        body_en: string;
        banner_asset_id: string | null;
        starts_at: number | null;
        ends_at: number | null;
        priority: number;
        min_client_version: number;
        published_at: number | null;
        created_at: number;
        banner_sha256: string | null;
        banner_size: number | null;
      }>(),
  ]);

  // Keep highest published version per map_key
  const seenKeys = new Set<string>();
  const maps: PublishedMapEntry[] = [];
  for (const m of mapRows.results) {
    if (seenKeys.has(m.map_key)) continue;
    seenKeys.add(m.map_key);
    maps.push({
      id: m.id,
      mapKey: m.map_key,
      version: m.version,
      mode: m.mode,
      displayNameFa: m.display_name_fa,
      displayNameEn: m.display_name_en,
      descriptionFa: m.description_fa,
      descriptionEn: m.description_en,
      schemaVersion: m.schema_version,
      minClientVersion: m.min_client_version,
      assetId: m.asset_id,
      downloadPath: `/content/assets/${m.asset_id}`,
      fileSize: m.byte_size,
      sha256: m.sha256,
      publishedAt: m.published_at ?? m.created_at,
    });
  }

  const announcements: PublishedAnnouncementEntry[] = annRows.results.map((a) => ({
    id: a.id,
    kind: a.kind,
    titleFa: a.title_fa,
    titleEn: a.title_en,
    bodyFa: a.body_fa,
    bodyEn: a.body_en,
    bannerAssetId: a.banner_asset_id,
    bannerPath: a.banner_asset_id ? `/content/assets/${a.banner_asset_id}` : null,
    bannerSha256: a.banner_sha256,
    bannerSize: a.banner_size,
    startsAt: a.starts_at,
    endsAt: a.ends_at,
    priority: a.priority,
    minClientVersion: a.min_client_version,
    publishedAt: a.published_at ?? a.created_at,
  }));

  return {
    releaseVersion,
    minClientVersion: cfgState.minClientVersion,
    publishedAt: nowMs,
    config: cfgState.config,
    maps,
    announcements,
  };
}

export async function publishLiveRelease(
  db: D1Database,
  params: { createdBy: string; summary: string; nowMs?: number }
): Promise<ReleaseManifestSnapshot> {
  const nowMs = params.nowMs ?? Date.now();
  const maxRow = await db
    .prepare(`SELECT COALESCE(MAX(release_version), 0) AS max_ver FROM content_releases`)
    .first<{ max_ver: number }>();
  const nextVersion = Number(maxRow?.max_ver ?? 0) + 1;

  const snapshot = await buildCurrentLiveSnapshot(db, nextVersion, nowMs);
  const manifestJson = JSON.stringify(snapshot);

  await db
    .prepare(
      `INSERT INTO content_releases (id, release_version, summary, manifest_json, min_client_version, status, created_by, created_at)
       VALUES (?, ?, ?, ?, ?, 'published', ?, ?)`
    )
    .bind(crypto.randomUUID(), nextVersion, sanitizeCmsText(params.summary, 200), manifestJson, snapshot.minClientVersion, params.createdBy, nowMs)
    .run();

  await db
    .prepare(
      `INSERT INTO content_state (id, active_release_version, active_config_version, updated_at)
       VALUES (1, ?, (SELECT COALESCE(active_config_version, 0) FROM content_state WHERE id = 1), ?)
       ON CONFLICT(id) DO UPDATE SET active_release_version = excluded.active_release_version, updated_at = excluded.updated_at`
    )
    .bind(nextVersion, nowMs)
    .run();

  return snapshot;
}

export async function rollbackLiveRelease(
  db: D1Database,
  params: { targetReleaseVersion: number; createdBy: string; reason: string; nowMs?: number }
): Promise<{ restored: ReleaseManifestSnapshot; newReleaseVersion: number } | null> {
  const nowMs = params.nowMs ?? Date.now();
  const targetRow = await db
    .prepare(`SELECT release_version, manifest_json, min_client_version FROM content_releases WHERE release_version = ?`)
    .bind(params.targetReleaseVersion)
    .first<{ release_version: number; manifest_json: string; min_client_version: number }>();
  if (!targetRow) return null;

  const targetSnapshot = JSON.parse(targetRow.manifest_json) as ReleaseManifestSnapshot;

  // Synchronize published flags in content_maps & content_announcements to match restored release snapshot
  const restoredMapIds = new Set(targetSnapshot.maps.map((m) => m.id));
  const restoredAnnIds = new Set(targetSnapshot.announcements.map((a) => a.id));

  await db.prepare(`UPDATE content_maps SET status = 'unpublished' WHERE status = 'published'`).run();
  for (const mapId of restoredMapIds) {
    await db.prepare(`UPDATE content_maps SET status = 'published', published_at = COALESCE(published_at, ?) WHERE id = ?`).bind(nowMs, mapId).run();
  }

  await db.prepare(`UPDATE content_announcements SET status = 'unpublished' WHERE status = 'published'`).run();
  for (const annId of restoredAnnIds) {
    await db.prepare(`UPDATE content_announcements SET status = 'published', published_at = COALESCE(published_at, ?) WHERE id = ?`).bind(nowMs, annId).run();
  }

  // Record restored config as a published config revision so active_config_version matches
  const cfgInsert = await db
    .prepare(
      `INSERT INTO content_config_releases (config_json, note, min_client_version, status, created_by, created_at, published_at)
       VALUES (?, ?, ?, 'published', ?, ?, ?)`
    )
    .bind(
      JSON.stringify(targetSnapshot.config),
      `Rollback config from release v${params.targetReleaseVersion}`,
      targetRow.min_client_version,
      params.createdBy,
      nowMs,
      nowMs
    )
    .run();
  const newConfigVersion = Number(cfgInsert.meta.last_row_id ?? 0);

  // Mark newer intermediate releases as rolled_back
  await db
    .prepare(`UPDATE content_releases SET status = 'rolled_back' WHERE release_version > ?`)
    .bind(params.targetReleaseVersion)
    .run();

  const maxRow = await db
    .prepare(`SELECT COALESCE(MAX(release_version), 0) AS max_ver FROM content_releases`)
    .first<{ max_ver: number }>();
  const nextVersion = Number(maxRow?.max_ver ?? 0) + 1;

  const restoredSnapshot: ReleaseManifestSnapshot = {
    releaseVersion: nextVersion,
    minClientVersion: targetSnapshot.minClientVersion,
    publishedAt: nowMs,
    config: targetSnapshot.config,
    maps: targetSnapshot.maps,
    announcements: targetSnapshot.announcements,
  };

  await db
    .prepare(
      `INSERT INTO content_releases (id, release_version, summary, manifest_json, min_client_version, status, created_by, created_at)
       VALUES (?, ?, ?, ?, ?, 'published', ?, ?)`
    )
    .bind(
      crypto.randomUUID(),
      nextVersion,
      sanitizeCmsText(`Rollback to v${params.targetReleaseVersion}: ${params.reason}`, 200),
      JSON.stringify(restoredSnapshot),
      restoredSnapshot.minClientVersion,
      params.createdBy,
      nowMs
    )
    .run();

  await db
    .prepare(
      `INSERT INTO content_state (id, active_release_version, active_config_version, updated_at)
       VALUES (1, ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET
         active_release_version = excluded.active_release_version,
         active_config_version = excluded.active_config_version,
         updated_at = excluded.updated_at`
    )
    .bind(nextVersion, newConfigVersion, nowMs)
    .run();

  const { markRollbackLifecycleStates } = await import('./cmsWorkflow');
  await markRollbackLifecycleStates(db, {
    restoredMapIds,
    restoredAnnIds,
    newConfigVersion,
    newReleaseVersion: nextVersion,
    nowMs,
  });

  return { restored: restoredSnapshot, newReleaseVersion: nextVersion };
}

export async function getPublicContentManifest(
  db: D1Database,
  clientVersionCode: number,
  nowMs: number = Date.now()
): Promise<ReleaseManifestSnapshot> {
  const state = await db
    .prepare(`SELECT active_release_version FROM content_state WHERE id = 1`)
    .first<{ active_release_version: number }>();
  const activeVer = Number(state?.active_release_version ?? 0);

  let rawSnapshot: ReleaseManifestSnapshot | null = null;
  if (activeVer > 0) {
    const rel = await db
      .prepare(`SELECT manifest_json FROM content_releases WHERE release_version = ?`)
      .bind(activeVer)
      .first<{ manifest_json: string }>();
    if (rel) {
      try {
        rawSnapshot = JSON.parse(rel.manifest_json) as ReleaseManifestSnapshot;
      } catch {
        rawSnapshot = null;
      }
    }
  }

  if (!rawSnapshot) {
    return {
      releaseVersion: 0,
      minClientVersion: 1,
      publishedAt: 0,
      config: { ...DEFAULT_REMOTE_GAME_CONFIG },
      maps: [],
      announcements: [],
    };
  }

  const compatibleMaps = rawSnapshot.maps.filter((m) => m.minClientVersion <= clientVersionCode);
  const compatibleAnnouncements = rawSnapshot.announcements.filter((a) => {
    if (a.minClientVersion > clientVersionCode) return false;
    if (a.startsAt !== null && nowMs < a.startsAt) return false;
    if (a.endsAt !== null && nowMs > a.endsAt) return false;
    return true;
  });

  // If active map keys are filtered out by clientVersion, keep config pointing to "default"
  const availableKeys = new Set(compatibleMaps.map((m) => m.mapKey));
  const safeConfig: RemoteGameConfig = {
    ...rawSnapshot.config,
    activeParkourMapKey:
      rawSnapshot.config.activeParkourMapKey !== 'default' && !availableKeys.has(rawSnapshot.config.activeParkourMapKey)
        ? 'default'
        : rawSnapshot.config.activeParkourMapKey,
    activeShooterMapKey:
      rawSnapshot.config.activeShooterMapKey !== 'default' && !availableKeys.has(rawSnapshot.config.activeShooterMapKey)
        ? 'default'
        : rawSnapshot.config.activeShooterMapKey,
  };

  return {
    releaseVersion: rawSnapshot.releaseVersion,
    minClientVersion: rawSnapshot.minClientVersion,
    publishedAt: rawSnapshot.publishedAt,
    config: safeConfig,
    maps: compatibleMaps,
    announcements: compatibleAnnouncements,
  };
}
