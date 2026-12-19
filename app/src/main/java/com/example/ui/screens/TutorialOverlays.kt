package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.localizeDigits
import com.example.game.model.GameMode
import com.example.game.tutorial.ParkourTutorialStep
import com.example.game.tutorial.ShooterTutorialStep
import com.example.game.tutorial.TutorialStepInfo
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.SavannaAmberBright
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing

/**
 * Non-blocking animated pulsing halo drawn around the currently highlighted HUD control.
 * Never consumes touch events so the player interacts directly with the real control.
 */
fun Modifier.tutorialHighlightRing(
  active: Boolean,
  color: Color = SavannaAmberBright,
  isCircle: Boolean = true,
): Modifier = composed {
  if (!active) return@composed this
  val transition = rememberInfiniteTransition(label = "tutorial_pulse")
  val pulse by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "tutorial_ring_alpha",
  )
  this.drawWithContent {
    drawContent()
    val strokeW = (3.0f + pulse * 2.2f).dp.toPx()
    val pad = (4.0f + pulse * 5.0f).dp.toPx()
    val alpha = 0.55f + pulse * 0.45f
    if (isCircle) {
      drawCircle(
        color = color.copy(alpha = alpha),
        radius = (size.minDimension * 0.5f) + pad,
        center = Offset(size.width * 0.5f, size.height * 0.5f),
        style = Stroke(width = strokeW),
      )
      drawCircle(
        color = color.copy(alpha = alpha * 0.20f),
        radius = (size.minDimension * 0.5f) + pad + strokeW * 0.8f,
        center = Offset(size.width * 0.5f, size.height * 0.5f),
        style = Stroke(width = 1.5.dp.toPx()),
      )
    } else {
      val cr = 8.dp.toPx()
      drawRoundRect(
        color = color.copy(alpha = alpha),
        topLeft = Offset(-pad, -pad),
        size = Size(size.width + pad * 2f, size.height + pad * 2f),
        cornerRadius = CornerRadius(cr, cr),
        style = Stroke(width = strokeW),
      )
    }
  }
}

/**
 * First-time-only Welcome Introduction floating over the live animated 3D world.
 * Displays the title, briefly introduces SHOOTER & PARKOUR, and offers START TUTORIAL or SKIP.
 */
@Composable
fun WelcomeIntroOverlay(
  onStartTutorial: () -> Unit,
  onSkip: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val layoutDir = if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.72f))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 580.dp)
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(GunmetalSurface.copy(alpha = 0.94f))
          .border(1.5.dp, SavannaAmber.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = strings.welcomeEyebrow,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = tacticalSpacing(1.8.sp),
            color = SavannaAmber,
          )
          Text(
            text = strings.gameTitleFull,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            letterSpacing = tacticalSpacing(3.sp),
            color = BoneWhite,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          ModeIntroCard(
            index = localizeDigits("01", lang),
            title = strings.shooterTitle,
            desc = strings.welcomeShooterDesc,
            accent = SavannaAmber,
            icon = Icons.Filled.GpsFixed,
            modifier = Modifier.weight(1f),
          )
          ModeIntroCard(
            index = localizeDigits("02", lang),
            title = strings.parkourTitle,
            desc = strings.welcomeParkourDesc,
            accent = OliveReady,
            icon = Icons.AutoMirrored.Filled.DirectionsRun,
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier
              .weight(1f)
              .height(50.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(Brush.horizontalGradient(listOf(SavannaAmber, SavannaAmberBright)))
              .clickable(onClick = onStartTutorial)
              .testTag("start_tutorial_button"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = CharcoalVoid, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = strings.startTutorial,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              letterSpacing = tacticalSpacing(1.6.sp),
              color = CharcoalVoid,
            )
          }

          Box(
            modifier = Modifier
              .height(50.dp)
              .width(114.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark)
              .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
              .clickable(onClick = onSkip)
              .testTag("welcome_skip_button"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = strings.skip,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              letterSpacing = tacticalSpacing(1.4.sp),
              color = BoneWhite,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ModeIntroCard(
  index: String,
  title: String,
  desc: String,
  accent: Color,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  modifier: Modifier = Modifier,
) {
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(GunmetalDark.copy(alpha = 0.88f))
      .border(1.dp, accent.copy(alpha = 0.60f), RoundedCornerShape(8.dp))
      .padding(horizontal = 14.dp, vertical = 11.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      Text(
        text = "$index  $title",
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        letterSpacing = tacticalSpacing(1.2.sp),
        color = BoneWhite,
      )
    }
    Text(
      text = desc,
      fontFamily = monoFont,
      fontSize = 10.sp,
      lineHeight = 15.sp,
      color = MutedSteel,
    )
  }
}

/**
 * Compact, non-blocking interactive tutorial overlay rendered over the live 3D game HUD.
 * Keeps the arena clearly visible and lets the player touch controls directly underneath.
 */
@Composable
fun TutorialPromptOverlay(
  step: TutorialStepInfo,
  onSkip: () -> Unit,
  onNext: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val layoutDir = if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
  val accent = if (step.mode == GameMode.PARKOUR) OliveReady else SavannaAmber

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = 56.dp, start = 16.dp, end = 16.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      AnimatedContent(
        targetState = step,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "tutorial_step_card",
      ) { current ->
        val localizedStep = if (current.mode == GameMode.PARKOUR) {
          ParkourTutorialStep.entries.getOrNull(current.index)?.let { strings.parkourStep(it) }
        } else {
          ShooterTutorialStep.entries.getOrNull(current.index)?.let { strings.shooterStep(it) }
        }
        val titleText = localizedStep?.title ?: current.title
        val instructionText = localizedStep?.instruction ?: current.instruction
        val actionHintText = localizedStep?.actionHint ?: current.actionHint
        val stepCounter = localizeDigits("${current.index + 1}/${current.total}", lang)
        val modeLabel = strings.modeLabel(current.mode)

        Column(
          modifier = Modifier
            .widthIn(min = 290.dp, max = 480.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CharcoalVoid.copy(alpha = 0.80f))
            .border(1.4.dp, accent.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          // Header: Mode label + step dots + SKIP
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "$modeLabel  $stepCounter",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = tacticalSpacing(1.2.sp),
                color = accent,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(current.total) { dotIdx ->
                  val active = dotIdx == current.index
                  val done = dotIdx < current.index
                  Box(
                    modifier = Modifier
                      .size(if (active) 7.dp else 5.dp)
                      .clip(CircleShape)
                      .background(
                        when {
                          done -> OliveReady
                          active -> accent
                          else -> TacticalBorder
                        },
                      ),
                  )
                }
              }
            }

            Box(
              modifier = Modifier
                .height(48.dp)
                .padding(vertical = 8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalElevated.copy(alpha = 0.90f))
                .border(1.dp, TacticalBorder, RoundedCornerShape(4.dp))
                .clickable(onClick = onSkip)
                .padding(horizontal = 10.dp)
                .testTag("tutorial_skip_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = strings.skip,
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = tacticalSpacing(1.sp),
                color = BoneWhite,
              )
            }
          }

          Text(
            text = titleText,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            letterSpacing = tacticalSpacing(1.4.sp),
            color = BoneWhite,
          )
          Text(
            text = instructionText,
            fontFamily = monoFont,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = MutedSteel,
          )

          if (current.showAdsGuideChips) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              GuideChip(strings.guideTapFire, accent)
              GuideChip(strings.guideHoldDragAds, accent)
              GuideChip(strings.guideReleaseFire, accent)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = actionHintText,
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              letterSpacing = tacticalSpacing(1.sp),
              color = accent,
            )

            if (current.showNextButton) {
              Box(
                modifier = Modifier
                  .height(48.dp)
                  .padding(vertical = 6.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(accent)
                  .clickable(onClick = onNext)
                  .padding(horizontal = 14.dp)
                  .testTag("tutorial_next_button"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = if (current.index + 1 >= current.total) strings.done else strings.next,
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  letterSpacing = tacticalSpacing(1.2.sp),
                  color = CharcoalVoid,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GuideChip(label: String, accent: Color) {
  val monoFont = activeMonoFont()
  Text(
    text = label,
    fontFamily = monoFont,
    fontWeight = FontWeight.Bold,
    fontSize = 9.sp,
    color = BoneWhite,
    modifier = Modifier
      .clip(RoundedCornerShape(4.dp))
      .background(GunmetalDark.copy(alpha = 0.85f))
      .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
      .padding(horizontal = 6.dp, vertical = 3.dp),
  )
}

/**
 * Clean tutorial completion modal shown after completing either Shooter or Parkour tutorial.
 */
@Composable
fun TutorialCompleteOverlay(
  completedMode: GameMode,
  showTryParkourTutorial: Boolean,
  onPlayMode: () -> Unit,
  onTryOtherTutorial: () -> Unit,
  onMainMenu: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val layoutDir = if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
  val accent = if (completedMode == GameMode.PARKOUR) OliveReady else SavannaAmber
  val modeLabel = strings.modeLabel(completedMode)

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.78f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 310.dp, max = 400.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(GunmetalSurface)
          .border(1.6.dp, accent.copy(alpha = 0.88f), RoundedCornerShape(10.dp))
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
        Text(
          text = strings.tutorialCompleteTitle,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 21.sp,
          letterSpacing = tacticalSpacing(2.sp),
          color = accent,
          textAlign = TextAlign.Center,
        )
        Text(
          text = if (completedMode == GameMode.PARKOUR) {
            strings.tutorialCompleteParkourBody
          } else {
            strings.tutorialCompleteShooterBody
          },
          fontFamily = monoFont,
          fontSize = 11.sp,
          lineHeight = 16.sp,
          color = MutedSteel,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent)
            .clickable(onClick = onPlayMode)
            .testTag("tutorial_done_play_button"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = strings.playModeButton(modeLabel),
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            letterSpacing = tacticalSpacing(1.6.sp),
            color = CharcoalVoid,
          )
        }
        if (showTryParkourTutorial) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalElevated)
              .border(1.dp, OliveReady.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
              .clickable(onClick = onTryOtherTutorial)
              .testTag("tutorial_next_mode_button"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = strings.tryParkourTutorialButton,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              letterSpacing = tacticalSpacing(1.4.sp),
              color = OliveReady,
            )
          }
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(GunmetalDark)
            .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onMainMenu)
            .testTag("tutorial_done_menu_button"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = strings.mainMenu,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = tacticalSpacing(1.4.sp),
            color = BoneWhite,
          )
        }
      }
    }
  }
}
