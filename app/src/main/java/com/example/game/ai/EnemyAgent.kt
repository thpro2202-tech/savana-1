package com.example.game.ai

import com.example.game.engine.Math3D
import com.example.game.engine.Vec3
import com.example.game.model.CharacterAnimState
import com.example.game.model.EnemyDifficulty
import com.example.game.modes.EnemyVariant
import com.example.game.world.ParkourArenaMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Lightweight emitted shot descriptor consumed by GameSimulation to spawn a visible projectile. */
data class EnemyShotEvent(
  val enemyId: Int,
  val originX: Float,
  val originY: Float,
  val originZ: Float,
  val dirX: Float,
  val dirY: Float,
  val dirZ: Float,
  val speed: Float,
)

/** Distinct movement archetype per enemy so characters move with varied FPS personalities. */
enum class EnemyMovementStyle {
  FLANKER,
  RUSHER,
  OVERWATCH,
  ACROBAT,
}

/**
 * Parkour-based enemy AI agent navigating the real ParkourArenaMap geometry via ParkourNavGraph.
 * Supports:
 * - Real gravity/floor/ramp/wall collision physics
 * - Ballistic platform-to-platform jumping & obstacle vaulting
 * - Low-clearance tunnel sliding (underneath 1.42m hazard beams)
 * - Landing detection & animation
 * - Missed-jump & stuck-wall recovery with automatic rerouting
 * - Difficulty-scaled LOS detection, reaction delay, burst shooting, accuracy spread & cooldowns
 * - Immediate ceasefire whenever line of sight to the player is broken
 */
class EnemyAgent(
  val id: Int,
  private val navGraph: ParkourNavGraph,
  private val spawnNodeId: Int,
  val accentColor: Triple<Float, Float, Float>,
  private val rng: Random = Random(100 + id * 31),
) {
  val movementStyle: EnemyMovementStyle = EnemyMovementStyle.entries[id % EnemyMovementStyle.entries.size]

  var x = navGraph.nodes[spawnNodeId].x
  var y = navGraph.nodes[spawnNodeId].y
  var z = navGraph.nodes[spawnNodeId].z
  var velX = 0f
  var velY = 0f
  var velZ = 0f
  var yawDeg = 0f
  var yawVelocityDeg = 0f
  var leanRollDeg = 0f
  var strafeFactor = 0f

  var isGrounded = true
  var isSliding = false
  var animState = CharacterAnimState.IDLE
  var animPhase = 0f

  // Smooth procedural animation blend weights (0..1) for natural transitions
  var runBlend = 0f
  var jumpBlend = 0f
  var landBlend = 0f
  var slideBlend = 0f
  var shootBlend = 0f
  var upperTwistDeg = 0f

  // Combat & feedback state
  var alive = true
  var respawnTimer = 0f
  var hitFlashTimer = 0f
  var shootAnimTimer = 0f
  var muzzleFlashTimer = 0f
  var hasLosToPlayer = false
  var isTargetingPlayer = false
  var teamId: Int = 1 // 0 = Ally (Blue), 1 = Enemy (Red)
  var variant: EnemyVariant = EnemyVariant.STANDARD
  var maxHp: Int = 100
  var hp: Int = 100
  var autoRespawn: Boolean = true
  var bossStage: Int = 1
  var scaleMult: Float = 1f

  fun configureUnit(
    teamId: Int = 1,
    variant: EnemyVariant = EnemyVariant.STANDARD,
    maxHp: Int = 100,
    autoRespawn: Boolean = true,
  ) {
    this.teamId = teamId
    this.variant = variant
    this.maxHp = maxHp.coerceAtLeast(1)
    this.hp = this.maxHp
    this.autoRespawn = autoRespawn
    this.bossStage = 1
    this.scaleMult = when (variant) {
      EnemyVariant.BOSS_TITAN -> 1.75f
      EnemyVariant.ZOMBIE_BRUTE -> 1.32f
      EnemyVariant.ZOMBIE_RUNNER -> 0.94f
      else -> 1.0f
    }
  }

  // Navigation state
  private val path = ArrayList<NavEdge>(16)
  private val recentGoalNodes = IntArray(3) { -1 }
  private var recentGoalCursor = 0
  private var currentEdge: NavEdge? = null
  private var currentNodeId = spawnNodeId
  private var edgeElapsed = 0f
  private var jumpLaunched = false
  private var jumpTargetVx = 0f
  private var jumpTargetVz = 0f
  private var landTimer = 0f
  private var replanTimer = id * 0.15f
  private var losTimer = id * 0.03f
  private var repositionTimer = 2.0f + id * 0.7f
  private var stuckTimer = 0f
  private var lastProgressX = x
  private var lastProgressZ = z
  private var recoveryCount = 0
  private var routeSeed = id * 13 + 7

  // Dynamic combat strafing & evasive hop state
  private var strafeDir = if (id % 2 == 0) 1f else -1f
  private var strafeFlipTimer = 1.0f + (id % 3) * 0.45f
  private var dodgeCooldownTimer = 2.0f + (id % 3) * 0.8f

  // Shooting state machine
  private var reactionTimer = 0f
  private var cooldownTimer = 0.6f + id * 0.25f
  private var burstRemaining = 0
  private var burstIntervalTimer = 0f
  private val tmpShotDir = Vec3()

  // Exposed telemetry for unit testing & verification
  var totalJumpsPerformed = 0
    private set
  var totalSlidesPerformed = 0
    private set
  var totalShotsFired = 0
    private set
  var totalRecoveries = 0
    private set
  var totalLandings = 0
    private set
  var totalStrafeFlips = 0
    private set
  var totalDodgeHops = 0
    private set

  val headCenterY get() = y + (if (isSliding) 0.96f else 1.56f)
  val headRadius = 0.25f
  val bodyCenterY get() = y + (if (isSliding) 0.56f else 0.88f)
  val bodyRadius = 0.42f

  private val gravity = 19.8f
  private val playerRadius = 0.36f

  fun resetAtSpawn(difficulty: EnemyDifficulty, overrideNodeId: Int = spawnNodeId) {
    val node = navGraph.nodes[overrideNodeId]
    x = node.x; y = node.y; z = node.z
    velX = 0f; velY = 0f; velZ = 0f
    yawVelocityDeg = 0f
    leanRollDeg = 0f
    strafeFactor = 0f
    runBlend = 0f
    jumpBlend = 0f
    landBlend = 0f
    slideBlend = 0f
    shootBlend = 0f
    upperTwistDeg = 0f
    isGrounded = true
    isSliding = false
    currentNodeId = overrideNodeId
    currentEdge = null
    path.clear()
    jumpLaunched = false
    edgeElapsed = 0f
    landTimer = 0f
    stuckTimer = 0f
    lastProgressX = x; lastProgressZ = z
    strafeDir = if ((id + overrideNodeId) % 2 == 0) 1f else -1f
    strafeFlipTimer = 0.9f + rng.nextFloat() * 0.9f
    dodgeCooldownTimer = 1.6f + rng.nextFloat() * 1.4f
    alive = true
    hp = maxHp
    bossStage = 1
    respawnTimer = 0f
    hitFlashTimer = 0f
    shootAnimTimer = 0f
    muzzleFlashTimer = 0f
    hasLosToPlayer = false
    isTargetingPlayer = false
    reactionTimer = 0f
    burstRemaining = 0
    burstIntervalTimer = 0f
    cooldownTimer = difficulty.shotCooldownSec * 0.45f
    replanTimer = id * 0.12f
    repositionTimer = styleRepositionHold(difficulty, inCombat = true)
    animState = CharacterAnimState.IDLE
  }

  fun syncDifficulty(difficulty: EnemyDifficulty) {
    if (cooldownTimer > difficulty.shotCooldownSec) {
      cooldownTimer = difficulty.shotCooldownSec
    }
  }

  /**
   * Advances AI thinking, parkour navigation, physics, landing/recovery, and shooting.
   * Returns an [EnemyShotEvent] when firing this tick, or null otherwise.
   */
  fun update(
    dt: Float,
    map: ParkourArenaMap,
    difficulty: EnemyDifficulty,
    combatEnabled: Boolean,
    playerX: Float,
    playerY: Float,
    playerZ: Float,
    reactionMult: Float = 1f,
    spreadMult: Float = 1f,
  ): EnemyShotEvent? {
    if (hitFlashTimer > 0f) hitFlashTimer = (hitFlashTimer - dt).coerceAtLeast(0f)
    if (shootAnimTimer > 0f) shootAnimTimer = (shootAnimTimer - dt).coerceAtLeast(0f)
    if (muzzleFlashTimer > 0f) muzzleFlashTimer = (muzzleFlashTimer - dt).coerceAtLeast(0f)
    if (landTimer > 0f) landTimer = (landTimer - dt).coerceAtLeast(0f)

    if (!alive) {
      hasLosToPlayer = false
      isTargetingPlayer = false
      burstRemaining = 0
      if (autoRespawn) {
        respawnTimer -= dt
        if (respawnTimer <= 0f) {
          val nodeId = pickRespawnNode(playerX, playerZ)
          resetAtSpawn(difficulty, nodeId)
        }
      }
      return null
    }

    // 1. Throttled LOS check against actual arena geometry
    var shotEvent: EnemyShotEvent? = null
    if (!combatEnabled) {
      hasLosToPlayer = false
      isTargetingPlayer = false
      burstRemaining = 0
      reactionTimer = 0f
    } else {
      losTimer -= dt
      if (losTimer <= 0f) {
        losTimer = 0.11f
        hasLosToPlayer = checkLineOfSight(map, difficulty.detectRange, playerX, playerY, playerZ)
      }
      shotEvent = updateCombat(dt, difficulty, playerX, playerY, playerZ, reactionMult, spreadMult)
    }

    // 2. Parkour navigation planning & repositioning (never camp in one place)
    replanTimer -= dt
    repositionTimer -= dt
    if ((currentEdge == null && path.isEmpty()) || (repositionTimer <= 0f && isGrounded && !isSliding)) {
      if (replanTimer <= 0f || currentEdge == null) {
        planNextRoute(difficulty, combatEnabled, playerX, playerY, playerZ)
        replanTimer = difficulty.replanIntervalSec
        repositionTimer = styleRepositionHold(difficulty, combatEnabled)
      }
    }

    // 3. Dynamic combat strafing timer & evasive dodge hop while in sight of player
    strafeFlipTimer -= dt
    dodgeCooldownTimer = (dodgeCooldownTimer - dt).coerceAtLeast(0f)
    if (strafeFlipTimer <= 0f) {
      strafeDir = -strafeDir
      totalStrafeFlips++
      val baseFlip = when (difficulty) {
        EnemyDifficulty.EASY -> 1.85f
        EnemyDifficulty.NORMAL -> 1.15f
        EnemyDifficulty.HARD -> 0.72f
      }
      val styleScale = when (movementStyle) {
        EnemyMovementStyle.FLANKER -> 0.85f
        EnemyMovementStyle.RUSHER -> 1.05f
        EnemyMovementStyle.OVERWATCH -> 1.25f
        EnemyMovementStyle.ACROBAT -> 0.78f
      }
      strafeFlipTimer = baseFlip * styleScale + rng.nextFloat() * 0.65f
    }

    // 4. Execute current parkour edge (RUN / JUMP / SLIDE / DROP) + smooth strafing & physics
    stepParkourPhysics(dt, map, difficulty, combatEnabled, playerX, playerZ)

    // 5. Natural clamped turning (no instant snapping) & upper-body aiming twist
    val moveSpd = sqrt(velX * velX + velZ * velZ)
    val desiredYaw = when {
      combatEnabled && hasLosToPlayer -> {
        val dx = playerX - x
        val dz = playerZ - z
        atan2(-dx, -dz) * (180f / PI.toFloat())
      }
      moveSpd > 0.35f -> atan2(-velX, -velZ) * (180f / PI.toFloat())
      else -> yawDeg
    }
    var yawDiff = desiredYaw - yawDeg
    while (yawDiff > 180f) yawDiff -= 360f
    while (yawDiff < -180f) yawDiff += 360f

    val maxTurnRateDegPerSec = when (difficulty) {
      EnemyDifficulty.EASY -> if (hasLosToPlayer) 260f else 210f
      EnemyDifficulty.NORMAL -> if (hasLosToPlayer) 390f else 300f
      EnemyDifficulty.HARD -> if (hasLosToPlayer) 540f else 400f
    }
    val smoothTurn = yawDiff * (if (hasLosToPlayer) 10.5f else 8.0f)
    val targetYawVel = smoothTurn.coerceIn(-maxTurnRateDegPerSec, maxTurnRateDegPerSec)
    yawVelocityDeg = Math3D.lerp(yawVelocityDeg, targetYawVel, Math3D.smoothFactor(16f, dt))
    val maxStep = abs(yawDiff)
    val stepYaw = (yawVelocityDeg * dt).coerceIn(-maxStep, maxStep)
    yawDeg += stepYaw

    // Subtle upper-torso twist toward movement direction when shooting across a flank
    val moveYaw = if (moveSpd > 0.6f) atan2(-velX, -velZ) * (180f / PI.toFloat()) else yawDeg
    var twistErr = yawDeg - moveYaw
    while (twistErr > 180f) twistErr -= 360f
    while (twistErr < -180f) twistErr += 360f
    val targetTwist = if (combatEnabled && hasLosToPlayer) {
      Math3D.clamp(twistErr * 0.35f, -22f, 22f)
    } else {
      0f
    }
    upperTwistDeg = Math3D.lerp(upperTwistDeg, targetTwist, Math3D.smoothFactor(10f, dt))

    // Compute local lateral strafe velocity (-1..1) and athletic lean/bank angle
    val yr = yawDeg * Math3D.DEG_TO_RAD
    val rightX = cos(yr)
    val rightZ = -sin(yr)
    val lateralVel = velX * rightX + velZ * rightZ
    val targetStrafe = Math3D.clamp(lateralVel / difficulty.moveSpeed.coerceAtLeast(1f), -1f, 1f)
    strafeFactor = Math3D.lerp(strafeFactor, targetStrafe, Math3D.smoothFactor(11f, dt))
    val targetLean = Math3D.clamp(-strafeFactor * 9.5f - (yawVelocityDeg / 500f) * 7.5f, -15f, 15f)
    leanRollDeg = Math3D.lerp(leanRollDeg, targetLean, Math3D.smoothFactor(10f, dt))

    // 6. Update procedural animation state & smooth blend weights
    animState = when {
      isSliding -> CharacterAnimState.SLIDE
      !isGrounded -> CharacterAnimState.JUMP
      landTimer > 0f -> CharacterAnimState.LAND
      shootAnimTimer > 0f -> CharacterAnimState.SHOOT
      moveSpd > 0.45f -> CharacterAnimState.RUN
      else -> CharacterAnimState.IDLE
    }
    val blendF = Math3D.smoothFactor(13f, dt)
    val speedNorm = (moveSpd / difficulty.moveSpeed.coerceAtLeast(1f)).coerceIn(0f, 1.2f)
    runBlend = Math3D.lerp(runBlend, if (isGrounded && !isSliding && moveSpd > 0.35f) speedNorm else 0f, blendF)
    jumpBlend = Math3D.lerp(jumpBlend, if (!isGrounded && !isSliding) 1f else 0f, blendF)
    landBlend = Math3D.lerp(landBlend, if (isGrounded && landTimer > 0f) 1f else 0f, Math3D.smoothFactor(18f, dt))
    slideBlend = Math3D.lerp(slideBlend, if (isSliding) 1f else 0f, blendF)
    shootBlend = Math3D.lerp(shootBlend, if (shootAnimTimer > 0f) 1f else 0f, Math3D.smoothFactor(18f, dt))

    animPhase += dt * when {
      isSliding -> 4.2f
      !isGrounded -> 3.4f
      landTimer > 0f -> 6.4f
      moveSpd > 0.4f -> 8.6f + speedNorm * 4.2f
      shootAnimTimer > 0f -> 7.2f
      else -> 2.4f
    }

    return shotEvent
  }

  private fun styleRepositionHold(difficulty: EnemyDifficulty, inCombat: Boolean): Float {
    val baseHold = if (inCombat) (2.5f - difficulty.aggression * 1.35f) else 3.0f
    val styleMult = when (movementStyle) {
      EnemyMovementStyle.FLANKER -> 0.85f
      EnemyMovementStyle.RUSHER -> 0.78f
      EnemyMovementStyle.OVERWATCH -> 1.22f
      EnemyMovementStyle.ACROBAT -> 0.72f
    }
    return (baseHold * styleMult + rng.nextFloat() * 0.95f).coerceAtLeast(0.65f)
  }

  private fun updateCombat(
    dt: Float,
    difficulty: EnemyDifficulty,
    playerX: Float,
    playerY: Float,
    playerZ: Float,
    reactionMult: Float = 1f,
    spreadMult: Float = 1f,
  ): EnemyShotEvent? {
    if (cooldownTimer > 0f) cooldownTimer = (cooldownTimer - dt).coerceAtLeast(0f)

    if (!hasLosToPlayer) {
      // STRICT: Immediately stop shooting when visual contact is lost
      burstRemaining = 0
      burstIntervalTimer = 0f
      isTargetingPlayer = false
      reactionTimer = (reactionTimer - dt * 2.2f).coerceAtLeast(0f)
      return null
    }

    isTargetingPlayer = true
    reactionTimer += dt

    if (burstRemaining > 0) {
      burstIntervalTimer -= dt
      if (burstIntervalTimer <= 0f) {
        burstRemaining--
        burstIntervalTimer = difficulty.burstIntervalSec
        if (burstRemaining == 0) {
          cooldownTimer = difficulty.shotCooldownSec
        }
        return fireShotAt(difficulty, playerX, playerY, playerZ, spreadMult)
      }
      return null
    }

    if (reactionTimer >= difficulty.reactionTimeSec * reactionMult && cooldownTimer <= 0f) {
      burstRemaining = (difficulty.burstShots - 1).coerceAtLeast(0)
      burstIntervalTimer = difficulty.burstIntervalSec
      if (burstRemaining == 0) {
        cooldownTimer = difficulty.shotCooldownSec
      }
      return fireShotAt(difficulty, playerX, playerY, playerZ, spreadMult)
    }

    return null
  }

  private fun fireShotAt(
    difficulty: EnemyDifficulty,
    playerX: Float,
    playerY: Float,
    playerZ: Float,
    spreadMult: Float = 1f,
  ): EnemyShotEvent {
    val ox = x
    val oy = y + (if (isSliding) 0.88f else 1.32f)
    val oz = z
    val tx = playerX
    val ty = playerY + 1.24f
    val tz = playerZ
    val dx = tx - ox
    val dy = ty - oy
    val dz = tz - oz
    val baseYaw = atan2(-dx, -dz) * (180f / PI.toFloat())
    val horiz = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
    val basePitch = atan2(dy, horiz) * (180f / PI.toFloat())

    val effectiveSpread = difficulty.spreadDeg * spreadMult
    val yawSpread = (rng.nextFloat() * 2f - 1f) * effectiveSpread
    val pitchSpread = (rng.nextFloat() * 2f - 1f) * effectiveSpread * 0.72f
    Math3D.forwardFromYawPitch(baseYaw + yawSpread, basePitch + pitchSpread, tmpShotDir)

    shootAnimTimer = 0.24f
    muzzleFlashTimer = 0.08f
    totalShotsFired++

    return EnemyShotEvent(
      enemyId = id,
      originX = ox + tmpShotDir.x * 0.48f,
      originY = oy + tmpShotDir.y * 0.48f,
      originZ = oz + tmpShotDir.z * 0.48f,
      dirX = tmpShotDir.x,
      dirY = tmpShotDir.y,
      dirZ = tmpShotDir.z,
      speed = difficulty.projectileSpeed,
    )
  }

  private fun checkLineOfSight(
    map: ParkourArenaMap,
    maxRange: Float,
    playerX: Float,
    playerY: Float,
    playerZ: Float,
  ): Boolean {
    val ox = x
    val oy = y + (if (isSliding) 0.90f else 1.48f)
    val oz = z
    val tx = playerX
    val ty = playerY + 1.32f
    val tz = playerZ
    val dx = tx - ox; val dy = ty - oy; val dz = tz - oz
    val dist = sqrt(dx * dx + dy * dy + dz * dz)
    if (dist > maxRange || dist < 0.25f) return false
    val inv = 1f / dist
    val hitDist = map.raycastWorld(ox, oy, oz, dx * inv, dy * inv, dz * inv, dist)
    return hitDist >= dist - 0.55f
  }

  private fun planNextRoute(
    difficulty: EnemyDifficulty,
    combatEnabled: Boolean,
    playerX: Float,
    playerY: Float,
    playerZ: Float,
  ) {
    val startId = navGraph.findNearestNode(x, y, z)
    currentNodeId = startId
    routeSeed++

    val preferElevated = movementStyle == EnemyMovementStyle.OVERWATCH ||
      (movementStyle == EnemyMovementStyle.ACROBAT && routeSeed % 2 == 0) ||
      (id % 2 == 0)
    val goalId = if (combatEnabled && (hasLosToPlayer || rng.nextFloat() < difficulty.aggression)) {
      val styleAgg = Math3D.clamp(
        difficulty.aggression + when (movementStyle) {
          EnemyMovementStyle.RUSHER -> 0.14f
          EnemyMovementStyle.OVERWATCH -> -0.14f
          EnemyMovementStyle.FLANKER -> 0.05f
          EnemyMovementStyle.ACROBAT -> 0.08f
        },
        0.15f,
        0.95f,
      )
      navGraph.pickFlankNode(startId, playerX, playerY, playerZ, styleAgg, routeSeed, recentGoalNodes)
    } else {
      navGraph.pickPatrolNode(startId, preferredElevated = preferElevated, seed = routeSeed, avoidNodes = recentGoalNodes)
    }

    val ok = navGraph.findPath(startId, goalId, path)
    if (ok && path.isNotEmpty()) {
      recentGoalNodes[recentGoalCursor] = goalId
      recentGoalCursor = (recentGoalCursor + 1) % recentGoalNodes.size
      currentEdge = path.removeAt(0)
      edgeElapsed = 0f
      jumpLaunched = false
    } else {
      currentEdge = null
    }
  }

  private fun stepParkourPhysics(
    dt: Float,
    map: ParkourArenaMap,
    difficulty: EnemyDifficulty,
    combatEnabled: Boolean,
    playerX: Float,
    playerZ: Float,
  ) {
    var edge = currentEdge
    if (edge == null && path.isNotEmpty()) {
      edge = path.removeAt(0)
      currentEdge = edge
      edgeElapsed = 0f
      jumpLaunched = false
    }

    val accelRate = when (difficulty) {
      EnemyDifficulty.EASY -> 8.2f
      EnemyDifficulty.NORMAL -> 11.5f
      EnemyDifficulty.HARD -> 14.5f
    }
    val decelRate = 10.5f

    // Compute lateral strafe vector perpendicular to line toward player when engaged
    var strafeVx = 0f
    var strafeVz = 0f
    val activeStrafe = combatEnabled && hasLosToPlayer && isGrounded && !isSliding &&
      (edge == null || edge.move == NavMoveType.RUN)
    if (activeStrafe) {
      val pdx = playerX - x
      val pdz = playerZ - z
      val plen = sqrt(pdx * pdx + pdz * pdz)
      if (plen > 2.0f) {
        val rx = -pdz / plen
        val rz = pdx / plen
        val diffStrafe = when (difficulty) {
          EnemyDifficulty.EASY -> 0.24f
          EnemyDifficulty.NORMAL -> 0.44f
          EnemyDifficulty.HARD -> 0.64f
        }
        val styleStrafe = when (movementStyle) {
          EnemyMovementStyle.FLANKER -> 1.15f
          EnemyMovementStyle.OVERWATCH -> 1.20f
          EnemyMovementStyle.RUSHER -> 0.85f
          EnemyMovementStyle.ACROBAT -> 1.10f
        }
        val sMag = difficulty.moveSpeed * diffStrafe * styleStrafe * strafeDir
        strafeVx = rx * sMag
        strafeVz = rz * sMag

        // Occasional evasive dodge hop while strafing in combat (NORMAL / HARD mainly)
        val dodgeChance = when (difficulty) {
          EnemyDifficulty.EASY -> 0.0f
          EnemyDifficulty.NORMAL -> if (movementStyle == EnemyMovementStyle.ACROBAT) 0.35f else 0.16f
          EnemyDifficulty.HARD -> if (movementStyle == EnemyMovementStyle.ACROBAT) 0.58f else 0.34f
        }
        if (dodgeCooldownTimer <= 0f && shootAnimTimer <= 0f && dodgeChance > 0f && rng.nextFloat() < dodgeChance * dt * 2.5f) {
          velY = difficulty.jumpSpeed * 0.72f
          isGrounded = false
          dodgeCooldownTimer = (if (difficulty == EnemyDifficulty.HARD) 2.2f else 3.8f) + rng.nextFloat() * 1.4f
          totalDodgeHops++
          totalJumpsPerformed++
        }
      }
    }

    if (edge == null) {
      if (activeStrafe) {
        val f = Math3D.smoothFactor(accelRate, dt)
        velX = Math3D.lerp(velX, strafeVx, f)
        velZ = Math3D.lerp(velZ, strafeVz, f)
      } else {
        val f = Math3D.smoothFactor(decelRate, dt)
        velX = Math3D.lerp(velX, 0f, f)
        velZ = Math3D.lerp(velZ, 0f, f)
      }
      if (!map.hasLowCeiling(x, y, z)) isSliding = false
      val nx = Math3D.clamp(x + velX * dt, -map.halfW + 0.9f, map.halfW - 0.9f)
      if (!collides(map, nx, y, z, 1.66f)) x = nx else { velX = 0f; if (activeStrafe) strafeDir = -strafeDir }
      val nz = Math3D.clamp(z + velZ * dt, -map.halfL + 0.9f, map.halfL - 0.9f)
      if (!collides(map, x, y, nz, 1.66f)) z = nz else { velZ = 0f; if (activeStrafe) strafeDir = -strafeDir }
      integrateVerticalAndFloor(dt, map)
      return
    }

    edgeElapsed += dt
    val target = navGraph.nodes[edge.to]
    val dx = target.x - x
    val dz = target.z - z
    val dy = target.y - y
    val horizDist = sqrt(dx * dx + dz * dz)

    when (edge.move) {
      NavMoveType.RUN -> {
        isSliding = map.hasLowCeiling(x, y, z)
        val spd = difficulty.moveSpeed
        val inv = if (horizDist > 0.01f) 1f / horizDist else 0f
        var desVx = dx * inv * spd
        var desVz = dz * inv * spd
        // Blend tactical left-right strafe cleanly while moving & engaging in LOS
        if (activeStrafe && horizDist > 2.0f) {
          val blend = if (shootAnimTimer > 0f) 0.58f else 0.36f
          desVx = Math3D.lerp(desVx, desVx * 0.72f + strafeVx * 0.92f, blend)
          desVz = Math3D.lerp(desVz, desVz * 0.72f + strafeVz * 0.92f, blend)
          // Clamp combined speed so enemies don't exceed athletic pace
          val mag = sqrt(desVx * desVx + desVz * desVz)
          val maxRun = spd * 1.08f
          if (mag > maxRun) {
            desVx *= maxRun / mag
            desVz *= maxRun / mag
          }
        }
        val f = Math3D.smoothFactor(if (isGrounded) accelRate else 5.2f, dt)
        velX = Math3D.lerp(velX, desVx, f)
        velZ = Math3D.lerp(velZ, desVz, f)

        // Auto-hop cleanly if approaching a small lip while running
        if (isGrounded && dy > 0.85f && horizDist < 2.2f) {
          velY = maxOf(difficulty.jumpSpeed, sqrt(2f * gravity * (dy + 0.45f)))
          isGrounded = false
          totalJumpsPerformed++
        }

        if (horizDist < 0.75f && abs(dy) < 1.2f) {
          advanceEdge(edge.to)
        }
      }

      NavMoveType.SLIDE -> {
        isSliding = true
        if (!jumpLaunched) {
          jumpLaunched = true
          totalSlidesPerformed++
        }
        val slideSpd = difficulty.moveSpeed * 1.28f
        val inv = if (horizDist > 0.01f) 1f / horizDist else 0f
        val f = Math3D.smoothFactor(12f, dt)
        velX = Math3D.lerp(velX, dx * inv * slideSpd, f)
        velZ = Math3D.lerp(velZ, dz * inv * slideSpd, f)
        if (horizDist < 0.75f && !map.hasLowCeiling(x, y, z)) {
          isSliding = false
          advanceEdge(edge.to)
        }
      }

      NavMoveType.JUMP -> {
        isSliding = false
        if (!jumpLaunched) {
          if (isGrounded || edgeElapsed > 0.12f) {
            val apexExtra = maxOf(edge.jumpPeakExtraY, 0.58f)
            val peakY = maxOf(y, target.y) + apexExtra
            val vy = sqrt(2f * gravity * (peakY - y).coerceAtLeast(0.35f))
            val tUp = vy / gravity
            val tDown = sqrt(2f * gravity * (peakY - target.y).coerceAtLeast(0.15f)) / gravity
            val tTotal = (tUp + tDown).coerceIn(0.34f, 1.45f)
            jumpTargetVx = dx / tTotal
            jumpTargetVz = dz / tTotal
            velX = jumpTargetVx
            velZ = jumpTargetVz
            velY = vy
            isGrounded = false
            jumpLaunched = true
            totalJumpsPerformed++
          } else {
            val inv = if (horizDist > 0.01f) 1f / horizDist else 0f
            val f = Math3D.smoothFactor(accelRate, dt)
            velX = Math3D.lerp(velX, dx * inv * difficulty.moveSpeed, f)
            velZ = Math3D.lerp(velZ, dz * inv * difficulty.moveSpeed, f)
          }
        } else {
          // Gentle mid-air course correction toward ledge target
          val inv = if (horizDist > 0.01f) 1f / horizDist else 0f
          val airSpd = maxOf(difficulty.moveSpeed * 0.85f, sqrt(jumpTargetVx * jumpTargetVx + jumpTargetVz * jumpTargetVz))
          val desiredVx = dx * inv * airSpd
          val desiredVz = dz * inv * airSpd
          val f = Math3D.smoothFactor(4.8f, dt)
          velX = Math3D.lerp(velX, desiredVx, f)
          velZ = Math3D.lerp(velZ, desiredVz, f)
        }

        // Check landing on target platform or missed-jump recovery!
        if (jumpLaunched && edgeElapsed > 0.18f && isGrounded) {
          if (horizDist < 2.1f && abs(y - target.y) < 1.1f) {
            advanceEdge(edge.to)
          } else {
            recoverAndReplan()
          }
        }
      }

      NavMoveType.DROP -> {
        isSliding = false
        val spd = difficulty.moveSpeed * 0.92f
        val inv = if (horizDist > 0.01f) 1f / horizDist else 0f
        val f = Math3D.smoothFactor(accelRate * 0.85f, dt)
        velX = Math3D.lerp(velX, dx * inv * spd, f)
        velZ = Math3D.lerp(velZ, dz * inv * spd, f)
        if (horizDist < 1.15f && y <= target.y + 0.5f) {
          advanceEdge(edge.to)
        }
      }
    }

    // Move horizontally with real arena wall collision (while allowing slide tunnel passage)
    val headH = if (isSliding) 0.95f else 1.66f
    val ignoreLedgeWall = edge.move == NavMoveType.JUMP && jumpLaunched && y > target.y - 1.35f
    val nx = Math3D.clamp(x + velX * dt, -map.halfW + 0.9f, map.halfW - 0.9f)
    if (!collides(map, nx, y, z, headH) || (ignoreLedgeWall && velY > 0f)) {
      x = nx
    } else {
      velX = 0f
      if (activeStrafe) strafeDir = -strafeDir
    }
    val nz = Math3D.clamp(z + velZ * dt, -map.halfL + 0.9f, map.halfL - 0.9f)
    if (!collides(map, x, y, nz, headH) || (ignoreLedgeWall && velY > 0f)) {
      z = nz
    } else {
      velZ = 0f
      if (activeStrafe) strafeDir = -strafeDir
    }

    integrateVerticalAndFloor(dt, map)

    // Stuck & timeout recovery (prevents enemies ever pinning against walls or looping impossible jumps)
    val moved = sqrt((x - lastProgressX) * (x - lastProgressX) + (z - lastProgressZ) * (z - lastProgressZ))
    if (moved > 0.45f) {
      lastProgressX = x
      lastProgressZ = z
      stuckTimer = 0f
    } else {
      stuckTimer += dt
      if (stuckTimer > 0.72f || edgeElapsed > 3.2f) {
        recoverAndReplan()
      }
    }
  }

  private fun integrateVerticalAndFloor(dt: Float, map: ParkourArenaMap) {
    val prevGrounded = isGrounded
    velY -= gravity * dt
    y += velY * dt
    val floorY = map.sampleFloorHeight(x, z, y)
    if (y <= floorY) {
      if (!prevGrounded && velY < -3.2f) {
        landTimer = 0.22f
        totalLandings++
      }
      y = floorY
      velY = 0f
      isGrounded = true
    } else if (prevGrounded && velY <= 0.1f && y - floorY < 0.40f) {
      y = floorY
      velY = 0f
      isGrounded = true
    } else {
      isGrounded = false
    }
  }

  private fun advanceEdge(reachedNodeId: Int) {
    currentNodeId = reachedNodeId
    currentEdge = if (path.isNotEmpty()) path.removeAt(0) else null
    edgeElapsed = 0f
    jumpLaunched = false
    stuckTimer = 0f
  }

  private fun recoverAndReplan() {
    recoveryCount++
    totalRecoveries++
    stuckTimer = 0f
    edgeElapsed = 0f
    jumpLaunched = false
    isSliding = false
    path.clear()
    currentEdge = null
    // Snap search origin to closest reachable node matching current elevation
    currentNodeId = navGraph.findNearestNode(x, y, z)
    val nearest = navGraph.nodes[currentNodeId]
    // Tiny nudge away from wall contact toward walkable node center
    val dx = nearest.x - x
    val dz = nearest.z - z
    val d = sqrt(dx * dx + dz * dz)
    if (d > 0.15f && d < 3.5f) {
      x += (dx / d) * 0.25f
      z += (dz / d) * 0.25f
    }
    if (isGrounded && recoveryCount % 2 == 1) {
      velY = 4.6f
      isGrounded = false
    }
    replanTimer = 0f
  }

  private fun collides(map: ParkourArenaMap, px: Float, py: Float, pz: Float, headH: Float): Boolean {
    val footTol = py + 0.72f
    val headY = py + headH
    for (box in map.colliders) {
      if (!box.blocksPlayer) continue
      if (box.maxY <= footTol || box.minY >= headY) continue
      if (px + playerRadius > box.minX && px - playerRadius < box.maxX &&
        pz + playerRadius > box.minZ && pz - playerRadius < box.maxZ
      ) {
        return true
      }
    }
    return false
  }

  private fun pickRespawnNode(playerX: Float, playerZ: Float): Int {
    val candidates = navGraph.enemySpawnNodes
    var best = candidates[id % candidates.size]
    var bestDist = -1f
    for (nodeId in candidates) {
      val n = navGraph.nodes[nodeId]
      val d = sqrt((n.x - playerX) * (n.x - playerX) + (n.z - playerZ) * (n.z - playerZ))
      val jitter = rng.nextFloat() * 6f
      if (d + jitter > bestDist) {
        bestDist = d + jitter
        best = nodeId
      }
    }
    return best
  }

  /** One-shot elimination on any valid player hit (headshot or body shot). Returns true if newly eliminated. */
  fun eliminate(difficulty: EnemyDifficulty): Boolean {
    if (!alive) return false
    hitFlashTimer = 0.16f
    hp = 0
    alive = false
    respawnTimer = difficulty.respawnDelaySec
    hasLosToPlayer = false
    isTargetingPlayer = false
    burstRemaining = 0
    return true
  }

  /** Applies numeric damage (used by multi-stage Boss, Zombie Brutes, and Weapon Tiers). Returns true if defeated. */
  fun applyDamage(amount: Int, difficulty: EnemyDifficulty): Boolean {
    if (!alive) return false
    hitFlashTimer = 0.14f
    hp = (hp - amount.coerceAtLeast(1)).coerceAtLeast(0)
    if (variant == EnemyVariant.BOSS_TITAN && maxHp > 0) {
      val ratio = hp.toFloat() / maxHp.toFloat()
      bossStage = when {
        ratio <= 0.33f -> 3
        ratio <= 0.66f -> 2
        else -> 1
      }
    }
    if (hp <= 0) {
      return eliminate(difficulty)
    }
    return false
  }

  fun currentNode(): Int = currentNodeId

  fun forcePathTo(goalNodeId: Int): Boolean {
    val startId = navGraph.findNearestNode(x, y, z)
    currentNodeId = startId
    val ok = navGraph.findPath(startId, goalNodeId, path)
    if (ok && path.isNotEmpty()) {
      currentEdge = path.removeAt(0)
      edgeElapsed = 0f
      jumpLaunched = false
      replanTimer = 5f
      repositionTimer = 5f
      return true
    }
    return false
  }
}
