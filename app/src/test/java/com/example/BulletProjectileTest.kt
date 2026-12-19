package com.example

import com.example.game.engine.EnemyProjectile
import com.example.game.engine.Math3D
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Test

class BulletProjectileTest {

  private fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
    val tx = m[0] * x + m[4] * y + m[8] * z + m[12]
    val ty = m[1] * x + m[5] * y + m[9] * z + m[13]
    val tz = m[2] * x + m[6] * y + m[10] * z + m[14]
    return Triple(tx, ty, tz)
  }

  private fun dot(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float =
    ax * bx + ay * by + az * bz

  private fun determinant3x3(m: FloatArray): Float {
    val a = m[0]; val b = m[4]; val c = m[8]
    val d = m[1]; val e = m[5]; val f = m[9]
    val g = m[2]; val h = m[6]; val i = m[10]
    return a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
  }

  @Test
  fun buildAlignedTransform_alignsLocalZAndStaysOrthonormal() {
    val directions = listOf(
      Triple(0f, 0f, -1f),   // forward -Z
      Triple(0f, 0f, 1f),    // reversed +Z
      Triple(1f, 0f, 0f),    // +X
      Triple(-1f, 0f, 0f),   // -X
      Triple(0f, 1f, 0f),    // straight up +Y (gimbal check)
      Triple(0f, -1f, 0f),   // straight down -Y (gimbal check)
      Triple(0.3f, 0.7f, -0.5f), // diagonal
      Triple(-2f, 0.1f, 3f),     // unnormalized input
    )

    val mat = FloatArray(16)
    val px = 4.5f
    val py = 2.25f
    val pz = -7.0f

    for ((dx, dy, dz) in directions) {
      val len = sqrt(dx * dx + dy * dy + dz * dz)
      val ndx = dx / len
      val ndy = dy / len
      val ndz = dz / len

      Math3D.buildAlignedTransform(px, py, pz, dx, dy, dz, mat)

      // Exact translation
      assertEquals(px, mat[12], 1e-5f)
      assertEquals(py, mat[13], 1e-5f)
      assertEquals(pz, mat[14], 1e-5f)
      assertEquals(1f, mat[15], 1e-5f)

      // Local +Z bullet tip aligns with normalized travel direction
      val (tx, ty, tz) = transformPoint(mat, 0f, 0f, 1f)
      assertEquals(px + ndx, tx, 1e-5f)
      assertEquals(py + ndy, ty, 1e-5f)
      assertEquals(pz + ndz, tz, 1e-5f)

      // Unit-length orthogonal basis vectors
      val rx = mat[0]; val ry = mat[1]; val rz = mat[2]
      val ux = mat[4]; val uy = mat[5]; val uz = mat[6]
      val fx = mat[8]; val fy = mat[9]; val fz = mat[10]

      assertEquals(1f, sqrt(rx * rx + ry * ry + rz * rz), 1e-5f)
      assertEquals(1f, sqrt(ux * ux + uy * uy + uz * uz), 1e-5f)
      assertEquals(1f, sqrt(fx * fx + fy * fy + fz * fz), 1e-5f)

      assertEquals(0f, abs(dot(rx, ry, rz, ux, uy, uz)), 1e-5f)
      assertEquals(0f, abs(dot(rx, ry, rz, fx, fy, fz)), 1e-5f)
      assertEquals(0f, abs(dot(ux, uy, uz, fx, fy, fz)), 1e-5f)

      // Right-handed (no mirroring/inversion)
      assertEquals(1f, determinant3x3(mat), 1e-5f)
    }
  }

  @Test
  fun enemyProjectile_resetOverwritesAllFieldsForPooling() {
    val proj = EnemyProjectile(
      x = 1f, y = 2f, z = 3f,
      dirX = 1f, dirY = 0f, dirZ = 0f,
      speed = 10f, life = 0.2f, consumed = true,
    )

    proj.reset(
      x = -5f, y = 3.5f, z = 8f,
      dirX = 0f, dirY = -0.2f, dirZ = -0.98f,
      speed = 32f, life = 1.8f,
    )

    assertEquals(-5f, proj.x, 1e-5f)
    assertEquals(3.5f, proj.y, 1e-5f)
    assertEquals(8f, proj.z, 1e-5f)
    assertEquals(0f, proj.dirX, 1e-5f)
    assertEquals(-0.2f, proj.dirY, 1e-5f)
    assertEquals(-0.98f, proj.dirZ, 1e-5f)
    assertEquals(32f, proj.speed, 1e-5f)
    assertEquals(1.8f, proj.life, 1e-5f)
    assertEquals(false, proj.consumed)
  }
}
