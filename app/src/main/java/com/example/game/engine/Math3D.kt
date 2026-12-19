package com.example.game.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
  fun set(nx: Float, ny: Float, nz: Float): Vec3 {
    x = nx
    y = ny
    z = nz
    return this
  }

  fun copyFrom(o: Vec3): Vec3 {
    x = o.x
    y = o.y
    z = o.z
    return this
  }

  fun length(): Float = sqrt(x * x + y * y + z * z)

  fun lengthXZ(): Float = sqrt(x * x + z * z)

  fun normalize(): Vec3 {
    val l = length()
    if (l > 1e-6f) {
      x /= l
      y /= l
      z /= l
    }
    return this
  }
}

data class AABB(
  val minX: Float,
  val minY: Float,
  val minZ: Float,
  val maxX: Float,
  val maxY: Float,
  val maxZ: Float,
  val blocksBullets: Boolean = true,
  val blocksPlayer: Boolean = true,
) {
  val centerX get() = (minX + maxX) * 0.5f
  val centerY get() = (minY + maxY) * 0.5f
  val centerZ get() = (minZ + maxZ) * 0.5f

  fun intersectsSphere(cx: Float, cy: Float, cz: Float, r: Float): Boolean {
    val dx = max(minX - cx, max(0f, cx - maxX))
    val dy = max(minY - cy, max(0f, cy - maxY))
    val dz = max(minZ - cz, max(0f, cz - maxZ))
    return dx * dx + dy * dy + dz * dz < r * r
  }
}

/**
 * Walkable sloped ramp aligned to either X or Z axis so the player can smoothly
 * climb staircases, warehouse catwalks, and the guard watchtower.
 */
data class RampSurface(
  val minX: Float,
  val maxX: Float,
  val minZ: Float,
  val maxZ: Float,
  val startY: Float,
  val endY: Float,
  /** "X+", "X-", "Z+", "Z-" indicating which direction increases height */
  val axis: String,
) {
  fun sampleHeight(px: Float, pz: Float, pad: Float = 0.15f): Float? {
    if (px < minX - pad || px > maxX + pad || pz < minZ - pad || pz > maxZ + pad) return null
    val t =
      when (axis) {
        "X+" -> ((px - minX) / (maxX - minX).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        "X-" -> ((maxX - px) / (maxX - minX).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        "Z+" -> ((pz - minZ) / (maxZ - minZ).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        "Z-" -> ((maxZ - pz) / (maxZ - minZ).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        else -> 0f
      }
    return startY + (endY - startY) * t
  }
}

object Math3D {
  const val DEG_TO_RAD = (PI / 180.0).toFloat()
  const val RAD_TO_DEG = (180.0 / PI).toFloat()

  fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

  fun clamp(v: Float, lo: Float, hi: Float): Float = max(lo, min(hi, v))

  /** Frame-rate independent exponential smoothing factor */
  fun smoothFactor(sharpness: Float, dt: Float): Float =
    1f - kotlin.math.exp((-sharpness * dt).toDouble()).toFloat()

  fun forwardFromYawPitch(yawDeg: Float, pitchDeg: Float, out: Vec3): Vec3 {
    val yr = yawDeg * DEG_TO_RAD
    val pr = pitchDeg * DEG_TO_RAD
    val cp = cos(pr)
    out.x = -sin(yr) * cp
    out.y = sin(pr)
    out.z = -cos(yr) * cp
    return out
  }

  /**
   * Builds a right-handed 4x4 column-major transform matrix whose local +Z axis aligns
   * exactly with normalized direction (dx, dy, dz) and origin sits at (px, py, pz).
   * Gimbal-free even for vertical shots.
   */
  fun buildAlignedTransform(
    px: Float, py: Float, pz: Float,
    dx: Float, dy: Float, dz: Float,
    out: FloatArray,
  ) {
    val fl = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
    val fx = dx / fl; val fy = dy / fl; val fz = dz / fl

    // Pick a stable reference up vector non-parallel to forward
    val upRefX = if (kotlin.math.abs(fy) > 0.95f) 1f else 0f
    val upRefY = if (kotlin.math.abs(fy) > 0.95f) 0f else 1f
    val upRefZ = 0f

    // right = normalize(upRef x forward)
    var rx = upRefY * fz - upRefZ * fy
    var ry = upRefZ * fx - upRefX * fz
    var rz = upRefX * fy - upRefY * fx
    val rl = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-6f)
    rx /= rl; ry /= rl; rz /= rl

    // up = forward x right
    val ux = fy * rz - fz * ry
    val uy = fz * rx - fx * rz
    val uz = fx * ry - fy * rx

    out[0] = rx;  out[1] = ry;  out[2] = rz;  out[3] = 0f
    out[4] = ux;  out[5] = uy;  out[6] = uz;  out[7] = 0f
    out[8] = fx;  out[9] = fy;  out[10] = fz; out[11] = 0f
    out[12] = px; out[13] = py; out[14] = pz; out[15] = 1f
  }

  /** Slab method ray-AABB intersection. Returns distance t >= 0 or -1f on miss. */
  fun rayIntersectsAABB(
    ox: Float,
    oy: Float,
    oz: Float,
    dx: Float,
    dy: Float,
    dz: Float,
    box: AABB,
    maxDist: Float,
  ): Float {
    var tmin = 0f
    var tmax = maxDist

    if (kotlin.math.abs(dx) < 1e-6f) {
      if (ox < box.minX || ox > box.maxX) return -1f
    } else {
      val inv = 1f / dx
      var t1 = (box.minX - ox) * inv
      var t2 = (box.maxX - ox) * inv
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tmin = max(tmin, t1)
      tmax = min(tmax, t2)
      if (tmin > tmax) return -1f
    }

    if (kotlin.math.abs(dy) < 1e-6f) {
      if (oy < box.minY || oy > box.maxY) return -1f
    } else {
      val inv = 1f / dy
      var t1 = (box.minY - oy) * inv
      var t2 = (box.maxY - oy) * inv
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tmin = max(tmin, t1)
      tmax = min(tmax, t2)
      if (tmin > tmax) return -1f
    }

    if (kotlin.math.abs(dz) < 1e-6f) {
      if (oz < box.minZ || oz > box.maxZ) return -1f
    } else {
      val inv = 1f / dz
      var t1 = (box.minZ - oz) * inv
      var t2 = (box.maxZ - oz) * inv
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      tmin = max(tmin, t1)
      tmax = min(tmax, t2)
      if (tmin > tmax) return -1f
    }

    return if (tmin >= 0f && tmin <= maxDist) tmin else -1f
  }

  /** Ray-sphere intersection. Returns hit distance >= 0 or -1f on miss. */
  fun rayIntersectsSphere(
    ox: Float,
    oy: Float,
    oz: Float,
    dx: Float,
    dy: Float,
    dz: Float,
    cx: Float,
    cy: Float,
    cz: Float,
    radius: Float,
    maxDist: Float,
  ): Float {
    val lx = ox - cx
    val ly = oy - cy
    val lz = oz - cz
    val b = lx * dx + ly * dy + lz * dz
    val c = lx * lx + ly * ly + lz * lz - radius * radius
    if (c > 0f && b > 0f) return -1f
    val disc = b * b - c
    if (disc < 0f) return -1f
    var t = -b - sqrt(disc)
    if (t < 0f) t = 0f
    return if (t <= maxDist) t else -1f
  }
}
