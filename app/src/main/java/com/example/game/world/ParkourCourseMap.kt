package com.example.game.world

import com.example.game.engine.AABB
import com.example.game.engine.MeshBuilder
import com.example.game.engine.RampSurface
import com.example.game.engine.TexId
import com.example.game.engine.Vec3
import com.example.game.modes.MovingPlatform

data class ParkourCheckpoint(
  val index: Int,
  val label: String,
  val section: String,
  val x: Float,
  val y: Float,
  val z: Float,
  val respawnYawDeg: Float,
  val halfSizeX: Float = 2.6f,
  val halfSizeZ: Float = 2.6f,
  val isFinish: Boolean = false,
  var reached: Boolean = false,
)

/**
 * Completely separate, combat-free 3D Parkour Obstacle Course (Skyline Run).
 * Features:
 * - True void drops (falling below the floating course cleanly respawns at latest checkpoint!)
 * - Section 1 — BEGINNER: launch pad, warm-up speed ramp, stepped blocks, Slide Tunnel #1 -> CP1
 * - Section 2 — INTERMEDIATE: narrow balance beam, jump gaps, dual split routes
 *   (LEFT: fast ramp + hopping blocks  |  RIGHT: low-clearance Slide Tunnel #2 + wall hop) -> CP2
 * - Section 3 — ADVANCED: elevated climb tower, narrow passage, double-gap rooftop chain,
 *   Slide Tunnel #3 speed dash -> ramp launch -> CP3 & glowing FINISH deck!
 *
 * ZERO enemies, ZERO weapons, ZERO combat, ZERO ammo/health pickups.
 */
class ParkourCourseMap : WorldMap {
  override val colliders = ArrayList<AABB>(120)
  override val ramps = ArrayList<RampSurface>(12)
  override val batches = ArrayList<TexturedBatch>(10)
  val checkpoints = ArrayList<ParkourCheckpoint>(6)
  val movingPlatforms = ArrayList<MovingPlatform>(6)

  var courseId: String = "default"
    private set
  var activeBuiltInCourseId: String = "canyon_containers"
    private set
  var spawnYawDeg: Float = 0f
    private set
  @Volatile private var remoteBundle: com.example.game.content.RemoteMapBundleDto? = null
  private var includeGroundZero: Boolean = false

  override var halfW = 34f
    private set
  override var halfL = 48f
    private set
  override var playerSpawn = Vec3(0f, 0.0f, 38f)
    private set
  override var hasVoidFall: Boolean = true
    private set
  override var voidFallY: Float = -3.8f
    private set

  private val builders = HashMap<TexId, MeshBuilder>()
  private fun b(tex: TexId): MeshBuilder = builders.getOrPut(tex) { MeshBuilder() }

  fun selectBuiltInCourse(id: String) {
    remoteBundle = null
    activeBuiltInCourseId = when (id) {
      "dune_sprint", "watchtower_run", "canyon_containers" -> id
      else -> "canyon_containers"
    }
    courseId = activeBuiltInCourseId
    when (activeBuiltInCourseId) {
      "dune_sprint" -> {
        halfW = 28f; halfL = 44f
        playerSpawn = Vec3(0f, 0.0f, 34f); spawnYawDeg = 0f
      }
      "watchtower_run" -> {
        halfW = 32f; halfL = 44f
        playerSpawn = Vec3(0f, 0.0f, 34f); spawnYawDeg = 0f
      }
      else -> {
        halfW = 34f; halfL = 48f
        playerSpawn = Vec3(0f, 0.0f, 38f); spawnYawDeg = 0f
      }
    }
    hasVoidFall = true
    voidFallY = -3.8f
    includeGroundZero = false
    populateMovingPlatforms()
    buildCollisionOnly()
  }

  fun populateMovingPlatforms(enableExtreme: Boolean = true) {
    movingPlatforms.clear()
    if (!enableExtreme) return
    movingPlatforms.add(MovingPlatform(0, -3.5f, 1.35f, 18f, 2.1f, 0.25f, 2.1f, ampX = 3.2f, ampY = 0f, ampZ = 0f, speed = 1.4f, phase = 0f))
    movingPlatforms.add(MovingPlatform(1, 3.5f, 2.15f, 6f, 2.0f, 0.25f, 2.0f, ampX = 3.6f, ampY = 0.55f, ampZ = 0f, speed = 1.65f, phase = 1.5f))
    movingPlatforms.add(MovingPlatform(2, 0f, 2.65f, -10f, 2.2f, 0.25f, 2.2f, ampX = 0f, ampY = 0.9f, ampZ = 2.8f, speed = 1.35f, phase = 0.7f))
  }

  fun setRemoteBundle(bundle: com.example.game.content.RemoteMapBundleDto?) {
    if (bundle == null || bundle.mode != "parkour") {
      remoteBundle = null
      courseId = "default"
      halfW = 34f
      halfL = 48f
      playerSpawn = Vec3(0f, 0.0f, 38f)
      spawnYawDeg = 0f
      hasVoidFall = true
      voidFallY = -3.8f
      includeGroundZero = false
    } else {
      remoteBundle = bundle
      courseId = bundle.mapKey
      halfW = bundle.halfW
      halfL = bundle.halfL
      playerSpawn = Vec3(bundle.playerSpawn.x, bundle.playerSpawn.y, bundle.playerSpawn.z)
      spawnYawDeg = bundle.playerSpawn.yawDeg
      hasVoidFall = bundle.hasVoidFall
      voidFallY = bundle.voidFallY
      includeGroundZero = bundle.includeGroundZero
    }
    buildCollisionOnly()
  }

  fun buildCollisionOnly() {
    colliders.clear()
    ramps.clear()
    checkpoints.clear()
    builders.clear()
    buildCourseGeometry()
    builders.clear()
  }

  override fun buildGeometry() {
    colliders.clear()
    ramps.clear()
    checkpoints.clear()
    builders.clear()
    buildCourseGeometry()

    batches.forEach { it.mesh.release() }
    batches.clear()
    val materialParams = mapOf(
      TexId.ARENA_FLOOR to (0.12f to 18f),
      TexId.WALL_CONCRETE to (0.08f to 14f),
      TexId.ROOF_DECK to (0.14f to 20f),
      TexId.ACCENT_ORANGE to (0.28f to 32f),
      TexId.HAZARD_SLIDE to (0.18f to 22f),
      TexId.STEEL_DARK to (0.45f to 52f),
      TexId.WHITE to (0.20f to 26f),
      TexId.DESERT_SAND to (0.04f to 8f),
      TexId.ROCK_MESA to (0.06f to 10f),
      TexId.CONTAINER_RUST to (0.28f to 32f),
      TexId.CONTAINER_OLIVE to (0.26f to 30f),
      TexId.WOOD_CRATE to (0.08f to 12f),
      TexId.CANVAS_TENT to (0.04f to 8f),
      TexId.FOLIAGE_DRY to (0.04f to 8f),
    )
    for ((tex, mb) in builders) {
      if (!mb.isEmpty()) {
        val (spec, shin) = materialParams[tex] ?: (0.10f to 16f)
        batches.add(TexturedBatch(tex, mb.build(), spec, shin))
      }
    }
    builders.clear()
  }

  override fun release() {
    batches.forEach { it.mesh.release() }
    batches.clear()
  }

  override fun sampleFloorHeight(px: Float, pz: Float, currentY: Float): Float {
    var best = WorldCollision.sampleFloorHeight(px, pz, currentY, ramps, colliders, allowGroundZero = includeGroundZero)
    for (mp in movingPlatforms) {
      val topY = mp.y + mp.halfH
      if (px >= mp.x - mp.halfW && px <= mp.x + mp.halfW &&
        pz >= mp.z - mp.halfL && pz <= mp.z + mp.halfL &&
        topY <= currentY + 1.05f && topY > best
      ) {
        best = topY
      }
    }
    return best
  }

  override fun hasLowCeiling(px: Float, py: Float, pz: Float, radius: Float): Boolean =
    WorldCollision.hasLowCeiling(px, py, pz, radius, colliders)

  override fun raycastWorld(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    maxDist: Float,
  ): Float = WorldCollision.raycastWorld(ox, oy, oz, dx, dy, dz, maxDist, colliders, includeGroundPlane = includeGroundZero)

  private fun solidBox(
    tex: TexId,
    minX: Float, minY: Float, minZ: Float,
    maxX: Float, maxY: Float, maxZ: Float,
    uvScale: Float = 0.35f,
    r: Float = 1f, g: Float = 1f, bc: Float = 1f,
  ) {
    b(tex).addBox(minX, minY, minZ, maxX, maxY, maxZ, uvScale, r, g, bc, 1f, false)
    colliders.add(AABB(minX, minY, minZ, maxX, maxY, maxZ, blocksBullets = true, blocksPlayer = true))
  }

  private fun addOrangeEdge(minX: Float, y: Float, minZ: Float, maxX: Float, maxZ: Float) {
    b(TexId.ACCENT_ORANGE).addBox(minX, y - 0.09f, minZ, maxX, y + 0.02f, maxZ, 0.45f, 1f, 1f, 1f, 1f, true)
  }

  private fun buildSlideGate(minX: Float, maxX: Float, baseY: Float, minZ: Float, maxZ: Float, clearance: Float = 1.42f) {
    val postW = 0.55f
    val topY = baseY + 2.85f
    // Side walls
    solidBox(TexId.STEEL_DARK, minX, baseY, minZ, minX + postW, topY, maxZ, 0.4f)
    solidBox(TexId.STEEL_DARK, maxX - postW, baseY, minZ, maxX, topY, maxZ, 0.4f)
    // Low overhead hazard beam (blocks standing head, clear for sliding!)
    solidBox(TexId.HAZARD_SLIDE, minX, baseY + clearance, minZ, maxX, topY, maxZ, 0.45f)
    // Orange runway cue
    b(TexId.ACCENT_ORANGE).addGroundPlane(minX + postW, minZ - 0.8f, maxX - postW, maxZ + 0.8f, baseY + 0.025f, 0.35f)
  }

  private fun buildRemoteCourse(bundle: com.example.game.content.RemoteMapBundleDto) {
    for (gp in bundle.groundPlanes) {
      val tex = runCatching { TexId.valueOf(gp.texId) }.getOrDefault(TexId.ARENA_FLOOR)
      b(tex).addGroundPlane(gp.minX, gp.minZ, gp.maxX, gp.maxZ, gp.y, gp.uvScale.coerceIn(0.05f, 2f))
    }
    for (bx in bundle.boxes) {
      val tex = runCatching { TexId.valueOf(bx.texId) }.getOrDefault(TexId.ROOF_DECK)
      val r = bx.tint.getOrElse(0) { 1f }.coerceIn(0.1f, 1f)
      val g = bx.tint.getOrElse(1) { 1f }.coerceIn(0.1f, 1f)
      val bl = bx.tint.getOrElse(2) { 1f }.coerceIn(0.1f, 1f)
      b(tex).addBox(bx.minX, bx.minY, bx.minZ, bx.maxX, bx.maxY, bx.maxZ, bx.uvScale.coerceIn(0.05f, 2f), r, g, bl, 1f, false)
      if (!bx.decorative && (bx.blocksPlayer || bx.blocksBullets)) {
        colliders.add(AABB(bx.minX, bx.minY, bx.minZ, bx.maxX, bx.maxY, bx.maxZ, blocksBullets = bx.blocksBullets, blocksPlayer = bx.blocksPlayer))
      }
    }
    for (rp in bundle.ramps) {
      val tex = runCatching { TexId.valueOf(rp.texId) }.getOrDefault(TexId.ACCENT_ORANGE)
      val ramp = RampSurface(rp.minX, rp.maxX, rp.minZ, rp.maxZ, rp.startY, rp.endY, rp.axis)
      ramps.add(ramp)
      b(tex).addRamp(ramp, rp.uvScale.coerceIn(0.05f, 2f))
    }
    bundle.checkpoints.sortedBy { it.index }.forEachIndexed { idx, cp ->
      checkpoints.add(
        ParkourCheckpoint(
          index = cp.index.takeIf { it >= 0 } ?: idx,
          label = cp.label,
          section = cp.section,
          x = cp.x,
          y = cp.y,
          z = cp.z,
          respawnYawDeg = cp.respawnYawDeg,
          halfSizeX = cp.halfSizeX.coerceIn(1.2f, 8f),
          halfSizeZ = cp.halfSizeZ.coerceIn(1.2f, 8f),
          isFinish = cp.isFinish,
        ),
      )
    }
  }

  private fun buildCourseGeometry() {
    val rb = remoteBundle
    if (rb != null) {
      buildRemoteCourse(rb)
      return
    }
    when (activeBuiltInCourseId) {
      "dune_sprint" -> {
        buildDuneSprintCourse()
        return
      }
      "watchtower_run" -> {
        buildWatchtowerCourse()
        return
      }
    }
    // =========================================================================
    // SECTION 1 — BEGINNER (Z: 42 -> 14, elevation 0.0 -> 2.4m)
    // Flowing warm-up: start deck -> ramp -> easy jump -> Slide Tunnel #1 -> CP1
    // =========================================================================
    // Launch deck
    solidBox(TexId.ROOF_DECK, -4.5f, -0.8f, 33.5f, 4.5f, 0.0f, 42.0f, 0.28f)
    addOrangeEdge(-4.5f, 0.0f, 33.5f, 4.5f, 34.1f)
    // Subtle starting arch framing the course sightline
    b(TexId.STEEL_DARK).addBox(-4.5f, 0f, 39.2f, -3.9f, 3.8f, 39.8f, 0.4f)
    b(TexId.STEEL_DARK).addBox(3.9f, 0f, 39.2f, 4.5f, 3.8f, 39.8f, 0.4f)
    b(TexId.ACCENT_ORANGE).addBox(-4.5f, 3.4f, 39.2f, 4.5f, 3.9f, 39.8f, 0.4f)

    // Warm-up ramp (Z: 33.5 -> 27.5, Y: 0.0 -> 1.8m)
    val startRamp = RampSurface(-3.0f, 3.0f, 27.5f, 33.5f, 0.0f, 1.8f, "Z-")
    ramps.add(startRamp)
    b(TexId.ACCENT_ORANGE).addRamp(startRamp, 0.34f)
    // Solid support skirt under ramp
    solidBox(TexId.WALL_CONCRETE, -3.0f, -0.8f, 27.5f, 3.0f, 1.8f, 28.0f, 0.4f)

    // Wide Beginner Deck A (Y = 1.8m, Z: 21.5 -> 27.5)
    solidBox(TexId.ROOF_DECK, -3.8f, -0.8f, 21.5f, 3.8f, 1.8f, 27.5f, 0.30f)
    addOrangeEdge(-3.8f, 1.8f, 21.5f, 3.8f, 22.0f)

    // Easy jump gap (2.6m) -> Slide Tunnel #1 Runway (Y = 1.8m, Z: 12.2 -> 18.9)
    solidBox(TexId.ROOF_DECK, -3.8f, -0.8f, 12.2f, 3.8f, 1.8f, 18.9f, 0.30f)
    addOrangeEdge(-3.8f, 1.8f, 18.4f, 3.8f, 18.9f)
    buildSlideGate(minX = -3.4f, maxX = 3.4f, baseY = 1.8f, minZ = 14.0f, maxZ = 17.2f, clearance = 1.42f)

    // Checkpoint 1 Platform (Y = 2.0m, Z: 5.8 -> 11.4)
    solidBox(TexId.ROOF_DECK, -4.6f, -0.8f, 5.8f, 4.6f, 2.0f, 11.4f, 0.28f)
    addOrangeEdge(-4.6f, 2.0f, 5.8f, 4.6f, 6.4f)
    checkpoints.add(ParkourCheckpoint(0, "CP 1", "BEGINNER", 0f, 2.0f, 8.6f, respawnYawDeg = 0f))

    // =========================================================================
    // SECTION 2 — INTERMEDIATE (Z: 5.8 -> -17.0, SPLIT ROUTES!)
    // Choice:
    //   LEFT ROUTE: Speed blocks + narrow balance passage (fast & high!)
    //   RIGHT ROUTE: Elevated ramp + Slide Tunnel #2 + crisp hop
    // Both converge at Checkpoint 2!
    // =========================================================================
    // Center Split Lead-in narrow bridge (width 2.0m — precision running!)
    solidBox(TexId.STEEL_DARK, -1.0f, 0.4f, -0.6f, 1.0f, 2.0f, 5.8f, 0.35f)
    addOrangeEdge(-1.0f, 2.0f, -0.6f, 1.0f, -0.1f)

    // ---- LEFT INTERMEDIATE ROUTE: Stepped Rhythm Jumps (X: -8..-3) ----
    solidBox(TexId.ROOF_DECK, -7.8f, 0.4f, -2.5f, -3.2f, 2.4f, 1.2f, 0.35f)
    addOrangeEdge(-7.8f, 2.4f, -2.5f, -3.2f, -2.0f)
    // Gap 2.9m
    solidBox(TexId.ROOF_DECK, -10.5f, 0.8f, -8.8f, -5.8f, 3.0f, -5.4f, 0.35f)
    addOrangeEdge(-10.5f, 3.0f, -8.8f, -5.8f, -8.3f)
    // Narrow passage wall corridor leading to CP2
    solidBox(TexId.ROOF_DECK, -9.8f, 1.2f, -15.6f, -5.6f, 3.4f, -11.4f, 0.35f)
    solidBox(TexId.WALL_CONCRETE, -9.8f, 3.4f, -15.6f, -9.1f, 5.6f, -11.4f, 0.45f)
    solidBox(TexId.WALL_CONCRETE, -6.3f, 3.4f, -15.6f, -5.6f, 5.6f, -11.4f, 0.45f)

    // ---- RIGHT INTERMEDIATE ROUTE: Ramp + Slide Tunnel #2 (X: +3..+11) ----
    solidBox(TexId.ROOF_DECK, 3.2f, 0.4f, -2.5f, 8.2f, 2.2f, 1.6f, 0.35f)
    val eastMidRamp = RampSurface(4.2f, 7.2f, -7.5f, -2.5f, 2.2f, 3.4f, "Z-")
    ramps.add(eastMidRamp)
    b(TexId.ACCENT_ORANGE).addRamp(eastMidRamp, 0.35f)
    solidBox(TexId.ROOF_DECK, 3.2f, 1.2f, -15.6f, 9.8f, 3.4f, -7.5f, 0.32f)
    buildSlideGate(minX = 3.8f, maxX = 9.2f, baseY = 3.4f, minZ = -13.2f, maxZ = -10.0f, clearance = 1.42f)

    // Checkpoint 2 Platform — Both Intermediate Routes Rejoin (Y = 3.6m)
    solidBox(TexId.ROOF_DECK, -4.6f, 1.2f, -21.8f, 4.6f, 3.6f, -16.4f, 0.28f)
    addOrangeEdge(-4.6f, 3.6f, -21.8f, 4.6f, -21.2f)
    checkpoints.add(ParkourCheckpoint(1, "CP 2", "INTERMEDIATE", 0f, 3.6f, -19.0f, respawnYawDeg = 0f))

    // =========================================================================
    // SECTION 3 — ADVANCED (Z: -21.8 -> -42.0 & loop East -> high FINISH tower!)
    // Double jump gaps -> vertical stepped climb -> narrow skybridge ->
    // high-speed Slide Tunnel #3 -> Final Ramp Launch -> FINISH!
    // =========================================================================
    // Advanced Jump Block 1 (3.1m gap, +0.6m up)
    solidBox(TexId.WALL_CONCRETE, -2.4f, 1.6f, -28.0f, 2.4f, 4.2f, -24.9f, 0.38f)
    addOrangeEdge(-2.4f, 4.2f, -28.0f, 2.4f, -27.5f)

    // Advanced Jump Block 2 (3.3m gap, +0.8m up)
    solidBox(TexId.WALL_CONCRETE, -1.8f, 2.2f, -34.2f, 1.8f, 5.0f, -31.3f, 0.38f)
    addOrangeEdge(-1.8f, 5.0f, -34.2f, 1.8f, -33.7f)

    // Checkpoint 3 — High Vista Corner Platform (Y = 5.4m, turns East!)
    solidBox(TexId.ROOF_DECK, 4.2f, 2.6f, -38.8f, 11.4f, 5.4f, -32.2f, 0.30f)
    addOrangeEdge(10.8f, 5.4f, -38.8f, 11.4f, -32.2f)
    checkpoints.add(ParkourCheckpoint(2, "CP 3", "ADVANCED", 7.8f, 5.4f, -35.5f, respawnYawDeg = -90f))

    // Narrow high skybridge heading East (+X: 11.4 -> 18.8, width 1.6m!)
    solidBox(TexId.STEEL_DARK, 11.4f, 4.1f, -36.3f, 18.8f, 5.4f, -34.7f, 0.35f)
    // Dramatic gap hurdle block mid-bridge (jump over!)
    solidBox(TexId.HAZARD_SLIDE, 14.5f, 5.4f, -36.3f, 15.6f, 6.25f, -34.7f, 0.45f)

    // East High Slide & Sprint Deck (turning South toward grand finale!)
    solidBox(TexId.ROOF_DECK, 18.8f, 2.6f, -38.2f, 26.2f, 5.4f, -26.2f, 0.28f)
    buildSlideGate(minX = 19.6f, maxX = 25.4f, baseY = 5.4f, minZ = -32.2f, maxZ = -29.0f, clearance = 1.42f)

    // Checkpoint 4 — Final Launch Deck (Y = 5.4m)
    solidBox(TexId.ROOF_DECK, 19.0f, 2.6f, -23.6f, 26.0f, 5.4f, -18.0f, 0.28f)
    addOrangeEdge(19.0f, 5.4f, -18.6f, 26.0f, -18.0f)
    checkpoints.add(ParkourCheckpoint(3, "CP 4", "FINALE", 22.5f, 5.4f, -20.8f, respawnYawDeg = 180f))

    // Final ascending speed ramp -> elevated jump gap -> FINISH PLATFORM!
    val finalRamp = RampSurface(20.2f, 24.8f, -18.0f, -11.8f, 5.4f, 7.2f, "Z+")
    ramps.add(finalRamp)
    b(TexId.ACCENT_ORANGE).addRamp(finalRamp, 0.35f)
    solidBox(TexId.WALL_CONCRETE, 20.2f, 2.6f, -12.3f, 24.8f, 7.2f, -11.8f, 0.4f)

    // Crisp 3.4m finale leap to glowing FINISH Deck (Y = 7.4m, Z: -8.4 -> 0.5)
    solidBox(TexId.ROOF_DECK, 17.8f, 3.8f, -8.4f, 27.2f, 7.4f, 0.5f, 0.28f)
    addOrangeEdge(17.8f, 7.4f, -8.4f, 27.2f, -7.8f)
    addOrangeEdge(17.8f, 7.4f, -0.1f, 27.2f, 0.5f)
    // Finish arch portal framing the triumph line!
    b(TexId.STEEL_DARK).addBox(18.6f, 7.4f, -4.6f, 19.3f, 11.4f, -3.9f, 0.4f)
    b(TexId.STEEL_DARK).addBox(25.7f, 7.4f, -4.6f, 26.4f, 11.4f, -3.9f, 0.4f)
    b(TexId.ACCENT_ORANGE).addBox(18.6f, 10.9f, -4.6f, 26.4f, 11.5f, -3.9f, 0.4f)
    b(TexId.WHITE).addGroundPlane(19.2f, -4.9f, 25.8f, -3.5f, 7.43f, 0.5f)

    checkpoints.add(
      ParkourCheckpoint(
        index = 4,
        label = "FINISH",
        section = "COMPLETE",
        x = 22.5f,
        y = 7.4f,
        z = -4.2f,
        respawnYawDeg = 180f,
        halfSizeX = 3.8f,
        halfSizeZ = 2.8f,
        isFinish = true,
      )
    )

    // Desert canyon mesas & floating container pylons framing the course vista
    WorldPropsBuilder.addSavannaMesaRing(::b, innerRadius = 64f, baseY = -28f, count = 12)
    WorldPropsBuilder.addWatchtower(::b, cx = -20f, baseY = -14f, cz = -24f, deckY = 18f, deckSize = 4.6f)
    WorldPropsBuilder.addShippingContainer(::b, null, -14.5f, -4f, 16f, 3.2f, 2.8f, 7.6f, TexId.CONTAINER_RUST)
    WorldPropsBuilder.addShippingContainer(::b, null, 31f, 4f, -14f, 3.2f, 2.8f, 7.6f, TexId.CONTAINER_OLIVE)
  }

  /**
   * Course 2 — DUNE SPRINT (Easy / Fast): wide ramps, smooth rhythm jumps & slide gates.
   */
  private fun buildDuneSprintCourse() {
    // Start deck
    solidBox(TexId.ROOF_DECK, -4.5f, -0.8f, 29.0f, 4.5f, 0.0f, 38.0f, 0.28f)
    addOrangeEdge(-4.5f, 0.0f, 29.0f, 4.5f, 29.6f)
    // Wide warm-up ramp up to 2.0m
    val r1 = RampSurface(-3.5f, 3.5f, 22.0f, 29.0f, 0.0f, 2.0f, "Z-")
    ramps.add(r1); b(TexId.ACCENT_ORANGE).addRamp(r1, 0.34f)
    solidBox(TexId.CONTAINER_OLIVE, -4.5f, -0.8f, 14.5f, 4.5f, 2.0f, 22.0f, 0.30f)
    addOrangeEdge(-4.5f, 2.0f, 14.5f, 4.5f, 15.1f)
    checkpoints.add(ParkourCheckpoint(0, "CP 1", "BEGINNER", 0f, 2.0f, 18.0f, 0f))

    // Wide easy hop to slide runway
    solidBox(TexId.ROOF_DECK, -4.2f, -0.8f, 1.5f, 4.2f, 2.0f, 12.2f, 0.30f)
    buildSlideGate(minX = -3.8f, maxX = 3.8f, baseY = 2.0f, minZ = 5.5f, maxZ = 8.6f, clearance = 1.44f)
    checkpoints.add(ParkourCheckpoint(1, "CP 2", "INTERMEDIATE", 0f, 2.0f, 3.2f, 0f))

    // Twin wide speed stepping containers
    solidBox(TexId.CONTAINER_RUST, -4.0f, -0.4f, -8.5f, 4.0f, 2.6f, -1.0f, 0.30f)
    addOrangeEdge(-4.0f, 2.6f, -8.5f, 4.0f, -7.9f)
    val r2 = RampSurface(-3.2f, 3.2f, -15.5f, -8.5f, 2.6f, 4.4f, "Z-")
    ramps.add(r2); b(TexId.ACCENT_ORANGE).addRamp(r2, 0.34f)
    solidBox(TexId.ROOF_DECK, -4.6f, 0.4f, -21.5f, 4.6f, 4.4f, -15.5f, 0.28f)
    checkpoints.add(ParkourCheckpoint(2, "CP 3", "FINALE", 0f, 4.4f, -18.5f, 0f))

    // Grand finale dash deck & finish arch
    solidBox(TexId.ROOF_DECK, -5.2f, 0.8f, -34.0f, 5.2f, 4.6f, -24.0f, 0.28f)
    addOrangeEdge(-5.2f, 4.6f, -34.0f, 5.2f, -33.4f)
    b(TexId.STEEL_DARK).addBox(-4.2f, 4.6f, -30.5f, -3.6f, 8.6f, -29.9f, 0.4f)
    b(TexId.STEEL_DARK).addBox(3.6f, 4.6f, -30.5f, 4.2f, 8.6f, -29.9f, 0.4f)
    b(TexId.ACCENT_ORANGE).addBox(-4.2f, 8.2f, -30.5f, 4.2f, 8.8f, -29.9f, 0.4f)
    b(TexId.WHITE).addGroundPlane(-3.4f, -31.2f, 3.4f, -29.2f, 4.63f, 0.5f)
    checkpoints.add(ParkourCheckpoint(3, "FINISH", "COMPLETE", 0f, 4.6f, -30.2f, 0f, 3.8f, 2.8f, isFinish = true))

    WorldPropsBuilder.addSavannaMesaRing(::b, innerRadius = 60f, baseY = -24f, count = 12)
    WorldPropsBuilder.addAcaciaTree(::b, -18f, -10f, 12f, height = 10f, canopyRadius = 5f)
    WorldPropsBuilder.addAcaciaTree(::b, 19f, -10f, -10f, height = 11f, canopyRadius = 5.4f)
  }

  /**
   * Course 3 — WATCHTOWER ASCENT (Hard): spiraling high-elevation precision jumps up to a savanna lookout.
   */
  private fun buildWatchtowerCourse() {
    solidBox(TexId.ROOF_DECK, -4.0f, -0.8f, 29.0f, 4.0f, 0.0f, 38.0f, 0.28f)
    addOrangeEdge(-4.0f, 0.0f, 29.0f, 4.0f, 29.5f)
    // First climb ramp + container hop
    val r1 = RampSurface(-2.6f, 2.6f, 21.5f, 29.0f, 0.0f, 2.2f, "Z-")
    ramps.add(r1); b(TexId.ACCENT_ORANGE).addRamp(r1, 0.34f)
    solidBox(TexId.CONTAINER_RUST, -3.2f, -0.4f, 14.2f, 3.2f, 2.2f, 21.5f, 0.30f)
    checkpoints.add(ParkourCheckpoint(0, "CP 1", "BEGINNER", 0f, 2.2f, 16.5f, 0f))

    // East precision offset climb
    solidBox(TexId.CONTAINER_OLIVE, 5.2f, 0.2f, 8.2f, 11.4f, 3.4f, 13.8f, 0.32f)
    addOrangeEdge(5.2f, 3.4f, 8.2f, 11.4f, 8.8f)
    solidBox(TexId.ROOF_DECK, 4.8f, 1.0f, -1.5f, 11.8f, 4.4f, 5.5f, 0.30f)
    buildSlideGate(minX = 5.4f, maxX = 11.2f, baseY = 4.4f, minZ = 0.8f, maxZ = 3.8f, clearance = 1.40f)
    checkpoints.add(ParkourCheckpoint(1, "CP 2", "INTERMEDIATE", 8.3f, 4.4f, -0.2f, 0f))

    // Narrow steel beam turning West across canyon gap
    solidBox(TexId.STEEL_DARK, -4.5f, 3.4f, -5.2f, 8.5f, 4.8f, -3.4f, 0.35f)
    solidBox(TexId.HAZARD_SLIDE, 1.0f, 4.8f, -5.2f, 2.2f, 5.65f, -3.4f, 0.45f)
    solidBox(TexId.ROOF_DECK, -11.5f, 2.0f, -8.8f, -4.5f, 5.8f, -1.8f, 0.30f)
    checkpoints.add(ParkourCheckpoint(2, "CP 3", "ADVANCED", -8.0f, 5.8f, -5.3f, 0f))

    // High vertical stepped climb north
    solidBox(TexId.CONTAINER_RUST, -11.0f, 3.0f, -16.8f, -5.0f, 6.8f, -11.5f, 0.32f)
    val r2 = RampSurface(-10.0f, -6.0f, -23.5f, -16.8f, 6.8f, 8.8f, "Z-")
    ramps.add(r2); b(TexId.ACCENT_ORANGE).addRamp(r2, 0.34f)
    solidBox(TexId.ROOF_DECK, -11.5f, 4.5f, -29.5f, -4.5f, 8.8f, -23.5f, 0.28f)
    checkpoints.add(ParkourCheckpoint(3, "CP 4", "FINALE", -8.0f, 8.8f, -26.5f, -90f))

    // Summit Watchtower Finish Deck (Y = 10.2m!)
    solidBox(TexId.WOOD_CRATE, -1.4f, 6.2f, -30.5f, 8.8f, 10.2f, -22.5f, 0.30f)
    addOrangeEdge(-1.4f, 10.2f, -30.5f, -0.8f, -22.5f)
    b(TexId.CANVAS_TENT).addBox(-1.6f, 13.8f, -30.7f, 9.0f, 14.2f, -22.3f, 0.25f)
    b(TexId.WOOD_CRATE).addBox(-1.2f, 10.2f, -30.3f, -0.8f, 13.8f, -29.9f, 0.4f)
    b(TexId.WOOD_CRATE).addBox(8.2f, 10.2f, -30.3f, 8.6f, 13.8f, -29.9f, 0.4f)
    b(TexId.WOOD_CRATE).addBox(-1.2f, 10.2f, -23.1f, -0.8f, 13.8f, -22.7f, 0.4f)
    b(TexId.WOOD_CRATE).addBox(8.2f, 10.2f, -23.1f, 8.6f, 13.8f, -22.7f, 0.4f)
    b(TexId.WHITE).addGroundPlane(1.2f, -28.8f, 6.2f, -24.2f, 10.23f, 0.5f)
    checkpoints.add(ParkourCheckpoint(4, "FINISH", "COMPLETE", 3.7f, 10.2f, -26.5f, -90f, 3.6f, 3.2f, isFinish = true))

    WorldPropsBuilder.addSavannaMesaRing(::b, innerRadius = 64f, baseY = -26f, count = 14)
  }
}
