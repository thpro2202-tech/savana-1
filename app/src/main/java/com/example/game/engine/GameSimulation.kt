package com.example.game.engine

import com.example.game.ai.EnemyAgent
import com.example.game.ai.EnemyShotEvent
import com.example.game.ai.ParkourNavGraph
import com.example.game.audio.SoundEngine
import com.example.game.content.RemoteGameConfigDto
import com.example.game.content.RemoteMapBundleDto
import com.example.game.entities.RemotePlayerAgent
import com.example.game.input.SmartShootController
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameSettings
import com.example.game.model.HudMinimapDot
import com.example.game.model.HudSnapshot
import com.example.game.model.PistolSpec
import com.example.game.model.SettingsStore
import com.example.game.model.TimeOfDayPreset
import com.example.game.model.WeatherType
import com.example.game.modes.EnemyVariant
import com.example.game.modes.ExtremeGameMode
import com.example.game.modes.ExtremeMatchResult
import com.example.game.modes.MatchMedal
import com.example.game.modes.WeaponArchetype
import com.example.game.network.IncomingRoomEvent
import com.example.game.network.WsPlayerDto
import com.example.game.offline.ActiveCosmetics
import com.example.game.offline.ShooterMissionDef
import com.example.game.world.ArenaMapId
import com.example.game.world.ParkourArenaMap
import com.example.game.world.ParkourCourseMap
import com.example.game.world.WorldMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class FxParticle(
  var x: Float = 0f, var y: Float = 0f, var z: Float = 0f,
  var vx: Float = 0f, var vy: Float = 0f, var vz: Float = 0f,
  var r: Float = 1f, var g: Float = 1f, var b: Float = 1f, var a: Float = 1f,
  var size: Float = 0.08f,
  var life: Float = 0f,
  var maxLife: Float = 0.45f,
)

class TracerBeam(
  var x0: Float = 0f, var y0: Float = 0f, var z0: Float = 0f,
  var x1: Float = 0f, var y1: Float = 0f, var z1: Float = 0f,
  var life: Float = 0.075f,
  var maxLife: Float = 0.075f,
)

class BulletImpact(
  val x: Float, val y: Float, val z: Float,
  var age: Float = 0f,
)

class EnemyProjectile(
  var x: Float = 0f,
  var y: Float = 0f,
  var z: Float = 0f,
  var dirX: Float = 0f,
  var dirY: Float = 0f,
  var dirZ: Float = -1f,
  var speed: Float = 24f,
  var life: Float = 2.4f,
  var consumed: Boolean = false,
) {
  fun reset(
    x: Float, y: Float, z: Float,
    dirX: Float, dirY: Float, dirZ: Float,
    speed: Float, life: Float = 2.4f,
  ) {
    this.x = x; this.y = y; this.z = z
    this.dirX = dirX; this.dirY = dirY; this.dirZ = dirZ
    this.speed = speed; this.life = life
    this.consumed = false
  }
}

/**
 * Fast-paced single-pistol parkour simulation:
 * - Always-run movement (moving joystick in any direction runs at full sprint speed; releasing stops cleanly)
 * - Coyote/buffered jumping, strong air control, and true overhead-aware sliding
 * - Automatic ledge-mantle/vault boost near platform lips
 * - Precision P9X Optical Pistol with ADS zoom, recoil, reload, muzzle flash, tracers & bullet impacts
 * - Parkour-based enemy AI navigating platforms, ramps, jump gaps & slide tunnels across 3 difficulties
 */
class GameSimulation(
  val map: ParkourArenaMap,
  private val sound: SoundEngine,
  private val settingsStore: SettingsStore,
  val parkourMap: ParkourCourseMap = ParkourCourseMap(),
) {
  @Volatile var mode: GameMode = GameMode.SHOOTER
  @Volatile var settings: GameSettings = settingsStore.load()
  @Volatile var phase: GamePhase = GamePhase.MENU

  val activeMap: WorldMap get() = if (mode == GameMode.PARKOUR) parkourMap else map

  // Live CMS configuration & deferred menu-safe remote map state
  @Volatile var worldGeometryDirty: Boolean = false
  @Volatile var remoteConfig: RemoteGameConfigDto = RemoteGameConfigDto()
    private set
  private val remoteMapLock = Any()
  @Volatile private var hasPendingRemoteMaps = false
  private var pendingParkourBundle: RemoteMapBundleDto? = null
  private var pendingShooterBundle: RemoteMapBundleDto? = null
  private var appliedParkourBundle: RemoteMapBundleDto? = null
  private var appliedShooterBundle: RemoteMapBundleDto? = null

  private val effectiveMagSize: Int
    get() = if (activeExtremeMode != null) activeWeapon.magSize else remoteConfig.pistolMagSize
  private val effectiveFireInterval: Float
    get() = if (activeExtremeMode != null) activeWeapon.fireIntervalSec else remoteConfig.pistolFireIntervalSec
  private val effectiveReloadTime: Float
    get() = if (activeExtremeMode != null) activeWeapon.reloadTimeSec else remoteConfig.pistolReloadTimeSec

  // Inputs written from UI thread
  @Volatile var moveX: Float = 0f
  @Volatile var moveY: Float = 0f
  @Volatile var adsActive: Boolean = false
  @Volatile private var pendingLookYaw = 0f
  @Volatile private var pendingLookPitch = 0f
  @Volatile private var pendingJump = false
  @Volatile private var pendingSlide = false
  @Volatile private var pendingReload = false
  private val shootController = SmartShootController()
  private val inputLock = Any()

  // Player physics
  var playerX = 0f
  var playerY = 0f
  var playerZ = 21f
  var velX = 0f
  var velY = 0f
  var velZ = 0f
  var yawDeg = 0f
  var pitchDeg = 0f
  var eyeHeight = 1.66f
  var isGrounded = true
  var isSprinting = false
  var isSliding = false
  var slideTimer = 0f
  var slideCooldown = 0f
  var slideDirX = 0f
  var slideDirZ = -1f
  var cameraRollDeg = 0f
  var bobTime = 0f
  var bobAmount = 0f
  var stepTimer = 0f
  var coyoteTimer = 0f
  var jumpBufferTimer = 0f
  var vaultCooldown = 0f

  // Camera feel
  var currentFov = PistolSpec.HIP_FOV_DEG
  var recoilPitchAccum = 0f
  var recoilYawAccum = 0f
  var screenShake = 0f
  private var lastShakeX = 0f
  private var lastShakeY = 0f
  private val tmpCamEye = Vec3()
  var dynamicLightPos = Vec3()
  var dynamicLightIntensity = 0f

  // Pistol state
  var magAmmo = PistolSpec.MAG_SIZE
  var reserveAmmo = PistolSpec.MAX_RESERVE
  var fireCooldown = 0f
  var reloadTimer = 0f
  var adsBlend = 0f
  var sprintBlend = 0f
  var slideBlend = 0f
  var recoilKick = 0f
  var muzzleFlashTimer = 0f

  // Feedback
  var hitMarkerAlpha = 0f
  var hitMarkerHeadshot = false
  var damageFlashAlpha = 0f
  var targetsHit = 0
  var enemiesDefeated = 0
  var isTargeted = false
  var threatAngleDeg = 0f
  var statusHint: String? = null
  var statusHintTimer = 0f

  // Active offline cosmetics, mission objectives & course selection
  @Volatile var activeCosmetics: ActiveCosmetics = ActiveCosmetics()
  @Volatile var activeMission: ShooterMissionDef? = null
  @Volatile var activeCourseId: String = "canyon_containers"
  @Volatile var onCombatStat: ((killAdded: Boolean, headshot: Boolean, targetHit: Boolean) -> Unit)? = null
  @Volatile var onMissionComplete: ((missionId: String, elapsedSec: Float, kills: Int, targets: Int) -> Unit)? = null
  @Volatile var onCourseComplete: ((courseId: String, elapsedSec: Float) -> Unit)? = null
  var playerHp: Int = 100
  var playerMaxHp: Int = 100
  var missionTimeSec: Float = 0f

  // Extreme Modes (12 playable modes across 8 maps) state
  @Volatile var activeExtremeMode: ExtremeGameMode? = null
  @Volatile var activeWeapon: WeaponArchetype = WeaponArchetype.PISTOL
  var weaponTierIndex: Int = 0
  var matchTimeRemainingSec: Float = 0f
  var teamBlueScore: Int = 0
  var teamRedScore: Int = 0
  var scoreLimit: Int = 0
  var waveNumber: Int = 0
  var waveTotal: Int = 0
  var shotsFired: Int = 0
  var shotsHit: Int = 0
  private var extremeMatchFinished: Boolean = false
  private var allyScoreTickAccum: Float = 0f
  private var domTickAccum: Float = 0f
  @Volatile var onExtremeMatchComplete: ((ExtremeMatchResult) -> Unit)? = null

  // Sticky Aim Assist Lock state (locks onto enemy until pulled out of aim, eliminated, or occluded)
  internal var lockedEnemyId: Int = -1
  internal var lockedRemoteId: String? = null
  internal var isAimLocked: Boolean = false

  // Automatic respawn & brief spawn protection (Shooter mode)
  var playerRespawnTimer = 0f
  var deathAnimBlend = 0f
  var spawnProtectionTimer = 0f
  private var preDeathPitchDeg = 0f
  val isSpawnProtected: Boolean get() = spawnProtectionTimer > 0f

  // Independent Parkour Mode state (zero weapons / zero combat)
  var activeCheckpointIndex = 0
  var courseSection = "BEGINNER"
  var courseTimeSec = 0f
  var courseTimerStarted = false
  var isNewBestTime = false
  private var respawnX = 0f
  private var respawnY = 0f
  private var respawnZ = 38f
  private var respawnYawDeg = 0f

  // Entities & FX
  val navGraph = ParkourNavGraph()
  val enemies = ArrayList<EnemyAgent>(4)
  val remotePlayers = ArrayList<RemotePlayerAgent>(4)
  val enemyProjectiles = ArrayList<EnemyProjectile>(20)
  private val projectilePool = ArrayList<EnemyProjectile>(24)
  val particles = ArrayList<FxParticle>(160)
  val tracers = ArrayList<TracerBeam>(20)
  val impacts = ArrayList<BulletImpact>(36)
  val dustMotes = ArrayList<Vec3>(80)

  // Multiplayer thread-safe bridge (network runs off GL thread; drained safely in update())
  @Volatile var multiplayerLocalUserId: String? = null
  @Volatile var multiplayerEventsQueue: ConcurrentLinkedQueue<IncomingRoomEvent>? = null
  @Volatile var onLocalMoveBroadcast: ((Float, Float, Float, Float, Float, Float, Float, Float, String, Boolean, Boolean, Boolean) -> Unit)? = null
  @Volatile var onLocalShootBroadcast: ((Float, Float, Float, Float, Float, Float) -> Unit)? = null
  @Volatile var onLocalHitClaim: ((String, Boolean) -> Unit)? = null

  private val enemyAccents = arrayOf(
    Triple(1.0f, 0.54f, 0.16f), // Orange visor
    Triple(0.26f, 0.78f, 0.96f), // Cyan visor
    Triple(0.98f, 0.30f, 0.28f), // Crimson visor
    Triple(0.48f, 0.92f, 0.34f), // Lime visor
  )

  private var menuOrbitAngle = 22f
  private var timeSec = 0f
  private val tmpFwd = Vec3()

  @Volatile var snapshot: HudSnapshot = HudSnapshot()

  init {
    rebuildEnemies(settings.difficulty)
    initDustMotes()
  }

  private fun rebuildEnemies(difficulty: EnemyDifficulty) {
    enemies.clear()
    val count = difficulty.activeEnemies.coerceIn(1, 4)
    val spawns = navGraph.enemySpawnNodes
    for (i in 0 until count) {
      val agent = EnemyAgent(
        id = i,
        navGraph = navGraph,
        spawnNodeId = spawns[i % spawns.size],
        accentColor = enemyAccents[i % enemyAccents.size],
      )
      agent.resetAtSpawn(difficulty, spawns[i % spawns.size])
      enemies.add(agent)
    }
  }

  private fun syncEnemyDifficulty(difficulty: EnemyDifficulty) {
    val targetCount = difficulty.activeEnemies.coerceIn(1, 4)
    val spawns = navGraph.enemySpawnNodes
    while (enemies.size > targetCount) {
      enemies.removeAt(enemies.size - 1)
    }
    for (e in enemies) e.syncDifficulty(difficulty)
    while (enemies.size < targetCount) {
      val id = enemies.size
      val agent = EnemyAgent(
        id = id,
        navGraph = navGraph,
        spawnNodeId = spawns[id % spawns.size],
        accentColor = enemyAccents[id % enemyAccents.size],
      )
      agent.resetAtSpawn(difficulty, spawns[id % spawns.size])
      enemies.add(agent)
    }
  }

  private fun initDustMotes() {
    dustMotes.clear()
    val rng = Random(202)
    for (i in 0 until 72) {
      dustMotes.add(
        Vec3(
          rng.nextFloat() * 54f - 27f,
          0.8f + rng.nextFloat() * 8.5f,
          rng.nextFloat() * 50f - 25f,
        )
      )
    }
  }

  fun queueRemoteContent(
    config: RemoteGameConfigDto,
    parkourBundle: RemoteMapBundleDto?,
    shooterBundle: RemoteMapBundleDto?,
  ) {
    remoteConfig = config.sanitized()
    synchronized(remoteMapLock) {
      pendingParkourBundle = parkourBundle
      pendingShooterBundle = shooterBundle
      hasPendingRemoteMaps = true
    }
  }

  fun consumePendingRemoteMaps(rebuildGlMeshes: Boolean = false): Boolean {
    if (phase != GamePhase.MENU || !hasPendingRemoteMaps) return false
    val pBundle: RemoteMapBundleDto?
    val sBundle: RemoteMapBundleDto?
    synchronized(remoteMapLock) {
      if (!hasPendingRemoteMaps) return false
      pBundle = pendingParkourBundle
      sBundle = pendingShooterBundle
      hasPendingRemoteMaps = false
    }

    var shooterChanged = false
    var parkourChanged = false

    val desiredParkourKey = pBundle?.mapKey ?: "default"
    if (parkourMap.courseId != desiredParkourKey || pBundle !== appliedParkourBundle) {
      appliedParkourBundle = pBundle
      parkourMap.setRemoteBundle(pBundle)
      parkourChanged = true
    }

    val desiredShooterKey = sBundle?.mapKey ?: "default"
    if (map.mapKey != desiredShooterKey || sBundle !== appliedShooterBundle) {
      appliedShooterBundle = sBundle
      map.setRemoteBundle(sBundle)
      if (sBundle != null) {
        navGraph.replaceFromRemote(sBundle.navGraph, map.playerSpawn, map.halfW, map.halfL)
      } else {
        navGraph.resetToDefault()
      }
      rebuildEnemies(settings.difficulty)
      shooterChanged = true
    }

    if (shooterChanged || parkourChanged) {
      if (rebuildGlMeshes) {
        if (shooterChanged) map.buildGeometry()
        if (parkourChanged) parkourMap.buildGeometry()
        worldGeometryDirty = false
      } else {
        worldGeometryDirty = true
      }
    }
    return shooterChanged || parkourChanged
  }

  fun startShooterMode() {
    consumePendingRemoteMaps(rebuildGlMeshes = false)
    activeMission = null
    activeExtremeMode = null
    activeWeapon = WeaponArchetype.PISTOL
    mode = GameMode.SHOOTER
    remotePlayers.clear()
    multiplayerEventsQueue = null
    startRun()
  }

  fun startShooterMission(mission: ShooterMissionDef) {
    consumePendingRemoteMaps(rebuildGlMeshes = false)
    activeMission = mission
    activeExtremeMode = null
    activeWeapon = WeaponArchetype.PISTOL
    settings = settings.copy(difficulty = mission.difficulty)
    mode = GameMode.SHOOTER
    remotePlayers.clear()
    multiplayerEventsQueue = null
    startRun()
  }

  fun startParkourMode() {
    consumePendingRemoteMaps(rebuildGlMeshes = false)
    activeExtremeMode = null
    activeWeapon = WeaponArchetype.PISTOL
    mode = GameMode.PARKOUR
    remotePlayers.clear()
    multiplayerEventsQueue = null
    startRun()
  }

  fun startParkourCourse(courseId: String) {
    activeCourseId = courseId
    activeExtremeMode = null
    activeWeapon = WeaponArchetype.PISTOL
    parkourMap.selectBuiltInCourse(courseId)
    worldGeometryDirty = true
    mode = GameMode.PARKOUR
    remotePlayers.clear()
    multiplayerEventsQueue = null
    startRun()
  }

  fun startExtremeMode(extremeMode: ExtremeGameMode, mapId: ArenaMapId = ArenaMapId.byNameOrDefault(extremeMode.recommendedMapId)) {
    consumePendingRemoteMaps(rebuildGlMeshes = false)
    activeMission = null
    activeExtremeMode = extremeMode
    activeWeapon = extremeMode.defaultWeapon
    weaponTierIndex = 0
    extremeMatchFinished = false
    remotePlayers.clear()
    multiplayerEventsQueue = null

    if (extremeMode.isParkourBased) {
      val courseKey = if (extremeMode == ExtremeGameMode.PARKOUR_EXTREME) "sky_towers" else "sunset_run"
      activeCourseId = courseKey
      parkourMap.selectBuiltInCourse(courseKey)
      parkourMap.populateMovingPlatforms(enableExtreme = true)
      map.selectArenaMap(mapId)
      worldGeometryDirty = true
      mode = GameMode.PARKOUR
    } else {
      map.selectArenaMap(mapId)
      worldGeometryDirty = true
      mode = GameMode.SHOOTER
    }
    startRun()
  }

  fun cycleTrainingWeapon() {
    if (activeExtremeMode != ExtremeGameMode.TRAINING_RANGE) return
    val ladder = WeaponArchetype.gunGameLadder
    weaponTierIndex = (weaponTierIndex + 1) % ladder.size
    activeWeapon = ladder[weaponTierIndex]
    magAmmo = activeWeapon.magSize
    reserveAmmo = activeWeapon.reserveSize * 4
    reloadTimer = 0f
    fireCooldown = 0f
    sound.playAmmoPickup()
    showHint(activeWeapon.labelEn)
    publishSnapshot(60)
  }

  fun startMultiplayerMode(
    localUserId: String?,
    initialPlayers: List<WsPlayerDto>,
    eventsQueue: ConcurrentLinkedQueue<IncomingRoomEvent>,
  ) {
    activeExtremeMode = null
    activeWeapon = WeaponArchetype.PISTOL
    multiplayerLocalUserId = localUserId
    multiplayerEventsQueue = eventsQueue
    mode = GameMode.MULTIPLAYER
    startRun()
    syncRemotePlayersFromDtos(initialPlayers, snapImmediately = true)
    val localDto = initialPlayers.firstOrNull { it.userId == localUserId }
    if (localDto != null) {
      playerX = localDto.lastMove.x
      playerY = localDto.lastMove.y
      playerZ = localDto.lastMove.z
      yawDeg = localDto.lastMove.yawDeg
    }
    spawnProtectionTimer = SPAWN_PROTECTION_SEC
    publishSnapshot(60)
  }

  fun startRun() {
    val spawn = activeMap.playerSpawn
    val startYaw = if (mode == GameMode.PARKOUR) parkourMap.spawnYawDeg else map.spawnYawDeg
    playerX = spawn.x
    playerY = spawn.y
    playerZ = spawn.z
    yawDeg = startYaw
    pitchDeg = 0f
    velX = 0f; velY = 0f; velZ = 0f
    eyeHeight = 1.66f
    isGrounded = true
    isSprinting = false
    isSliding = false
    slideTimer = 0f
    slideCooldown = 0f
    vaultCooldown = 0f
    cameraRollDeg = 0f
    shootController.onCancel()
    adsActive = false
    adsBlend = 0f
    recoilKick = 0f
    recoilPitchAccum = 0f
    recoilYawAccum = 0f
    clearAimLock()
    magAmmo = effectiveMagSize
    val ext = activeExtremeMode
    reserveAmmo = when (ext) {
      ExtremeGameMode.HARDCORE_SURVIVAL -> activeWeapon.magSize * 3
      ExtremeGameMode.TRAINING_RANGE -> 999
      null -> PistolSpec.MAX_RESERVE
      else -> activeWeapon.reserveSize
    }
    reloadTimer = 0f
    fireCooldown = 0f
    targetsHit = 0
    enemiesDefeated = 0
    missionTimeSec = 0f
    shotsFired = 0
    shotsHit = 0
    teamBlueScore = 0
    teamRedScore = 0
    allyScoreTickAccum = 0f
    domTickAccum = 0f
    extremeMatchFinished = false
    matchTimeRemainingSec = ext?.matchDurationSec ?: 0f
    scoreLimit = ext?.scoreLimit ?: 0
    waveNumber = if (ext == ExtremeGameMode.SURVIVAL || ext == ExtremeGameMode.ZOMBIE_APOCALYPSE || ext == ExtremeGameMode.HARDCORE_SURVIVAL) 1 else 0
    waveTotal = when (ext) {
      ExtremeGameMode.SURVIVAL -> ext.scoreLimit
      ExtremeGameMode.ZOMBIE_APOCALYPSE -> ext.scoreLimit
      ExtremeGameMode.HARDCORE_SURVIVAL -> ext.scoreLimit
      else -> 0
    }
    val m = activeMission
    playerMaxHp = when {
      ext == ExtremeGameMode.HARDCORE_SURVIVAL -> 70
      ext == ExtremeGameMode.BOSS_CHALLENGE -> 150
      ext == ExtremeGameMode.ZOMBIE_APOCALYPSE -> 130
      ext != null -> 120
      m != null -> m.playerMaxHp
      else -> 100
    }
    playerHp = playerMaxHp
    isTargeted = false
    threatAngleDeg = 0f
    hitMarkerAlpha = 0f
    damageFlashAlpha = 0f
    playerRespawnTimer = 0f
    deathAnimBlend = 0f
    spawnProtectionTimer = 0f
    statusHint = null
    statusHintTimer = 0f
    particles.clear()
    tracers.clear()
    impacts.clear()
    clearEnemyProjectiles()

    if (mode == GameMode.PARKOUR) {
      activeCheckpointIndex = 0
      courseSection = parkourMap.checkpoints.firstOrNull()?.section ?: "BEGINNER"
      courseTimeSec = 0f
      courseTimerStarted = false
      isNewBestTime = false
      respawnX = spawn.x
      respawnY = spawn.y
      respawnZ = spawn.z
      respawnYawDeg = parkourMap.spawnYawDeg
      for (cp in parkourMap.checkpoints) cp.reached = false
      showHint(ext?.titleEn ?: "BEGINNER")
    } else if (mode == GameMode.MULTIPLAYER) {
      enemies.clear()
      for (t in map.targets) { t.knockedDown = false; t.tiltAngle = 0f; t.resetTimer = 0f }
      for (p in map.ammoPads) { p.active = true; p.respawnTimer = 0f }
      spawnProtectionTimer = SPAWN_PROTECTION_SEC
    } else {
      if (ext != null) {
        setupExtremeUnits(ext)
        for (z in map.captureZones) { z.progress = 0f; z.ownerTeam = -1 }
      } else {
        rebuildEnemies(settings.difficulty)
      }
      for (t in map.targets) { t.knockedDown = false; t.tiltAngle = 0f; t.resetTimer = 0f }
      for (p in map.ammoPads) { p.active = true; p.respawnTimer = 0f }
    }
    phase = GamePhase.PLAYING
    publishSnapshot(60)
  }

  private fun setupExtremeUnits(ext: ExtremeGameMode) {
    enemies.clear()
    val diff = settings.difficulty
    val spawns = navGraph.enemySpawnNodes
    var nextId = 0
    fun addUnit(team: Int, variant: EnemyVariant, hp: Int, autoRespawn: Boolean, accent: Triple<Float, Float, Float>) {
      val sp = spawns[nextId % spawns.size]
      val agent = EnemyAgent(id = nextId, navGraph = navGraph, spawnNodeId = sp, accentColor = accent)
      agent.configureUnit(teamId = team, variant = variant, maxHp = hp, autoRespawn = autoRespawn)
      agent.resetAtSpawn(diff, sp)
      enemies.add(agent)
      nextId++
    }
    when (ext) {
      ExtremeGameMode.TEAM_DEATHMATCH -> {
        repeat(2) { addUnit(0, EnemyVariant.ALLY, 120, true, Triple(0.22f, 0.78f, 1.0f)) }
        repeat(4) { addUnit(1, EnemyVariant.STANDARD, 100, true, Triple(1.0f, 0.34f, 0.28f)) }
      }
      ExtremeGameMode.FREE_FOR_ALL -> {
        repeat(5) { addUnit(1, EnemyVariant.STANDARD, 95, true, enemyAccents[it % enemyAccents.size]) }
      }
      ExtremeGameMode.DOMINATION -> {
        repeat(2) { addUnit(0, EnemyVariant.ALLY, 120, true, Triple(0.22f, 0.78f, 1.0f)) }
        repeat(4) { addUnit(1, EnemyVariant.STANDARD, 100, true, Triple(1.0f, 0.34f, 0.28f)) }
      }
      ExtremeGameMode.SURVIVAL -> spawnWave(waveNumber, zombieMode = false, hardcore = false)
      ExtremeGameMode.ZOMBIE_APOCALYPSE -> spawnWave(waveNumber, zombieMode = true, hardcore = false)
      ExtremeGameMode.HARDCORE_SURVIVAL -> spawnWave(waveNumber, zombieMode = false, hardcore = true)
      ExtremeGameMode.SNIPER_CHALLENGE -> {
        repeat(3) { addUnit(1, EnemyVariant.STANDARD, 85, true, Triple(0.95f, 0.85f, 0.28f)) }
      }
      ExtremeGameMode.GUN_GAME -> {
        repeat(4) { addUnit(1, EnemyVariant.STANDARD, 90, true, Triple(0.75f, 0.42f, 1.0f)) }
      }
      ExtremeGameMode.TRAINING_RANGE -> {
        // Pure targets & sandbox — keep 1 calm stationary/roaming practice unit
        addUnit(1, EnemyVariant.STANDARD, 100, true, Triple(0.24f, 0.90f, 0.96f))
      }
      ExtremeGameMode.BOSS_CHALLENGE -> {
        addUnit(1, EnemyVariant.BOSS_TITAN, 1200, false, Triple(1.0f, 0.18f, 0.24f))
        addUnit(1, EnemyVariant.STANDARD, 90, true, Triple(1.0f, 0.56f, 0.16f))
      }
      else -> {}
    }
  }

  private fun spawnWave(wave: Int, zombieMode: Boolean, hardcore: Boolean) {
    enemies.clear()
    val diff = if (hardcore) EnemyDifficulty.HARD else settings.difficulty
    val spawns = navGraph.enemySpawnNodes
    val count = if (zombieMode) (3 + wave).coerceAtMost(8) else (2 + wave).coerceAtMost(6)
    for (i in 0 until count) {
      val variant = when {
        zombieMode && wave >= 3 && i == 0 -> EnemyVariant.ZOMBIE_BRUTE
        zombieMode && i % 2 == 1 -> EnemyVariant.ZOMBIE_RUNNER
        zombieMode -> EnemyVariant.ZOMBIE_SHAMBLER
        else -> EnemyVariant.STANDARD
      }
      val hp = when (variant) {
        EnemyVariant.ZOMBIE_BRUTE -> 220 + wave * 35
        EnemyVariant.ZOMBIE_RUNNER -> 75 + wave * 10
        EnemyVariant.ZOMBIE_SHAMBLER -> 105 + wave * 15
        else -> (if (hardcore) 110 else 85) + wave * 12
      }
      val accent = when (variant) {
        EnemyVariant.ZOMBIE_BRUTE -> Triple(0.55f, 1.0f, 0.24f)
        EnemyVariant.ZOMBIE_RUNNER -> Triple(0.84f, 1.0f, 0.28f)
        EnemyVariant.ZOMBIE_SHAMBLER -> Triple(0.38f, 0.88f, 0.34f)
        else -> Triple(1.0f, 0.38f, 0.24f)
      }
      val sp = spawns[i % spawns.size]
      val agent = EnemyAgent(id = i, navGraph = navGraph, spawnNodeId = sp, accentColor = accent)
      agent.configureUnit(teamId = 1, variant = variant, maxHp = hp, autoRespawn = false)
      agent.resetAtSpawn(diff, sp)
      enemies.add(agent)
    }
    showHint("WAVE $wave")
  }

  fun respawnAtCheckpoint() {
    if (mode != GameMode.PARKOUR) return
    playerX = respawnX
    playerY = respawnY + 0.15f
    playerZ = respawnZ
    yawDeg = respawnYawDeg
    pitchDeg = 0f
    velX = 0f; velY = 0f; velZ = 0f
    isGrounded = false
    isSliding = false
    slideTimer = 0f
    sound.playJump(isVault = true)
    showHint("CHECKPOINT")
  }

  /**
   * Automatic Shooter respawn after the 2-second elimination sequence.
   * Restores spawn position, pistol ammo, camera, and controls WITHOUT resetting difficulty,
   * score, enemy AI state, or returning to the main menu.
   */
  internal fun respawnPlayer() {
    val spawn = activeMap.playerSpawn
    playerX = spawn.x
    playerY = spawn.y
    playerZ = spawn.z
    yawDeg = 0f
    pitchDeg = 0f
    velX = 0f; velY = 0f; velZ = 0f
    eyeHeight = 1.66f
    isGrounded = true
    isSprinting = false
    isSliding = false
    slideTimer = 0f
    slideCooldown = 0f
    vaultCooldown = 0f
    cameraRollDeg = 0f
    bobAmount = 0f
    bobTime = 0f
    currentFov = PistolSpec.HIP_FOV_DEG
    synchronized(inputLock) {
      pendingLookYaw = 0f
      pendingLookPitch = 0f
      pendingJump = false
      pendingSlide = false
      pendingReload = false
    }
    moveX = 0f
    moveY = 0f
    shootController.onCancel()
    adsActive = false
    adsBlend = 0f
    magAmmo = effectiveMagSize
    reserveAmmo = PistolSpec.MAX_RESERVE
    reloadTimer = 0f
    fireCooldown = 0f
    recoilKick = 0f
    recoilPitchAccum = 0f
    recoilYawAccum = 0f
    muzzleFlashTimer = 0f
    dynamicLightIntensity = 0f
    screenShake = 0f
    lastShakeX = 0f
    lastShakeY = 0f
    hitMarkerAlpha = 0f
    damageFlashAlpha = 0f
    isTargeted = false
    threatAngleDeg = 0f
    playerRespawnTimer = 0f
    deathAnimBlend = 0f
    playerHp = playerMaxHp
    spawnProtectionTimer = SPAWN_PROTECTION_SEC
    clearEnemyProjectiles()
    phase = GamePhase.PLAYING
    showHint("RESPAWNED")
    publishSnapshot(60)
  }

  fun setPaused(paused: Boolean) {
    if (paused && phase == GamePhase.PLAYING) {
      shootController.onCancel()
      adsActive = false
      phase = GamePhase.PAUSED
    } else if (!paused && phase == GamePhase.PAUSED) {
      phase = GamePhase.PLAYING
    }
  }

  fun returnToMenu() {
    phase = GamePhase.MENU
    shootController.onCancel()
    adsActive = false
    isTargeted = false
    clearAimLock()
    remotePlayers.clear()
    multiplayerEventsQueue = null
    clearEnemyProjectiles()
    consumePendingRemoteMaps(rebuildGlMeshes = false)
  }

  fun addLookDelta(dxPx: Float, dyPx: Float) {
    synchronized(inputLock) {
      pendingLookYaw += dxPx
      pendingLookPitch += dyPx
    }
  }

  fun triggerJump() { pendingJump = true }
  fun triggerSlide() { pendingSlide = true }
  fun triggerReload() {
    if (phase == GamePhase.PLAYING && (mode == GameMode.SHOOTER || mode == GameMode.MULTIPLAYER)) pendingReload = true
  }
  fun onShootDown(pointerId: Long = 0L) {
    if (phase == GamePhase.PLAYING && (mode == GameMode.SHOOTER || mode == GameMode.MULTIPLAYER)) shootController.onDown(pointerId)
  }
  fun onShootUp(pointerId: Long) {
    if (mode == GameMode.SHOOTER || mode == GameMode.MULTIPLAYER) shootController.onUp(pointerId)
  }
  fun onShootCancel(pointerId: Long = SmartShootController.NO_POINTER) {
    shootController.onCancel(pointerId)
    if (!shootController.isAdsActive) adsActive = false
  }

  fun setDifficulty(difficulty: EnemyDifficulty) {
    if (settings.difficulty == difficulty) return
    val next = settings.copy(difficulty = difficulty)
    applySettings(next)
  }

  fun applySettings(newSettings: GameSettings) {
    val diffChanged = settings.difficulty != newSettings.difficulty
    settings = newSettings
    sound.masterVolume = newSettings.masterVolume
    sound.musicVolume = newSettings.musicVolume
    sound.muted = newSettings.muted
    sound.musicMuted = newSettings.musicMuted
    sound.hapticsEnabled = newSettings.hapticsEnabled
    if (diffChanged) {
      syncEnemyDifficulty(newSettings.difficulty)
      clearEnemyProjectiles()
    }
    settingsStore.save(newSettings)
  }

  private fun showHint(text: String) {
    statusHint = text
    statusHintTimer = 0.75f
  }

  fun update(rawDt: Float, fps: Int) {
    val dt = rawDt.coerceIn(0.001f, 0.05f)
    timeSec += dt
    menuOrbitAngle += dt * 9.5f

    for (m in dustMotes) {
      m.x += dt * 0.65f
      m.y += sin(timeSec * 0.8f + m.z * 0.2f) * dt * 0.12f
      if (m.x > 27f) m.x = -27f
    }

    if (mode == GameMode.MULTIPLAYER) {
      drainMultiplayerEvents()
    }

    if (phase != GamePhase.PLAYING) {
      if (phase == GamePhase.DEFEATED && (mode == GameMode.SHOOTER || mode == GameMode.MULTIPLAYER)) {
        // Smooth first-person death camera collapse + roll while waiting 2.0s to respawn
        deathAnimBlend = (deathAnimBlend + dt * 2.4f).coerceAtMost(1f)
        val eased = 1f - (1f - deathAnimBlend) * (1f - deathAnimBlend)
        eyeHeight = Math3D.lerp(1.66f, 0.56f, eased)
        cameraRollDeg = Math3D.lerp(0f, 26f, eased)
        pitchDeg = Math3D.lerp(preDeathPitchDeg, -22f, eased)
        adsBlend = Math3D.lerp(adsBlend, 0f, Math3D.smoothFactor(10f, dt))
        currentFov = Math3D.lerp(currentFov, PistolSpec.HIP_FOV_DEG, Math3D.smoothFactor(8f, dt))
        damageFlashAlpha = (damageFlashAlpha - dt * 0.35f).coerceAtLeast(0.42f)

        if (mode == GameMode.SHOOTER) {
          val diff = settings.difficulty
          for (i in enemies.indices) {
            enemies[i].update(dt, map, diff, combatEnabled = false, playerX, playerY, playerZ)
          }
          playerRespawnTimer -= dt
          if (playerRespawnTimer <= 0f) {
            respawnPlayer()
          } else {
            updateFx(dt)
            publishSnapshot(fps)
          }
        } else {
          for (i in remotePlayers.indices) {
            remotePlayers[i].update(dt)
          }
          playerRespawnTimer = (playerRespawnTimer - dt).coerceAtLeast(0f)
          updateFx(dt)
          publishSnapshot(fps)
        }
        return
      }

      // Apply pending remote maps while safely idle in MENU
      if (phase == GamePhase.MENU) {
        consumePendingRemoteMaps(rebuildGlMeshes = false)
      }

      // Animate parkour AI roaming live behind the main menu screen when previewing Shooter
      if (phase == GamePhase.MENU && mode == GameMode.SHOOTER) {
        val diff = settings.difficulty
        for (i in enemies.indices) {
          enemies[i].update(dt, map, diff, combatEnabled = false, playerX, playerY, playerZ)
        }
      }
      updateFx(dt)
      publishSnapshot(fps)
      return
    }

    if (activeMission != null && mode == GameMode.SHOOTER) {
      checkMissionVictory()
      if (phase != GamePhase.PLAYING) return
    }

    if (spawnProtectionTimer > 0f) {
      spawnProtectionTimer = (spawnProtectionTimer - dt).coerceAtLeast(0f)
    }

    if (statusHintTimer > 0f) {
      statusHintTimer -= dt
      if (statusHintTimer <= 0f) statusHint = null
    }
    if (dynamicLightIntensity > 0f) dynamicLightIntensity = (dynamicLightIntensity - dt * 14f).coerceAtLeast(0f)
    if (screenShake > 0f) {
      screenShake = (screenShake - dt * 8f).coerceAtLeast(0f)
      val shakeScale = 1f - adsBlend * 0.80f
      lastShakeX = (Random.nextFloat() * 2f - 1f) * screenShake * 0.06f * shakeScale
      lastShakeY = (Random.nextFloat() * 2f - 1f) * screenShake * 0.06f * shakeScale
    } else {
      lastShakeX = 0f
      lastShakeY = 0f
    }
    if (damageFlashAlpha > 0f) damageFlashAlpha = (damageFlashAlpha - dt * 2.2f).coerceAtLeast(0f)
    if (hitMarkerAlpha > 0f) hitMarkerAlpha = (hitMarkerAlpha - dt * 4.8f).coerceAtLeast(0f)

    updateLook(dt)
    updatePlayerMovement(dt)

    when (mode) {
      GameMode.PARKOUR -> {
        updateParkourCourse(dt)
        val targetFov = when {
          isSliding -> PistolSpec.SLIDE_FOV_DEG
          isSprinting -> PistolSpec.SPRINT_FOV_DEG
          else -> PistolSpec.HIP_FOV_DEG
        }
        currentFov = Math3D.lerp(currentFov, targetFov, Math3D.smoothFactor(12f, dt))
      }
      GameMode.SHOOTER -> {
        if (activeMission != null || activeExtremeMode != null) missionTimeSec += dt
        val ext = activeExtremeMode
        if (ext != null && ext.matchDurationSec > 0f && !extremeMatchFinished) {
          matchTimeRemainingSec = (matchTimeRemainingSec - dt).coerceAtLeast(0f)
          if (matchTimeRemainingSec <= 0f) {
            val won = when (ext) {
              ExtremeGameMode.TEAM_DEATHMATCH, ExtremeGameMode.DOMINATION -> teamBlueScore >= teamRedScore
              ExtremeGameMode.SNIPER_CHALLENGE -> (targetsHit + enemiesDefeated) >= ext.scoreLimit / 2
              ExtremeGameMode.FREE_FOR_ALL, ExtremeGameMode.GUN_GAME -> enemiesDefeated >= ext.scoreLimit / 2
              else -> false
            }
            finishExtremeMatch(won)
            return
          }
        }
        updatePistolState(dt)
        updateEnemies(dt)
        updateEnemyProjectiles(dt)
        updateTargetsAndPads(dt)
        if (ext != null && !extremeMatchFinished) {
          updateExtremeRules(ext, dt)
        }
      }
      GameMode.MULTIPLAYER -> {
        updatePistolState(dt)
        for (i in remotePlayers.indices) {
          remotePlayers[i].update(dt)
        }
        updateTargetsAndPads(dt)
        emitMultiplayerMoveSnapshot()
      }
    }

    updateFx(dt)
    publishSnapshot(fps)
  }

  private fun updateExtremeRules(ext: ExtremeGameMode, dt: Float) {
    when (ext) {
      ExtremeGameMode.TEAM_DEATHMATCH -> {
        allyScoreTickAccum += dt
        if (allyScoreTickAccum >= 6.5f) {
          allyScoreTickAccum = 0f
          if (Random.nextFloat() < 0.56f) teamBlueScore++ else teamRedScore++
        }
        if (teamBlueScore >= scoreLimit) finishExtremeMatch(true)
        else if (teamRedScore >= scoreLimit) finishExtremeMatch(false)
      }
      ExtremeGameMode.FREE_FOR_ALL -> {
        if (enemiesDefeated >= scoreLimit) finishExtremeMatch(true)
      }
      ExtremeGameMode.DOMINATION -> {
        // Player captures nearby zone
        for (z in map.captureZones) {
          val dx = playerX - z.x
          val dz = playerZ - z.z
          if (dx * dx + dz * dz <= z.radius * z.radius) {
            z.progress = (z.progress + dt * 0.45f).coerceIn(-1f, 1f)
            if (z.progress >= 0.99f && z.ownerTeam != 0) {
              z.ownerTeam = 0
              sound.playAmmoPickup()
              showHint("${z.label} CAPTURED")
            }
          } else {
            val enemyNear = enemies.any { it.alive && it.teamId == 1 && (it.x - z.x) * (it.x - z.x) + (it.z - z.z) * (it.z - z.z) <= (z.radius + 1.5f) * (z.radius + 1.5f) }
            if (enemyNear) {
              z.progress = (z.progress - dt * 0.30f).coerceIn(-1f, 1f)
              if (z.progress <= -0.99f) z.ownerTeam = 1
            }
          }
        }
        domTickAccum += dt
        if (domTickAccum >= 1.5f) {
          domTickAccum = 0f
          val blueZones = map.captureZones.count { it.ownerTeam == 0 }
          val redZones = map.captureZones.count { it.ownerTeam == 1 }
          teamBlueScore += blueZones * 2
          teamRedScore += redZones * 2
          if (teamBlueScore >= scoreLimit) finishExtremeMatch(true)
          else if (teamRedScore >= scoreLimit) finishExtremeMatch(false)
        }
      }
      ExtremeGameMode.SURVIVAL, ExtremeGameMode.ZOMBIE_APOCALYPSE, ExtremeGameMode.HARDCORE_SURVIVAL -> {
        if (enemies.isNotEmpty() && enemies.none { it.alive }) {
          if (waveNumber >= waveTotal) {
            finishExtremeMatch(true)
          } else {
            waveNumber++
            playerHp = (playerHp + 25).coerceAtMost(playerMaxHp)
            sound.playAmmoPickup()
            spawnWave(
              wave = waveNumber,
              zombieMode = ext == ExtremeGameMode.ZOMBIE_APOCALYPSE,
              hardcore = ext == ExtremeGameMode.HARDCORE_SURVIVAL,
            )
          }
        }
      }
      ExtremeGameMode.SNIPER_CHALLENGE -> {
        if (targetsHit + enemiesDefeated >= scoreLimit) finishExtremeMatch(true)
      }
      ExtremeGameMode.GUN_GAME -> {
        val targetTier = (enemiesDefeated / 2).coerceIn(0, WeaponArchetype.gunGameLadder.lastIndex)
        if (targetTier > weaponTierIndex) {
          weaponTierIndex = targetTier
          activeWeapon = WeaponArchetype.gunGameLadder[weaponTierIndex]
          magAmmo = activeWeapon.magSize
          reserveAmmo = activeWeapon.reserveSize
          reloadTimer = 0f
          sound.playAmmoPickup()
          showHint("UPGRADE: ${activeWeapon.labelEn}")
        }
        if (enemiesDefeated >= scoreLimit) finishExtremeMatch(true)
      }
      ExtremeGameMode.BOSS_CHALLENGE -> {
        val boss = enemies.firstOrNull { it.variant == EnemyVariant.BOSS_TITAN }
        if (boss != null && !boss.alive) {
          finishExtremeMatch(true)
        }
      }
      else -> {}
    }
  }

  private fun finishExtremeMatch(victory: Boolean) {
    val ext = activeExtremeMode ?: return
    if (extremeMatchFinished) return
    extremeMatchFinished = true
    shootController.onCancel()
    adsActive = false
    clearEnemyProjectiles()
    val acc = if (shotsFired > 0) ((shotsHit.toFloat() / shotsFired) * 100f).toInt().coerceIn(0, 100) else 0
    val elapsed = if (ext.isParkourBased) courseTimeSec else missionTimeSec
    val medal = when {
      !victory -> MatchMedal.NONE
      ext.isParkourBased && elapsed <= ext.matchDurationSec * 0.55f -> MatchMedal.GOLD
      ext.isParkourBased && elapsed <= ext.matchDurationSec * 0.80f -> MatchMedal.SILVER
      !ext.isParkourBased && (acc >= 55 || waveNumber >= waveTotal || teamBlueScore - teamRedScore >= 10) -> MatchMedal.GOLD
      !ext.isParkourBased && (acc >= 30 || victory) -> MatchMedal.SILVER
      else -> MatchMedal.BRONZE
    }
    if (victory) sound.playVictory() else sound.playPlayerHit()
    phase = GamePhase.MATCH_ENDED
    val result = ExtremeMatchResult(
      mode = ext,
      victory = victory,
      score = if (ext == ExtremeGameMode.TEAM_DEATHMATCH || ext == ExtremeGameMode.DOMINATION) teamBlueScore else enemiesDefeated + targetsHit,
      secondaryScore = teamRedScore,
      kills = enemiesDefeated,
      waveReached = waveNumber,
      accuracyPct = acc,
      elapsedSec = elapsed,
      medal = medal,
      coinsEarned = ext.rewardCoins,
      tokensEarned = ext.rewardTokens,
      xpEarned = ext.rewardXp,
      leveledUp = false,
      newLevel = 1,
    )
    onExtremeMatchComplete?.invoke(result)
    publishSnapshot(60)
  }

  private fun updateParkourCourse(dt: Float) {
    // Advance moving platforms & carry the standing player smoothly
    if (parkourMap.movingPlatforms.isNotEmpty()) {
      for (mp in parkourMap.movingPlatforms) {
        mp.update(timeSec)
        val dx = kotlin.math.abs(playerX - mp.x)
        val dz = kotlin.math.abs(playerZ - mp.z)
        if (dx <= mp.halfW + 0.35f && dz <= mp.halfL + 0.35f && kotlin.math.abs(playerY - (mp.y + mp.halfH)) < 0.35f) {
          playerX += mp.lastDeltaX
          playerY += mp.lastDeltaY
          playerZ += mp.lastDeltaZ
        }
      }
    }

    // Start optional speedrun timer automatically on first movement input
    if (!courseTimerStarted && (moveX * moveX + moveY * moveY > 0.04f || !isGrounded || isSliding)) {
      courseTimerStarted = true
    }
    if (courseTimerStarted) {
      courseTimeSec += dt
      val ext = activeExtremeMode
      if (ext != null && ext.matchDurationSec > 0f && !extremeMatchFinished) {
        matchTimeRemainingSec = (ext.matchDurationSec - courseTimeSec).coerceAtLeast(0f)
        if (matchTimeRemainingSec <= 0f) {
          finishExtremeMatch(false)
          return
        }
      }
    }

    // Check void fall -> smooth instant respawn at latest checkpoint
    if (parkourMap.hasVoidFall && playerY < parkourMap.voidFallY) {
      respawnAtCheckpoint()
      return
    }

    // Check checkpoints & Finish Line
    for (cp in parkourMap.checkpoints) {
      if (cp.reached) continue
      val dx = kotlin.math.abs(playerX - cp.x)
      val dz = kotlin.math.abs(playerZ - cp.z)
      val dy = kotlin.math.abs(playerY - cp.y)
      if (dx <= cp.halfSizeX && dz <= cp.halfSizeZ && dy <= 2.4f) {
        cp.reached = true
        if (cp.isFinish) {
          if (activeExtremeMode != null) {
            finishExtremeMatch(true)
            return
          }
          sound.playVictory()
          val prevBest = settings.bestParkourTimeSec
          isNewBestTime = prevBest <= 0f || courseTimeSec < prevBest
          if (isNewBestTime) {
            val next = settings.copy(bestParkourTimeSec = courseTimeSec)
            settings = next
            settingsStore.save(next)
          }
          phase = GamePhase.COURSE_COMPLETE
          onCourseComplete?.invoke(activeCourseId, courseTimeSec)
          publishSnapshot(60)
          return
        } else {
          activeCheckpointIndex = maxOf(activeCheckpointIndex, cp.index + 1)
          courseSection = cp.section
          respawnX = cp.x
          respawnY = cp.y
          respawnZ = cp.z
          respawnYawDeg = cp.respawnYawDeg
          sound.playAmmoPickup()
          showHint("${cp.label} // ${cp.section}")
        }
      }
    }
  }

  private fun updateEnemies(dt: Float) {
    val diff = settings.difficulty
    var anyTargeting = false
    var closestDistSq = Float.MAX_VALUE
    var closestThreatAngle = 0f

    for (i in enemies.indices) {
      val e = enemies[i]
      val isFriendly = e.teamId == 0
      val shot = e.update(
        dt = dt,
        map = map,
        difficulty = diff,
        combatEnabled = !isFriendly && activeExtremeMode != ExtremeGameMode.TRAINING_RANGE,
        playerX = playerX,
        playerY = playerY,
        playerZ = playerZ,
        reactionMult = remoteConfig.enemyReactionMult,
        spreadMult = remoteConfig.enemySpreadMult,
      )
      if (shot != null && !isFriendly) {
        spawnEnemyProjectile(shot)
      }
      if (e.alive && !isFriendly && e.isTargetingPlayer) {
        anyTargeting = true
        val dx = e.x - playerX
        val dz = e.z - playerZ
        val dSq = dx * dx + dz * dz
        if (dSq < closestDistSq) {
          closestDistSq = dSq
          val worldAngle = atan2(-dx, -dz) * (180f / PI.toFloat())
          var rel = worldAngle - yawDeg
          while (rel > 180f) rel -= 360f
          while (rel < -180f) rel += 360f
          closestThreatAngle = rel
        }
      }
    }

    isTargeted = anyTargeting
    threatAngleDeg = closestThreatAngle
  }

  private fun clearEnemyProjectiles() {
    while (enemyProjectiles.isNotEmpty()) {
      val proj = enemyProjectiles.removeAt(enemyProjectiles.lastIndex)
      if (projectilePool.size < 24) projectilePool.add(proj)
    }
  }

  private fun recycleEnemyProjectileAt(index: Int) {
    val proj = enemyProjectiles.removeAt(index)
    if (projectilePool.size < 24) projectilePool.add(proj)
  }

  private fun spawnEnemyProjectile(shot: EnemyShotEvent) {
    if (enemyProjectiles.size >= 18) recycleEnemyProjectileAt(0)
    val proj = if (projectilePool.isNotEmpty()) {
      projectilePool.removeAt(projectilePool.lastIndex)
    } else {
      EnemyProjectile()
    }
    proj.reset(
      x = shot.originX,
      y = shot.originY,
      z = shot.originZ,
      dirX = shot.dirX,
      dirY = shot.dirY,
      dirZ = shot.dirZ,
      speed = shot.speed,
    )
    enemyProjectiles.add(proj)
    // Subtle muzzle sparks at enemy barrel origin
    spawnBurst(shot.originX, shot.originY, shot.originZ, 2, 1f, 0.80f, 0.42f, 2.2f)
    sound.playEnemyShot()
  }

  internal fun updateEnemyProjectiles(dt: Float) {
    val pCenterY = playerY + eyeHeight * 0.68f
    val hitRadius = if (isSliding) 0.52f else 0.64f
    var i = enemyProjectiles.size - 1
    while (i >= 0) {
      val proj = enemyProjectiles[i]
      if (proj.consumed) {
        recycleEnemyProjectileAt(i)
        i--
        continue
      }
      proj.life -= dt
      if (proj.life <= 0f) {
        proj.consumed = true
        recycleEnemyProjectileAt(i)
        i--
        continue
      }
      val startX = proj.x
      val startY = proj.y
      val startZ = proj.z
      val step = proj.speed * dt
      val wallHit = map.raycastWorld(startX, startY, startZ, proj.dirX, proj.dirY, proj.dirZ, step)
      val maxSeg = minOf(step, wallHit)

      // Swept ray-sphere hit test against player capsule (prevents tunneling & wall pass-through)
      val playerHitT = Math3D.rayIntersectsSphere(
        startX, startY, startZ,
        proj.dirX, proj.dirY, proj.dirZ,
        playerX, pCenterY, playerZ,
        hitRadius, maxSeg,
      )
      if (playerHitT >= 0f) {
        proj.consumed = true
        if (spawnProtectionTimer > 0f) {
          // Brief spawn protection shields the player immediately after respawn
          val hx = startX + proj.dirX * playerHitT
          val hy = startY + proj.dirY * playerHitT
          val hz = startZ + proj.dirZ * playerHitT
          spawnBurst(hx, hy, hz, 3, 0.45f, 0.85f, 1.0f, 3.0f)
          recycleEnemyProjectileAt(i)
          i--
          continue
        }
        recycleEnemyProjectileAt(i)
        val m = activeMission
        val ext = activeExtremeMode
        val incomingDmg = when {
          ext == ExtremeGameMode.HARDCORE_SURVIVAL -> 38
          ext == ExtremeGameMode.BOSS_CHALLENGE -> 28
          ext == ExtremeGameMode.ZOMBIE_APOCALYPSE -> 22
          ext != null -> 20
          m != null -> m.enemyDamage
          else -> 0
        }
        if (incomingDmg > 0 && playerHp > incomingDmg) {
          playerHp -= incomingDmg
          damageFlashAlpha = 0.72f
          screenShake = (screenShake + 0.14f).coerceAtMost(0.32f)
          sound.playPlayerHit()
          i--
          continue
        }
        playerHp = 0
        if (ext == ExtremeGameMode.HARDCORE_SURVIVAL || ext == ExtremeGameMode.ZOMBIE_APOCALYPSE || ext == ExtremeGameMode.SURVIVAL) {
          finishExtremeMatch(false)
          return
        }
        eliminatePlayer()
        return
      }

      if (wallHit < step) {
        val hx = startX + proj.dirX * wallHit
        val hy = startY + proj.dirY * wallHit
        val hz = startZ + proj.dirZ * wallHit
        spawnBurst(hx, hy, hz, 4, 1f, 0.72f, 0.36f, 3.2f)
        proj.consumed = true
        recycleEnemyProjectileAt(i)
        i--
        continue
      }
      proj.x = startX + proj.dirX * step
      proj.y = startY + proj.dirY * step
      proj.z = startZ + proj.dirZ * step
      i--
    }
  }

  /** True one-shot elimination: any valid enemy bullet hit instantly eliminates the player and starts 2s respawn. */
  private fun eliminatePlayer() {
    if (phase != GamePhase.PLAYING || spawnProtectionTimer > 0f) return
    preDeathPitchDeg = pitchDeg
    deathAnimBlend = 0f
    playerRespawnTimer = PLAYER_RESPAWN_DELAY_SEC
    damageFlashAlpha = 0.88f
    screenShake = (screenShake + 0.18f).coerceAtMost(0.36f)
    sound.playPlayerHit()
    synchronized(inputLock) {
      pendingLookYaw = 0f
      pendingLookPitch = 0f
      pendingJump = false
      pendingSlide = false
      pendingReload = false
    }
    moveX = 0f
    moveY = 0f
    shootController.onCancel()
    adsActive = false
    isTargeted = false
    clearEnemyProjectiles()
    phase = GamePhase.DEFEATED
    publishSnapshot(60)
  }

  private fun clearAimLock() {
    lockedEnemyId = -1
    lockedRemoteId = null
    isAimLocked = false
  }

  private fun wrapAngleDeg(angle: Float): Float {
    var a = angle
    while (a > 180f) a -= 360f
    while (a < -180f) a += 360f
    return a
  }

  private fun hasLineOfSight(camX: Float, camY: Float, camZ: Float, tx: Float, ty: Float, tz: Float): Boolean {
    val dx = tx - camX
    val dy = ty - camY
    val dz = tz - camZ
    val dist = sqrt(dx * dx + dy * dy + dz * dz)
    if (dist < 0.05f) return true
    val hitDist = map.raycastWorld(camX, camY, camZ, dx / dist, dy / dist, dz / dist, dist)
    return hitDist >= dist - 0.55f
  }

  private fun computeTargetAngles(
    camX: Float, camY: Float, camZ: Float,
    tx: Float, ty: Float, tz: Float,
  ): Triple<Float, Float, Float> {
    val dx = tx - camX
    val dy = ty - camY
    val dz = tz - camZ
    val horiz = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
    val tYaw = atan2(-dx, -dz) * (180f / PI.toFloat())
    val tPitch = atan2(dy, horiz) * (180f / PI.toFloat())
    val angDist = sqrt(wrapAngleDeg(tYaw - yawDeg).let { it * it } + (tPitch - pitchDeg).let { it * it })
    return Triple(tYaw, tPitch, angDist)
  }

  private fun updateLook(dt: Float) {
    val dYaw: Float; val dPitch: Float
    synchronized(inputLock) {
      dYaw = pendingLookYaw; dPitch = pendingLookPitch
      pendingLookYaw = 0f; pendingLookPitch = 0f
    }
    val adsScale = Math3D.lerp(1f, settings.adsSensitivity, adsBlend)
    val sens = settings.lookSensitivity * adsScale * 0.23f
    val ySign = if (settings.invertY) -1f else 1f
    val rawYawDelta = -dYaw * sens
    val rawPitchDelta = -dPitch * sens * ySign
    val rawSwipeMag = sqrt(rawYawDelta * rawYawDelta + rawPitchDelta * rawPitchDelta)

    // Smooth sticky aim-assist dampening: stays gently glued on target while allowing deliberate pull-away
    val canAssist = settings.aimAssistEnabled &&
      (mode == GameMode.SHOOTER || mode == GameMode.MULTIPLAYER) &&
      phase == GamePhase.PLAYING
    val damp = if (canAssist && isAimLocked && rawSwipeMag < AIM_BREAK_SWIPE_DEG) {
      Math3D.lerp(0.54f, 0.40f, adsBlend)
    } else {
      1f
    }
    yawDeg += rawYawDelta * damp
    pitchDeg = Math3D.clamp(pitchDeg + rawPitchDelta * damp, -84f, 84f)

    // Snappy pistol recoil recovery
    val recF = Math3D.smoothFactor(12f, dt)
    val dRP = recoilPitchAccum * recF
    val dRY = recoilYawAccum * recF
    pitchDeg = Math3D.clamp(pitchDeg + dRP, -84f, 84f)
    yawDeg += dRY
    recoilPitchAccum -= dRP
    recoilYawAccum -= dRY

    if (!canAssist) {
      clearAimLock()
      return
    }

    computeCameraEye(tmpCamEye)
    val camX = tmpCamEye.x
    val camY = tmpCamEye.y
    val camZ = tmpCamEye.z
    val acquireBase = Math3D.lerp(AIM_ACQUIRE_HIP_DEG, AIM_ACQUIRE_ADS_DEG, adsBlend)
    val disengageBase = Math3D.lerp(AIM_HOLD_HIP_DEG, AIM_HOLD_ADS_DEG, adsBlend)

    var targetYaw = yawDeg
    var targetPitch = pitchDeg
    var targetAng = Float.MAX_VALUE
    var foundTarget = false

    if (mode == GameMode.SHOOTER) {
      // 1. Validate existing lock first so aim stays glued to the SAME enemy until it leaves aim / dies / hides
      if (lockedEnemyId >= 0) {
        val e = enemies.firstOrNull { it.id == lockedEnemyId }
        if (e != null && e.alive && e.teamId != 0) {
          val s = e.scaleMult
          val chestY = e.y + 1.12f * s
          val headY = e.y + 1.48f * s
          val dx = e.x - camX; val dz = e.z - camZ
          val dist = sqrt(dx * dx + dz * dz)
          if (dist <= AIM_LOCK_MAX_RANGE && hasLineOfSight(camX, camY, camZ, e.x, chestY, e.z)) {
            val (cYaw, cPitch, cAng) = computeTargetAngles(camX, camY, camZ, e.x, chestY, e.z)
            val (hYaw, hPitch, hAng) = computeTargetAngles(camX, camY, camZ, e.x, headY, e.z)
            val bestAng = minOf(cAng, hAng)
            val closeBonus = (1f - (dist / 14f).coerceIn(0f, 1f)) * 4.5f
            if (bestAng <= disengageBase + closeBonus) {
              // Favor head if player's reticle is closer to head, otherwise upper chest
              if (hAng + 0.6f < cAng) {
                targetYaw = hYaw; targetPitch = hPitch; targetAng = hAng
              } else {
                targetYaw = cYaw; targetPitch = cPitch; targetAng = cAng
              }
              foundTarget = true
            }
          }
        }
        if (!foundTarget) {
          clearAimLock()
        }
      }

      // 2. If unlocked, acquire best visible enemy inside the acquire cone
      if (!foundTarget) {
        var bestId = -1
        for (e in enemies) {
          if (!e.alive || e.teamId == 0) continue
          val s = e.scaleMult
          val chestY = e.y + 1.12f * s
          val headY = e.y + 1.48f * s
          val dx = e.x - camX; val dz = e.z - camZ
          val dist = sqrt(dx * dx + dz * dz)
          if (dist > AIM_LOCK_MAX_RANGE) continue
          val (cYaw, cPitch, cAng) = computeTargetAngles(camX, camY, camZ, e.x, chestY, e.z)
          val (hYaw, hPitch, hAng) = computeTargetAngles(camX, camY, camZ, e.x, headY, e.z)
          val ang = minOf(cAng, hAng)
          val closeBonus = (1f - (dist / 14f).coerceIn(0f, 1f)) * 3.8f
          if (ang <= acquireBase + closeBonus && ang < targetAng && hasLineOfSight(camX, camY, camZ, e.x, chestY, e.z)) {
            targetAng = ang
            bestId = e.id
            if (hAng + 0.6f < cAng) {
              targetYaw = hYaw; targetPitch = hPitch
            } else {
              targetYaw = cYaw; targetPitch = cPitch
            }
            foundTarget = true
          }
        }
        if (foundTarget) {
          lockedEnemyId = bestId
          isAimLocked = true
        }
      }
    } else if (mode == GameMode.MULTIPLAYER) {
      if (lockedRemoteId != null) {
        val rp = remotePlayers.firstOrNull { it.userId == lockedRemoteId }
        if (rp != null && rp.alive) {
          val chestY = rp.bodyCenterY
          val dx = rp.x - camX; val dz = rp.z - camZ
          val dist = sqrt(dx * dx + dz * dz)
          if (dist <= AIM_LOCK_MAX_RANGE && hasLineOfSight(camX, camY, camZ, rp.x, chestY, rp.z)) {
            val (cYaw, cPitch, cAng) = computeTargetAngles(camX, camY, camZ, rp.x, chestY, rp.z)
            if (cAng <= disengageBase) {
              targetYaw = cYaw; targetPitch = cPitch; targetAng = cAng
              foundTarget = true
            }
          }
        }
        if (!foundTarget) clearAimLock()
      }
      if (!foundTarget) {
        var bestRemoteId: String? = null
        for (rp in remotePlayers) {
          if (!rp.alive) continue
          val dx = rp.x - camX; val dz = rp.z - camZ
          val dist = sqrt(dx * dx + dz * dz)
          if (dist > AIM_LOCK_MAX_RANGE) continue
          val (cYaw, cPitch, cAng) = computeTargetAngles(camX, camY, camZ, rp.x, rp.bodyCenterY, rp.z)
          if (cAng <= acquireBase && cAng < targetAng && hasLineOfSight(camX, camY, camZ, rp.x, rp.bodyCenterY, rp.z)) {
            targetAng = cAng
            bestRemoteId = rp.userId
            targetYaw = cYaw; targetPitch = cPitch
            foundTarget = true
          }
        }
        if (foundTarget) {
          lockedRemoteId = bestRemoteId
          isAimLocked = true
        }
      }
    }

    // 3. Apply smooth sticky tracking unless the player is actively flicking away to break lock
    if (foundTarget && rawSwipeMag < AIM_BREAK_SWIPE_DEG) {
      val trackSharpness = Math3D.lerp(16f, 24f, adsBlend)
      val f = Math3D.smoothFactor(trackSharpness, dt)
      val errYaw = wrapAngleDeg(targetYaw - yawDeg)
      val errPitch = targetPitch - pitchDeg
      yawDeg += errYaw * f
      pitchDeg = Math3D.clamp(pitchDeg + errPitch * f, -84f, 84f)
    }
  }

  private fun updatePlayerMovement(dt: Float) {
    val inputLen = sqrt(moveX * moveX + moveY * moveY)
    val mx = if (inputLen > 1f) moveX / inputLen else moveX
    val my = if (inputLen > 1f) moveY / inputLen else moveY

    // Always-Run: moving the joystick in any direction runs automatically; releasing stops cleanly
    isSprinting = !adsActive && !isSliding && inputLen > 0.08f

    if (slideCooldown > 0f) slideCooldown -= dt
    if (vaultCooldown > 0f) vaultCooldown -= dt

    val yr = yawDeg * Math3D.DEG_TO_RAD
    val fwdX = -sin(yr); val fwdZ = -cos(yr)
    val rightX = cos(yr); val rightZ = -sin(yr)

    // Slide initiation (responsive burst under tunnels!)
    if (pendingSlide) {
      pendingSlide = false
      if (!isSliding && slideCooldown <= 0f) {
        val dirX = if (inputLen > 0.2f) fwdX * my + rightX * mx else fwdX
        val dirZ = if (inputLen > 0.2f) fwdZ * my + rightZ * mx else fwdZ
        val dl = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(0.01f)
        slideDirX = dirX / dl
        slideDirZ = dirZ / dl
        isSliding = true
        slideTimer = 0.62f
        slideCooldown = 0.55f
        sound.playSlide()
        showHint("SLIDE")
      }
    }

    val world = activeMap
    var targetVx: Float; var targetVz: Float
    if (isSliding) {
      slideTimer -= dt
      val speed = 12.6f * (0.58f + 0.42f * (slideTimer / 0.62f).coerceIn(0f, 1f))
      targetVx = slideDirX * speed
      targetVz = slideDirZ * speed
      // Stay low underneath low-clearance overhead tunnels until emerging!
      if (slideTimer <= 0f && !world.hasLowCeiling(playerX, playerY, playerZ)) {
        isSliding = false
      }
    } else {
      val baseSpd = (if (mode == GameMode.SHOOTER && adsActive) 4.6f else 9.6f) * remoteConfig.playerMoveSpeedMult
      targetVx = (fwdX * my + rightX * mx) * baseSpd
      targetVz = (fwdZ * my + rightZ * mx) * baseSpd
    }

    // Crisp ground accel + strong satisfying parkour air control!
    val accel = when {
      isSliding -> 16f
      isGrounded -> 14f
      else -> 7.8f
    }
    velX = Math3D.lerp(velX, targetVx, Math3D.smoothFactor(accel, dt))
    velZ = Math3D.lerp(velZ, targetVz, Math3D.smoothFactor(accel, dt))

    // Coyote time + Jump buffer for buttery parkour timing
    coyoteTimer = if (isGrounded) 0.14f else (coyoteTimer - dt).coerceAtLeast(0f)
    if (pendingJump) {
      pendingJump = false
      jumpBufferTimer = 0.14f
    } else {
      jumpBufferTimer = (jumpBufferTimer - dt).coerceAtLeast(0f)
    }

    if (jumpBufferTimer > 0f && coyoteTimer > 0f && !world.hasLowCeiling(playerX, playerY, playerZ)) {
      velY = 8.15f * remoteConfig.playerJumpMult // high snappy parkour jump!
      // Slight speed carry on slide-jump cancel!
      if (isSliding) {
        velX *= 1.15f
        velZ *= 1.15f
        isSliding = false
        showHint("SLIDE-JUMP")
      }
      isGrounded = false
      coyoteTimer = 0f
      jumpBufferTimer = 0f
      sound.playJump(isVault = false)
    }

    val prevGrounded = isGrounded
    velY -= 19.8f * dt

    val bodyTopHeight = if (isSliding) 1.02f else 1.70f
    val r = 0.38f

    // Integrate X with collision
    val nx = Math3D.clamp(playerX + velX * dt, -world.halfW + 0.8f, world.halfW - 0.8f)
    val hitWallX = collidesPlayer(nx, playerY, playerZ, r, bodyTopHeight)
    if (!hitWallX) {
      playerX = nx
    } else {
      // Auto-vault/mantle assist when pressing forward into a climbable ledge lip
      tryLedgeVault(nx, playerZ, my)
      velX = 0f
    }

    // Integrate Z with collision
    val nz = Math3D.clamp(playerZ + velZ * dt, -world.halfL + 0.8f, world.halfL - 0.8f)
    val hitWallZ = collidesPlayer(playerX, playerY, nz, r, bodyTopHeight)
    if (!hitWallZ) {
      playerZ = nz
    } else {
      tryLedgeVault(playerX, nz, my)
      velZ = 0f
    }

    // Integrate Y against floor & ramps
    playerY += velY * dt
    val floorY = world.sampleFloorHeight(playerX, playerZ, playerY)
    if (playerY <= floorY) {
      if (!prevGrounded && velY < -6.8f) {
        sound.playLand()
        screenShake = (screenShake + 0.16f).coerceAtMost(0.42f)
      }
      playerY = floorY
      velY = 0f
      isGrounded = true
    } else if (playerY - floorY < 0.30f && velY <= 0.1f && prevGrounded) {
      playerY = floorY
      velY = 0f
      isGrounded = true
    } else {
      isGrounded = false
    }

    // Dynamic eye height drop on slide + exhilarating roll tilt (leveled cleanly in ADS so optic stays aligned)
    val targetEye = if (isSliding) 0.86f else 1.66f
    eyeHeight = Math3D.lerp(eyeHeight, targetEye, Math3D.smoothFactor(14f, dt))
    val rollDamp = if (mode == GameMode.SHOOTER) (1f - adsBlend).coerceIn(0f, 1f) else 1f
    val targetRoll = (if (isSliding) -6.2f else (-mx * 1.8f)) * rollDamp
    cameraRollDeg = Math3D.lerp(cameraRollDeg, targetRoll, Math3D.smoothFactor(12f, dt))

    val horizSpd = sqrt(velX * velX + velZ * velZ)
    val bobTarget = if (isGrounded && !isSliding && horizSpd > 0.6f) (horizSpd / 6.5f).coerceIn(0f, 1.3f) else 0f
    bobAmount = Math3D.lerp(bobAmount, bobTarget, Math3D.smoothFactor(10f, dt))
    if (bobAmount > 0.1f) {
      bobTime += dt * (if (isSprinting) 12.6f else 8.8f)
      stepTimer -= dt
      if (stepTimer <= 0f) {
        sound.playFootstep(isSprinting)
        stepTimer = if (isSprinting) 0.27f else 0.42f
      }
    }

    sprintBlend = Math3D.lerp(sprintBlend, if (isSprinting) 1f else 0f, Math3D.smoothFactor(11f, dt))
    slideBlend = Math3D.lerp(slideBlend, if (isSliding) 1f else 0f, Math3D.smoothFactor(13f, dt))
  }

  private fun tryLedgeVault(testX: Float, testZ: Float, forwardInput: Float) {
    if (vaultCooldown > 0f || forwardInput < 0.35f) return
    val feetY = playerY
    for (box in activeMap.colliders) {
      if (!box.blocksPlayer) continue
      if (testX + 0.42f > box.minX && testX - 0.42f < box.maxX &&
        testZ + 0.42f > box.minZ && testZ - 0.42f < box.maxZ
      ) {
        val lipHeight = box.maxY - feetY
        if (lipHeight in 0.85f..1.65f && velY > -2.5f) {
          velY = 7.2f
          vaultCooldown = 0.45f
          sound.playJump(isVault = true)
          showHint("VAULT")
          return
        }
      }
    }
  }

  private fun collidesPlayer(px: Float, py: Float, pz: Float, r: Float, headH: Float): Boolean {
    val footTol = py + 0.68f
    val headY = py + headH
    for (box in activeMap.colliders) {
      if (!box.blocksPlayer) continue
      if (box.maxY <= footTol || box.minY >= headY) continue
      if (px + r > box.minX && px - r < box.maxX && pz + r > box.minZ && pz - r < box.maxZ) {
        return true
      }
    }
    return false
  }

  private fun updatePistolState(dt: Float) {
    val action = shootController.step()

    if (fireCooldown > 0f) fireCooldown -= dt
    if (muzzleFlashTimer > 0f) muzzleFlashTimer -= dt
    recoilKick = Math3D.lerp(recoilKick, 0f, Math3D.smoothFactor(16f, dt))

    if (pendingReload) {
      pendingReload = false
      startReload()
    }
    if (reloadTimer > 0f) {
      reloadTimer -= dt
      if (reloadTimer <= 0f) {
        reloadTimer = 0f
        val needed = (effectiveMagSize - magAmmo).coerceAtLeast(0)
        val take = minOf(needed, reserveAmmo)
        magAmmo += take
        reserveAmmo -= take
      }
    }

    // CRITICAL: Fire the shot BEFORE clearing ADS so aimed camera direction, spread,
    // recoil, muzzle flash, and sound all execute cleanly from the aimed state.
    if (action.fireShot && reloadTimer <= 0f && fireCooldown <= 0f) {
      firePistol(useAimed = action.firedWhileAiming || adsActive)
    }

    // Only after the shot fires do we transition adsActive to the controller's new aiming state.
    adsActive = action.isAiming && reloadTimer <= 0f

    val adsGoal = if (adsActive) 1f else 0f
    adsBlend = Math3D.lerp(adsBlend, adsGoal, Math3D.smoothFactor(15f, dt))

    val baseFov = when {
      isSliding -> PistolSpec.SLIDE_FOV_DEG
      isSprinting -> PistolSpec.SPRINT_FOV_DEG
      else -> PistolSpec.HIP_FOV_DEG
    }
    val targetFov = Math3D.lerp(baseFov, if (activeExtremeMode != null) activeWeapon.adsFovDeg else PistolSpec.ADS_FOV_DEG, adsBlend)
    currentFov = Math3D.lerp(currentFov, targetFov, Math3D.smoothFactor(14f, dt))
  }

  private fun startReload() {
    if (reloadTimer > 0f || magAmmo >= effectiveMagSize) return
    if (reserveAmmo <= 0) {
      if (activeExtremeMode == ExtremeGameMode.HARDCORE_SURVIVAL) {
        showHint("OUT OF AMMO")
        sound.playDryFire()
        return
      }
      // Seamless practice top-up if user runs completely empty on arena
      reserveAmmo = if (activeExtremeMode != null) activeWeapon.reserveSize else PistolSpec.MAX_RESERVE
    }
    reloadTimer = effectiveReloadTime
    // Temporarily exit ADS & clear any held shoot pointer cleanly so no shot fires mid-reload
    shootController.onCancel()
    adsActive = false
    sound.playReload()
  }

  private fun firePistol(useAimed: Boolean = adsActive) {
    fireCooldown = effectiveFireInterval
    if (magAmmo <= 0) {
      sound.playDryFire()
      startReload()
      return
    }
    if (activeExtremeMode != ExtremeGameMode.TRAINING_RANGE) {
      magAmmo--
    }
    shotsFired++
    recoilKick = 1f
    muzzleFlashTimer = 0.055f
    screenShake = (screenShake + 0.075f).coerceAtMost(0.32f)
    sound.playPistol()

    // Use the exact same camera eye position and world forward direction as the renderer
    computeCameraEye(tmpCamEye)
    Math3D.forwardFromYawPitch(yawDeg, pitchDeg, tmpFwd)
    dynamicLightPos.set(
      tmpCamEye.x + tmpFwd.x * 1.1f,
      tmpCamEye.y + tmpFwd.y * 1.1f - 0.1f,
      tmpCamEye.z + tmpFwd.z * 1.1f,
    )
    dynamicLightIntensity = 2.4f

    val effectiveAdsBlend = if (useAimed) 1f else adsBlend
    val baseSpread = if (activeExtremeMode != null) activeWeapon.spreadDeg else PistolSpec.BASE_SPREAD_DEG
    val pellets = if (activeExtremeMode != null) activeWeapon.pellets else 1
    val spreadDeg = if (useAimed && pellets == 1) {
      if (activeExtremeMode == null) PistolSpec.ADS_SPREAD_DEG else baseSpread * 0.25f
    } else {
      Math3D.lerp(baseSpread, baseSpread * 0.45f, effectiveAdsBlend) * (if (isSprinting) 1.12f else 1f)
    }

    for (p in 0 until pellets) {
      if (spreadDeg > 0.0001f) {
        val yj = (Random.nextFloat() * 2f - 1f) * spreadDeg
        val pj = (Random.nextFloat() * 2f - 1f) * spreadDeg
        Math3D.forwardFromYawPitch(yawDeg + yj, pitchDeg + pj, tmpFwd)
      } else {
        Math3D.forwardFromYawPitch(yawDeg, pitchDeg, tmpFwd)
      }
      castShot(tmpCamEye.x, tmpCamEye.y, tmpCamEye.z, tmpFwd.x, tmpFwd.y, tmpFwd.z)
    }

    // Snappy weapon recoil kick + automatic recovery
    val baseRecoil = if (activeExtremeMode != null) activeWeapon.recoilPitchDeg else PistolSpec.RECOIL_PITCH_DEG
    val rp = baseRecoil * (if (useAimed) 0.68f else 1f)
    val ry = (Random.nextFloat() * 2f - 1f) * PistolSpec.RECOIL_YAW_DEG * (if (useAimed) 0.6f else 1f)
    pitchDeg = Math3D.clamp(pitchDeg + rp, -84f, 84f)
    yawDeg += ry
    recoilPitchAccum -= rp * 0.78f
    recoilYawAccum -= ry * 0.70f

    if (magAmmo == 0) startReload()
  }

  internal fun castShot(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float) {
    if (mode == GameMode.MULTIPLAYER) {
      onLocalShootBroadcast?.invoke(ox, oy, oz, dx, dy, dz)
    }

    var bestDist = map.raycastWorld(ox, oy, oz, dx, dy, dz, PistolSpec.RANGE_METERS)
    var hitTargetId = -1
    var hitBullseye = false
    var hitEnemy: EnemyAgent? = null
    var hitEnemyHead = false
    var hitRemote: RemotePlayerAgent? = null
    var hitRemoteHead = false

    // Check 12 reactive precision shooting targets (inner bullseye vs outer plate!)
    for (t in map.targets) {
      if (t.knockedDown) continue
      val td = Math3D.rayIntersectsSphere(ox, oy, oz, dx, dy, dz, t.x, t.y + 1.08f, t.z, 0.72f, bestDist)
      if (td >= 0f && td < bestDist) {
        bestDist = td
        hitTargetId = t.id
        hitEnemy = null
        hitRemote = null
        val iy = oy + dy * td
        val ix = ox + dx * td
        val bullDist = sqrt((ix - t.x) * (ix - t.x) + (iy - (t.y + 1.08f)) * (iy - (t.y + 1.08f)))
        hitBullseye = bullDist < 0.24f
      }
    }

    if (mode == GameMode.SHOOTER) {
      // Check active parkour AI enemies (skip friendly allies; scale hitbox by scaleMult)
      for (e in enemies) {
        if (!e.alive || e.teamId == 0) continue
        val s = e.scaleMult
        val ht = Math3D.rayIntersectsSphere(ox, oy, oz, dx, dy, dz, e.x, e.y + 1.48f * s, e.z, e.headRadius * 1.22f * s, bestDist)
        if (ht >= 0f && ht < bestDist) {
          bestDist = ht; hitEnemy = e; hitEnemyHead = true; hitTargetId = -1
          continue
        }
        val bt = Math3D.rayIntersectsSphere(ox, oy, oz, dx, dy, dz, e.x, e.y + 0.85f * s, e.z, e.bodyRadius * 1.20f * s, bestDist)
        if (bt >= 0f && bt < bestDist) {
          bestDist = bt; hitEnemy = e; hitEnemyHead = false; hitTargetId = -1
        }
      }
    } else if (mode == GameMode.MULTIPLAYER) {
      // Check live remote human players (headshot + body hitboxes -> validated authoritatively by GameRoomDO)
      for (rp in remotePlayers) {
        if (!rp.alive) continue
        val ht = Math3D.rayIntersectsSphere(ox, oy, oz, dx, dy, dz, rp.x, rp.headCenterY, rp.z, rp.headRadius * 1.22f, bestDist)
        if (ht >= 0f && ht < bestDist) {
          bestDist = ht; hitRemote = rp; hitRemoteHead = true; hitTargetId = -1
          continue
        }
        val bt = Math3D.rayIntersectsSphere(ox, oy, oz, dx, dy, dz, rp.x, rp.bodyCenterY, rp.z, rp.bodyRadius * 1.20f, bestDist)
        if (bt >= 0f && bt < bestDist) {
          bestDist = bt; hitRemote = rp; hitRemoteHead = false; hitTargetId = -1
        }
      }
    }

    val hx = ox + dx * bestDist
    val hy = oy + dy * bestDist
    val hz = oz + dz * bestDist

    val yr = yawDeg * Math3D.DEG_TO_RAD
    val tracerSide = 0.14f * (1f - adsBlend)
    val tracerDrop = Math3D.lerp(0.10f, 0.025f, adsBlend)
    val rx = cos(yr) * tracerSide; val rz = -sin(yr) * tracerSide
    if (tracers.size > 16) tracers.removeAt(0)
    tracers.add(TracerBeam(ox + rx + dx * 0.55f, oy - tracerDrop + dy * 0.55f, oz + rz + dz * 0.55f, hx, hy, hz))

    when {
      hitTargetId >= 0 -> {
        val rt = map.targets.firstOrNull { it.id == hitTargetId }
        if (rt != null) {
          rt.knockedDown = true
          rt.resetTimer = 3.2f
          targetsHit++
          shotsHit++
          hitMarkerAlpha = 1f
          hitMarkerHeadshot = hitBullseye
          val vc = activeCosmetics.vfxColor
          sound.playTargetHit(hitBullseye)
          spawnBurst(hx, hy, hz, if (hitBullseye) 12 else 7, vc.first, vc.second, vc.third, 4.4f)
          if (hitBullseye) showHint("BULLSEYE")
          onCombatStat?.invoke(false, false, true)
          checkMissionVictory()
        }
      }
      hitEnemy != null -> {
        shotsHit++
        val eliminated = if (activeExtremeMode != null && hitEnemy.maxHp > 0 && activeExtremeMode != ExtremeGameMode.SNIPER_CHALLENGE) {
          val dmg = activeWeapon.damage * (if (hitEnemyHead) 2 else 1)
          hitEnemy.applyDamage(dmg, settings.difficulty)
        } else {
          // Preserve classic instant one-shot elimination!
          hitEnemy.eliminate(settings.difficulty)
        }
        hitMarkerAlpha = 1f
        hitMarkerHeadshot = hitEnemyHead || eliminated
        if (eliminated) {
          enemiesDefeated++
          if (activeExtremeMode == ExtremeGameMode.TEAM_DEATHMATCH) teamBlueScore++
          val vc = activeWeapon.tracerRgb
          sound.playEnemyDown()
          spawnBurst(hx, hy, hz, if (hitEnemy.variant == EnemyVariant.BOSS_TITAN) 26 else 14, vc.first, vc.second, vc.third, 4.8f)
          showHint(
            when {
              hitEnemy.variant == EnemyVariant.BOSS_TITAN -> "TITAN DEFEATED!"
              hitEnemyHead -> "HEADSHOT KO"
              else -> "ELIMINATED"
            },
          )
          onCombatStat?.invoke(true, hitEnemyHead, false)
          checkMissionVictory()
        } else {
          sound.playTargetHit(hitEnemyHead)
          spawnBurst(hx, hy, hz, 6, 1.0f, 0.72f, 0.28f, 3.6f)
        }
      }
      hitRemote != null -> {
        hitMarkerAlpha = 1f
        hitMarkerHeadshot = hitRemoteHead
        hitRemote.hitFlashTimer = 0.22f
        sound.playTargetHit(hitRemoteHead)
        spawnBurst(hx, hy, hz, 12, 1f, 0.62f, 0.20f, 4.6f)
        onLocalHitClaim?.invoke(hitRemote.userId, hitRemoteHead)
      }
      bestDist < PistolSpec.RANGE_METERS -> {
        // Concrete/steel bullet impact mark + bright ricochet sparks
        sound.playImpact()
        spawnBurst(hx, hy, hz, 7, 1.0f, 0.86f, 0.56f, 3.8f)
        if (impacts.size >= 34) impacts.removeAt(0)
        impacts.add(BulletImpact(hx, hy, hz))
      }
    }
  }

  private fun updateTargetsAndPads(dt: Float) {
    for (rt in map.targets) {
      val goal = if (rt.knockedDown) 84f else 0f
      rt.tiltAngle = Math3D.lerp(rt.tiltAngle, goal, Math3D.smoothFactor(11f, dt))
      if (rt.knockedDown) {
        rt.resetTimer -= dt
        if (rt.resetTimer <= 0f) rt.knockedDown = false
      }
    }
    for (pad in map.ammoPads) {
      if (!pad.active) {
        pad.respawnTimer -= dt
        if (pad.respawnTimer <= 0f) pad.active = true
        continue
      }
      val d = sqrt((pad.x - playerX) * (pad.x - playerX) + (pad.z - playerZ) * (pad.z - playerZ))
      if (d < 1.8f && kotlin.math.abs(pad.y - playerY) < 1.4f && reserveAmmo < PistolSpec.MAX_RESERVE) {
        reserveAmmo = PistolSpec.MAX_RESERVE
        pad.active = false
        pad.respawnTimer = 8f
        sound.playAmmoPickup()
        showHint("AMMO FULL")
      }
    }
  }

  private fun spawnBurst(x: Float, y: Float, z: Float, count: Int, r: Float, g: Float, b: Float, speed: Float) {
    val cap = settings.graphicsPreset.maxParticles
    repeat(count) {
      if (particles.size >= cap) particles.removeAt(0)
      val ang = Random.nextFloat() * 6.28f
      val el = Random.nextFloat() * 1.4f - 0.15f
      val sp = speed * (0.35f + Random.nextFloat() * 0.75f)
      particles.add(
        FxParticle(
          x = x, y = y, z = z,
          vx = cos(ang) * cos(el) * sp,
          vy = sin(el) * sp + 1.4f,
          vz = sin(ang) * cos(el) * sp,
          r = r, g = g, b = b, a = 1f,
          size = 0.06f + Random.nextFloat() * 0.05f,
          life = 0.28f + Random.nextFloat() * 0.30f,
          maxLife = 0.58f,
        )
      )
    }
  }

  private fun updateFx(dt: Float) {
    var i = particles.size - 1
    while (i >= 0) {
      val p = particles[i]
      p.life -= dt
      if (p.life <= 0f) particles.removeAt(i)
      else {
        p.vy -= 10.5f * dt
        p.x += p.vx * dt
        p.y = (p.y + p.vy * dt).coerceAtLeast(0.05f)
        p.z += p.vz * dt
        p.a = (p.life / p.maxLife).coerceIn(0f, 1f)
      }
      i--
    }
    var j = tracers.size - 1
    while (j >= 0) {
      val tr = tracers[j]
      tr.life -= dt
      if (tr.life <= 0f) tracers.removeAt(j)
      j--
    }
    var k = impacts.size - 1
    while (k >= 0) {
      val im = impacts[k]
      im.age += dt
      if (im.age > 14f) impacts.removeAt(k)
      k--
    }
  }

  private fun computeCameraEye(outEye: Vec3) {
    val bobScale = bobAmount * (1f - adsBlend).coerceIn(0f, 1f)
    val bobOffY = sin(bobTime * 2f) * 0.044f * bobScale
    val bobOffSide = cos(bobTime) * 0.020f * bobScale
    val yr = yawDeg * Math3D.DEG_TO_RAD
    val ex = playerX + cos(yr) * bobOffSide + lastShakeX
    val ey = playerY + eyeHeight + bobOffY + lastShakeY
    val ez = playerZ - sin(yr) * bobOffSide
    outEye.set(ex, ey, ez)
  }

  fun getCameraPositionAndTarget(outEye: Vec3, outCenter: Vec3) {
    if (phase == GamePhase.MENU) {
      // Clean sweeping orbit around the modern Parkour Arena & animated runners!
      val rad = menuOrbitAngle * Math3D.DEG_TO_RAD
      outEye.set(cos(rad) * 26f, 11.5f + sin(rad * 0.7f) * 2.0f, sin(rad) * 24f)
      outCenter.set(0f, 2.2f, -2f)
      return
    }
    computeCameraEye(outEye)
    Math3D.forwardFromYawPitch(yawDeg, pitchDeg, tmpFwd)
    outCenter.set(outEye.x + tmpFwd.x, outEye.y + tmpFwd.y, outEye.z + tmpFwd.z)
  }

  fun getReloadProgress(): Float {
    if (reloadTimer <= 0f) return 0f
    return (1f - reloadTimer / effectiveReloadTime.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
  }

  private fun emitMultiplayerMoveSnapshot() {
    val cb = onLocalMoveBroadcast ?: return
    val animName = when {
      isSliding -> "slide"
      !isGrounded -> "jump"
      adsActive -> "ads"
      isSprinting -> "run"
      else -> "idle"
    }
    cb.invoke(
      playerX, playerY, playerZ,
      velX, velY, velZ,
      yawDeg, pitchDeg,
      animName,
      isSliding,
      adsActive,
      isGrounded,
    )
  }

  private fun syncRemotePlayersFromDtos(dtos: List<WsPlayerDto>, snapImmediately: Boolean) {
    val localId = multiplayerLocalUserId
    val keepIds = HashSet<String>(dtos.size)
    for (dto in dtos) {
      if (dto.userId == localId) continue
      keepIds.add(dto.userId)
      var existing = remotePlayers.firstOrNull { it.userId == dto.userId }
      if (existing == null) {
        existing = RemotePlayerAgent(
          userId = dto.userId,
          username = dto.username,
          displayName = dto.displayName,
          slotIndex = dto.slotIndex,
          accentColor = enemyAccents[dto.slotIndex % enemyAccents.size],
        )
        remotePlayers.add(existing)
      }
      existing.applyFullPlayerDto(dto, snapImmediately = snapImmediately)
    }
    remotePlayers.removeAll { it.userId !in keepIds }
  }

  private fun drainMultiplayerEvents() {
    val queue = multiplayerEventsQueue ?: return
    while (true) {
      val ev = queue.poll() ?: break
      when (ev) {
        is IncomingRoomEvent.MatchStarted -> {
          startRun()
          syncRemotePlayersFromDtos(ev.players, snapImmediately = true)
          val localDto = ev.players.firstOrNull { it.userId == multiplayerLocalUserId }
          if (localDto != null) {
            playerX = localDto.lastMove.x
            playerY = localDto.lastMove.y
            playerZ = localDto.lastMove.z
            yawDeg = localDto.lastMove.yawDeg
          }
          spawnProtectionTimer = SPAWN_PROTECTION_SEC
        }
        is IncomingRoomEvent.PlayerJoined -> {
          if (ev.player.userId != multiplayerLocalUserId) {
            val existing = remotePlayers.firstOrNull { it.userId == ev.player.userId }
            if (existing == null) {
              val agent = RemotePlayerAgent(
                userId = ev.player.userId,
                username = ev.player.username,
                displayName = ev.player.displayName,
                slotIndex = ev.player.slotIndex,
                accentColor = enemyAccents[ev.player.slotIndex % enemyAccents.size],
              )
              agent.applyFullPlayerDto(ev.player, snapImmediately = true)
              remotePlayers.add(agent)
            } else {
              existing.applyFullPlayerDto(ev.player, snapImmediately = false)
            }
          }
        }
        is IncomingRoomEvent.PlayerLeft -> {
          remotePlayers.removeAll { it.userId == ev.userId }
        }
        is IncomingRoomEvent.PlayerMoved -> {
          remotePlayers.firstOrNull { it.userId == ev.userId }?.applyMoveSnapshot(ev.move)
        }
        is IncomingRoomEvent.PlayerShot -> {
          val rp = remotePlayers.firstOrNull { it.userId == ev.userId }
          if (rp != null) {
            rp.triggerShotVisual()
            val ox = ev.origin?.x ?: rp.x
            val oy = ev.origin?.y ?: (rp.y + 1.35f)
            val oz = ev.origin?.z ?: rp.z
            val dx = ev.dir?.x ?: 0f
            val dy = ev.dir?.y ?: 0f
            val dz = ev.dir?.z ?: -1f
            if (tracers.size > 16) tracers.removeAt(0)
            tracers.add(TracerBeam(ox, oy, oz, ox + dx * 28f, oy + dy * 28f, oz + dz * 28f))
            spawnBurst(ox, oy, oz, 2, 1f, 0.80f, 0.42f, 2.2f)
            sound.playEnemyShot()
          }
        }
        is IncomingRoomEvent.PlayerEliminated -> {
          if (ev.targetUserId == multiplayerLocalUserId) {
            eliminatePlayer()
          } else {
            val rp = remotePlayers.firstOrNull { it.userId == ev.targetUserId }
            if (rp != null) {
              rp.alive = false
              rp.deaths++
              rp.hitFlashTimer = 0.25f
              spawnBurst(rp.x, rp.bodyCenterY, rp.z, 12, 1f, 0.58f, 0.22f, 4.4f)
            }
            if (ev.killerUserId == multiplayerLocalUserId) {
              enemiesDefeated++
              sound.playEnemyDown()
              showHint(if (ev.headshot) "HEADSHOT KO" else "ELIMINATED")
            }
          }
        }
        is IncomingRoomEvent.PlayerRespawned -> {
          if (ev.userId == multiplayerLocalUserId) {
            respawnPlayer()
            playerX = ev.move.x
            playerY = ev.move.y
            playerZ = ev.move.z
            yawDeg = ev.move.yawDeg
          } else {
            val rp = remotePlayers.firstOrNull { it.userId == ev.userId }
            if (rp != null) {
              rp.alive = true
              rp.applyMoveSnapshot(ev.move, snapImmediately = true)
            }
          }
        }
        is IncomingRoomEvent.MatchEnded -> {
          shootController.onCancel()
          adsActive = false
          clearEnemyProjectiles()
          phase = GamePhase.MATCH_ENDED
        }
      }
    }
  }

  private fun publishSnapshot(fps: Int) {
    val spreadBase = Math3D.lerp(PistolSpec.BASE_SPREAD_DEG, PistolSpec.ADS_SPREAD_DEG, adsBlend)
    val spreadPx = 6f + spreadBase * 8.5f + (if (isSprinting) 4f else 0f) + recoilKick * 11f
    val activeRemoteCount = remotePlayers.count { it.alive }
    val boss = enemies.firstOrNull { it.variant == EnemyVariant.BOSS_TITAN && it.alive }
    val mapDef = map.activeArenaMapId
    val activeTod = if (settings.timeOfDay == TimeOfDayPreset.AUTO) mapDef.defaultTimeOfDay else settings.timeOfDay
    val activeWeather = if (settings.weather == WeatherType.AUTO) mapDef.defaultWeather else settings.weather
    val accPct = if (shotsFired > 0) ((shotsHit.toFloat() / shotsFired) * 100f).toInt().coerceIn(0, 100) else 0
    val hw = map.halfW.coerceAtLeast(1f)
    val hl = map.halfL.coerceAtLeast(1f)
    val dots = if (activeExtremeMode?.hasMinimap == true || mode == GameMode.SHOOTER) {
      buildList {
        for (e in enemies) {
          if (!e.alive) continue
          val kind = when {
            e.variant == EnemyVariant.BOSS_TITAN -> 6
            e.teamId == 0 -> 0
            else -> 1
          }
          add(HudMinimapDot((e.x / hw).coerceIn(-1f, 1f), (e.z / hl).coerceIn(-1f, 1f), kind))
        }
        if (activeExtremeMode == ExtremeGameMode.DOMINATION) {
          for (z in map.captureZones) {
            val kind = when (z.ownerTeam) {
              0 -> 4
              1 -> 5
              else -> 3
            }
            add(HudMinimapDot((z.x / hw).coerceIn(-1f, 1f), (z.z / hl).coerceIn(-1f, 1f), kind))
          }
        }
      }
    } else emptyList()

    val zonesStr = if (activeExtremeMode == ExtremeGameMode.DOMINATION) {
      map.captureZones.joinToString("  ") { z ->
        val tag = when (z.ownerTeam) {
          0 -> "B"
          1 -> "R"
          else -> "-"
        }
        "${z.label}:$tag"
      }
    } else ""

    snapshot =
      HudSnapshot(
        mode = mode,
        phase = phase,
        difficulty = settings.difficulty,
        magAmmo = magAmmo,
        reserveAmmo = reserveAmmo,
        reloading = reloadTimer > 0f,
        reloadProgress = getReloadProgress(),
        isAds = adsActive,
        adsBlend = adsBlend,
        isSprinting = isSprinting,
        isSliding = isSliding,
        isGrounded = isGrounded,
        spreadPx = spreadPx,
        hitMarkerAlpha = hitMarkerAlpha,
        hitMarkerHeadshot = hitMarkerHeadshot,
        damageFlashAlpha = damageFlashAlpha,
        isTargeted = isTargeted,
        threatAngleDeg = threatAngleDeg,
        enemiesDefeated = enemiesDefeated,
        activeEnemyCount = when (mode) {
          GameMode.SHOOTER -> enemies.count { it.alive && it.teamId == 1 }
          GameMode.MULTIPLAYER -> activeRemoteCount
          GameMode.PARKOUR -> 0
        },
        playerRespawnRemainingSec = playerRespawnTimer.coerceAtLeast(0f),
        playerRespawnDurationSec = PLAYER_RESPAWN_DELAY_SEC,
        spawnProtectionActive = spawnProtectionTimer > 0f,
        targetsHit = targetsHit,
        targetsTotal = map.targets.size,
        checkpointIndex = activeCheckpointIndex,
        checkpointTotal = (parkourMap.checkpoints.size - 1).coerceAtLeast(1),
        courseSection = courseSection,
        courseTimeSec = courseTimeSec,
        courseTimerStarted = courseTimerStarted,
        bestCourseTimeSec = settings.bestParkourTimeSec,
        isNewBestTime = isNewBestTime,
        playerY = playerY,
        fps = fps,
        statusHint = statusHint,
        playerHp = playerHp,
        playerMaxHp = playerMaxHp,
        activeMissionId = activeMission?.id,
        missionGoalKills = activeMission?.targetKills ?: 0,
        missionGoalTargets = activeMission?.targetPlates ?: 0,
        missionTimeSec = missionTimeSec,
        activeCourseId = activeCourseId,
        extremeModeId = activeExtremeMode?.id,
        activeMapId = mapDef.name,
        activeWeaponName = activeWeapon.labelEn,
        weaponTierIndex = weaponTierIndex,
        weaponTierTotal = if (activeExtremeMode == ExtremeGameMode.GUN_GAME || activeExtremeMode == ExtremeGameMode.TRAINING_RANGE) WeaponArchetype.gunGameLadder.size else 1,
        matchTimeRemainingSec = matchTimeRemainingSec,
        teamBlueScore = teamBlueScore,
        teamRedScore = teamRedScore,
        scoreLimit = scoreLimit,
        waveNumber = waveNumber,
        waveTotal = waveTotal,
        bossHp = boss?.hp ?: 0,
        bossMaxHp = boss?.maxHp ?: 0,
        bossStage = boss?.bossStage ?: 0,
        accuracyPct = accPct,
        shotsFired = shotsFired,
        shotsHit = shotsHit,
        zonesSummary = zonesStr,
        playerYawDeg = yawDeg,
        playerMinimapX = (playerX / hw).coerceIn(-1f, 1f),
        playerMinimapZ = (playerZ / hl).coerceIn(-1f, 1f),
        minimapDots = dots,
        activeWeather = activeWeather,
        activeTimeOfDay = activeTod,
        isAimLocked = isAimLocked,
      )
  }

  private fun checkMissionVictory() {
    val m = activeMission ?: return
    if (phase != GamePhase.PLAYING) return
    if (enemiesDefeated >= m.targetKills && targetsHit >= m.targetPlates) {
      shootController.onCancel()
      adsActive = false
      clearEnemyProjectiles()
      sound.playVictory()
      phase = GamePhase.MISSION_COMPLETE
      onMissionComplete?.invoke(m.id, missionTimeSec, enemiesDefeated, targetsHit)
      publishSnapshot(60)
    }
  }

  companion object {
    const val PLAYER_RESPAWN_DELAY_SEC = 2.0f
    const val SPAWN_PROTECTION_SEC = 1.0f
    const val AIM_ACQUIRE_HIP_DEG = 8.5f
    const val AIM_ACQUIRE_ADS_DEG = 10.5f
    const val AIM_HOLD_HIP_DEG = 15.5f
    const val AIM_HOLD_ADS_DEG = 18.5f
    const val AIM_BREAK_SWIPE_DEG = 3.2f
    const val AIM_LOCK_MAX_RANGE = 75f
  }
}
