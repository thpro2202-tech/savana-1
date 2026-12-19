package com.example.game.engine

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * CPU-parsed binary glTF 2.0 geometry ready for instant upload on the GL thread.
 */
class RawGlbModel(
  val opaqueVerts: FloatArray,
  val opaqueIndices: IntArray,
  val glassVerts: FloatArray?,
  val glassIndices: IntArray?,
  val glassCenterX: Float,
  val glassCenterY: Float,
  val glassCenterZ: Float,
  val minX: Float, val minY: Float, val minZ: Float,
  val maxX: Float, val maxY: Float, val maxZ: Float,
) {
  fun uploadToGl(): LoadedGlbModel {
    val opaqueMesh = Mesh(opaqueVerts, opaqueIndices)
    val glassMesh = if (glassVerts != null && glassIndices != null && glassIndices.isNotEmpty()) {
      Mesh(glassVerts, glassIndices)
    } else null
    return LoadedGlbModel(
      opaque = opaqueMesh,
      glass = glassMesh,
      glassCenterX = glassCenterX,
      glassCenterY = glassCenterY,
      glassCenterZ = glassCenterZ,
      minX = minX, minY = minY, minZ = minZ,
      maxX = maxX, maxY = maxY, maxZ = maxZ,
    )
  }
}

data class LoadedGlbModel(
  val opaque: Mesh,
  val glass: Mesh?,
  val glassCenterX: Float,
  val glassCenterY: Float,
  val glassCenterZ: Float,
  val minX: Float, val minY: Float, val minZ: Float,
  val maxX: Float, val maxY: Float, val maxZ: Float,
) {
  fun release() {
    opaque.release()
    glass?.release()
  }
}

/**
 * Lightweight primitive-array buffer builder avoiding boxed Float/Int allocations.
 */
private class FloatBuf(initialCap: Int) {
  var data = FloatArray(initialCap)
  var size = 0

  fun ensure(extra: Int) {
    if (size + extra > data.size) {
      data = data.copyOf(maxOf(data.size * 2, size + extra))
    }
  }

  fun pushVertex(
    px: Float, py: Float, pz: Float,
    nx: Float, ny: Float, nz: Float,
    u: Float, v: Float,
    r: Float, g: Float, b: Float, a: Float,
  ) {
    ensure(12)
    val i = size
    data[i] = px; data[i + 1] = py; data[i + 2] = pz
    data[i + 3] = nx; data[i + 4] = ny; data[i + 5] = nz
    data[i + 6] = u; data[i + 7] = v
    data[i + 8] = r; data[i + 9] = g; data[i + 10] = b; data[i + 11] = a
    size = i + 12
  }

  fun toTrimmed(): FloatArray = data.copyOf(size)
}

private class IntBuf(initialCap: Int) {
  var data = IntArray(initialCap)
  var size = 0

  fun push(v: Int) {
    if (size == data.size) data = data.copyOf(data.size * 2)
    data[size++] = v
  }

  fun toTrimmed(): IntArray = data.copyOf(size)
}

/**
 * Fast, zero-dependency binary glTF 2.0 (.glb) loader split into CPU parsing
 * (`parseFromAssets`, safe on any thread) and GL upload (`RawGlbModel.uploadToGl`).
 */
object GlbMeshLoader {
  private const val GLB_MAGIC = 0x46546C67 // "glTF"
  private const val CHUNK_JSON = 0x4E4F534A // "JSON"
  private const val CHUNK_BIN = 0x004E4942 // "BIN\0"

  fun parseFromAssets(
    assets: AssetManager,
    assetPath: String,
    rotateYPlus90: Boolean = true,
    scaleMultiplier: Float = 1f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    offsetZ: Float = 0f,
    glassAlpha: Float = 0.24f,
  ): RawGlbModel {
    val bytes = assets.open(assetPath).use { it.readBytes() }
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    val magic = buf.int
    require(magic == GLB_MAGIC) { "Invalid GLB magic in $assetPath" }
    val version = buf.int
    require(version == 2) { "Unsupported glTF version $version in $assetPath" }
    buf.int // total length

    var jsonBytes: ByteArray? = null
    var binBytes: ByteArray? = null
    while (buf.remaining() >= 8) {
      val chunkLen = buf.int
      val chunkType = buf.int
      val chunkData = ByteArray(chunkLen)
      buf.get(chunkData)
      when (chunkType) {
        CHUNK_JSON -> jsonBytes = chunkData
        CHUNK_BIN -> binBytes = chunkData
      }
    }

    val gltf = JSONObject(String(requireNotNull(jsonBytes), Charsets.UTF_8))
    val bin = ByteBuffer.wrap(requireNotNull(binBytes)).order(ByteOrder.LITTLE_ENDIAN)
    val accessors = gltf.getJSONArray("accessors")
    val bufferViews = gltf.getJSONArray("bufferViews")
    val meshes = gltf.getJSONArray("meshes")
    val materials = gltf.optJSONArray("materials") ?: JSONArray()
    val nodes = gltf.optJSONArray("nodes") ?: JSONArray()

    val worldMats = Array(nodes.length()) { identityMat() }
    val isChild = BooleanArray(nodes.length())
    for (i in 0 until nodes.length()) {
      val children = nodes.getJSONObject(i).optJSONArray("children") ?: continue
      for (c in 0 until children.length()) isChild[children.getInt(c)] = true
    }

    fun traverse(nodeIdx: Int, parentMat: FloatArray) {
      val node = nodes.getJSONObject(nodeIdx)
      val world = mulMat4(parentMat, nodeLocalMat(node))
      worldMats[nodeIdx] = world
      val children = node.optJSONArray("children") ?: return
      for (c in 0 until children.length()) traverse(children.getInt(c), world)
    }
    val idMat = identityMat()
    for (i in 0 until nodes.length()) {
      if (!isChild[i]) traverse(i, idMat)
    }

    val opVerts = FloatBuf(24000)
    val opIdx = IntBuf(6000)
    val glVerts = FloatBuf(2048)
    val glIdx = IntBuf(1024)

    var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
    var gSumX = 0f; var gSumY = 0f; var gSumZ = 0f; var gCount = 0

    for (nIdx in 0 until nodes.length()) {
      val node = nodes.getJSONObject(nIdx)
      if (!node.has("mesh")) continue
      val meshObj = meshes.getJSONObject(node.getInt("mesh"))
      val nodeMat = worldMats[nIdx]
      val prims = meshObj.getJSONArray("primitives")

      for (pIdx in 0 until prims.length()) {
        val prim = prims.getJSONObject(pIdx)
        val attrs = prim.getJSONObject("attributes")
        val posAccIdx = attrs.getInt("POSITION")
        val normAccIdx = if (attrs.has("NORMAL")) attrs.getInt("NORMAL") else -1
        val matIdx = prim.optInt("material", -1)

        var r = 0.72f; var g = 0.74f; var b = 0.78f; var a = 1f
        var isGlass = false
        if (matIdx in 0 until materials.length()) {
          val matObj = materials.getJSONObject(matIdx)
          val matName = matObj.optString("name", "")
          isGlass = matName.contains("glass", ignoreCase = true) ||
            matObj.optString("alphaMode", "OPAQUE").equals("BLEND", ignoreCase = true)
          val pbr = matObj.optJSONObject("pbrMetallicRoughness")
          val bc = pbr?.optJSONArray("baseColorFactor")
          if (bc != null && bc.length() >= 4) {
            r = linearToSrgb(bc.getDouble(0).toFloat())
            g = linearToSrgb(bc.getDouble(1).toFloat())
            b = linearToSrgb(bc.getDouble(2).toFloat())
            a = if (isGlass) glassAlpha else bc.getDouble(3).toFloat()
          } else if (isGlass) {
            a = glassAlpha
          }
        }

        val targetVerts = if (isGlass) glVerts else opVerts
        val targetIdx = if (isGlass) glIdx else opIdx
        val baseVertex = targetVerts.size / 12

        val posAcc = accessors.getJSONObject(posAccIdx)
        val posBv = bufferViews.getJSONObject(posAcc.getInt("bufferView"))
        val posOffset = posBv.optInt("byteOffset", 0) + posAcc.optInt("byteOffset", 0)
        val posStride = posBv.optInt("byteStride", 12).coerceAtLeast(12)
        val vertCount = posAcc.getInt("count")

        val normAcc = if (normAccIdx >= 0) accessors.getJSONObject(normAccIdx) else null
        val normBv = if (normAcc != null) bufferViews.getJSONObject(normAcc.getInt("bufferView")) else null
        val normOffset = if (normAcc != null && normBv != null) {
          normBv.optInt("byteOffset", 0) + normAcc.optInt("byteOffset", 0)
        } else 0
        val normStride = normBv?.optInt("byteStride", 12)?.coerceAtLeast(12) ?: 12

        targetVerts.ensure(vertCount * 12)
        for (i in 0 until vertCount) {
          val pOff = posOffset + i * posStride
          val lx = bin.getFloat(pOff)
          val ly = bin.getFloat(pOff + 4)
          val lz = bin.getFloat(pOff + 8)

          var wx = nodeMat[0] * lx + nodeMat[4] * ly + nodeMat[8] * lz + nodeMat[12]
          var wy = nodeMat[1] * lx + nodeMat[5] * ly + nodeMat[9] * lz + nodeMat[13]
          var wz = nodeMat[2] * lx + nodeMat[6] * ly + nodeMat[10] * lz + nodeMat[14]

          if (rotateYPlus90) {
            val rx = wz
            val rz = -wx
            wx = rx
            wz = rz
          }
          wx = wx * scaleMultiplier + offsetX
          wy = wy * scaleMultiplier + offsetY
          wz = wz * scaleMultiplier + offsetZ

          var nx = 0f; var ny = 1f; var nz = 0f
          if (normAcc != null) {
            val nOff = normOffset + i * normStride
            val lnx = bin.getFloat(nOff)
            val lny = bin.getFloat(nOff + 4)
            val lnz = bin.getFloat(nOff + 8)
            nx = nodeMat[0] * lnx + nodeMat[4] * lny + nodeMat[8] * lnz
            ny = nodeMat[1] * lnx + nodeMat[5] * lny + nodeMat[9] * lnz
            nz = nodeMat[2] * lnx + nodeMat[6] * lny + nodeMat[10] * lnz
            if (rotateYPlus90) {
              val rnx = nz
              val rnz = -nx
              nx = rnx
              nz = rnz
            }
            val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= nl; ny /= nl; nz /= nl
          }

          targetVerts.pushVertex(wx, wy, wz, nx, ny, nz, 0.5f, 0.5f, r, g, b, a)
          if (wx < minX) minX = wx; if (wy < minY) minY = wy; if (wz < minZ) minZ = wz
          if (wx > maxX) maxX = wx; if (wy > maxY) maxY = wy; if (wz > maxZ) maxZ = wz
          if (isGlass) {
            gSumX += wx; gSumY += wy; gSumZ += wz; gCount++
          }
        }

        if (prim.has("indices")) {
          val idxAcc = accessors.getJSONObject(prim.getInt("indices"))
          val idxBv = bufferViews.getJSONObject(idxAcc.getInt("bufferView"))
          val idxOff = idxBv.optInt("byteOffset", 0) + idxAcc.optInt("byteOffset", 0)
          val idxCount = idxAcc.getInt("count")
          val compType = idxAcc.getInt("componentType")
          for (i in 0 until idxCount) {
            val idxVal = when (compType) {
              5121 -> bin.get(idxOff + i).toInt() and 0xFF
              5123 -> bin.getShort(idxOff + i * 2).toInt() and 0xFFFF
              else -> bin.getInt(idxOff + i * 4)
            }
            targetIdx.push(baseVertex + idxVal)
          }
        } else {
          for (i in 0 until vertCount) targetIdx.push(baseVertex + i)
        }
      }
    }

    val gcx = if (gCount > 0) gSumX / gCount else 0f
    val gcy = if (gCount > 0) gSumY / gCount else 0f
    val gcz = if (gCount > 0) gSumZ / gCount else 0f

    return RawGlbModel(
      opaqueVerts = opVerts.toTrimmed(),
      opaqueIndices = opIdx.toTrimmed(),
      glassVerts = if (glIdx.size > 0) glVerts.toTrimmed() else null,
      glassIndices = if (glIdx.size > 0) glIdx.toTrimmed() else null,
      glassCenterX = gcx,
      glassCenterY = gcy,
      glassCenterZ = gcz,
      minX = minX, minY = minY, minZ = minZ,
      maxX = maxX, maxY = maxY, maxZ = maxZ,
    )
  }

  private fun linearToSrgb(c: Float): Float {
    val clamped = c.coerceIn(0f, 1f)
    return clamped.toDouble().pow(1.0 / 2.2).toFloat().coerceIn(0f, 1f)
  }

  private fun identityMat(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f,
    0f, 0f, 1f, 0f,
    0f, 0f, 0f, 1f,
  )

  private fun nodeLocalMat(node: JSONObject): FloatArray {
    val t = node.optJSONArray("translation")
    val tx = t?.optDouble(0, 0.0)?.toFloat() ?: 0f
    val ty = t?.optDouble(1, 0.0)?.toFloat() ?: 0f
    val tz = t?.optDouble(2, 0.0)?.toFloat() ?: 0f

    val s = node.optJSONArray("scale")
    val sx = s?.optDouble(0, 1.0)?.toFloat() ?: 1f
    val sy = s?.optDouble(1, 1.0)?.toFloat() ?: 1f
    val sz = s?.optDouble(2, 1.0)?.toFloat() ?: 1f

    val r = node.optJSONArray("rotation")
    val qx = r?.optDouble(0, 0.0)?.toFloat() ?: 0f
    val qy = r?.optDouble(1, 0.0)?.toFloat() ?: 0f
    val qz = r?.optDouble(2, 0.0)?.toFloat() ?: 0f
    val qw = r?.optDouble(3, 1.0)?.toFloat() ?: 1f

    val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
    val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
    val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

    return floatArrayOf(
      (1f - 2f * (yy + zz)) * sx, (2f * (xy + wz)) * sx, (2f * (xz - wy)) * sx, 0f,
      (2f * (xy - wz)) * sy, (1f - 2f * (xx + zz)) * sy, (2f * (yz + wx)) * sy, 0f,
      (2f * (xz + wy)) * sz, (2f * (yz - wx)) * sz, (1f - 2f * (xx + yy)) * sz, 0f,
      tx, ty, tz, 1f,
    )
  }

  private fun mulMat4(a: FloatArray, b: FloatArray): FloatArray {
    val out = FloatArray(16)
    for (col in 0 until 4) {
      for (row in 0 until 4) {
        out[col * 4 + row] =
          a[0 * 4 + row] * b[col * 4 + 0] +
          a[1 * 4 + row] * b[col * 4 + 1] +
          a[2 * 4 + row] * b[col * 4 + 2] +
          a[3 * 4 + row] * b[col * 4 + 3]
      }
    }
    return out
  }
}
