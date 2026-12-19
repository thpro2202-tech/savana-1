package com.example.game.world

import com.example.game.engine.AABB
import com.example.game.engine.MeshBuilder
import com.example.game.engine.RampSurface
import com.example.game.engine.TexId
import com.example.game.engine.Vec3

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

  override val halfW = 34f
  override val halfL = 48f
  override val playerSpawn = Vec3(0f, 0.0f, 38f)
  override val hasVoidFall: Boolean = true
  override val voidFallY: Float = -3.8f

  private val builders = HashMap<TexId, MeshBuilder>()
  private fun b(tex: TexId): MeshBuilder = builders.getOrPut(tex) { MeshBuilder() }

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

  override fun sampleFloorHeight(px: Float, pz: Float, currentY: Float): Float =
    WorldCollision.sampleFloorHeight(px, pz, currentY, ramps, colliders, allowGroundZero = false)

  override fun hasLowCeiling(px: Float, py: Float, pz: Float, radius: Float): Boolean =
    WorldCollision.hasLowCeiling(px, py, pz, radius, colliders)

  override fun raycastWorld(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    maxDist: Float,
  ): Float = WorldCollision.raycastWorld(ox, oy, oz, dx, dy, dz, maxDist, colliders, includeGroundPlane = false)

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

  private fun buildCourseGeometry() {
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

    // Distant floating skyline silhouettes purely for exhilarating height & parallax
    val wall = b(TexId.WALL_CONCRETE)
    val dark = b(TexId.STEEL_DARK)
    val orange = b(TexId.ACCENT_ORANGE)
    val towers = arrayOf(
      floatArrayOf(-38f, 26f, 14f, 28f, 14f),
      floatArrayOf(-34f, -12f, 16f, 36f, 16f),
      floatArrayOf(-24f, -48f, 18f, 30f, 16f),
      floatArrayOf(12f, -56f, 22f, 26f, 18f),
      floatArrayOf(46f, -36f, 14f, 40f, 16f),
      floatArrayOf(48f, 6f, 16f, 26f, 16f),
      floatArrayOf(38f, 34f, 18f, 24f, 14f),
    )
    for ((idx, t) in towers.withIndex()) {
      val cx = t[0]; val cz = t[1]; val w = t[2]; val h = t[3]; val d = t[4]
      val target = if (idx % 2 == 0) wall else dark
      target.addBox(cx - w * 0.5f, -26f, cz - d * 0.5f, cx + w * 0.5f, h - 14f, cz + d * 0.5f, 0.14f, 0.78f, 0.82f, 0.86f)
      if (idx % 2 == 0) {
        orange.addBox(cx - w * 0.5f, h - 15.2f, cz - d * 0.5f, cx + w * 0.5f, h - 14.3f, cz + d * 0.5f, 0.25f, 0.95f, 0.95f, 0.95f)
      }
    }
  }
}
