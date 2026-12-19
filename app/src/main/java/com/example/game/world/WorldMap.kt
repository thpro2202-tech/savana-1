package com.example.game.world

import com.example.game.engine.AABB
import com.example.game.engine.Math3D
import com.example.game.engine.RampSurface
import com.example.game.engine.Vec3

/**
 * Shared contract for playable 3D maps so both SHOOTER and PARKOUR modes reuse
 * the exact same movement physics, collision, and batched OpenGL ES 3.0 renderer.
 */
interface WorldMap {
  val colliders: List<AABB>
  val ramps: List<RampSurface>
  val batches: List<TexturedBatch>
  val halfW: Float
  val halfL: Float
  val playerSpawn: Vec3
  val hasVoidFall: Boolean get() = false
  val voidFallY: Float get() = -3.0f

  fun sampleFloorHeight(px: Float, pz: Float, currentY: Float): Float
  fun hasLowCeiling(px: Float, py: Float, pz: Float, radius: Float = 0.32f): Boolean
  fun raycastWorld(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    maxDist: Float,
  ): Float
  fun buildGeometry()
  fun release()
}

/** Shared lightweight collision math reused by both Shooter Arena and Parkour Course. */
object WorldCollision {
  fun sampleFloorHeight(
    px: Float, pz: Float, currentY: Float,
    ramps: List<RampSurface>,
    colliders: List<AABB>,
    allowGroundZero: Boolean,
  ): Float {
    var bestY = if (allowGroundZero) 0f else -100f
    val stepMax = currentY + 0.90f
    for (r in ramps) {
      val ry = r.sampleHeight(px, pz) ?: continue
      if (ry <= stepMax && ry > bestY) bestY = ry
    }
    for (box in colliders) {
      if (!box.blocksPlayer) continue
      if (px >= box.minX - 0.14f && px <= box.maxX + 0.14f &&
        pz >= box.minZ - 0.14f && pz <= box.maxZ + 0.14f
      ) {
        if (box.maxY <= stepMax && box.maxY > bestY) {
          bestY = box.maxY
        }
      }
    }
    return bestY
  }

  fun hasLowCeiling(
    px: Float, py: Float, pz: Float, radius: Float,
    colliders: List<AABB>,
  ): Boolean {
    val standHeadY = py + 1.66f
    val crouchHeadY = py + 0.92f
    for (box in colliders) {
      if (!box.blocksPlayer) continue
      if (px + radius > box.minX && px - radius < box.maxX &&
        pz + radius > box.minZ && pz - radius < box.maxZ
      ) {
        if (box.minY > crouchHeadY && box.minY < standHeadY + 0.08f) {
          return true
        }
      }
    }
    return false
  }

  fun raycastWorld(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    maxDist: Float,
    colliders: List<AABB>,
    includeGroundPlane: Boolean,
  ): Float {
    var best = maxDist
    if (includeGroundPlane && dy < -1e-5f) {
      val tg = -oy / dy
      if (tg >= 0f && tg < best) best = tg
    }
    for (box in colliders) {
      if (!box.blocksBullets) continue
      val t = Math3D.rayIntersectsAABB(ox, oy, oz, dx, dy, dz, box, best)
      if (t >= 0f && t < best) best = t
    }
    return best
  }
}
