package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.formatCourseTime
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.tutorial.TutorialHighlight
import com.example.ui.components.VirtualJoystick
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing

/**
 * Pure, combat-free Parkour Mode HUD:
 * - Zero crosshair, zero HP, zero ammo, zero weapon/shoot/reload controls, zero enemy warnings.
 * - Shows current course section, checkpoint progress, optional timer, quick CP respawn & pause.
 * - Keeps LTR ergonomic button placement (joystick bottom-left, jump/slide bottom-right).
 */
@Composable
fun ParkourHudOverlay(
  hud: HudSnapshot,
  settings: GameSettings,
  onMove: (Float, Float) -> Unit,
  onLookDelta: (Float, Float) -> Unit,
  onJump: () -> Unit,
  onSlide: () -> Unit,
  onRespawnCheckpoint: () -> Unit,
  onPause: () -> Unit,
  modifier: Modifier = Modifier,
  tutorialHighlight: TutorialHighlight = TutorialHighlight.NONE,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val btnScale = settings.buttonScale.coerceIn(0.75f, 1.35f)
  val hudAlpha = settings.hudOpacity.coerceIn(0.35f, 1f)

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(modifier = modifier.fillMaxSize()) {
      // Right-side smooth camera look drag surface
      Box(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true)
              if (down.position.x < size.width * 0.28f) return@awaitEachGesture
              val pid = down.id
              while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                if (!ch.pressed || ch.isConsumed) break
                val d = ch.positionChange()
                if (d.x != 0f || d.y != 0f) onLookDelta(d.x, d.y)
              }
            }
          },
      )

      Box(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        // ---- TOP-LEFT: Section + Checkpoint progress + optional FPS ----
        Row(
          modifier = Modifier
            .align(Alignment.TopStart)
            .alpha(hudAlpha),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .background(GunmetalDark.copy(alpha = 0.74f))
              .border(1.dp, OliveReady.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = strings.localizeCourseSection(hud.courseSection),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              letterSpacing = tacticalSpacing(1.2.sp),
              color = OliveReady,
            )
            Text(
              text = strings.checkpointBadge(hud.checkpointIndex, hud.checkpointTotal),
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              color = BoneWhite,
            )
          }

          if (settings.showFps) {
            Text(
              text = strings.fpsSuffix(hud.fps),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (hud.fps >= 45) OliveReady else SavannaAmber,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.68f))
                .padding(horizontal = 7.dp, vertical = 4.dp),
            )
          }
        }

        // ---- TOP-CENTER: Optional completion timer + status hint pill ----
        Column(
          modifier = Modifier.align(Alignment.TopCenter),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (settings.showParkourTimer) {
            Row(
              modifier = Modifier
                .tutorialHighlightRing(tutorialHighlight == TutorialHighlight.TIMER, color = OliveReady, isCircle = false)
                .alpha(hudAlpha)
                .clip(RoundedCornerShape(5.dp))
                .background(GunmetalDark.copy(alpha = 0.76f))
                .border(1.dp, TacticalBorder, RoundedCornerShape(5.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = formatCourseTime(hud.courseTimeSec, lang),
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = tacticalSpacing(1.sp),
                color = if (hud.courseTimerStarted) BoneWhite else MutedSteel,
              )
              if (hud.bestCourseTimeSec > 0f) {
                Text(
                  text = strings.personalBestBadge(formatCourseTime(hud.bestCourseTimeSec, lang)),
                  fontFamily = monoFont,
                  fontSize = 10.sp,
                  color = OliveReady,
                )
              }
            }
          }

          hud.statusHint?.let { hint ->
            Text(
              text = strings.localizeStatusHint(hint),
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              letterSpacing = tacticalSpacing(1.2.sp),
              color = BoneWhite,
              modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(CharcoalVoid.copy(alpha = 0.64f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }

        // ---- TOP-RIGHT: Quick Checkpoint Respawn + Pause ----
        Row(
          modifier = Modifier.align(Alignment.TopEnd),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onRespawnCheckpoint,
            modifier = Modifier
              .tutorialHighlightRing(tutorialHighlight == TutorialHighlight.CHECKPOINT, color = OliveReady, isCircle = false)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.74f))
              .border(1.dp, OliveReady.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
              .testTag("checkpoint_button"),
          ) {
            Icon(
              Icons.Filled.RestartAlt,
              contentDescription = strings.descCheckpointRespawn,
              tint = OliveReady,
              modifier = Modifier.size(22.dp),
            )
          }

          IconButton(
            onClick = onPause,
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.74f))
              .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
              .testTag("pause_button"),
          ) {
            Icon(
              Icons.Filled.Pause,
              contentDescription = strings.descPause,
              tint = BoneWhite,
              modifier = Modifier.size(22.dp),
            )
          }
        }

        // ---- BOTTOM-LEFT: Virtual Joystick (Always-Run movement) ----
        VirtualJoystick(
          sizeDp = (128f * btnScale).dp,
          opacity = hudAlpha,
          isSprinting = hud.isSprinting,
          onMove = onMove,
          modifier = Modifier
            .align(Alignment.BottomStart)
            .tutorialHighlightRing(tutorialHighlight == TutorialHighlight.JOYSTICK, color = OliveReady, isCircle = true),
        )

        // ---- BOTTOM-RIGHT: Only Slide & Jump controls ----
        Row(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(bottom = 8.dp, end = 4.dp),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          TacticalCircleButton(
            icon = Icons.Filled.Bolt,
            label = strings.btnSlide,
            sizeDp = (64f * btnScale).dp,
            active = hud.isSliding,
            opacity = hudAlpha,
            onClick = onSlide,
            testTag = "slide_button",
            highlighted = tutorialHighlight == TutorialHighlight.SLIDE,
            highlightColor = OliveReady,
          )
          TacticalCircleButton(
            icon = Icons.Filled.ArrowUpward,
            label = strings.btnJump,
            sizeDp = (74f * btnScale).dp,
            active = !hud.isGrounded,
            opacity = hudAlpha,
            onClick = onJump,
            testTag = "jump_button",
            highlighted = tutorialHighlight == TutorialHighlight.JUMP,
            highlightColor = OliveReady,
          )
        }
      }
    }
  }
}
