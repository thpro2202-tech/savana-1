package com.example.game.model

import com.example.game.i18n.AppLanguage

enum class GameMode {
  SHOOTER,
  PARKOUR,
  MULTIPLAYER,
}

enum class GamePhase {
  MENU,
  PLAYING,
  PAUSED,
  DEFEATED,
  COURSE_COMPLETE,
  MATCH_ENDED,
}

enum class CharacterAnimState {
  IDLE,
  RUN,
  JUMP,
  LAND,
  SLIDE,
  SHOOT,
}

/**
 * Three genuinely distinct difficulty levels controlling enemy AI behavior,
 * reaction speed, shooting accuracy, burst cooldowns, aggression, and parkour pace.
 */
enum class EnemyDifficulty(
  val label: String,
  val activeEnemies: Int,
  val reactionTimeSec: Float,
  val spreadDeg: Float,
  val burstShots: Int,
  val burstIntervalSec: Float,
  val shotCooldownSec: Float,
  val moveSpeed: Float,
  val jumpSpeed: Float,
  val aggression: Float,
  val replanIntervalSec: Float,
  val detectRange: Float,
  val projectileSpeed: Float,
  val respawnDelaySec: Float,
) {
  EASY(
    label = "EASY",
    activeEnemies = 2,
    reactionTimeSec = 0.78f,
    spreadDeg = 7.5f,
    burstShots = 2,
    burstIntervalSec = 0.24f,
    shotCooldownSec = 2.65f,
    moveSpeed = 5.4f,
    jumpSpeed = 6.8f,
    aggression = 0.30f,
    replanIntervalSec = 0.85f,
    detectRange = 28f,
    projectileSpeed = 24f,
    respawnDelaySec = 4.8f,
  ),
  NORMAL(
    label = "NORMAL",
    activeEnemies = 3,
    reactionTimeSec = 0.42f,
    spreadDeg = 4.0f,
    burstShots = 3,
    burstIntervalSec = 0.18f,
    shotCooldownSec = 1.65f,
    moveSpeed = 6.8f,
    jumpSpeed = 7.4f,
    aggression = 0.60f,
    replanIntervalSec = 0.55f,
    detectRange = 36f,
    projectileSpeed = 30f,
    respawnDelaySec = 3.5f,
  ),
  HARD(
    label = "HARD",
    activeEnemies = 4,
    reactionTimeSec = 0.20f,
    spreadDeg = 1.85f,
    burstShots = 4,
    burstIntervalSec = 0.13f,
    shotCooldownSec = 1.05f,
    moveSpeed = 8.1f,
    jumpSpeed = 8.2f,
    aggression = 0.88f,
    replanIntervalSec = 0.35f,
    detectRange = 46f,
    projectileSpeed = 36f,
    respawnDelaySec = 2.6f,
  ),
}

/**
 * Single weapon tuning spec — modern M9X tactical pistol with top-mounted reflex optic.
 */
object PistolSpec {
  const val DISPLAY_NAME = "P9X OPTIC"
  const val FIRE_INTERVAL = 0.175f // snappy responsive semi-auto
  const val MAG_SIZE = 15
  const val MAX_RESERVE = 90
  const val RELOAD_TIME = 1.55f
  const val BASE_SPREAD_DEG = 1.15f
  const val ADS_SPREAD_DEG = 0.0f
  const val RECOIL_PITCH_DEG = 2.0f
  const val RECOIL_YAW_DEG = 0.45f
  const val HIP_FOV_DEG = 74f
  const val SPRINT_FOV_DEG = 82f
  const val SLIDE_FOV_DEG = 80f
  const val ADS_FOV_DEG = 52f
  const val RANGE_METERS = 95f
}

enum class GraphicsPreset(
  val label: String,
  val shadowsEnabled: Boolean,
  val shadowMapSize: Int,
  val fogEnabled: Boolean,
  val maxParticles: Int,
  val dustMotes: Int,
) {
  LOW("LOW", false, 512, true, 45, 18),
  MEDIUM("MEDIUM", true, 512, true, 90, 40),
  HIGH("HIGH", true, 1024, true, 150, 72),
}

data class GameSettings(
  val language: AppLanguage = AppLanguage.PERSIAN,
  val graphicsPreset: GraphicsPreset = GraphicsPreset.MEDIUM,
  val difficulty: EnemyDifficulty = EnemyDifficulty.NORMAL,
  val lookSensitivity: Float = 1.0f,
  val adsSensitivity: Float = 0.65f,
  val buttonScale: Float = 1.0f,
  val hudOpacity: Float = 0.90f,
  val masterVolume: Float = 0.85f,
  val muted: Boolean = false,
  val showFps: Boolean = true,
  val showParkourTimer: Boolean = true,
  val bestParkourTimeSec: Float = 0f,
  val welcomeShown: Boolean = false,
  val shooterTutorialCompleted: Boolean = false,
  val parkourTutorialCompleted: Boolean = false,
  val autoSprint: Boolean = false,
  val invertY: Boolean = false,
  val hapticsEnabled: Boolean = true,
)

data class HudSnapshot(
  val mode: GameMode = GameMode.SHOOTER,
  val phase: GamePhase = GamePhase.MENU,
  val difficulty: EnemyDifficulty = EnemyDifficulty.NORMAL,
  val magAmmo: Int = PistolSpec.MAG_SIZE,
  val reserveAmmo: Int = PistolSpec.MAX_RESERVE,
  val reloading: Boolean = false,
  val reloadProgress: Float = 0f,
  val isAds: Boolean = false,
  val adsBlend: Float = 0f,
  val isSprinting: Boolean = false,
  val isSliding: Boolean = false,
  val isGrounded: Boolean = true,
  val spreadPx: Float = 12f,
  val hitMarkerAlpha: Float = 0f,
  val hitMarkerHeadshot: Boolean = false,
  val damageFlashAlpha: Float = 0f,
  val isTargeted: Boolean = false,
  val threatAngleDeg: Float = 0f,
  val enemiesDefeated: Int = 0,
  val activeEnemyCount: Int = 0,
  val playerRespawnRemainingSec: Float = 0f,
  val playerRespawnDurationSec: Float = 2.0f,
  val spawnProtectionActive: Boolean = false,
  val targetsHit: Int = 0,
  val targetsTotal: Int = 12,
  val checkpointIndex: Int = 0,
  val checkpointTotal: Int = 4,
  val courseSection: String = "BEGINNER",
  val courseTimeSec: Float = 0f,
  val courseTimerStarted: Boolean = false,
  val bestCourseTimeSec: Float = 0f,
  val isNewBestTime: Boolean = false,
  val playerY: Float = 0f,
  val fps: Int = 60,
  val statusHint: String? = null,
)
