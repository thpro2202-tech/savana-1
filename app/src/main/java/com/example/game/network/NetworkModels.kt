package com.example.game.network

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
  val error: String = "Request failed",
  val retryAfterSeconds: Int? = null,
)

@JsonClass(generateAdapter = true)
data class HealthDatabaseInfo(
  val connected: Boolean = false,
  val latencyMs: Long? = null,
  val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class HealthResponse(
  val status: String = "error",
  val apiVersion: String = "",
  val environment: String = "",
  val database: HealthDatabaseInfo = HealthDatabaseInfo(),
  val timestamp: String = "",
)

@JsonClass(generateAdapter = true)
data class UsageCountersDto(
  val httpRequests: Int = 0,
  val authOps: Int = 0,
  val d1Reads: Int = 0,
  val d1Writes: Int = 0,
  val roomsCreated: Int = 0,
  val matchesCompleted: Int = 0,
)

@JsonClass(generateAdapter = true)
data class FreeTierLimitsDto(
  val workerRequestsPerDay: Int = 100_000,
  val d1RowsReadPerDay: Int = 5_000_000,
  val d1RowsWrittenPerDay: Int = 100_000,
  val doRequestsPerDay: Int = 100_000,
  val note: String = "",
)

@JsonClass(generateAdapter = true)
data class UsageUtilizationDto(
  val workerRequests: Double = 0.0,
  val d1Reads: Double = 0.0,
  val d1Writes: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class UsageSnapshotResponse(
  val dayKey: String = "",
  val counters: UsageCountersDto = UsageCountersDto(),
  val freeTierLimits: FreeTierLimitsDto = FreeTierLimitsDto(),
  val estimatedUtilizationPct: UsageUtilizationDto = UsageUtilizationDto(),
)

@JsonClass(generateAdapter = true)
data class RegisterRequest(
  val username: String,
  val password: String,
  val displayName: String? = null,
  val preferredLang: String = "fa",
)

@JsonClass(generateAdapter = true)
data class LoginRequest(
  val username: String,
  val password: String,
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
  val id: String,
  val username: String,
  val displayName: String,
  val preferredLang: String = "fa",
  val avatarAccent: String = "cyan",
  val role: String = "player",
  val isOwner: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class AuthResponse(
  val token: String,
  val expiresAt: Long,
  val user: AuthUserDto,
)

@JsonClass(generateAdapter = true)
data class LogoutResponse(
  val loggedOut: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class PlayerStatsDto(
  val matchesPlayed: Int = 0,
  val wins: Int = 0,
  val kills: Int = 0,
  val deaths: Int = 0,
  val headshots: Int = 0,
  val totalScore: Int = 0,
  val bestParkourMs: Long? = null,
)

@JsonClass(generateAdapter = true)
data class ProfileDto(
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarAccent: String = "cyan",
  val bio: String = "",
  val preferredLang: String = "fa",
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class MeUserDto(
  val id: String,
  val username: String,
  val displayName: String,
  val avatarAccent: String = "cyan",
  val bio: String = "",
  val preferredLang: String = "fa",
  val role: String = "player",
  val isOwner: Boolean = false,
  val createdAt: Long = 0L,
  val lastLoginAt: Long? = null,
)

@JsonClass(generateAdapter = true)
data class MeResponse(
  val user: MeUserDto,
  val stats: PlayerStatsDto,
)

@JsonClass(generateAdapter = true)
data class ProfileResponse(
  val profile: ProfileDto,
  val stats: PlayerStatsDto,
)

@JsonClass(generateAdapter = true)
data class UpdateProfileRequest(
  val displayName: String? = null,
  val avatarAccent: String? = null,
  val bio: String? = null,
  val preferredLang: String? = null,
)

@JsonClass(generateAdapter = true)
data class UpdateProfileResponse(
  val profile: ProfileDto,
)

@JsonClass(generateAdapter = true)
data class CloudSaveDataDto(
  val localUpdatedAtMs: Long = 0L,
  val bestParkourTimeSec: Float = 0f,
  val shooterTutorialCompleted: Boolean = false,
  val parkourTutorialCompleted: Boolean = false,
  val welcomeShown: Boolean = false,
  val preferredDifficulty: String = "NORMAL",
  val lookSensitivity: Float = 1.0f,
  val adsSensitivity: Float = 0.65f,
  val invertY: Boolean = false,
  val hapticsEnabled: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class CloudSaveResponse(
  val hasSave: Boolean = false,
  val saveVersion: Int = 0,
  val saveData: CloudSaveDataDto? = null,
  val updatedAt: Long? = null,
)

@JsonClass(generateAdapter = true)
data class PutCloudSaveRequest(
  val saveVersion: Int = 1,
  val saveData: CloudSaveDataDto,
)

@JsonClass(generateAdapter = true)
data class PutCloudSaveResponse(
  val saved: Boolean = true,
  val saveVersion: Int = 1,
  val byteLength: Int = 0,
  val updatedAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class LeaderboardEntryDto(
  val rank: Int = 0,
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarAccent: String = "cyan",
  val matchesPlayed: Int = 0,
  val wins: Int = 0,
  val kills: Int = 0,
  val deaths: Int = 0,
  val headshots: Int = 0,
  val totalScore: Int = 0,
  val bestTimeMs: Long? = null,
  val checkpointsCleared: Int? = null,
  val achievedAt: Long? = null,
)

@JsonClass(generateAdapter = true)
data class LeaderboardResponse(
  val metric: String = "kills",
  val courseId: String? = null,
  val entries: List<LeaderboardEntryDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SubmitParkourRecordRequest(
  val courseId: String = "default",
  val bestTimeMs: Long,
  val checkpointsCleared: Int = 0,
)

@JsonClass(generateAdapter = true)
data class ParkourRecordDto(
  val courseId: String = "default",
  val bestTimeMs: Long = 0L,
  val checkpointsCleared: Int = 0,
  val achievedAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class SubmitParkourRecordResponse(
  val isNewPersonalBest: Boolean = false,
  val record: ParkourRecordDto = ParkourRecordDto(),
)

@JsonClass(generateAdapter = true)
data class MatchHistoryItemDto(
  val matchId: String = "",
  val roomCode: String = "",
  val mode: String = "shooter",
  val startedAt: Long = 0L,
  val endedAt: Long = 0L,
  val durationMs: Long = 0L,
  val winnerUserId: String? = null,
  val won: Boolean = false,
  val playerCount: Int = 0,
  val kills: Int = 0,
  val deaths: Int = 0,
  val headshots: Int = 0,
  val score: Int = 0,
  val placement: Int = 1,
)

@JsonClass(generateAdapter = true)
data class MatchHistoryResponse(
  val matches: List<MatchHistoryItemDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RoomSummaryDto(
  val roomCode: String = "",
  val title: String = "",
  val mode: String = "shooter",
  val maxPlayers: Int = 4,
  val currentPlayers: Int = 0,
  val status: String = "waiting",
  val isPublic: Boolean = true,
  val targetKills: Int = 10,
  val matchDurationSec: Int = 180,
  val hostUserId: String = "",
  val hostUsername: String = "",
  val hostDisplayName: String = "",
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class RoomListResponse(
  val rooms: List<RoomSummaryDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CreateRoomRequest(
  val title: String,
  val mode: String = "shooter",
  val maxPlayers: Int = 4,
  val isPublic: Boolean = true,
  val targetKills: Int = 10,
  val matchDurationSec: Int = 180,
)

@JsonClass(generateAdapter = true)
data class CreateRoomResponse(
  val roomCode: String,
  val wsPath: String,
  val room: RoomSummaryDto,
)

@JsonClass(generateAdapter = true)
data class JoinRoomResponse(
  val roomCode: String,
  val wsPath: String,
  val room: RoomSummaryDto,
)

// ---- WebSocket Protocol Models matching backend/src/durable/GameRoomDO.ts ----

@JsonClass(generateAdapter = true)
data class WsMovePayload(
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
  val vx: Float = 0f,
  val vy: Float = 0f,
  val vz: Float = 0f,
  val yawDeg: Float = 0f,
  val pitchDeg: Float = 0f,
  val animState: String = "idle",
  val isSliding: Boolean = false,
  val isAds: Boolean = false,
  val isGrounded: Boolean = true,
  val seq: Int = 0,
  val clientTs: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class WsVec3(
  val x: Float = 0f,
  val y: Float = 0f,
  val z: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class WsPlayerDto(
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val slotIndex: Int = 0,
  val connected: Boolean = true,
  val ready: Boolean = false,
  val alive: Boolean = true,
  val kills: Int = 0,
  val deaths: Int = 0,
  val headshots: Int = 0,
  val score: Int = 0,
  val lastMove: WsMovePayload = WsMovePayload(),
)

@JsonClass(generateAdapter = true)
data class WsRoomMetaDto(
  val roomCode: String = "",
  val hostUserId: String = "",
  val title: String = "",
  val mode: String = "shooter",
  val maxPlayers: Int = 4,
  val status: String = "waiting",
  val matchId: String? = null,
  val startedAt: Long? = null,
  val targetKills: Int = 10,
  val matchDurationMs: Long = 180_000L,
  val createdAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class WsWelcomeYouDto(
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val slotIndex: Int = 0,
  val reconnected: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class WsMatchPlayerResultDto(
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val kills: Int = 0,
  val deaths: Int = 0,
  val headshots: Int = 0,
  val score: Int = 0,
  val placement: Int = 1,
)

@JsonClass(generateAdapter = true)
data class WsMatchReportDto(
  val matchId: String = "",
  val roomCode: String = "",
  val mode: String = "shooter",
  val startedAt: Long = 0L,
  val endedAt: Long = 0L,
  val durationMs: Long = 0L,
  val winnerUserId: String? = null,
  val players: List<WsMatchPlayerResultDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class WsIncomingEnvelope(
  val type: String = "",
  val error: String? = null,
  val userId: String? = null,
  val killerUserId: String? = null,
  val targetUserId: String? = null,
  val newHostUserId: String? = null,
  val headshot: Boolean? = null,
  val ready: Boolean? = null,
  val reason: String? = null,
  val matchId: String? = null,
  val respawnAt: Long? = null,
  val spawnProtectedUntil: Long? = null,
  val graceMs: Long? = null,
  val clientTs: Long? = null,
  val serverTs: Long? = null,
  val shotId: String? = null,
  val you: WsWelcomeYouDto? = null,
  val room: WsRoomMetaDto? = null,
  val player: WsPlayerDto? = null,
  val players: List<WsPlayerDto>? = null,
  val move: WsMovePayload? = null,
  val origin: WsVec3? = null,
  val dir: WsVec3? = null,
  val report: WsMatchReportDto? = null,
)
