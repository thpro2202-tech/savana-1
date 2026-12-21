package com.example.game.world

import com.example.game.engine.AABB
import com.example.game.engine.MeshBuilder
import com.example.game.engine.RampSurface
import com.example.game.engine.TexId
import com.example.game.modes.ControlZone

/**
 * Distinct handcrafted 3D layouts for the 7 additional maps beyond DESERT_OUTPOST.
 * Every map ships full collision geometry, tactical cover, ramps, flanking routes,
 * surrounding horizon silhouettes, reactive range targets, ammo pads & capture zones.
 */
object ArenaMapBuilders {
  fun build(
    mapId: ArenaMapId,
    halfW: Float,
    halfL: Float,
    b: (TexId) -> MeshBuilder,
    colliders: MutableList<AABB>,
    ramps: MutableList<RampSurface>,
    targets: MutableList<RangeTarget>,
    ammoPads: MutableList<AmmoPad>,
    zones: MutableList<ControlZone>,
  ) {
    fun solidBox(
      tex: TexId,
      minX: Float, minY: Float, minZ: Float,
      maxX: Float, maxY: Float, maxZ: Float,
      uvScale: Float = 0.35f,
      r: Float = 1f, g: Float = 1f, bl: Float = 1f,
    ) {
      b(tex).addBox(minX, minY, minZ, maxX, maxY, maxZ, uvScale, r, g, bl, 1f, false)
      colliders.add(AABB(minX, minY, minZ, maxX, maxY, maxZ, blocksBullets = true, blocksPlayer = true))
    }

    fun addRamp(tex: TexId, minX: Float, maxX: Float, minZ: Float, maxZ: Float, startY: Float, endY: Float, axis: String) {
      val rp = RampSurface(minX, maxX, minZ, maxZ, startY, endY, axis)
      ramps.add(rp)
      b(tex).addRamp(rp, 0.35f)
    }

    fun perimeter(wallTex: TexId, h: Float = 4.8f, r: Float = 1f, g: Float = 1f, bl: Float = 1f) {
      val wt = 1.0f
      solidBox(wallTex, -halfW - wt, 0f, -halfL - wt, halfW + wt, h, -halfL, 0.25f, r, g, bl)
      solidBox(wallTex, -halfW - wt, 0f, halfL, halfW + wt, h, halfL + wt, 0.25f, r, g, bl)
      solidBox(wallTex, -halfW - wt, 0f, -halfL, -halfW, h, halfL, 0.25f, r, g, bl)
      solidBox(wallTex, halfW, 0f, -halfL, halfW + wt, h, halfL, 0.25f, r, g, bl)
    }

    fun defaultZones() {
      zones.add(ControlZone("A", "A", -14f, 0.05f, -6f))
      zones.add(ControlZone("B", "B", 0f, 0.05f, 0f))
      zones.add(ControlZone("C", "C", 14f, 0.05f, 6f))
    }

    fun addStandardTargetsAndPads() {
      val spots = listOf(
        Triple(-12f, 0f, -15f), Triple(-4f, 0f, -18f), Triple(4f, 0f, -18f), Triple(12f, 0f, -15f),
        Triple(-18f, 0f, -4f), Triple(18f, 0f, -4f), Triple(-16f, 0f, 8f), Triple(16f, 0f, 8f),
        Triple(-8f, 0f, 10f), Triple(8f, 0f, 10f), Triple(0f, 0f, -10f), Triple(0f, 0f, -20f),
      )
      spots.forEachIndexed { idx, (tx, ty, tz) ->
        targets.add(RangeTarget(idx, tx, ty, tz, facingYawDeg = if (tx < 0) 20f else if (tx > 0) -20f else 0f))
      }
      ammoPads.add(AmmoPad(-11f, 0.02f, 14f))
      ammoPads.add(AmmoPad(11f, 0.02f, -12f))
    }

    when (mapId) {
      ArenaMapId.ABANDONED_BASE -> {
        b(TexId.TARMAC_ROAD).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.16f, 0.85f, 0.86f, 0.88f)
        b(TexId.DESERT_SAND).addGroundPlane(-130f, -130f, 130f, 130f, -0.35f, 0.06f, 0.72f, 0.70f, 0.65f)
        perimeter(TexId.WALL_CONCRETE, 5.2f, 0.80f, 0.82f, 0.84f)
        WorldPropsBuilder.addSurroundingMountains(b, 84f, 18, 24f, 0.56f, 0.58f, 0.62f, false)
        WorldPropsBuilder.addRadarTower(b, -38f, 0f, -28f, 14f)
        WorldPropsBuilder.addWatchtower(b, 36f, 0f, -24f, 5.8f, 4.2f)
        // Ruined central hangars & bunker walls
        WorldPropsBuilder.addRuinedBuilding(b, colliders, -13f, 0f, -8f, 8.2f, 7.0f, 5.4f, TexId.WALL_CONCRETE)
        WorldPropsBuilder.addRuinedBuilding(b, colliders, 13f, 0f, 6f, 8.0f, 6.8f, 5.0f, TexId.WALL_CONCRETE)
        WorldPropsBuilder.addShippingContainer(b, colliders, 0f, 0f, -14f, 6.4f, 2.7f, 2.6f, TexId.CONTAINER_OLIVE)
        WorldPropsBuilder.addShippingContainer(b, colliders, -16f, 0f, 10f, 2.6f, 2.7f, 6.2f, TexId.CONTAINER_RUST)
        WorldPropsBuilder.addShippingContainer(b, colliders, 16f, 0f, -11f, 2.6f, 2.7f, 6.0f, TexId.CONTAINER_OLIVE)
        WorldPropsBuilder.addSandbagWall(b, colliders, -5f, 0f, 2f, 5f, 3.1f, 1.18f)
        WorldPropsBuilder.addSandbagWall(b, colliders, -4f, 0f, 12f, 4f, 13.0f, 1.15f)
        WorldPropsBuilder.addFuelBarrel(b, colliders, -6.5f, 0f, -6f, red = true)
        WorldPropsBuilder.addFuelBarrel(b, colliders, 6.8f, 0f, 5f, red = true)
        WorldPropsBuilder.addFuelBarrel(b, colliders, 5.2f, 0f, -14f, red = false)
        addRamp(TexId.STEEL_DARK, -3.5f, 0f, -10f, -3f, 0f, 2.7f, "z")
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.LOST_CITY -> {
        b(TexId.DESERT_SAND).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.22f, 0.96f, 0.78f, 0.56f)
        b(TexId.DESERT_SAND).addGroundPlane(-135f, -135f, 135f, 135f, -0.35f, 0.06f, 0.88f, 0.68f, 0.48f)
        perimeter(TexId.ROCK_MESA, 5.0f, 0.96f, 0.76f, 0.58f)
        WorldPropsBuilder.addSavannaMesaRing(b, 66f, -10f, 16)
        // Central sunken plaza + ancient colonnade & ruined buildings
        b(TexId.WALL_CONCRETE).addGroundPlane(-10f, -10f, 10f, 10f, 0.04f, 0.24f, 0.94f, 0.78f, 0.60f)
        WorldPropsBuilder.addRuinedBuilding(b, colliders, -16f, 0f, -10f, 7.6f, 7.0f, 6.2f, TexId.ROCK_MESA)
        WorldPropsBuilder.addRuinedBuilding(b, colliders, 16f, 0f, -10f, 7.6f, 7.0f, 5.6f, TexId.ROCK_MESA)
        WorldPropsBuilder.addRuinedBuilding(b, colliders, -14f, 0f, 12f, 7.0f, 6.0f, 4.8f, TexId.ROCK_MESA)
        WorldPropsBuilder.addRuinedBuilding(b, colliders, 14f, 0f, 12f, 7.0f, 6.0f, 5.2f, TexId.ROCK_MESA)
        for (ix in listOf(-6f, 6f)) {
          for (iz in listOf(-6f, 6f)) {
            WorldPropsBuilder.addTemplePillar(b, colliders, ix, 0f, iz, 0.68f, 5.2f)
          }
        }
        // Central elevated sandstone dais with dual ramps
        solidBox(TexId.ROCK_MESA, -3.5f, 0f, -3.5f, 3.5f, 1.5f, 3.5f, 0.35f, 0.94f, 0.78f, 0.58f)
        addRamp(TexId.ROCK_MESA, -1.8f, 1.8f, 3.5f, 7.5f, 0f, 1.5f, "z")
        addRamp(TexId.ROCK_MESA, -1.8f, 1.8f, -7.5f, -3.5f, 1.5f, 0f, "z")
        WorldPropsBuilder.addWoodenCrate(b, colliders, -9f, 0f, 0f)
        WorldPropsBuilder.addWoodenCrate(b, colliders, 9f, 0f, 0f)
        WorldPropsBuilder.addAcaciaTree(b, -22f, 0f, 2f, 5.4f, 3.2f)
        WorldPropsBuilder.addAcaciaTree(b, 22f, 0f, -1f, 5.8f, 3.5f)
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.MOUNTAIN_FORTRESS -> {
        b(TexId.WALL_CONCRETE).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.20f, 0.76f, 0.80f, 0.86f)
        b(TexId.ROCK_MESA).addGroundPlane(-135f, -135f, 135f, 135f, -0.35f, 0.05f, 0.64f, 0.70f, 0.80f)
        perimeter(TexId.WALL_CONCRETE, 5.6f, 0.70f, 0.74f, 0.82f)
        WorldPropsBuilder.addSurroundingMountains(b, 80f, 22, 36f, 0.62f, 0.68f, 0.78f, snowCap = true)
        // Twin alpine bastions linked by high catwalk bridge
        solidBox(TexId.WALL_CONCRETE, -18f, 0f, -6f, -9f, 3.8f, 6f, 0.30f, 0.74f, 0.78f, 0.84f)
        solidBox(TexId.WALL_CONCRETE, 9f, 0f, -6f, 18f, 3.8f, 6f, 0.30f, 0.74f, 0.78f, 0.84f)
        solidBox(TexId.STEEL_DARK, -9f, 3.45f, -2.2f, 9f, 3.8f, 2.2f, 0.35f)
        addRamp(TexId.ROOF_DECK, -16f, -11f, 6f, 14f, 0f, 3.8f, "z")
        addRamp(TexId.ROOF_DECK, 11f, 16f, 6f, 14f, 0f, 3.8f, "z")
        // Rear keep wall & watchtowers
        solidBox(TexId.WALL_CONCRETE, -10f, 0f, -19f, 10f, 4.4f, -15.5f, 0.28f, 0.68f, 0.74f, 0.80f)
        WorldPropsBuilder.addWatchtower(b, -23f, 0f, -22f, 6.2f, 4.0f)
        WorldPropsBuilder.addWatchtower(b, 23f, 0f, -22f, 6.2f, 4.0f)
        WorldPropsBuilder.addSandbagWall(b, colliders, -4.5f, 0f, 8f, 4.5f, 9.1f, 1.2f)
        WorldPropsBuilder.addWoodenCrate(b, colliders, -5f, 0f, -8f)
        WorldPropsBuilder.addWoodenCrate(b, colliders, 5f, 0f, -8f)
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.INDUSTRIAL_ZONE -> {
        b(TexId.TARMAC_ROAD).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.16f, 0.70f, 0.74f, 0.80f)
        b(TexId.TARMAC_ROAD).addGroundPlane(-135f, -135f, 135f, 135f, -0.35f, 0.05f, 0.45f, 0.48f, 0.54f)
        perimeter(TexId.STEEL_DARK, 5.2f)
        WorldPropsBuilder.addSurroundingMountains(b, 88f, 18, 22f, 0.48f, 0.52f, 0.58f, false)
        // Tall industrial silos & multi-tier cargo containers
        WorldPropsBuilder.addIndustrialSilo(b, colliders, -16f, 0f, -13f, 2.5f, 9.5f)
        WorldPropsBuilder.addIndustrialSilo(b, colliders, -10.5f, 0f, -14f, 2.2f, 8.2f)
        WorldPropsBuilder.addIndustrialSilo(b, colliders, 16f, 0f, -13f, 2.6f, 9.8f)
        WorldPropsBuilder.addShippingContainer(b, colliders, -6f, 0f, 4f, 6.5f, 2.7f, 2.6f, TexId.CONTAINER_RUST)
        WorldPropsBuilder.addShippingContainer(b, colliders, 6f, 0f, -2f, 6.5f, 2.7f, 2.6f, TexId.CONTAINER_OLIVE)
        WorldPropsBuilder.addShippingContainer(b, colliders, 6f, 2.7f, -2f, 6.2f, 2.6f, 2.4f, TexId.CONTAINER_RUST)
        WorldPropsBuilder.addShippingContainer(b, colliders, -16f, 0f, 8f, 2.7f, 2.7f, 6.4f, TexId.CONTAINER_OLIVE)
        WorldPropsBuilder.addShippingContainer(b, colliders, 16f, 0f, 9f, 2.7f, 2.7f, 6.4f, TexId.CONTAINER_RUST)
        // Elevated steel catwalk
        solidBox(TexId.STEEL_DARK, -14f, 3.2f, -5f, 14f, 3.5f, -3.2f, 0.4f)
        addRamp(TexId.STEEL_DARK, -14f, -11.5f, -3.2f, 5.2f, 0f, 3.2f, "z")
        addRamp(TexId.STEEL_DARK, 11.5f, 14f, -3.2f, 5.2f, 0f, 3.2f, "z")
        WorldPropsBuilder.addFuelBarrel(b, colliders, 0f, 0f, 7f, red = true)
        WorldPropsBuilder.addFuelBarrel(b, colliders, 1.0f, 0f, 7.6f, red = true)
        WorldPropsBuilder.addFuelBarrel(b, colliders, -1.0f, 0f, -8f, red = true)
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.JUNGLE_RUINS -> {
        b(TexId.FOLIAGE_DRY).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.22f, 0.34f, 0.48f, 0.28f)
        b(TexId.FOLIAGE_DRY).addGroundPlane(-135f, -135f, 135f, 135f, -0.35f, 0.06f, 0.22f, 0.36f, 0.20f)
        perimeter(TexId.ROCK_MESA, 4.8f, 0.48f, 0.56f, 0.44f)
        WorldPropsBuilder.addSurroundingMountains(b, 80f, 20, 28f, 0.26f, 0.42f, 0.28f, false)
        // Central stepped Mayan/Khmer-inspired stone altar
        solidBox(TexId.WALL_CONCRETE, -6f, 0f, -6f, 6f, 1.1f, 6f, 0.35f, 0.62f, 0.68f, 0.56f)
        solidBox(TexId.WALL_CONCRETE, -3.8f, 1.1f, -3.8f, 3.8f, 2.2f, 3.8f, 0.35f, 0.68f, 0.72f, 0.58f)
        addRamp(TexId.WALL_CONCRETE, -1.8f, 1.8f, 6f, 9f, 0f, 1.1f, "z")
        addRamp(TexId.WALL_CONCRETE, -1.8f, 1.8f, -9f, -6f, 1.1f, 0f, "z")
        // Ancient pillars & lush canopy ring
        for (px in listOf(-12f, 12f)) {
          for (pz in listOf(-12f, 0f, 12f)) {
            WorldPropsBuilder.addTemplePillar(b, colliders, px, 0f, pz, 0.66f, 5.8f)
          }
        }
        val treeSpots = listOf(
          -22f to -18f, 22f to -18f, -24f to 0f, 24f to 0f,
          -21f to 18f, 21f to 18f, -8f to -21f, 8f to -21f,
          -34f to -12f, 34f to 10f, -36f to 16f, 35f to -14f,
        )
        treeSpots.forEachIndexed { idx, (tx, tz) ->
          WorldPropsBuilder.addJungleTree(b, tx, 0f, tz, 6.8f + (idx % 3) * 1.4f, 3.8f + (idx % 2) * 0.9f)
        }
        WorldPropsBuilder.addDesertRock(b, -9f, 0f, 10f, 1.8f, 1.3f, 1.5f)
        WorldPropsBuilder.addDesertRock(b, 9f, 0f, -10f, 2.0f, 1.4f, 1.6f)
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.DESERT_CANYON -> {
        b(TexId.DESERT_SAND).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.20f, 0.92f, 0.62f, 0.38f)
        b(TexId.DESERT_SAND).addGroundPlane(-135f, -135f, 135f, 135f, -0.35f, 0.05f, 0.84f, 0.56f, 0.34f)
        perimeter(TexId.ROCK_MESA, 7.6f, 0.86f, 0.50f, 0.30f)
        WorldPropsBuilder.addSavannaMesaRing(b, 60f, -8f, 18)
        // Tall red-rock canyon corridor boulders & elevated sniper mesas
        solidBox(TexId.ROCK_MESA, -18f, 0f, -8f, -10f, 4.2f, 8f, 0.25f, 0.88f, 0.50f, 0.30f)
        solidBox(TexId.ROCK_MESA, 10f, 0f, -8f, 18f, 4.2f, 8f, 0.25f, 0.88f, 0.50f, 0.30f)
        solidBox(TexId.WOOD_CRATE, -10f, 3.85f, -1.6f, 10f, 4.2f, 1.6f, 0.4f)
        addRamp(TexId.ROCK_MESA, -16f, -12f, 8f, 16f, 0f, 4.2f, "z")
        addRamp(TexId.ROCK_MESA, 12f, 16f, 8f, 16f, 0f, 4.2f, "z")
        WorldPropsBuilder.addDesertRock(b, -4.5f, 0f, -14f, 2.2f, 1.8f, 2.0f)
        WorldPropsBuilder.addDesertRock(b, 4.5f, 0f, 11f, 2.0f, 1.4f, 1.8f)
        WorldPropsBuilder.addShippingContainer(b, colliders, 0f, 0f, -6f, 5.4f, 2.5f, 2.4f, TexId.CONTAINER_RUST)
        WorldPropsBuilder.addSandbagWall(b, colliders, -4f, 0f, 14f, 4f, 15.1f, 1.1f)
        WorldPropsBuilder.addWatchtower(b, 0f, 0f, -22f, 5.8f, 4.2f)
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.UNDERGROUND_FACILITY -> {
        b(TexId.TARMAC_ROAD).addGroundPlane(-halfW, -halfL, halfW, halfL, 0f, 0.18f, 0.56f, 0.60f, 0.66f)
        perimeter(TexId.WALL_CONCRETE, 7.2f, 0.48f, 0.52f, 0.58f)
        // Armored bunker ceiling with recessed light strips
        b(TexId.STEEL_DARK).addBox(-halfW - 1f, 7.2f, -halfL - 1f, halfW + 1f, 7.8f, halfL + 1f, 0.18f, 0.36f, 0.40f, 0.46f)
        for (lz in listOf(-14f, 0f, 14f)) {
          for (lx in listOf(-12f, 0f, 12f)) {
            val isCenter = lx == 0f
            WorldPropsBuilder.addBunkerLightBar(
              b, lx, 7.05f, lz, 4.0f,
              r = if (isCenter) 0.25f else 1.0f,
              g = if (isCenter) 0.90f else 0.56f,
              bl = if (isCenter) 1.0f else 0.18f,
            )
          }
        }
        // Tactical pillars, central reactor cube & steel cover barriers
        for (px in listOf(-12f, 12f)) {
          for (pz in listOf(-12f, 12f)) {
            solidBox(TexId.WALL_CONCRETE, px - 1.2f, 0f, pz - 1.2f, px + 1.2f, 7.2f, pz + 1.2f, 0.35f, 0.54f, 0.58f, 0.64f)
          }
        }
        solidBox(TexId.STEEL_DARK, -3.2f, 0f, -3.2f, 3.2f, 2.8f, 3.2f, 0.35f, 0.42f, 0.52f, 0.62f)
        b(TexId.WHITE).addBox(-2.4f, 0.8f, -3.28f, 2.4f, 2.0f, -3.2f, 0.5f, 0.2f, 0.95f, 1.0f, 1f)
        b(TexId.WHITE).addBox(-2.4f, 0.8f, 3.2f, 2.4f, 2.0f, 3.28f, 0.5f, 0.2f, 0.95f, 1.0f, 1f)
        WorldPropsBuilder.addShippingContainer(b, colliders, -16f, 0f, 0f, 2.7f, 2.6f, 6.6f, TexId.CONTAINER_OLIVE)
        WorldPropsBuilder.addShippingContainer(b, colliders, 16f, 0f, 0f, 2.7f, 2.6f, 6.6f, TexId.CONTAINER_RUST)
        WorldPropsBuilder.addSandbagWall(b, colliders, -6f, 0f, 10f, 6f, 11.1f, 1.15f)
        WorldPropsBuilder.addSandbagWall(b, colliders, -6f, 0f, -11.1f, 6f, -10f, 1.15f)
        WorldPropsBuilder.addFuelBarrel(b, colliders, -8f, 0f, -4f, red = true)
        WorldPropsBuilder.addFuelBarrel(b, colliders, 8f, 0f, 4f, red = true)
        defaultZones()
        addStandardTargetsAndPads()
      }

      ArenaMapId.DESERT_OUTPOST -> {
        defaultZones()
        addStandardTargetsAndPads()
      }
    }
  }
}
