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
  ARENA_FLOOR,      // Sun-baked compacted desert sand & dusty courtyard grid
  WALL_CONCRETE,    // Weathered desert concrete with formwork seams & dust
  ROOF_DECK,        // Sun-bleached industrial steel/concrete deck
  ACCENT_ORANGE,    // Painted savanna-amber parkour route strip / ramp deck
  HAZARD_SLIDE,     // Diagonal amber/charcoal stripes marking low slide-under passages
  STEEL_DARK,       // Weathered dark structural steel trusses, pillars & rails
  TARGET_BULLSEYE,  // Crisp high-contrast training target plate
  AMMO_PAD,         // Clean tactical ammo resupply tile
  DESERT_SAND,      // Rich rippled savanna sand with pebbles & dust variation
  ROCK_MESA,        // Stratified reddish-ochre canyon rock
  CONTAINER_RUST,   // Corrugated rusted terracotta shipping container steel
  CONTAINER_OLIVE,  // Corrugated military olive shipping container steel
  WOOD_CRATE,       // Weathered timber supply crate planks with corner framing
  FUEL_BARREL,      // Painted red/weathered metal fuel drum with hoops
  TARMAC_ROAD,      // Cracked sun-faded desert asphalt road with sand drift
  CANVAS_TENT,      // Military canvas awning/roof fabric
  FOLIAGE_DRY,      // Dry savanna acacia leaves & olive scrub
  SAND_BAGS,        // Stacked burlap sandbag pattern
}

/**
 * Lightweight procedural PBR-inspired texture generator tuned for a sun-drenched
 * Far Cry 2-inspired African savanna / desert military outpost.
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
        // Warm sun-baked desert compound earth with subtle packed gravel speckles
        canvas.drawColor(Color.rgb(176, 144, 102))
        for (i in 0 until 520) {
          val v = rng.nextInt(-22, 20)
          paint.color = Color.argb(
            82,
            (176 + v).coerceIn(0, 255),
            (144 + v).coerceIn(0, 255),
            (102 + v - 2).coerceIn(0, 255),
          )
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 7f + 1.5f, paint)
        }
        // Wind-blown dusty streaks
        paint.color = Color.argb(40, 208, 178, 132)
        for (i in 0 until 18) {
          val y = rng.nextFloat() * s
          paint.strokeWidth = rng.nextFloat() * 3.5f + 1f
          canvas.drawLine(0f, y, s.toFloat(), y + rng.nextFloat() * 6f - 3f, paint)
        }
        // Subtle fine pebble dots
        for (i in 0 until 90) {
          paint.color = Color.argb(110, 122, 96, 68)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 1.8f + 0.6f, paint)
        }
      }

      TexId.DESERT_SAND -> {
        canvas.drawColor(Color.rgb(198, 162, 110))
        for (i in 0 until 320) {
          val v = rng.nextInt(-18, 18)
          paint.color = Color.argb(70, (198 + v).coerceIn(0, 255), (162 + v).coerceIn(0, 255), (110 + v).coerceIn(0, 255))
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 10f + 2f, paint)
        }
        // Soft sand ripples
        paint.style = Paint.Style.STROKE
        for (row in 0 until 8) {
          val ry = row * (s / 8f) + 6f
          paint.color = Color.argb(60, 152, 118, 74)
          paint.strokeWidth = 3f
          canvas.drawLine(0f, ry, s.toFloat(), ry + 4f, paint)
          paint.color = Color.argb(45, 224, 192, 138)
          paint.strokeWidth = 2f
          canvas.drawLine(0f, ry + 3f, s.toFloat(), ry + 7f, paint)
        }
        paint.style = Paint.Style.FILL
      }

      TexId.WALL_CONCRETE -> {
        // Sun-baked ochre-dusted military concrete panels
        canvas.drawColor(Color.rgb(186, 170, 146))
        for (i in 0 until 340) {
          val v = rng.nextInt(-18, 16)
          paint.color = Color.argb(72, (186 + v).coerceIn(0, 255), (170 + v).coerceIn(0, 255), (146 + v).coerceIn(0, 255))
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 13f + 2.5f, paint)
        }
        // Lower sand-dust grime gradient
        for (i in 0 until 6) {
          paint.color = Color.argb(26, 138, 108, 72)
          canvas.drawRect(0f, s - i * 8f - 8f, s.toFloat(), s.toFloat(), paint)
        }
        // Formwork seams & tie-rod holes
        paint.color = Color.argb(115, 112, 98, 82)
        paint.strokeWidth = 3f
        canvas.drawLine(0f, s * 0.5f, s.toFloat(), s * 0.5f, paint)
        canvas.drawLine(s * 0.5f, 0f, s * 0.5f, s.toFloat(), paint)
        paint.color = Color.argb(125, 86, 74, 62)
        for (px in floatArrayOf(22f, s - 22f)) {
          for (py in floatArrayOf(22f, s * 0.5f - 22f, s * 0.5f + 22f, s - 22f)) {
            canvas.drawCircle(px, py, 3.2f, paint)
          }
        }
      }

      TexId.ROOF_DECK -> {
        // Warm weathered steel-concrete industrial platform deck
        canvas.drawColor(Color.rgb(164, 152, 136))
        for (i in 0 until 260) {
          val v = rng.nextInt(-16, 14)
          paint.color = Color.argb(66, (164 + v).coerceIn(0, 255), (152 + v).coerceIn(0, 255), (136 + v).coerceIn(0, 255))
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 10f + 2f, paint)
        }
        paint.color = Color.argb(72, 102, 90, 76)
        paint.strokeWidth = 2f
        var y = 16f
        while (y < s) {
          canvas.drawLine(0f, y, s.toFloat(), y, paint)
          y += 32f
        }
        paint.color = Color.argb(110, 88, 78, 66)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        canvas.drawRect(1.5f, 1.5f, s - 1.5f, s - 1.5f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.ACCENT_ORANGE -> {
        canvas.drawColor(Color.rgb(232, 128, 36))
        for (i in 0 until 90) {
          val v = rng.nextInt(-18, 16)
          paint.color = Color.argb(64, (232 + v).coerceIn(0, 255), (128 + v).coerceIn(0, 255), 36)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 8f + 2f, paint)
        }
        paint.color = Color.argb(68, 255, 224, 174)
        paint.strokeWidth = s * 0.036f
        paint.style = Paint.Style.STROKE
        canvas.drawLine(s * 0.14f, s * 0.68f, s * 0.5f, s * 0.34f, paint)
        canvas.drawLine(s * 0.5f, s * 0.34f, s * 0.86f, s * 0.68f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.HAZARD_SLIDE -> {
        canvas.drawColor(Color.rgb(34, 34, 36))
        paint.color = Color.rgb(238, 150, 32)
        paint.strokeWidth = s * 0.11f
        val step = s * 0.28f
        var x = -s.toFloat()
        while (x < s * 2f) {
          canvas.drawLine(x, 0f, x + s, s.toFloat(), paint)
          x += step
        }
        // Subtle sand dust weathering
        for (i in 0 until 80) {
          paint.color = Color.argb(38, 186, 154, 110)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 6f + 1.5f, paint)
        }
        paint.color = Color.argb(180, 22, 22, 24)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.04f
        val m = paint.strokeWidth * 0.5f
        canvas.drawRect(m, m, s - m, s - m, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.STEEL_DARK -> {
        canvas.drawColor(Color.rgb(54, 52, 50))
        for (i in 0 until 200) {
          val v = rng.nextInt(-12, 14)
          paint.color = Color.argb(80, (54 + v).coerceIn(0, 255), (52 + v).coerceIn(0, 255), (50 + v).coerceIn(0, 255))
          canvas.drawRect(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * s, paint)
        }
        // Subtle rust patches
        for (i in 0 until 26) {
          paint.color = Color.argb(65, 130, 68, 36)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 9f + 2f, paint)
        }
        paint.color = Color.argb(110, 96, 92, 86)
        paint.strokeWidth = 3.5f
        paint.style = Paint.Style.STROKE
        canvas.drawRect(2f, 2f, s - 2f, s - 2f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.ROCK_MESA -> {
        canvas.drawColor(Color.rgb(154, 102, 72))
        // Stratified sedimentary bands like African canyon mesas
        for (row in 0 until 12) {
          val y = row * (s / 12f)
          val shift = rng.nextInt(-22, 22)
          paint.color = Color.argb(
            145,
            (154 + shift).coerceIn(0, 255),
            (102 + shift * 2 / 3).coerceIn(0, 255),
            (72 + shift / 2).coerceIn(0, 255),
          )
          canvas.drawRect(0f, y, s.toFloat(), y + (s / 12f) + 2f, paint)
        }
        for (i in 0 until 160) {
          paint.color = Color.argb(68, 96, 62, 44)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 6f + 1.5f, paint)
        }
      }

      TexId.CONTAINER_RUST, TexId.CONTAINER_OLIVE -> {
        val baseR = if (id == TexId.CONTAINER_RUST) 152 else 86
        val baseG = if (id == TexId.CONTAINER_RUST) 78 else 98
        val baseB = if (id == TexId.CONTAINER_RUST) 52 else 66
        canvas.drawColor(Color.rgb(baseR, baseG, baseB))
        // Vertical corrugated metal ribs
        val ribW = s / 16f
        for (i in 0 until 16) {
          val x = i * ribW
          paint.color = if (i % 2 == 0) Color.argb(65, 255, 232, 200) else Color.argb(72, 24, 18, 12)
          canvas.drawRect(x, 0f, x + ribW * 0.55f, s.toFloat(), paint)
        }
        // Rust & dust weathering
        for (i in 0 until 42) {
          paint.color = Color.argb(62, 134, 72, 34)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 10f + 2f, paint)
        }
        paint.color = Color.argb(145, 42, 32, 24)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        canvas.drawRect(3f, 3f, s - 3f, s - 3f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.WOOD_CRATE -> {
        canvas.drawColor(Color.rgb(154, 112, 66))
        // Horizontal wooden planks
        val plankH = s / 5f
        for (i in 0 until 5) {
          val y = i * plankH
          val d = rng.nextInt(-14, 14)
          paint.color = Color.rgb((154 + d).coerceIn(0, 255), (112 + d).coerceIn(0, 255), (66 + d).coerceIn(0, 255))
          canvas.drawRect(0f, y, s.toFloat(), y + plankH - 1.5f, paint)
          paint.color = Color.argb(135, 68, 44, 24)
          canvas.drawRect(0f, y + plankH - 2f, s.toFloat(), y + plankH, paint)
        }
        // Heavy crate frame border + diagonal brace
        paint.color = Color.rgb(112, 78, 44)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        canvas.drawRect(5f, 5f, s - 5f, s - 5f, paint)
        paint.strokeWidth = 7f
        canvas.drawLine(10f, s - 10f, s - 10f, 10f, paint)
        paint.style = Paint.Style.FILL
      }

      TexId.FUEL_BARREL -> {
        canvas.drawColor(Color.rgb(168, 48, 36))
        // Weathering scuffs
        for (i in 0 until 65) {
          paint.color = Color.argb(65, 84, 38, 24)
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 8f + 1.5f, paint)
        }
        // Horizontal metal rolling ribs + cream center band
        paint.color = Color.argb(190, 224, 198, 152)
        canvas.drawRect(0f, s * 0.40f, s.toFloat(), s * 0.56f, paint)
        paint.color = Color.argb(160, 42, 24, 18)
        canvas.drawRect(0f, s * 0.25f, s.toFloat(), s * 0.30f, paint)
        canvas.drawRect(0f, s * 0.70f, s.toFloat(), s * 0.75f, paint)
      }

      TexId.TARMAC_ROAD -> {
        canvas.drawColor(Color.rgb(66, 62, 58))
        for (i in 0 until 420) {
          val v = rng.nextInt(-14, 14)
          paint.color = Color.argb(80, (66 + v).coerceIn(0, 255), (62 + v).coerceIn(0, 255), (58 + v).coerceIn(0, 255))
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 4f + 1f, paint)
        }
        // Dust drifting across asphalt edges
        for (i in 0 until 28) {
          paint.color = Color.argb(68, 186, 152, 106)
          canvas.drawCircle(rng.nextFloat() * 24f, rng.nextFloat() * s, rng.nextFloat() * 9f + 3f, paint)
          canvas.drawCircle(s - rng.nextFloat() * 24f, rng.nextFloat() * s, rng.nextFloat() * 9f + 3f, paint)
        }
        // Faded ochre dashed center stripe
        paint.color = Color.argb(165, 222, 178, 86)
        canvas.drawRect(s * 0.47f, s * 0.12f, s * 0.53f, s * 0.54f, paint)
      }

      TexId.CANVAS_TENT -> {
        canvas.drawColor(Color.rgb(162, 148, 114))
        paint.color = Color.argb(38, 102, 92, 68)
        for (i in 0 until s step 6) {
          canvas.drawLine(0f, i.toFloat(), s.toFloat(), i.toFloat(), paint)
          canvas.drawLine(i.toFloat(), 0f, i.toFloat(), s.toFloat(), paint)
        }
        paint.color = Color.argb(72, 112, 96, 66)
        paint.strokeWidth = 3f
        canvas.drawLine(s * 0.5f, 0f, s * 0.5f, s.toFloat(), paint)
      }

      TexId.FOLIAGE_DRY -> {
        canvas.drawColor(Color.rgb(86, 102, 52))
        for (i in 0 until 220) {
          val gShift = rng.nextInt(-24, 24)
          paint.color = Color.argb(
            135,
            (86 + gShift / 2).coerceIn(0, 255),
            (102 + gShift).coerceIn(0, 255),
            (48 + gShift / 3).coerceIn(0, 255),
          )
          canvas.drawCircle(rng.nextFloat() * s, rng.nextFloat() * s, rng.nextFloat() * 9f + 2f, paint)
        }
      }

      TexId.SAND_BAGS -> {
        canvas.drawColor(Color.rgb(142, 120, 86))
        val rows = 4
        val rowH = s / rows.toFloat()
        for (r in 0 until rows) {
          val offset = if (r % 2 == 0) 0f else s * 0.25f
          for (c in -1..2) {
            val bx = offset + c * (s * 0.5f)
            val by = r * rowH
            paint.color = Color.rgb(176 + rng.nextInt(-10, 10), 150 + rng.nextInt(-10, 10), 108)
            canvas.drawRoundRect(bx + 2f, by + 2f, bx + s * 0.5f - 2f, by + rowH - 2f, 12f, 12f, paint)
            paint.color = Color.argb(120, 88, 70, 46)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            canvas.drawRoundRect(bx + 2f, by + 2f, bx + s * 0.5f - 2f, by + rowH - 2f, 12f, 12f, paint)
            paint.style = Paint.Style.FILL
          }
        }
      }

      TexId.TARGET_BULLSEYE -> {
        canvas.drawColor(Color.rgb(238, 232, 218))
        paint.color = Color.rgb(42, 38, 34)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        canvas.drawRect(8f, 8f, s - 8f, s - 8f, paint)
        paint.style = Paint.Style.FILL
        val cx = s * 0.5f; val cy = s * 0.48f
        paint.color = Color.rgb(44, 40, 36)
        canvas.drawCircle(cx, cy, 88f, paint)
        paint.color = Color.rgb(242, 236, 224)
        canvas.drawCircle(cx, cy, 66f, paint)
        paint.color = Color.rgb(44, 40, 36)
        canvas.drawCircle(cx, cy, 44f, paint)
        paint.color = Color.rgb(240, 96, 36)
        canvas.drawCircle(cx, cy, 24f, paint)
        paint.color = Color.rgb(255, 222, 92)
        canvas.drawCircle(cx, cy, 9f, paint)
      }

      TexId.AMMO_PAD -> {
        canvas.drawColor(Color.rgb(34, 34, 30))
        paint.color = Color.rgb(240, 170, 56)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        canvas.drawRect(14f, 14f, s - 14f, s - 14f, paint)
        paint.style = Paint.Style.FILL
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
