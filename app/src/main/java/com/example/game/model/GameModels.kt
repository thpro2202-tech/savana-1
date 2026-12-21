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
  MISSION_COMPLETE,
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
 * Time-of-day cinematic lighting presets applied dynamically across sky, sun, fog & ambient fill.
 */
enum class TimeOfDayPreset(
  val labelEn: String,
  val labelFa: String,
  val sunDir: Triple<Float, Float, Float>,
  val sunColor: Triple<Float, Float, Float>,
  val skyColor: Triple<Float, Float, Float>,
  val groundColor: Triple<Float, Float, Float>,
  val fogColor: Triple<Float, Float, Float>,
  val zenithColor: Triple<Float, Float, Float>,
  val midSkyColor: Triple<Float, Float, Float>,
  val horizonColor: Triple<Float, Float, Float>,
  val starIntensity: Float,
  val ambientMult: Float,
) {
  AUTO(
    "MAP DEFAULT", "پیش‌فرض نقشه",
    Triple(0.52f, 0.56f, -0.64f),
    Triple(1.0f, 0.88f, 0.68f),
    Triple(0.78f, 0.72f, 0.60f),
    Triple(0.44f, 0.34f, 0.22f),
    Triple(0.88f, 0.72f, 0.50f),
    Triple(0.24f, 0.40f, 0.58f),
    Triple(0.68f, 0.64f, 0.52f),
    Triple(0.95f, 0.74f, 0.46f),
    0f, 0.56f,
  ),
  SUNRISE(
    "SUNRISE", "طلوع خورشید",
    Triple(0.76f, 0.26f, -0.58f),
    Triple(1.0f, 0.72f, 0.46f),
    Triple(0.76f, 0.62f, 0.68f),
    Triple(0.38f, 0.28f, 0.24f),
    Triple(0.92f, 0.68f, 0.54f),
    Triple(0.22f, 0.30f, 0.54f),
    Triple(0.72f, 0.52f, 0.58f),
    Triple(0.98f, 0.68f, 0.42f),
    0.15f, 0.50f,
  ),
  NOON(
    "DAY", "روز",
    Triple(0.30f, 0.88f, -0.36f),
    Triple(1.0f, 0.97f, 0.90f),
    Triple(0.68f, 0.80f, 0.94f),
    Triple(0.46f, 0.42f, 0.36f),
    Triple(0.78f, 0.84f, 0.90f),
    Triple(0.18f, 0.44f, 0.78f),
    Triple(0.50f, 0.70f, 0.88f),
    Triple(0.84f, 0.88f, 0.92f),
    0f, 0.62f,
  ),
  GOLDEN_HOUR(
    "GOLDEN", "طلایی",
    Triple(0.52f, 0.48f, -0.70f),
    Triple(1.0f, 0.84f, 0.56f),
    Triple(0.78f, 0.70f, 0.56f),
    Triple(0.44f, 0.33f, 0.20f),
    Triple(0.88f, 0.72f, 0.48f),
    Triple(0.22f, 0.36f, 0.56f),
    Triple(0.68f, 0.60f, 0.48f),
    Triple(0.96f, 0.72f, 0.42f),
    0f, 0.56f,
  ),
  SUNSET(
    "SUNSET", "غروب",
    Triple(-0.74f, 0.22f, -0.62f),
    Triple(1.0f, 0.54f, 0.28f),
    Triple(0.64f, 0.38f, 0.44f),
    Triple(0.28f, 0.20f, 0.18f),
    Triple(0.78f, 0.46f, 0.34f),
    Triple(0.14f, 0.16f, 0.36f),
    Triple(0.56f, 0.30f, 0.38f),
    Triple(0.96f, 0.48f, 0.24f),
    0.35f, 0.44f,
  ),
  NIGHT(
    "NIGHT", "شب",
    Triple(-0.42f, 0.62f, -0.66f),
    Triple(0.52f, 0.66f, 0.92f),
    Triple(0.20f, 0.28f, 0.44f),
    Triple(0.12f, 0.14f, 0.18f),
    Triple(0.10f, 0.14f, 0.22f),
    Triple(0.02f, 0.04f, 0.10f),
    Triple(0.06f, 0.10f, 0.18f),
    Triple(0.14f, 0.18f, 0.28f),
    1.0f, 0.38f,
  );

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn
}

/**
 * Dynamic atmospheric weather systems with sky, fog, wetness & 3D particle rendering.
 */
enum class WeatherType(
  val labelEn: String,
  val labelFa: String,
  val fogDensityMult: Float,
  val cloudDensity: Float,
  val wetness: Float,
) {
  AUTO("MAP DEFAULT", "پیش‌فرض نقشه", 1.0f, 0.40f, 0.0f),
  CLEAR("CLEAR", "صاف", 0.72f, 0.24f, 0.0f),
  FOG("HEAVY FOG", "مه غلیظ", 2.65f, 0.78f, 0.18f),
  SANDSTORM("SANDSTORM", "طوفان شن", 2.35f, 0.85f, 0.0f),
  RAIN("RAIN", "بارانی", 1.65f, 0.92f, 0.45f),
  DUSTY("DUSTY", "غبارآلود", 1.45f, 0.56f, 0.0f);

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn
}

enum class QualityLevel(val labelEn: String, val labelFa: String) {
  LOW("LOW", "پایین"),
  MEDIUM("MEDIUM", "متوسط"),
  HIGH("HIGH", "بالا");

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn
}

enum class ViewDistanceLevel(val labelEn: String, val labelFa: String, val farClip: Float) {
  NEAR("NEAR", "نزدیک", 120f),
  MEDIUM("MEDIUM", "متوسط", 185f),
  FAR("FAR", "دور", 260f);

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn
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
 * Base weapon tuning spec — P9X Tactical Optic Pistol.
 */
object PistolSpec {
  const val DISPLAY_NAME = "P9X OPTIC"
  const val FIRE_INTERVAL = 0.175f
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
  MEDIUM("MEDIUM", true, 1024, true, 110, 48),
  HIGH("HIGH", true, 2048, true, 180, 96),
}

data class GameSettings(
  val language: AppLanguage = AppLanguage.PERSIAN,
  val graphicsPreset: GraphicsPreset = GraphicsPreset.MEDIUM,
  val shadowQuality: QualityLevel = QualityLevel.MEDIUM,
  val textureQuality: QualityLevel = QualityLevel.MEDIUM,
  val resolutionScale: Float = 1.0f,
  val antiAliasing: Boolean = true,
  val effectsQuality: QualityLevel = QualityLevel.MEDIUM,
  val viewDistance: ViewDistanceLevel = ViewDistanceLevel.MEDIUM,
  val timeOfDay: TimeOfDayPreset = TimeOfDayPreset.AUTO,
  val weather: WeatherType = WeatherType.AUTO,
  val difficulty: EnemyDifficulty = EnemyDifficulty.NORMAL,
  val lookSensitivity: Float = 1.0f,
  val adsSensitivity: Float = 0.65f,
  val buttonScale: Float = 1.0f,
  val hudOpacity: Float = 0.90f,
  val masterVolume: Float = 0.85f,
  val musicVolume: Float = 0.35f,
  val muted: Boolean = false,
  val musicMuted: Boolean = false,
  val showFps: Boolean = true,
  val showParkourTimer: Boolean = true,
  val bestParkourTimeSec: Float = 0f,
  val welcomeShown: Boolean = false,
  val shooterTutorialCompleted: Boolean = false,
  val parkourTutorialCompleted: Boolean = false,
  val autoSprint: Boolean = false,
  val invertY: Boolean = false,
  val hapticsEnabled: Boolean = true,
  val aimAssistEnabled: Boolean = true,
) {
  fun withPreset(preset: GraphicsPreset): GameSettings = when (preset) {
    GraphicsPreset.LOW -> copy(
      graphicsPreset = preset,
      shadowQuality = QualityLevel.LOW,
      textureQuality = QualityLevel.LOW,
      resolutionScale = 0.72f,
      antiAliasing = false,
      effectsQuality = QualityLevel.LOW,
      viewDistance = ViewDistanceLevel.NEAR,
    )
    GraphicsPreset.MEDIUM -> copy(
      graphicsPreset = preset,
      shadowQuality = QualityLevel.MEDIUM,
      textureQuality = QualityLevel.MEDIUM,
      resolutionScale = 0.88f,
      antiAliasing = true,
      effectsQuality = QualityLevel.MEDIUM,
      viewDistance = ViewDistanceLevel.MEDIUM,
    )
    GraphicsPreset.HIGH -> copy(
      graphicsPreset = preset,
      shadowQuality = QualityLevel.HIGH,
      textureQuality = QualityLevel.HIGH,
      resolutionScale = 1.0f,
      antiAliasing = true,
      effectsQuality = QualityLevel.HIGH,
      viewDistance = ViewDistanceLevel.FAR,
    )
  }
}

data class HudMinimapDot(
  val relX: Float, // normalized -1..1 relative to map center
  val relZ: Float,
  val kind: Int,   // 0=ally, 1=enemy, 2=target, 3=zone_neutral, 4=zone_ally, 5=zone_enemy, 6=boss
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
  val playerHp: Int = 100,
  val playerMaxHp: Int = 100,
  val activeMissionId: String? = null,
  val missionGoalKills: Int = 0,
  val missionGoalTargets: Int = 0,
  val missionTimeSec: Float = 0f,
  val activeCourseId: String = "canyon_containers",
  // Extreme Modes telemetry
  val extremeModeId: String? = null,
  val activeMapId: String = "DESERT_OUTPOST",
  val activeWeaponName: String = PistolSpec.DISPLAY_NAME,
  val weaponTierIndex: Int = 0,
  val weaponTierTotal: Int = 1,
  val matchTimeRemainingSec: Float = 0f,
  val teamBlueScore: Int = 0,
  val teamRedScore: Int = 0,
  val scoreLimit: Int = 0,
  val waveNumber: Int = 0,
  val waveTotal: Int = 0,
  val bossHp: Int = 0,
  val bossMaxHp: Int = 0,
  val bossStage: Int = 0,
  val accuracyPct: Int = 0,
  val shotsFired: Int = 0,
  val shotsHit: Int = 0,
  val zonesSummary: String = "",
  val playerYawDeg: Float = 0f,
  val playerMinimapX: Float = 0f,
  val playerMinimapZ: Float = 0f,
  val minimapDots: List<HudMinimapDot> = emptyList(),
  val activeWeather: WeatherType = WeatherType.CLEAR,
  val activeTimeOfDay: TimeOfDayPreset = TimeOfDayPreset.GOLDEN_HOUR,
  val isAimLocked: Boolean = false,
)
