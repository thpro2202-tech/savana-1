package com.example.game.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interleaved static/reusable mesh:
 * pos(3) + normal(3) + uv(2) + color(4) = 12 floats (48 bytes) per vertex.
 */
class Mesh(vertices: FloatArray, indices: IntArray) {
  private val vao: Int
  private val vbo: Int
  private val ebo: Int
  val indexCount: Int = indices.size

  init {
    val vaos = IntArray(1)
    val vbos = IntArray(1)
    val ebos = IntArray(1)
    GLES30.glGenVertexArrays(1, vaos, 0)
    GLES30.glGenBuffers(1, vbos, 0)
    GLES30.glGenBuffers(1, ebos, 0)
    vao = vaos[0]
    vbo = vbos[0]
    ebo = ebos[0]

    val vb: FloatBuffer =
      ByteBuffer.allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .put(vertices)
    vb.position(0)

    val ib: IntBuffer =
      ByteBuffer.allocateDirect(indices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asIntBuffer()
        .put(indices)
    ib.position(0)

    GLES30.glBindVertexArray(vao)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vb, GLES30.GL_STATIC_DRAW)

    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
    GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

    val stride = 12 * 4
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
    GLES30.glEnableVertexAttribArray(1)
    GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
    GLES30.glEnableVertexAttribArray(2)
    GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
    GLES30.glEnableVertexAttribArray(3)
    GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, stride, 8 * 4)

    GLES30.glBindVertexArray(0)
  }

  fun draw() {
    GLES30.glBindVertexArray(vao)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
  }

  fun release() {
    GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
    GLES30.glDeleteBuffers(1, intArrayOf(vbo, ebo), 0)
  }
}

/**
 * Rich procedural 3D geometry builder supporting textured boxes, sloped ramps,
 * cylinders, tapered barrels/cones, spheres, curved katana blades, and sky domes.
 */
class MeshBuilder {
  private val verts = ArrayList<Float>(1024)
  private val idx = ArrayList<Int>(1536)

  private fun vert(
    px: Float, py: Float, pz: Float,
    nx: Float, ny: Float, nz: Float,
    u: Float, v: Float,
    r: Float, g: Float, b: Float, a: Float = 1f,
  ): Int {
    val id = verts.size / 12
    verts.add(px); verts.add(py); verts.add(pz)
    verts.add(nx); verts.add(ny); verts.add(nz)
    verts.add(u); verts.add(v)
    verts.add(r); verts.add(g); verts.add(b); verts.add(a)
    return id
  }

  private fun quad(
    p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
    nx: Float, ny: Float, nz: Float,
    uMax: Float, vMax: Float,
    r: Float, g: Float, b: Float, a: Float = 1f,
  ) {
    val i0 = vert(p0[0], p0[1], p0[2], nx, ny, nz, 0f, vMax, r, g, b, a)
    val i1 = vert(p1[0], p1[1], p1[2], nx, ny, nz, uMax, vMax, r, g, b, a)
    val i2 = vert(p2[0], p2[1], p2[2], nx, ny, nz, uMax, 0f, r, g, b, a)
    val i3 = vert(p3[0], p3[1], p3[2], nx, ny, nz, 0f, 0f, r, g, b, a)
    idx.add(i0); idx.add(i1); idx.add(i2)
    idx.add(i0); idx.add(i2); idx.add(i3)
  }

  /** Axis-aligned box with automatic world-space UV tiling scale */
  fun addBox(
    minX: Float, minY: Float, minZ: Float,
    maxX: Float, maxY: Float, maxZ: Float,
    uvScale: Float = 0.5f,
    r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f,
    skipBottom: Boolean = false,
  ) {
    val dx = (maxX - minX) * uvScale
    val dy = (maxY - minY) * uvScale
    val dz = (maxZ - minZ) * uvScale

    // Front (+Z)
    quad(
      floatArrayOf(minX, minY, maxZ), floatArrayOf(maxX, minY, maxZ),
      floatArrayOf(maxX, maxY, maxZ), floatArrayOf(minX, maxY, maxZ),
      0f, 0f, 1f, dx, dy, r, g, b, a,
    )
    // Back (-Z)
    quad(
      floatArrayOf(maxX, minY, minZ), floatArrayOf(minX, minY, minZ),
      floatArrayOf(minX, maxY, minZ), floatArrayOf(maxX, maxY, minZ),
      0f, 0f, -1f, dx, dy, r, g, b, a,
    )
    // Right (+X)
    quad(
      floatArrayOf(maxX, minY, maxZ), floatArrayOf(maxX, minY, minZ),
      floatArrayOf(maxX, maxY, minZ), floatArrayOf(maxX, maxY, maxZ),
      1f, 0f, 0f, dz, dy, r, g, b, a,
    )
    // Left (-X)
    quad(
      floatArrayOf(minX, minY, minZ), floatArrayOf(minX, minY, maxZ),
      floatArrayOf(minX, maxY, maxZ), floatArrayOf(minX, maxY, minZ),
      -1f, 0f, 0f, dz, dy, r, g, b, a,
    )
    // Top (+Y)
    quad(
      floatArrayOf(minX, maxY, maxZ), floatArrayOf(maxX, maxY, maxZ),
      floatArrayOf(maxX, maxY, minZ), floatArrayOf(minX, maxY, minZ),
      0f, 1f, 0f, dx, dz, r, g, b, a,
    )
    // Bottom (-Y)
    if (!skipBottom) {
      quad(
        floatArrayOf(minX, minY, minZ), floatArrayOf(maxX, minY, minZ),
        floatArrayOf(maxX, minY, maxZ), floatArrayOf(minX, minY, maxZ),
        0f, -1f, 0f, dx, dz, r, g, b, a,
      )
    }
  }

  /** Box centered at (cx, cy, cz) with full dimensions (sx, sy, sz) and exact 0..1 UVs per face */
  fun addCenteredBox(
    cx: Float, cy: Float, cz: Float,
    sx: Float, sy: Float, sz: Float,
    r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f,
    uvExact: Boolean = true,
    uvScale: Float = 1f,
  ) {
    val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
    if (uvExact) {
      val x0 = cx - hx; val x1 = cx + hx
      val y0 = cy - hy; val y1 = cy + hy
      val z0 = cz - hz; val z1 = cz + hz
      quad(floatArrayOf(x0,y0,z1), floatArrayOf(x1,y0,z1), floatArrayOf(x1,y1,z1), floatArrayOf(x0,y1,z1), 0f,0f,1f, uvScale,uvScale, r,g,b,a)
      quad(floatArrayOf(x1,y0,z0), floatArrayOf(x0,y0,z0), floatArrayOf(x0,y1,z0), floatArrayOf(x1,y1,z0), 0f,0f,-1f, uvScale,uvScale, r,g,b,a)
      quad(floatArrayOf(x1,y0,z1), floatArrayOf(x1,y0,z0), floatArrayOf(x1,y1,z0), floatArrayOf(x1,y1,z1), 1f,0f,0f, uvScale,uvScale, r,g,b,a)
      quad(floatArrayOf(x0,y0,z0), floatArrayOf(x0,y0,z1), floatArrayOf(x0,y1,z1), floatArrayOf(x0,y1,z0), -1f,0f,0f, uvScale,uvScale, r,g,b,a)
      quad(floatArrayOf(x0,y1,z1), floatArrayOf(x1,y1,z1), floatArrayOf(x1,y1,z0), floatArrayOf(x0,y1,z0), 0f,1f,0f, uvScale,uvScale, r,g,b,a)
      quad(floatArrayOf(x0,y0,z0), floatArrayOf(x1,y0,z0), floatArrayOf(x1,y0,z1), floatArrayOf(x0,y0,z1), 0f,-1f,0f, uvScale,uvScale, r,g,b,a)
    } else {
      addBox(cx - hx, cy - hy, cz - hz, cx + hx, cy + hy, cz + hz, uvScale, r, g, b, a)
    }
  }

  /** Flat horizontal ground quad */
  fun addGroundPlane(
    minX: Float, minZ: Float, maxX: Float, maxZ: Float,
    y: Float, uvScale: Float = 0.2f,
    r: Float = 1f, g: Float = 1f, b: Float = 1f,
  ) {
    quad(
      floatArrayOf(minX, y, maxZ), floatArrayOf(maxX, y, maxZ),
      floatArrayOf(maxX, y, minZ), floatArrayOf(minX, y, minZ),
      0f, 1f, 0f, (maxX - minX) * uvScale, (maxZ - minZ) * uvScale, r, g, b, 1f,
    )
  }

  /** Sloped wedge ramp mesh matching RampSurface */
  fun addRamp(ramp: RampSurface, uvScale: Float = 0.4f, r: Float = 1f, g: Float = 1f, b: Float = 1f) {
    val x0 = ramp.minX; val x1 = ramp.maxX
    val z0 = ramp.minZ; val z1 = ramp.maxZ
    val yLo = ramp.startY; val yHi = ramp.endY

    val p00: FloatArray; val p10: FloatArray; val p11: FloatArray; val p01: FloatArray
    when (ramp.axis) {
      "X+" -> {
        p00 = floatArrayOf(x0, yLo, z1); p10 = floatArrayOf(x1, yHi, z1)
        p11 = floatArrayOf(x1, yHi, z0); p01 = floatArrayOf(x0, yLo, z0)
      }
      "X-" -> {
        p00 = floatArrayOf(x0, yHi, z1); p10 = floatArrayOf(x1, yLo, z1)
        p11 = floatArrayOf(x1, yLo, z0); p01 = floatArrayOf(x0, yHi, z0)
      }
      "Z+" -> {
        p00 = floatArrayOf(x0, yHi, z1); p10 = floatArrayOf(x1, yHi, z1)
        p11 = floatArrayOf(x1, yLo, z0); p01 = floatArrayOf(x0, yLo, z0)
      }
      else -> {
        p00 = floatArrayOf(x0, yLo, z1); p10 = floatArrayOf(x1, yLo, z1)
        p11 = floatArrayOf(x1, yHi, z0); p01 = floatArrayOf(x0, yHi, z0)
      }
    }

    // Slope normal via cross product
    val ux = p10[0] - p00[0]; val uy = p10[1] - p00[1]; val uz = p10[2] - p00[2]
    val vx = p01[0] - p00[0]; val vy = p01[1] - p00[1]; val vz = p01[2] - p00[2]
    var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
    val nl = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
    nx /= nl; ny /= nl; nz /= nl
    quad(p00, p10, p11, p01, nx, ny, nz, (x1 - x0) * uvScale, (z1 - z0) * uvScale, r, g, b)

    // Solid side skirts so the ramp looks substantial from underneath
    val base = minOf(yLo, yHi) - 0.1f
    quad(floatArrayOf(x0, base, z1), floatArrayOf(x1, base, z1), p10, p00, 0f, 0f, 1f, (x1 - x0) * uvScale, 1f, r * 0.85f, g * 0.85f, b * 0.85f)
    quad(floatArrayOf(x1, base, z0), floatArrayOf(x0, base, z0), p01, p11, 0f, 0f, -1f, (x1 - x0) * uvScale, 1f, r * 0.85f, g * 0.85f, b * 0.85f)
    quad(floatArrayOf(x1, base, z1), floatArrayOf(x1, base, z0), p11, p10, 1f, 0f, 0f, (z1 - z0) * uvScale, 1f, r * 0.8f, g * 0.8f, b * 0.8f)
    quad(floatArrayOf(x0, base, z0), floatArrayOf(x0, base, z1), p00, p01, -1f, 0f, 0f, (z1 - z0) * uvScale, 1f, r * 0.8f, g * 0.8f, b * 0.8f)
  }

  /** Cylinder / frustum along Y axis */
  fun addCylinderY(
    cx: Float, minY: Float, cz: Float,
    rBottom: Float, rTop: Float, height: Float,
    segments: Int = 12,
    r: Float = 1f, g: Float = 1f, b: Float = 1f,
    caps: Boolean = true,
  ) {
    val maxY = minY + height
    val slope = (rBottom - rTop) / height.coerceAtLeast(1e-4f)
    val startIdx = verts.size / 12

    for (i in 0..segments) {
      val a = (i.toFloat() / segments * 2f * PI).toFloat()
      val ca = cos(a); val sa = sin(a)
      val u = i.toFloat() / segments
      val nx = ca; val ny = slope; val nz = sa
      val nl = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
      vert(cx + ca * rBottom, minY, cz + sa * rBottom, nx / nl, ny / nl, nz / nl, u, 1f, r, g, b)
      vert(cx + ca * rTop, maxY, cz + sa * rTop, nx / nl, ny / nl, nz / nl, u, 0f, r, g, b)
    }
    for (i in 0 until segments) {
      val i0 = startIdx + i * 2
      val i1 = i0 + 1
      val i2 = i0 + 2
      val i3 = i0 + 3
      idx.add(i0); idx.add(i2); idx.add(i1)
      idx.add(i1); idx.add(i2); idx.add(i3)
    }
    if (caps && rTop > 1e-4f) {
      val cTop = vert(cx, maxY, cz, 0f, 1f, 0f, 0.5f, 0.5f, r, g, b)
      for (i in 0 until segments) {
        val a0 = (i.toFloat() / segments * 2f * PI).toFloat()
        val a1 = ((i + 1).toFloat() / segments * 2f * PI).toFloat()
        val v0 = vert(cx + cos(a0) * rTop, maxY, cz + sin(a0) * rTop, 0f, 1f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f, r, g, b)
        val v1 = vert(cx + cos(a1) * rTop, maxY, cz + sin(a1) * rTop, 0f, 1f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f, r, g, b)
        idx.add(cTop); idx.add(v1); idx.add(v0)
      }
    }
    if (caps && rBottom > 1e-4f) {
      val cBot = vert(cx, minY, cz, 0f, -1f, 0f, 0.5f, 0.5f, r * 0.85f, g * 0.85f, b * 0.85f)
      for (i in 0 until segments) {
        val a0 = (i.toFloat() / segments * 2f * PI).toFloat()
        val a1 = ((i + 1).toFloat() / segments * 2f * PI).toFloat()
        val v0 = vert(cx + cos(a0) * rBottom, minY, cz + sin(a0) * rBottom, 0f, -1f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f, r * 0.85f, g * 0.85f, b * 0.85f)
        val v1 = vert(cx + cos(a1) * rBottom, minY, cz + sin(a1) * rBottom, 0f, -1f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f, r * 0.85f, g * 0.85f, b * 0.85f)
        idx.add(cBot); idx.add(v0); idx.add(v1)
      }
    }
  }

  /** Cylinder aligned along Z axis (ideal for gun barrels, scopes, suppressors) */
  fun addCylinderZ(
    cx: Float, cy: Float, zStart: Float, zEnd: Float,
    rStart: Float, rEnd: Float,
    segments: Int = 10,
    r: Float = 1f, g: Float = 1f, b: Float = 1f,
    caps: Boolean = true,
  ) {
    val startIdx = verts.size / 12
    for (i in 0..segments) {
      val a = (i.toFloat() / segments * 2f * PI).toFloat()
      val ca = cos(a); val sa = sin(a)
      val u = i.toFloat() / segments
      vert(cx + ca * rStart, cy + sa * rStart, zStart, ca, sa, 0f, u, 0f, r, g, b)
      vert(cx + ca * rEnd, cy + sa * rEnd, zEnd, ca, sa, 0f, u, 1f, r, g, b)
    }
    for (i in 0 until segments) {
      val i0 = startIdx + i * 2
      idx.add(i0); idx.add(i0 + 1); idx.add(i0 + 2)
      idx.add(i0 + 1); idx.add(i0 + 3); idx.add(i0 + 2)
    }
    if (caps) {
      val c0 = vert(cx, cy, zStart, 0f, 0f, -1f, 0.5f, 0.5f, r * 0.9f, g * 0.9f, b * 0.9f)
      val c1 = vert(cx, cy, zEnd, 0f, 0f, 1f, 0.5f, 0.5f, r * 0.9f, g * 0.9f, b * 0.9f)
      for (i in 0 until segments) {
        val a0 = (i.toFloat() / segments * 2f * PI).toFloat()
        val a1 = ((i + 1).toFloat() / segments * 2f * PI).toFloat()
        val v0 = vert(cx + cos(a0) * rStart, cy + sin(a0) * rStart, zStart, 0f, 0f, -1f, 0.5f, 0.5f, r * 0.9f, g * 0.9f, b * 0.9f)
        val v1 = vert(cx + cos(a1) * rStart, cy + sin(a1) * rStart, zStart, 0f, 0f, -1f, 0.5f, 0.5f, r * 0.9f, g * 0.9f, b * 0.9f)
        idx.add(c0); idx.add(v0); idx.add(v1)
        val w0 = vert(cx + cos(a0) * rEnd, cy + sin(a0) * rEnd, zEnd, 0f, 0f, 1f, 0.5f, 0.5f, r * 0.9f, g * 0.9f, b * 0.9f)
        val w1 = vert(cx + cos(a1) * rEnd, cy + sin(a1) * rEnd, zEnd, 0f, 0f, 1f, 0.5f, 0.5f, r * 0.9f, g * 0.9f, b * 0.9f)
        idx.add(c1); idx.add(w1); idx.add(w0)
      }
    }
  }

  /** Stylized low-poly sphere (for savanna foliage, boulders, helmet domes) */
  fun addSphere(
    cx: Float, cy: Float, cz: Float,
    rx: Float, ry: Float, rz: Float,
    rings: Int = 6, sectors: Int = 10,
    r: Float = 1f, g: Float = 1f, b: Float = 1f,
  ) {
    val startIdx = verts.size / 12
    for (ri in 0..rings) {
      val v = ri.toFloat() / rings
      val phi = (v * PI).toFloat()
      val sp = sin(phi); val cp = cos(phi)
      for (si in 0..sectors) {
        val u = si.toFloat() / sectors
        val th = (u * 2f * PI).toFloat()
        val nx = sp * cos(th)
        val ny = cp
        val nz = sp * sin(th)
        vert(cx + nx * rx, cy + ny * ry, cz + nz * rz, nx, ny, nz, u, v, r, g, b)
      }
    }
    val stride = sectors + 1
    for (ri in 0 until rings) {
      for (si in 0 until sectors) {
        val a = startIdx + ri * stride + si
        val bIdx = a + stride
        idx.add(a); idx.add(a + 1); idx.add(bIdx)
        idx.add(a + 1); idx.add(bIdx + 1); idx.add(bIdx)
      }
    }
  }

  /** Slightly tapered curved katana blade segments extending along -Z */
  fun addKatanaBlade(
    segments: Int = 8,
    length: Float = 0.72f,
    r: Float = 0.88f, g: Float = 0.91f, b: Float = 0.95f,
  ) {
    val spineCol = floatArrayOf(0.55f, 0.59f, 0.64f)
    for (i in 0 until segments) {
      val t0 = i.toFloat() / segments
      val t1 = (i + 1).toFloat() / segments
      val z0 = -t0 * length
      val z1 = -t1 * length
      val curve0 = t0 * t0 * 0.055f
      val curve1 = t1 * t1 * 0.055f
      val h0 = 0.022f * (1f - t0 * 0.45f)
      val h1 = 0.022f * (1f - t1 * 0.45f)
      val tipZ1 = if (i == segments - 1) z1 - 0.045f else z1
      val edgeY0 = curve0 - h0 * 0.5f
      val edgeY1 = if (i == segments - 1) curve1 + h1 * 0.5f else curve1 - h1 * 0.5f
      val spineY0 = curve0 + h0 * 0.5f
      val spineY1 = curve1 + h1 * 0.5f
      val w = 0.0045f * (1f - t0 * 0.55f)
      // Right bright beveled edge
      quad(
        floatArrayOf(0f, edgeY0, z0), floatArrayOf(w, spineY0 * 0.6f + edgeY0 * 0.4f, z0),
        floatArrayOf(w * 0.8f, spineY1 * 0.6f + edgeY1 * 0.4f, tipZ1), floatArrayOf(0f, edgeY1, tipZ1),
        0.92f, -0.35f, 0f, 1f, 1f, r, g, b,
      )
      // Left bright beveled edge
      quad(
        floatArrayOf(-w, spineY0 * 0.6f + edgeY0 * 0.4f, z0), floatArrayOf(0f, edgeY0, z0),
        floatArrayOf(0f, edgeY1, tipZ1), floatArrayOf(-w * 0.8f, spineY1 * 0.6f + edgeY1 * 0.4f, tipZ1),
        -0.92f, -0.35f, 0f, 1f, 1f, r, g, b,
      )
      // Right spine flat
      quad(
        floatArrayOf(w, spineY0 * 0.6f + edgeY0 * 0.4f, z0), floatArrayOf(w * 0.8f, spineY0, z0),
        floatArrayOf(w * 0.65f, spineY1, tipZ1), floatArrayOf(w * 0.8f, spineY1 * 0.6f + edgeY1 * 0.4f, tipZ1),
        1f, 0.1f, 0f, 1f, 1f, spineCol[0], spineCol[1], spineCol[2],
      )
      // Left spine flat
      quad(
        floatArrayOf(-w * 0.8f, spineY0, z0), floatArrayOf(-w, spineY0 * 0.6f + edgeY0 * 0.4f, z0),
        floatArrayOf(-w * 0.8f, spineY1 * 0.6f + edgeY1 * 0.4f, tipZ1), floatArrayOf(-w * 0.65f, spineY1, tipZ1),
        -1f, 0.1f, 0f, 1f, 1f, spineCol[0], spineCol[1], spineCol[2],
      )
      // Top ridge
      quad(
        floatArrayOf(w * 0.8f, spineY0, z0), floatArrayOf(-w * 0.8f, spineY0, z0),
        floatArrayOf(-w * 0.65f, spineY1, tipZ1), floatArrayOf(w * 0.65f, spineY1, tipZ1),
        0f, 1f, 0f, 1f, 1f, spineCol[0] * 0.9f, spineCol[1] * 0.9f, spineCol[2] * 0.9f,
      )
    }
  }

  /**
   * Smooth lathed 3D bullet oriented along local +Z:
   * beveled boat-tail rear -> elongated cylindrical body -> rounded tapered ogive front tip.
   * Uses warm metallic brass & copper-jacketed shading with accurate outward surface normals.
   */
  fun addBulletProfileZ(segments: Int = 10) {
    // Profile rings: (z, radius, r, g, b)
    val rings = arrayOf(
      floatArrayOf(-0.145f, 0.000f, 0.44f, 0.36f, 0.24f), // Rear base center cap
      floatArrayOf(-0.145f, 0.017f, 0.62f, 0.50f, 0.30f), // Beveled boat-tail edge
      floatArrayOf(-0.125f, 0.024f, 0.84f, 0.70f, 0.42f), // Start of cylindrical body (brass)
      floatArrayOf( 0.010f, 0.024f, 0.88f, 0.74f, 0.46f), // End of cylindrical body
      floatArrayOf( 0.036f, 0.021f, 0.92f, 0.64f, 0.36f), // Ogive curve 1 (copper jacket)
      floatArrayOf( 0.062f, 0.016f, 0.95f, 0.60f, 0.32f), // Ogive curve 2
      floatArrayOf( 0.084f, 0.010f, 0.98f, 0.64f, 0.34f), // Ogive curve 3
      floatArrayOf( 0.098f, 0.0045f, 1.00f, 0.72f, 0.40f), // Rounded nose shoulder
      floatArrayOf( 0.105f, 0.000f, 1.00f, 0.80f, 0.50f), // Rounded front tip pole
    )

    val startIdx = verts.size / 12
    val ringCount = rings.size
    val stride = segments + 1

    for (ri in 0 until ringCount) {
      val z = rings[ri][0]
      val rad = rings[ri][1]
      val cr = rings[ri][2]
      val cg = rings[ri][3]
      val cb = rings[ri][4]
      val v = ri.toFloat() / (ringCount - 1)

      // Compute smooth radial/axial normal from neighboring profile points
      val prev = rings[(ri - 1).coerceAtLeast(0)]
      val next = rings[(ri + 1).coerceAtMost(ringCount - 1)]
      val dz = next[0] - prev[0]
      val dr = next[1] - prev[1]
      // Outward tangent perpendicular in (r, z) plane: (dz, -dr)
      val nRad = dz
      val nZ = -dr
      val nl = kotlin.math.sqrt(nRad * nRad + nZ * nZ).coerceAtLeast(1e-6f)
      val rn = if (ri == 0) 0f else if (ri == ringCount - 1) 0f else nRad / nl
      val zn = if (ri == 0) -1f else if (ri == ringCount - 1) 1f else nZ / nl

      for (si in 0..segments) {
        val u = si.toFloat() / segments
        val a = (u * 2f * PI).toFloat()
        val ca = cos(a)
        val sa = sin(a)
        vert(
          px = ca * rad,
          py = sa * rad,
          pz = z,
          nx = ca * rn,
          ny = sa * rn,
          nz = zn,
          u = u,
          v = v,
          r = cr,
          g = cg,
          b = cb,
        )
      }
    }

    for (ri in 0 until ringCount - 1) {
      for (si in 0 until segments) {
        val a = startIdx + ri * stride + si
        val bIdx = a + stride
        idx.add(a); idx.add(a + 1); idx.add(bIdx)
        idx.add(a + 1); idx.add(bIdx + 1); idx.add(bIdx)
      }
    }
  }

  fun isEmpty(): Boolean = idx.isEmpty()

  fun build(): Mesh = Mesh(verts.toFloatArray(), idx.toIntArray())
}

object PrimitiveMeshes {
  fun createSkySphere(): Mesh {
    val mb = MeshBuilder()
    mb.addSphere(0f, 0f, 0f, 1f, 1f, 1f, rings = 12, sectors = 24)
    return mb.build()
  }

  fun createUnitCube(): Mesh {
    val mb = MeshBuilder()
    mb.addCenteredBox(0f, 0f, 0f, 1f, 1f, 1f)
    return mb.build()
  }

  fun createBulletMesh(): Mesh {
    val mb = MeshBuilder()
    mb.addBulletProfileZ(segments = 10)
    return mb.build()
  }
}
