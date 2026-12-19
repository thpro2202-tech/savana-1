package com.example.game.world

import com.example.game.engine.AABB
import com.example.game.engine.Math3D
import com.example.game.engine.Mesh
import com.example.game.engine.MeshBuilder
import com.example.game.engine.RampSurface
import com.example.game.engine.TexId
import com.example.game.engine.Vec3

data class TexturedBatch(
  val texId: TexId,
  val mesh: Mesh,
  val specStrength: Float = 0.08f,
  val shininess: Float = 16f,
)

data class RangeTarget(
  val id: Int,
  val x: Float,
  val y: Float,
  val z: Float,
  val facingYawDeg: Float = 0f,
  var knockedDown: Boolean = false,
  var tiltAngle: Float = 0f,
  var resetTimer: Float = 0f,
)

data class AmmoPad(
  val x: Float,
  val y: Float,
  val z: Float,
  var active: Boolean = true,
  var respawnTimer: Float = 0f,
)

/**
 * ONE compact, thoughtfully engineered 3D Parkour Training Arena (58m x 54m).
 * Supports 3 flowing skill routes with:
 * - Elevated platforms & rooftops (2.2m, 4.2m, 6.2m)
 * - Speed ramps
 * - Climbable stepped blocks & auto-mantle ledges
 * - Concrete cover barriers & walls
 * - Jumping gaps
 * - 3 TRUE low-clearance sliding passages (1.42m ceiling — slide cleanly underneath!)
 * - 12 reactive precision shooting targets across sightlines & parkour lanes
 */
class ParkourArenaMap : WorldMap {
  override val colliders = ArrayList<AABB>(140)
  override val ramps = ArrayList<RampSurface>(10)
  override val batches = ArrayList<TexturedBatch>(12)
  val targets = ArrayList<RangeTarget>(16)
  val ammoPads = ArrayList<AmmoPad>(4)

  override val halfW = 29f
  override val halfL = 27f
  override val playerSpawn = Vec3(0f, 0f, 21f)

  private val builders = HashMap<TexId, MeshBuilder>()
  private fun b(tex: TexId): MeshBuilder = builders.getOrPut(tex) { MeshBuilder() }

  fun buildCollisionOnly() {
    colliders.clear()
    ramps.clear()
    targets.clear()
    ammoPads.clear()
    builders.clear()

    buildFloorAndPerimeter()
    buildCenterSlideAlley()        // Straight run + 2 low slide tunnels + concrete barriers
    buildWestRooftopRoute()        // Ramps, elevated rooftops, jumping gaps & high bridge
    buildEastClimbAndGallery()     // Climbable stepped tower, elevated target deck & tunnel #3
    buildSurroundingSkyline()      // Stylized architectural silhouettes outside arena fence
    populateTargetsAndPads()       // 12 precision shooting targets + 2 ammo pads
    builders.clear()
  }

  override fun buildGeometry() {
    colliders.clear()
    ramps.clear()
    targets.clear()
    ammoPads.clear()
    builders.clear()

    buildFloorAndPerimeter()
    buildCenterSlideAlley()        // Straight run + 2 low slide tunnels + concrete barriers
    buildWestRooftopRoute()        // Ramps, elevated rooftops, jumping gaps & high bridge
    buildEastClimbAndGallery()     // Climbable stepped tower, elevated target deck & tunnel #3
    buildSurroundingSkyline()      // Stylized architectural silhouettes outside arena fence
    populateTargetsAndPads()       // 12 precision shooting targets + 2 ammo pads

    batches.forEach { it.mesh.release() }
    batches.clear()
    val materialParams = mapOf(
      TexId.ARENA_FLOOR to (0.10f to 16f),
      TexId.WALL_CONCRETE to (0.08f to 14f),
      TexId.ROOF_DECK to (0.12f to 18f),
      TexId.ACCENT_ORANGE to (0.24f to 30f),
      TexId.HAZARD_SLIDE to (0.16f to 22f),
      TexId.STEEL_DARK to (0.45f to 52f),
      TexId.WHITE to (0.18f to 24f),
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

  /**
   * Computes walkable floor elevation beneath (px, pz) reachable from currentY.
   */
  override fun sampleFloorHeight(px: Float, pz: Float, currentY: Float): Float =
    WorldCollision.sampleFloorHeight(px, pz, currentY, ramps, colliders, allowGroundZero = true)

  /**
   * Returns true if a ceiling exists low enough to prevent standing up from a slide.
   */
  override fun hasLowCeiling(px: Float, py: Float, pz: Float, radius: Float): Boolean =
    WorldCollision.hasLowCeiling(px, py, pz, radius, colliders)

  private fun solidBox(
    tex: TexId,
    minX: Float, minY: Float, minZ: Float,
    maxX: Float, maxY: Float, maxZ: Float,
    uvScale: Float = 0.35f,
    r: Float = 1f, g: Float = 1f, bc: Float = 1f,
    skipBottom: Boolean = false,
  ) {
    b(tex).addBox(minX, minY, minZ, maxX, maxY, maxZ, uvScale, r, g, bc, 1f, skipBottom)
    colliders.add(AABB(minX, minY, minZ, maxX, maxY, maxZ, blocksBullets = true, blocksPlayer = true))
  }

  private fun addOrangeLedgeStrip(minX: Float, y: Float, minZ: Float, maxX: Float, maxZ: Float) {
    b(TexId.ACCENT_ORANGE).addBox(minX, y - 0.08f, minZ, maxX, y + 0.02f, maxZ, 0.5f, 1f, 1f, 1f, 1f, true)
  }

  private fun buildFloorAndPerimeter() {
    // Main arena floor
    b(TexId.ARENA_FLOOR).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, uvScale = 0.25f)

    // Subtle painted orange starting pad + center sprint guideline
    b(TexId.ACCENT_ORANGE).addGroundPlane(-2.8f, 18.2f, 2.8f, 23.6f, 0.02f, uvScale = 0.32f)
    b(TexId.ACCENT_ORANGE).addGroundPlane(-0.45f, -18f, 0.45f, 18.2f, 0.018f, uvScale = 0.3f)

    // Perimeter concrete retaining walls (clean low-clutter arena enclosure)
    val wt = 1.0f
    val wh = 4.6f
    solidBox(TexId.WALL_CONCRETE, -halfW - wt, 0f, -halfL - wt, halfW + wt, wh, -halfL, 0.28f)
    solidBox(TexId.WALL_CONCRETE, -halfW - wt, 0f, halfL, halfW + wt, wh, halfL + wt, 0.28f)
    solidBox(TexId.WALL_CONCRETE, -halfW - wt, 0f, -halfL, -halfW, wh, halfL, 0.28f)
    solidBox(TexId.WALL_CONCRETE, halfW, 0f, -halfL, halfW + wt, wh, halfL, 0.28f)

    // Dark steel top trim coping around perimeter walls
    b(TexId.STEEL_DARK).addBox(-halfW - wt, wh, -halfL - wt, halfW + wt, wh + 0.35f, -halfL + 0.1f, 0.4f)
    b(TexId.STEEL_DARK).addBox(-halfW - wt, wh, halfL - 0.1f, halfW + wt, wh + 0.35f, halfL + wt, 0.4f)
    b(TexId.STEEL_DARK).addBox(-halfW - wt, wh, -halfL, -halfW + 0.1f, wh + 0.35f, halfL, 0.4f)
    b(TexId.STEEL_DARK).addBox(halfW - 0.1f, wh, -halfL, halfW + wt, wh + 0.35f, halfL, 0.4f)
  }

  /**
   * ROUTE B — CENTER SLIDE ALLEY
   * Fast central corridor with concrete peek barriers, Slide Tunnel #1 & #2 (1.42m clearance!),
   * and an elevated central rooftop tower with dual speed ramps.
   */
  private fun buildCenterSlideAlley() {
    // Low concrete peek barriers near start for instant optic ADS practice
    solidBox(TexId.WALL_CONCRETE, -5.2f, 0f, 13.5f, -1.6f, 1.15f, 14.4f, 0.55f)
    solidBox(TexId.WALL_CONCRETE, 1.6f, 0f, 13.5f, 5.2f, 1.15f, 14.4f, 0.55f)
    addOrangeLedgeStrip(-5.2f, 1.15f, 13.5f, -1.6f, 14.4f)
    addOrangeLedgeStrip(1.6f, 1.15f, 13.5f, 5.2f, 14.4f)

    // ---- SLIDE TUNNEL #1 (Z: 4.5 .. 8.2, clearance Y = 1.42m) ----
    buildSlideTunnel(minX = -3.4f, maxX = 3.4f, minZ = 4.5f, maxZ = 8.2f, clearance = 1.42f, topY = 3.0f)

    // Concrete zigzag cover walls in mid courtyard
    solidBox(TexId.WALL_CONCRETE, -7.2f, 0f, -1.5f, -3.0f, 2.2f, -0.7f, 0.45f)
    solidBox(TexId.WALL_CONCRETE, 3.0f, 0f, -1.5f, 7.2f, 2.2f, -0.7f, 0.45f)
    solidBox(TexId.WALL_CONCRETE, -1.8f, 0f, -4.6f, 1.8f, 1.18f, -3.8f, 0.55f)

    // ---- SLIDE TUNNEL #2 (Z: -11.5 .. -8.2, clearance Y = 1.42m) ----
    buildSlideTunnel(minX = -3.8f, maxX = 3.8f, minZ = -11.5f, maxZ = -8.2f, clearance = 1.42f, topY = 2.9f)

    // Central Back Elevated Platform (North center: X -9..9, Z -24..-16, height 4.2m)
    solidBox(TexId.ROOF_DECK, -9.0f, 0f, -24.5f, 9.0f, 4.2f, -16.5f, 0.28f)
    addOrangeLedgeStrip(-9.0f, 4.2f, -16.9f, 9.0f, -16.5f)
    // Parapet waist-high cover on center rooftop
    solidBox(TexId.WALL_CONCRETE, -3.2f, 4.2f, -17.0f, 3.2f, 5.25f, -16.4f, 0.45f)

    // Smooth dual side ramps up to the central platform
    val rampL = RampSurface(minX = -15.5f, maxX = -9.0f, minZ = -21.5f, maxZ = -17.5f, startY = 0f, endY = 4.2f, axis = "X+")
    val rampR = RampSurface(minX = 9.0f, maxX = 15.5f, minZ = -21.5f, maxZ = -17.5f, startY = 0f, endY = 4.2f, axis = "X-")
    ramps.add(rampL); ramps.add(rampR)
    b(TexId.ACCENT_ORANGE).addRamp(rampL, 0.35f)
    b(TexId.ACCENT_ORANGE).addRamp(rampR, 0.35f)
  }

  /** Builds a true overhead hazard-striped sliding passage where standing is blocked and sliding zooms through! */
  private fun buildSlideTunnel(
    minX: Float, maxX: Float,
    minZ: Float, maxZ: Float,
    clearance: Float,
    topY: Float,
  ) {
    val postW = 0.55f
    // Side walls
    solidBox(TexId.STEEL_DARK, minX, 0f, minZ, minX + postW, topY, maxZ, 0.4f)
    solidBox(TexId.STEEL_DARK, maxX - postW, 0f, minZ, maxX, topY, maxZ, 0.4f)
    // Overhead beam (blocks standing player head, clear for sliding!)
    solidBox(TexId.HAZARD_SLIDE, minX, clearance, minZ, maxX, topY, maxZ, 0.45f)
    // Bright floor slide arrow runway strip
    b(TexId.ACCENT_ORANGE).addGroundPlane(minX + postW, minZ - 1.2f, maxX - postW, maxZ + 1.2f, 0.025f, 0.35f)
  }

  /**
   * ROUTE A — WEST ROOFTOP & JUMPING GAPS
   * Speed ramp -> Elevated Roof 1 (2.4m) -> 3.8m Jump Gap -> Rooftop 2 (4.2m) -> High Bridge (6.0m!)
   */
  private fun buildWestRooftopRoute() {
    // Entry speed ramp heading North (-Z)
    val entryRamp = RampSurface(minX = -22.5f, maxX = -17.5f, minZ = 11.5f, maxZ = 19.5f, startY = 0f, endY = 2.4f, axis = "Z-")
    ramps.add(entryRamp)
    b(TexId.ACCENT_ORANGE).addRamp(entryRamp, 0.36f)

    // Elevated Platform W1 (2.4m)
    solidBox(TexId.ROOF_DECK, -24.5f, 0f, 3.5f, -15.5f, 2.4f, 11.5f, 0.30f)
    addOrangeLedgeStrip(-24.5f, 2.4f, 3.5f, -15.5f, 4.0f)

    // Crisp JUMPING GAP #1 (Z: 3.5 -> -0.3 = 3.8m gap!) to Rooftop W2 (3.0m)
    solidBox(TexId.ROOF_DECK, -25.0f, 0f, -9.5f, -15.5f, 3.0f, -0.3f, 0.30f)
    addOrangeLedgeStrip(-25.0f, 3.0f, -0.8f, -15.5f, -0.3f)
    addOrangeLedgeStrip(-25.0f, 3.0f, -9.5f, -15.5f, -9.0f)
    // Concrete cover block on W2
    solidBox(TexId.WALL_CONCRETE, -16.8f, 3.0f, -6.4f, -15.8f, 4.1f, -2.8f, 0.5f)

    // Stepped climbable vault blocks along west wall up to High Sniper/Vista Rooftop W3 (6.0m)
    solidBox(TexId.STEEL_DARK, -26.5f, 0f, 1.5f, -23.5f, 1.3f, 3.3f, 0.45f)
    solidBox(TexId.WALL_CONCRETE, -26.2f, 0f, -13.2f, -21.8f, 4.2f, -9.8f, 0.35f)
    addOrangeLedgeStrip(-26.2f, 4.2f, -13.2f, -21.8f, -12.7f)

    // High West Rooftop Deck W3 (6.0m overlooking whole arena!)
    solidBox(TexId.ROOF_DECK, -26.5f, 0f, -24.5f, -17.5f, 6.0f, -16.0f, 0.28f)
    addOrangeLedgeStrip(-18.0f, 6.0f, -24.5f, -17.5f, -16.0f)

    // Narrow skybridge jumping gap between W3 (6.0m) and Central Platform (4.2m)
    val bridgeRamp = RampSurface(minX = -17.5f, maxX = -13.0f, minZ = -23.5f, maxZ = -21.2f, startY = 4.2f, endY = 6.0f, axis = "X-")
    ramps.add(bridgeRamp)
    b(TexId.STEEL_DARK).addRamp(bridgeRamp, 0.45f)

    // Drop-down concrete stepping barrier along south-west courtyard
    solidBox(TexId.WALL_CONCRETE, -12.8f, 0f, 9.5f, -8.8f, 1.4f, 11.2f, 0.5f)
    addOrangeLedgeStrip(-12.8f, 1.4f, 9.5f, -8.8f, 11.2f)
  }

  /**
   * ROUTE C — EAST CLIMB TOWER, SLIDE PASSAGE #3 & ELEVATED SHOOTING GALLERY
   */
  private fun buildEastClimbAndGallery() {
    // ---- SLIDE TUNNEL #3 (East approach X: 14.5..21.5, Z: 10.5..14.0) ----
    buildSlideTunnel(minX = 14.5f, maxX = 21.5f, minZ = 10.5f, maxZ = 14.0f, clearance = 1.42f, topY = 2.8f)

    // Stepped Climbable Parkour Tower (East side: progressively taller vault blocks)
    solidBox(TexId.WALL_CONCRETE, 15.0f, 0f, 4.5f, 18.8f, 1.35f, 8.0f, 0.4f)
    addOrangeLedgeStrip(15.0f, 1.35f, 4.5f, 18.8f, 8.0f)

    solidBox(TexId.WALL_CONCRETE, 19.6f, 0f, 2.5f, 24.5f, 2.75f, 7.2f, 0.35f)
    addOrangeLedgeStrip(19.6f, 2.75f, 2.5f, 24.5f, 7.2f)

    // Jump gap to East Elevated Shooting Gallery Deck (4.0m)
    solidBox(TexId.ROOF_DECK, 16.0f, 0f, -12.0f, 25.5f, 4.0f, -1.0f, 0.30f)
    addOrangeLedgeStrip(16.0f, 4.0f, -12.0f, 16.6f, -1.0f)
    addOrangeLedgeStrip(16.0f, 4.0f, -1.6f, 25.5f, -1.0f)

    // Protective steel rail posts + waist-high firing wall on gallery edge
    solidBox(TexId.STEEL_DARK, 16.0f, 4.0f, -8.8f, 16.4f, 5.1f, -3.5f, 0.45f)

    // Jump-gap walkway ramp descending north to central high platform
    val eastJumpPlatform = 4.2f
    solidBox(TexId.ROOF_DECK, 16.5f, 0f, -18.5f, 24.0f, eastJumpPlatform, -14.8f, 0.35f)
    addOrangeLedgeStrip(16.5f, eastJumpPlatform, -15.3f, 24.0f, -14.8f)

    // Ground wall-run / vault block chain near east flank
    solidBox(TexId.WALL_CONCRETE, 9.5f, 0f, 3.0f, 12.2f, 1.3f, 8.8f, 0.45f)
    addOrangeLedgeStrip(9.5f, 1.3f, 3.0f, 12.2f, 8.8f)
    solidBox(TexId.WALL_CONCRETE, 9.5f, 0f, -6.5f, 12.2f, 2.1f, -2.5f, 0.45f)
  }

  /** Clean stylized city/training-facility towers framing the sky outside the arena */
  private fun buildSurroundingSkyline() {
    val wall = b(TexId.WALL_CONCRETE)
    val dark = b(TexId.STEEL_DARK)
    val orange = b(TexId.ACCENT_ORANGE)
    val towers = arrayOf(
      floatArrayOf(-44f, -38f, 12f, 26f, 12f),
      floatArrayOf(-26f, -46f, 16f, 34f, 14f),
      floatArrayOf(0f, -52f, 20f, 22f, 16f),
      floatArrayOf(28f, -46f, 14f, 38f, 14f),
      floatArrayOf(46f, -22f, 12f, 28f, 16f),
      floatArrayOf(46f, 14f, 12f, 18f, 18f),
      floatArrayOf(-48f, 8f, 14f, 24f, 18f),
      floatArrayOf(-38f, 38f, 18f, 20f, 14f),
      floatArrayOf(34f, 40f, 20f, 25f, 14f),
    )
    for ((idx, t) in towers.withIndex()) {
      val cx = t[0]; val cz = t[1]; val w = t[2]; val h = t[3]; val d = t[4]
      val target = if (idx % 2 == 0) wall else dark
      target.addBox(cx - w * 0.5f, -0.5f, cz - d * 0.5f, cx + w * 0.5f, h, cz + d * 0.5f, 0.14f, 0.78f, 0.82f, 0.86f)
      if (idx % 3 == 0) {
        orange.addBox(cx - w * 0.5f, h - 1.4f, cz - d * 0.5f, cx + w * 0.5f, h - 0.5f, cz + d * 0.5f, 0.25f, 0.95f, 0.95f, 0.95f)
      }
    }
  }

  private fun populateTargetsAndPads() {
    val coords = listOf(
      // Opening sightline calibration targets directly ahead of spawn
      Triple(-3.4f, 1.15f, 13.8f) to 0f,
      Triple(3.4f, 1.15f, 13.8f) to 0f,
      // Surprise targets framed straight out of Slide Tunnel #1!
      Triple(-5.0f, 0.0f, -1.0f) to 0f,
      Triple(5.0f, 0.0f, -1.0f) to 0f,
      Triple(0.0f, 1.18f, -4.1f) to 0f,
      // West rooftop route targets
      Triple(-20.0f, 2.4f, 4.2f) to 0f,
      Triple(-20.5f, 3.0f, -8.5f) to 0f,
      Triple(-22.0f, 6.0f, -19.0f) to 0f,
      // Center elevated rooftop targets
      Triple(-5.8f, 4.2f, -19.5f) to 0f,
      Triple(5.8f, 4.2f, -19.5f) to 0f,
      // East gallery & climb tower targets
      Triple(18.0f, 4.0f, -6.5f) to -45f,
      Triple(21.0f, 4.2f, -16.8f) to 0f,
    )
    coords.forEachIndexed { idx, (pos, yaw) ->
      targets.add(RangeTarget(idx, pos.first, pos.second, pos.third, yaw))
    }

    // Two convenient ammo resupply pads along the loops
    ammoPads.add(AmmoPad(0f, 0.02f, 1.2f))
    ammoPads.add(AmmoPad(0f, 4.22f, -20.5f))
  }

  /** Cast bullet ray against all solid arena geometry. */
  override fun raycastWorld(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    maxDist: Float,
  ): Float = WorldCollision.raycastWorld(ox, oy, oz, dx, dy, dz, maxDist, colliders, includeGroundPlane = true)
}
