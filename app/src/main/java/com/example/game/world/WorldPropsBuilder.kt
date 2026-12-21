package com.example.game.world

import com.example.game.engine.AABB
import com.example.game.engine.MeshBuilder
import com.example.game.engine.TexId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable procedural 3D environment prop builder for the Far Cry 2-inspired
 * savanna desert military outpost. Constructs multi-part silhouettes instead of plain boxes.
 */
object WorldPropsBuilder {

  fun addShippingContainer(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    cx: Float, baseY: Float, cz: Float,
    sx: Float, sy: Float, sz: Float,
    tex: TexId,
  ) {
    val hx = sx * 0.5f
    val hz = sz * 0.5f
    // Main corrugated body
    b(tex).addBox(cx - hx, baseY, cz - hz, cx + hx, baseY + sy, cz + hz, 0.38f, skipBottom = true)
    // Heavy dark steel corner frame posts & top/bottom beams
    val p = 0.14f
    val s = b(TexId.STEEL_DARK)
    s.addBox(cx - hx - 0.04f, baseY, cz - hz - 0.04f, cx - hx + p, baseY + sy + 0.05f, cz - hz + p, 0.5f)
    s.addBox(cx + hx - p, baseY, cz - hz - 0.04f, cx + hx + 0.04f, baseY + sy + 0.05f, cz - hz + p, 0.5f)
    s.addBox(cx - hx - 0.04f, baseY, cz + hz - p, cx - hx + p, baseY + sy + 0.05f, cz + hz + 0.04f, 0.5f)
    s.addBox(cx + hx - p, baseY, cz + hz - p, cx + hx + 0.04f, baseY + sy + 0.05f, cz + hz + 0.04f, 0.5f)
    // Roof rim rail
    s.addBox(cx - hx - 0.04f, baseY + sy - 0.08f, cz - hz - 0.04f, cx + hx + 0.04f, baseY + sy + 0.06f, cz + hz + 0.04f, 0.25f)
    colliders?.add(AABB(cx - hx, baseY, cz - hz, cx + hx, baseY + sy, cz + hz, blocksBullets = true, blocksPlayer = true))
  }

  fun addFuelBarrel(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    cx: Float, baseY: Float, cz: Float,
    radius: Float = 0.34f,
    height: Float = 1.02f,
    red: Boolean = true,
  ) {
    val tex = if (red) TexId.FUEL_BARREL else TexId.CONTAINER_OLIVE
    b(tex).addCylinderY(cx, baseY, cz, radius, radius, height, segments = 10)
    // Top & bottom raised rim rings
    b(TexId.STEEL_DARK).addCylinderY(cx, baseY, cz, radius + 0.025f, radius + 0.025f, 0.06f, segments = 10)
    b(TexId.STEEL_DARK).addCylinderY(cx, baseY + height - 0.06f, cz, radius + 0.025f, radius + 0.025f, 0.06f, segments = 10)
    colliders?.add(
      AABB(
        cx - radius, baseY, cz - radius,
        cx + radius, baseY + height, cz + radius,
        blocksBullets = true, blocksPlayer = true,
      ),
    )
  }

  fun addWoodenCrate(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    cx: Float, baseY: Float, cz: Float,
    size: Float = 1.15f,
    height: Float = 1.05f,
  ) {
    val h = size * 0.5f
    b(TexId.WOOD_CRATE).addBox(cx - h, baseY, cz - h, cx + h, baseY + height, cz + h, 0.85f)
    colliders?.add(AABB(cx - h, baseY, cz - h, cx + h, baseY + height, cz + h, blocksBullets = true, blocksPlayer = true))
  }

  fun addSandbagWall(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    minX: Float, baseY: Float, minZ: Float,
    maxX: Float, maxZ: Float,
    height: Float = 1.12f,
  ) {
    b(TexId.SAND_BAGS).addBox(minX, baseY, minZ, maxX, baseY + height, maxZ, 0.55f, skipBottom = true)
    // Slight stepped top cap for softer silhouette
    val pad = 0.08f
    b(TexId.SAND_BAGS).addBox(
      minX + pad, baseY + height - 0.05f, minZ + pad,
      maxX - pad, baseY + height + 0.14f, maxZ - pad,
      0.6f, 0.96f, 0.93f, 0.88f, skipBottom = true,
    )
    colliders?.add(AABB(minX, baseY, minZ, maxX, baseY + height + 0.12f, maxZ, blocksBullets = true, blocksPlayer = true))
  }

  fun addWatchtower(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    deckY: Float = 5.4f,
    deckSize: Float = 4.0f,
  ) {
    val half = deckSize * 0.5f
    val postR = 0.16f
    val wood = b(TexId.WOOD_CRATE)
    val steel = b(TexId.STEEL_DARK)
    val canvas = b(TexId.CANVAS_TENT)

    // 4 heavy corner timber legs
    val offsets = listOf(
      -half + 0.25f to -half + 0.25f,
      half - 0.25f to -half + 0.25f,
      -half + 0.25f to half - 0.25f,
      half - 0.25f to half - 0.25f,
    )
    for ((ox, oz) in offsets) {
      wood.addBox(cx + ox - postR, baseY, cz + oz - postR, cx + ox + postR, baseY + deckY + 2.8f, cz + oz + postR, 0.5f)
    }
    // Horizontal cross beams halfway up
    val midY = baseY + deckY * 0.48f
    steel.addBox(cx - half + 0.2f, midY, cz - half + 0.2f, cx + half - 0.2f, midY + 0.18f, cz - half + 0.36f, 0.4f)
    steel.addBox(cx - half + 0.2f, midY, cz + half - 0.36f, cx + half - 0.2f, midY + 0.18f, cz + half - 0.2f, 0.4f)

    // Elevated deck floor & waist parapet rail
    wood.addBox(cx - half - 0.25f, baseY + deckY - 0.22f, cz - half - 0.25f, cx + half + 0.25f, baseY + deckY, cz + half + 0.25f, 0.35f)
    wood.addBox(cx - half, baseY + deckY, cz - half, cx + half, baseY + deckY + 0.95f, cz - half + 0.18f, 0.5f)
    wood.addBox(cx - half, baseY + deckY, cz + half - 0.18f, cx + half, baseY + deckY + 0.95f, cz + half, 0.5f)
    wood.addBox(cx - half, baseY + deckY, cz - half, cx - half + 0.18f, baseY + deckY + 0.95f, cz + half, 0.5f)
    wood.addBox(cx + half - 0.18f, baseY + deckY, cz - half, cx + half, baseY + deckY + 0.95f, cz + half, 0.5f)

    // Sloped sun-bleached canvas roof canopy
    canvas.addBox(cx - half - 0.65f, baseY + deckY + 2.75f, cz - half - 0.65f, cx + half + 0.65f, baseY + deckY + 3.0f, cz + half + 0.65f, 0.25f)
  }

  fun addAcaciaTree(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    height: Float = 5.6f,
    canopyRadius: Float = 3.2f,
  ) {
    // Tapered weathered trunk
    b(TexId.WOOD_CRATE).addCylinderY(cx, baseY, cz, 0.32f, 0.17f, height * 0.78f, segments = 7, r = 0.72f, g = 0.58f, b = 0.44f)
    // Secondary angled trunk branch visual
    b(TexId.WOOD_CRATE).addCylinderY(cx + 0.55f, baseY + height * 0.48f, cz - 0.2f, 0.14f, 0.08f, height * 0.35f, segments = 6, r = 0.72f, g = 0.58f, b = 0.44f)
    // Iconic flat-topped African savanna umbrella canopy clusters
    val fol = b(TexId.FOLIAGE_DRY)
    fol.addSphere(cx, baseY + height * 0.85f, cz, canopyRadius, 0.75f, canopyRadius * 0.88f, rings = 4, sectors = 9, r = 0.92f, g = 0.95f, b = 0.76f)
    fol.addSphere(cx + canopyRadius * 0.46f, baseY + height * 0.90f, cz - 0.4f, canopyRadius * 0.58f, 0.55f, canopyRadius * 0.55f, rings = 4, sectors = 8, r = 0.88f, g = 0.90f, b = 0.68f)
    fol.addSphere(cx - canopyRadius * 0.42f, baseY + height * 0.82f, cz + 0.45f, canopyRadius * 0.52f, 0.48f, canopyRadius * 0.50f, rings = 4, sectors = 8, r = 0.80f, g = 0.84f, b = 0.62f)
  }

  fun addDesertBush(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    scale: Float = 1.0f,
  ) {
    val fol = b(TexId.FOLIAGE_DRY)
    fol.addSphere(cx, baseY + 0.38f * scale, cz, 0.78f * scale, 0.48f * scale, 0.68f * scale, rings = 4, sectors = 7, r = 0.96f, g = 0.88f, b = 0.62f)
    fol.addSphere(cx + 0.42f * scale, baseY + 0.28f * scale, cz + 0.25f * scale, 0.48f * scale, 0.35f * scale, 0.45f * scale, rings = 3, sectors = 6, r = 0.88f, g = 0.78f, b = 0.54f)
  }

  fun addDesertRock(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    rx: Float, ry: Float, rz: Float,
  ) {
    b(TexId.ROCK_MESA).addSphere(cx, baseY + ry * 0.42f, cz, rx, ry, rz, rings = 4, sectors = 7, r = 0.98f, g = 0.88f, b = 0.78f)
  }

  fun addCampLamp(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    height: Float = 4.8f,
  ) {
    b(TexId.STEEL_DARK).addCylinderY(cx, baseY, cz, 0.11f, 0.07f, height, segments = 6)
    b(TexId.STEEL_DARK).addBox(cx - 0.16f, baseY + height - 0.1f, cz - 0.16f, cx + 0.65f, baseY + height + 0.08f, cz + 0.16f, 0.5f)
    // Warm amber lamp head
    b(TexId.ACCENT_ORANGE).addBox(cx + 0.36f, baseY + height - 0.20f, cz - 0.12f, cx + 0.62f, baseY + height - 0.08f, cz + 0.12f, 1.0f, 1.0f, 0.92f, 0.68f)
  }

  /**
   * Builds a sweeping panoramic ring of flat-topped desert mesas & hills surrounding
   * the compound so the horizon feels expansive and authentic instead of boxy towers.
   */
  fun addSavannaMesaRing(
    b: (TexId) -> MeshBuilder,
    innerRadius: Float = 62f,
    baseY: Float = -12f,
    count: Int = 14,
  ) {
    val rock = b(TexId.ROCK_MESA)
    val sand = b(TexId.DESERT_SAND)
    // Vast outer desert terrain skirt so player never sees empty void beyond walls
    sand.addGroundPlane(-135f, -135f, 135f, 135f, -0.35f, uvScale = 0.06f, r = 0.95f, g = 0.86f, b = 0.72f)

    for (i in 0 until count) {
      val ang = (i.toFloat() / count) * (2f * PI.toFloat()) + (i % 3) * 0.08f
      val dist = innerRadius + (i % 4) * 9.5f
      val cx = cos(ang) * dist
      val cz = sin(ang) * dist
      val wBot = 18f + (i % 3) * 7f
      val wTop = wBot * 0.58f
      val h = 18f + ((i * 7) % 19)
      val tint = 0.86f + (i % 3) * 0.06f
      // Tapered mesa cylinder gives gorgeous natural desert silhouette
      rock.addCylinderY(cx, baseY, cz, wBot, wTop, h, segments = 8, r = tint, g = tint * 0.90f, b = tint * 0.82f)
    }
  }

  fun addSurroundingMountains(
    b: (TexId) -> MeshBuilder,
    radius: Float = 86f,
    count: Int = 20,
    peakHeight: Float = 30f,
    tintR: Float = 0.66f,
    tintG: Float = 0.72f,
    tintB: Float = 0.82f,
    snowCap: Boolean = false,
  ) {
    val rock = b(TexId.ROCK_MESA)
    for (i in 0 until count) {
      val ang = (i.toFloat() / count) * (PI.toFloat() * 2f)
      val dist = radius + (i % 3) * 11f
      val mx = cos(ang) * dist
      val mz = sin(ang) * dist
      val baseR = 16f + (i % 4) * 6f
      val h = peakHeight * (0.68f + ((i * 5) % 9) * 0.06f)
      rock.addCylinderY(mx, -3f, mz, baseR, baseR * 0.14f, h, segments = 6, r = tintR, g = tintG, b = tintB)
      if (snowCap) {
        b(TexId.WHITE).addCylinderY(mx, h * 0.66f - 3f, mz, baseR * 0.42f, baseR * 0.08f, h * 0.34f, segments = 6, r = 0.92f, g = 0.96f, b = 1.0f)
      }
    }
  }

  fun addRuinedBuilding(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    cx: Float, baseY: Float, cz: Float,
    w: Float = 7.2f,
    d: Float = 6.2f,
    h: Float = 5.2f,
    wallTex: TexId = TexId.WALL_CONCRETE,
  ) {
    val hx = w * 0.5f
    val hz = d * 0.5f
    val t = 0.45f
    val m = b(wallTex)
    m.addBox(cx - hx, baseY, cz - hz, cx + hx, baseY + h, cz - hz + t, 0.32f, skipBottom = true)
    m.addBox(cx - hx, baseY, cz - hz, cx - hx + t, baseY + h * 0.85f, cz + hz, 0.32f, skipBottom = true)
    m.addBox(cx + hx - t, baseY, cz - hz, cx + hx, baseY + h * 0.62f, cz + hz * 0.65f, 0.32f, skipBottom = true)
    m.addBox(cx - hx, baseY, cz + hz - t, cx - 1.1f, baseY + h * 0.68f, cz + hz, 0.32f, skipBottom = true)
    m.addBox(cx + 1.1f, baseY, cz + hz - t, cx + hx, baseY + h * 0.46f, cz + hz, 0.32f, skipBottom = true)
    m.addBox(cx - hx - 0.15f, baseY + h - 0.25f, cz - hz - 0.15f, cx + hx * 0.45f, baseY + h, cz, 0.28f)
    b(TexId.STEEL_DARK).addBox(cx + hx * 0.45f, baseY + h * 0.6f, cz - hz + 0.15f, cx + hx - 0.2f, baseY + h * 0.6f + 0.14f, cz - hz + 0.32f, 0.5f)
    colliders?.add(AABB(cx - hx, baseY, cz - hz, cx + hx, baseY + h, cz - hz + t, blocksBullets = true, blocksPlayer = true))
    colliders?.add(AABB(cx - hx, baseY, cz - hz, cx - hx + t, baseY + h * 0.85f, cz + hz, blocksBullets = true, blocksPlayer = true))
    colliders?.add(AABB(cx + hx - t, baseY, cz - hz, cx + hx, baseY + h * 0.62f, cz + hz * 0.65f, blocksBullets = true, blocksPlayer = true))
    colliders?.add(AABB(cx - hx, baseY, cz + hz - t, cx - 1.1f, baseY + h * 0.68f, cz + hz, blocksBullets = true, blocksPlayer = true))
    colliders?.add(AABB(cx + 1.1f, baseY, cz + hz - t, cx + hx, baseY + h * 0.46f, cz + hz, blocksBullets = true, blocksPlayer = true))
  }

  fun addRadarTower(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    height: Float = 12f,
  ) {
    val s = b(TexId.STEEL_DARK)
    s.addCylinderY(cx, baseY, cz, 1.3f, 0.65f, height, segments = 6)
    s.addBox(cx - 2.2f, baseY + height, cz - 2.2f, cx + 2.2f, baseY + height + 0.4f, cz + 2.2f, 0.35f)
    b(TexId.WHITE).addSphere(cx, baseY + height + 2.2f, cz, 2.8f, 2.2f, 0.65f, rings = 5, sectors = 10, r = 0.86f, g = 0.88f, b = 0.90f)
    s.addCylinderY(cx, baseY + height + 2.0f, cz - 0.5f, 0.14f, 0.08f, 2.6f, segments = 6)
  }

  fun addIndustrialSilo(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    cx: Float, baseY: Float, cz: Float,
    radius: Float = 2.1f,
    height: Float = 8.4f,
  ) {
    b(TexId.CONTAINER_RUST).addCylinderY(cx, baseY, cz, radius, radius, height, segments = 12, r = 0.72f, g = 0.74f, b = 0.76f)
    b(TexId.STEEL_DARK).addCylinderY(cx, baseY + height, cz, radius * 1.04f, radius * 0.18f, 1.8f, segments = 12)
    b(TexId.STEEL_DARK).addCylinderY(cx, baseY + height * 0.5f, cz, radius + 0.08f, radius + 0.08f, 0.25f, segments = 12)
    colliders?.add(AABB(cx - radius, baseY, cz - radius, cx + radius, baseY + height, cz + radius, blocksBullets = true, blocksPlayer = true))
  }

  fun addJungleTree(
    b: (TexId) -> MeshBuilder,
    cx: Float, baseY: Float, cz: Float,
    height: Float = 7.4f,
    canopyRadius: Float = 3.8f,
  ) {
    b(TexId.WOOD_CRATE).addCylinderY(cx, baseY, cz, 0.42f, 0.22f, height * 0.76f, segments = 7, r = 0.46f, g = 0.34f, b = 0.24f)
    val fol = b(TexId.FOLIAGE_DRY)
    fol.addSphere(cx, baseY + height * 0.80f, cz, canopyRadius, 1.8f, canopyRadius * 0.92f, rings = 5, sectors = 9, r = 0.24f, g = 0.56f, b = 0.28f)
    fol.addSphere(cx + canopyRadius * 0.45f, baseY + height * 0.68f, cz - 0.5f, canopyRadius * 0.62f, 1.3f, canopyRadius * 0.60f, rings = 4, sectors = 8, r = 0.20f, g = 0.48f, b = 0.24f)
    fol.addSphere(cx - canopyRadius * 0.40f, baseY + height * 0.72f, cz + 0.5f, canopyRadius * 0.58f, 1.2f, canopyRadius * 0.55f, rings = 4, sectors = 8, r = 0.28f, g = 0.62f, b = 0.30f)
  }

  fun addTemplePillar(
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>?,
    cx: Float, baseY: Float, cz: Float,
    radius: Float = 0.62f,
    height: Float = 5.4f,
  ) {
    val st = b(TexId.WALL_CONCRETE)
    st.addBox(cx - radius - 0.16f, baseY, cz - radius - 0.16f, cx + radius + 0.16f, baseY + 0.55f, cz + radius + 0.16f, 0.45f, 0.74f, 0.76f, 0.66f)
    st.addCylinderY(cx, baseY + 0.55f, cz, radius, radius * 0.88f, height - 1.1f, segments = 8, r = 0.72f, g = 0.76f, b = 0.64f)
    st.addBox(cx - radius - 0.20f, baseY + height - 0.55f, cz - radius - 0.20f, cx + radius + 0.20f, baseY + height, cz + radius + 0.20f, 0.45f, 0.76f, 0.78f, 0.68f)
    colliders?.add(AABB(cx - radius, baseY, cz - radius, cx + radius, baseY + height, cz + radius, blocksBullets = true, blocksPlayer = true))
  }

  fun addBunkerLightBar(
    b: (TexId) -> MeshBuilder,
    cx: Float, y: Float, cz: Float,
    length: Float = 3.2f,
    r: Float = 0.28f, g: Float = 0.88f, bl: Float = 1.0f,
  ) {
    b(TexId.STEEL_DARK).addBox(cx - length * 0.5f, y, cz - 0.22f, cx + length * 0.5f, y + 0.16f, cz + 0.22f, 0.5f)
    b(TexId.WHITE).addBox(cx - length * 0.45f, y - 0.08f, cz - 0.14f, cx + length * 0.45f, y, cz + 0.14f, 0.5f, r, g, bl, 1f)
  }
}
