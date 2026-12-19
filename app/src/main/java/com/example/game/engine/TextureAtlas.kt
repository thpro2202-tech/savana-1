package com.example.game.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.random.Random

enum class TexId {
  WHITE,
  ARENA_FLOOR,      // Clean slate-gray concrete grid for parkour ground
  WALL_CONCRETE,    // Architectural panel concrete with subtle weathering
  ROOF_DECK,        // Bright cool-gray rooftop training deck with subtle grip pattern
  ACCENT_ORANGE,    // Painted parkour route strip / ramp deck / ledge highlight
  HAZARD_SLIDE,     // Diagonal amber/charcoal stripes marking low slide-under passages
  STEEL_DARK,       // Dark structural steel trusses, pillars & rails
  TARGET_BULLSEYE,  // Crisp high-contrast training target plate
  AMMO_PAD,         // Clean tactical ammo resupply tile
}

/**
 * Lightweight procedural PBR-inspired texture generator tuned for a modern stylized
 * parkour FPS training arena — high visual contrast for instant spatial readability!
 */
class TextureAtlas {
  private val handles = IntArray(TexId.entries.size)

  fun init() {
    uploadBitmaps(prepareBitmaps())
  }

  fun prepareBitmaps(): Array<Bitmap> = Array(TexId.entries.size) { i ->
    generateBitmap(TexId.entries[i])
  }

  fun uploadBitmaps(bitmaps: Array<Bitmap>) {
    for (t in TexId.entries) {
      val bmp = bitmaps[t.ordinal]
      handles[t.ordinal] = uploadBitmap(bmp, clamp = (t == TexId.TARGET_BULLSEYE || t == TexId.AMMO_PAD))
      bmp.recycle()
    }
  }

  fun get(id: TexId): Int = handles[id.ordinal]

  fun release() {
    GLES30.glDeleteTextures(handles.size, handles, 0)
  }

  private fun uploadBitmap(bmp: Bitmap, clamp: Boolean): Int {
    val tex = IntArray(1)
    GLES30.glGenTextures(1, tex, 0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    val wrap = if (clamp) GLES30.GL_CLAMP_TO_EDGE else GLES30.GL_REPEAT
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
    GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
    GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    return tex[0]
  }

  private fun generateBitmap(id: TexId): Bitmap {
    val s = when (id) {
      TexId.WHITE -> 16
      TexId.TARGET_BULLSEYE, TexId.AMMO_PAD -> 256
      else -> 128
    }
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val rng = Random(id.ordinal * 313 + 9)

    when (id) {
      TexId.WHITE -> canvas.drawColor(Color.WHITE)

      TexId.ARENA_FLOOR -> {
        canvas.drawColor(Color.rgb(92, 102, 112))
        // Subtle concrete speckle grain
        for (i in 0 until 450) {
          val v = rng.nextInt(-16, 16)
          paint.color = Color.argb(75, 92 + v, 102 + v, 112 + v)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 8f + 2f, paint)
        }
        // Clean architectural grid lines for fast speed perception
        paint.color = Color.argb(120, 56, 64, 74)
        paint.strokeWidth = 3f
        canvas.drawRect(1.5f, 1.5f, s - 1.5f, s - 1.5f, paint.apply { style = Paint.Style.STROKE })
        paint.color = Color.argb(65, 130, 142, 155)
        paint.strokeWidth = 1.5f
        canvas.drawLine(0f, s * 0.5f, s.toFloat(), s * 0.5f, paint)
        canvas.drawLine(s * 0.5f, 0f, s * 0.5f, s.toFloat(), paint)
        paint.style = Paint.Style.FILL
      }

      TexId.WALL_CONCRETE -> {
        canvas.drawColor(Color.rgb(174, 182, 188))
        for (i in 0 until 320) {
          val v = rng.nextInt(-16, 16)
          paint.color = Color.argb(70, 172 + v, 180 + v, 186 + v)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 14f + 3f, paint)
        }
        // Formwork panel seams + tie-rod holes
        paint.color = Color.argb(105, 105, 116, 126)
        paint.strokeWidth = 3f
        canvas.drawLine(0f, s * 0.5f, s.toFloat(), s * 0.5f, paint)
        canvas.drawLine(s * 0.5f, 0f, s * 0.5f, s.toFloat(), paint)
        paint.color = Color.argb(120, 82, 92, 102)
        for (px in floatArrayOf(24f, s - 24f)) {
          for (py in floatArrayOf(24f, s * 0.5f - 24f, s * 0.5f + 24f, s - 24f)) {
            canvas.drawCircle(px, py, 3.5f, paint)
          }
        }
      }

      TexId.ROOF_DECK -> {
        canvas.drawColor(Color.rgb(208, 212, 214))
        for (i in 0 until 280) {
          val v = rng.nextInt(-14, 14)
          paint.color = Color.argb(65, 204 + v, 208 + v, 210 + v)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 10f + 2f, paint)
        }
        // Anti-slip parkour deck grooves
        paint.color = Color.argb(65, 130, 138, 146)
        paint.strokeWidth = 2f
        var y = 16f
        while (y < s) {
          canvas.drawLine(0f, y, s.toFloat(), y, paint)
          y += 32f
        }
        paint.color = Color.argb(95, 115, 124, 132)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        canvas.drawRect(1.5f, 1.5f, s - 1.5f, s - 1.5f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.ACCENT_ORANGE -> {
        // Mirror's Edge inspired energetic parkour orange painted surface
        canvas.drawColor(Color.rgb(242, 124, 34))
        for (i in 0 until 80) {
          val v = rng.nextInt(-14, 14)
          paint.color = Color.argb(60, (242 + v).coerceIn(0, 255), (124 + v).coerceIn(0, 255), 34)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 8f + 2f, paint)
        }
        // Subtle grip chevrons pointing forward
        paint.color = Color.argb(55, 255, 224, 180)
        paint.strokeWidth = s * 0.032f
        paint.style = Paint.Style.STROKE
        canvas.drawLine(s * 0.125f, s * 0.66f, s * 0.5f, s * 0.36f, paint)
        canvas.drawLine(s * 0.5f, s * 0.36f, s * 0.875f, s * 0.66f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.HAZARD_SLIDE -> {
        canvas.drawColor(Color.rgb(34, 40, 48))
        paint.color = Color.rgb(245, 152, 34)
        paint.strokeWidth = s * 0.11f
        val step = s * 0.28f
        var x = -s.toFloat()
        while (x < s * 2f) {
          canvas.drawLine(x, 0f, x + s, s.toFloat(), paint)
          x += step
        }
        paint.color = Color.argb(180, 22, 26, 32)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.04f
        val m = paint.strokeWidth * 0.5f
        canvas.drawRect(m, m, s - m, s - m, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.STEEL_DARK -> {
        canvas.drawColor(Color.rgb(46, 54, 64))
        for (i in 0 until 200) {
          val v = rng.nextInt(-10, 12)
          paint.color = Color.argb(80, 48 + v, 56 + v, 66 + v)
          canvas.drawRect(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * s, paint)
        }
        paint.color = Color.argb(110, 82, 94, 108)
        paint.strokeWidth = 4f
        paint.style = Paint.Style.STROKE
        canvas.drawRect(2f, 2f, s - 2f, s - 2f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.TARGET_BULLSEYE -> {
        canvas.drawColor(Color.rgb(238, 242, 244))
        paint.color = Color.rgb(28, 36, 44)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        canvas.drawRect(8f, 8f, s - 8f, s - 8f, paint)
        paint.style = Paint.Style.FILL
        val cx = s * 0.5f; val cy = s * 0.48f
        paint.color = Color.rgb(34, 42, 52)
        canvas.drawCircle(cx, cy, 88f, paint)
        paint.color = Color.rgb(242, 244, 246)
        canvas.drawCircle(cx, cy, 66f, paint)
        paint.color = Color.rgb(34, 42, 52)
        canvas.drawCircle(cx, cy, 44f, paint)
        paint.color = Color.rgb(245, 96, 36)
        canvas.drawCircle(cx, cy, 24f, paint)
        paint.color = Color.rgb(255, 224, 96)
        canvas.drawCircle(cx, cy, 9f, paint)
      }

      TexId.AMMO_PAD -> {
        canvas.drawColor(Color.rgb(28, 36, 46))
        paint.color = Color.rgb(86, 184, 230)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        canvas.drawRect(14f, 14f, s - 14f, s - 14f, paint)
        paint.style = Paint.Style.FILL
        // Simple 3-round ammo silhouette icon
        for (i in -1..1) {
          val bx = s * 0.5f + i * 38f
          canvas.drawRect(bx - 9f, 92f, bx + 9f, 178f, paint)
          canvas.drawCircle(bx, 92f, 9f, paint)
        }
      }
    }
    return bmp
  }
}
