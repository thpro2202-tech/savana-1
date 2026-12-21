package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.game.model.HudSnapshot
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.ThreatCrimson
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Responsive left virtual joystick with floating thumb puck and sprint glow ring.
 */
@Composable
fun VirtualJoystick(
  sizeDp: Dp = 128.dp,
  opacity: Float = 0.88f,
  isSprinting: Boolean = false,
  onMove: (Float, Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var thumbOffset by remember { mutableStateOf(Offset.Zero) }

  Box(
    modifier = modifier
      .size(sizeDp)
      .alpha(opacity)
      .testTag("virtual_joystick")
      .pointerInput(Unit) {
        val maxRadius = size.width * 0.36f
        detectDragGestures(
          onDragStart = { start ->
            val center = Offset(size.width / 2f, size.height / 2f)
            val delta = start - center
            val dist = sqrt(delta.x * delta.x + delta.y * delta.y)
            val clamped = if (dist > maxRadius) delta * (maxRadius / dist) else delta
            thumbOffset = clamped
            onMove(clamped.x / maxRadius, -clamped.y / maxRadius)
          },
          onDragEnd = {
            thumbOffset = Offset.Zero
            onMove(0f, 0f)
          },
          onDragCancel = {
            thumbOffset = Offset.Zero
            onMove(0f, 0f)
          },
          onDrag = { change, dragAmount ->
            change.consume()
            val next = thumbOffset + dragAmount
            val dist = sqrt(next.x * next.x + next.y * next.y)
            val clamped = if (dist > maxRadius) next * (maxRadius / dist) else next
            thumbOffset = clamped
            onMove(clamped.x / maxRadius, -clamped.y / maxRadius)
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val c = Offset(size.width / 2f, size.height / 2f)
      val rOuter = min(size.width, size.height) * 0.45f
      val accent = if (isSprinting) SavannaAmber else BoneWhite

      drawCircle(color = GunmetalDark.copy(alpha = 0.42f), radius = rOuter, center = c)
      drawCircle(
        color = accent.copy(alpha = if (isSprinting) 0.78f else 0.32f),
        radius = rOuter,
        center = c,
        style = Stroke(width = 2.dp.toPx()),
      )
      val tickLen = 7.dp.toPx()
      for (i in 0 until 4) {
        val a = i * Math.PI / 2.0
        drawLine(
          accent.copy(alpha = 0.45f),
          Offset(c.x + (cos(a) * (rOuter - tickLen)).toFloat(), c.y + (sin(a) * (rOuter - tickLen)).toFloat()),
          Offset(c.x + (cos(a) * rOuter).toFloat(), c.y + (sin(a) * rOuter).toFloat()),
          strokeWidth = 2.dp.toPx(),
        )
      }
      val puck = c + thumbOffset
      drawCircle(color = CharcoalVoid.copy(alpha = 0.75f), radius = rOuter * 0.42f, center = puck)
      drawCircle(
        color = if (thumbOffset != Offset.Zero) SavannaAmber else BoneWhite.copy(alpha = 0.68f),
        radius = rOuter * 0.40f,
        center = puck,
        style = Stroke(width = 2.2.dp.toPx()),
      )
      drawCircle(
        color = if (isSprinting) SavannaAmber else BoneWhite.copy(alpha = 0.85f),
        radius = 4.dp.toPx(),
        center = puck,
      )
    }
  }
}

/**
 * Clean minimal FPS crosshair, hit marker X flash, and circular reload arc indicator.
 * Gently fades outer arms when aiming directly through the pistol's 3D optical reflex sight!
 */
@Composable
fun MinimalCrosshairOverlay(hud: HudSnapshot, modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.fillMaxSize()) {
    val cx = size.width / 2f
    val cy = size.height / 2f

    // Circular reload progress arc centered neatly on reticle
    if (hud.reloading) {
      val r = 20.dp.toPx()
      drawArc(
        color = CharcoalVoid.copy(alpha = 0.55f),
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 2.6.dp.toPx()),
      )
      drawArc(
        color = SavannaAmber,
        startAngle = -90f,
        sweepAngle = 360f * hud.reloadProgress,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
      )
    } else {
      // Hipfire crosshair fades out smoothly as ADS engages
      val locked = hud.isAimLocked
      val baseColor = if (locked) SavannaAmber else BoneWhite
      val armAlpha = (1f - hud.adsBlend * 1.15f).coerceIn(0f, 1f) * (if (locked) 0.96f else 0.88f)
      if (armAlpha > 0.04f) {
        val gap = hud.spreadPx.dp.toPx() * (if (locked) 0.38f else 0.48f)
        val arm = 6.dp.toPx()
        drawLine(baseColor.copy(alpha = armAlpha), Offset(cx - gap - arm, cy), Offset(cx - gap, cy), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(baseColor.copy(alpha = armAlpha), Offset(cx + gap, cy), Offset(cx + gap + arm, cy), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(baseColor.copy(alpha = armAlpha), Offset(cx, cy - gap - arm), Offset(cx, cy - gap), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(baseColor.copy(alpha = armAlpha), Offset(cx, cy + gap), Offset(cx, cy + gap + arm), 1.8.dp.toPx(), StrokeCap.Round)
        drawCircle(baseColor.copy(alpha = armAlpha), radius = if (locked) 2.4.dp.toPx() else 1.8.dp.toPx(), center = Offset(cx, cy))
      }

      // Optical sight scope reticle fades in cleanly during hold-to-ADS and hides on release
      val scopeAlpha = ((hud.adsBlend - 0.12f) / 0.65f).coerceIn(0f, 1f)
      if (scopeAlpha > 0.02f) {
        val scopeCol = if (locked) HeadshotGold else SavannaAmber
        val ringR = (30f - hud.adsBlend * 4f).dp.toPx()
        drawCircle(
          color = scopeCol.copy(alpha = scopeAlpha * (if (locked) 0.82f else 0.45f)),
          radius = ringR,
          center = Offset(cx, cy),
          style = Stroke(width = if (locked) 2.0.dp.toPx() else 1.4.dp.toPx()),
        )
        val innerGap = 7.dp.toPx()
        val tickLen = 9.dp.toPx()
        val tickColor = scopeCol.copy(alpha = scopeAlpha * 0.88f)
        drawLine(tickColor, Offset(cx - innerGap - tickLen, cy), Offset(cx - innerGap, cy), 1.4.dp.toPx(), StrokeCap.Round)
        drawLine(tickColor, Offset(cx + innerGap, cy), Offset(cx + innerGap + tickLen, cy), 1.4.dp.toPx(), StrokeCap.Round)
        drawLine(tickColor, Offset(cx, cy - innerGap - tickLen), Offset(cx, cy - innerGap), 1.4.dp.toPx(), StrokeCap.Round)
        drawLine(tickColor, Offset(cx, cy + innerGap), Offset(cx, cy + innerGap + tickLen), 1.4.dp.toPx(), StrokeCap.Round)
        drawCircle(scopeCol.copy(alpha = scopeAlpha), radius = 2.6.dp.toPx(), center = Offset(cx, cy))
      }

      // Subtle lock-on diamond brackets confirming sticky target lock
      if (locked) {
        val br = 16.dp.toPx()
        val bl = 5.dp.toPx()
        val bCol = HeadshotGold.copy(alpha = 0.86f)
        val bStroke = 1.8.dp.toPx()
        for (sx in listOf(-1f, 1f)) {
          for (sy in listOf(-1f, 1f)) {
            drawLine(bCol, Offset(cx + sx * br, cy + sy * br), Offset(cx + sx * (br - bl), cy + sy * br), bStroke, StrokeCap.Round)
            drawLine(bCol, Offset(cx + sx * br, cy + sy * br), Offset(cx + sx * br, cy + sy * (br - bl)), bStroke, StrokeCap.Round)
          }
        }
      }
    }

    // Crisp hit marker flash (gold on bullseye/headshot, white on normal hit)
    if (hud.hitMarkerAlpha > 0.02f) {
      val col = if (hud.hitMarkerHeadshot) HeadshotGold else BoneWhite
      val inner = 5.dp.toPx()
      val outer = if (hud.hitMarkerHeadshot) 14.dp.toPx() else 11.dp.toPx()
      val sw = if (hud.hitMarkerHeadshot) 2.5.dp.toPx() else 1.8.dp.toPx()
      for (sx in listOf(-1f, 1f)) {
        for (sy in listOf(-1f, 1f)) {
          drawLine(
            color = col.copy(alpha = hud.hitMarkerAlpha),
            start = Offset(cx + sx * inner, cy + sy * inner),
            end = Offset(cx + sx * outer, cy + sy * outer),
            strokeWidth = sw,
            cap = StrokeCap.Round,
          )
        }
      }
    }

    // Directional lock-on indicator arc pointing toward the enemy targeting the player
    if (hud.isTargeted) {
      val r = 46.dp.toPx()
      // Convert threatAngleDeg (0 = ahead/top, +90 = right, -90 = left) into Canvas degrees (-90 = top)
      val arcCenterDeg = -90f + hud.threatAngleDeg
      drawArc(
        color = ThreatCrimson.copy(alpha = 0.88f),
        startAngle = arcCenterDeg - 26f,
        sweepAngle = 52f,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
      )
    }
  }
}
