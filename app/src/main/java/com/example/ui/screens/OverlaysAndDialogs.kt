package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.formatCourseTime
import com.example.game.i18n.formatPercent
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.ui.components.DifficultySelector
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.ThreatCrimson
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing
import java.util.Locale

@Composable
private fun RtlScope(content: @Composable () -> Unit) {
  val dir = if (LocalAppLanguage.current.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
  CompositionLocalProvider(LocalLayoutDirection provides dir, content = content)
}

/**
 * Compact Pause Overlay (Resume / Reset Run / Settings / Menu)
 */
@Composable
fun PauseOverlay(
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onOpenSettings: () -> Unit,
  onMainMenu: () -> Unit,
  showRestart: Boolean = true,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.78f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .width(300.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, SavannaAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          strings.paused,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 22.sp,
          letterSpacing = tacticalSpacing(2.5.sp),
          color = SavannaAmber,
        )
        Spacer(modifier = Modifier.height(2.dp))
        OverlayBtn(strings.resume, Icons.Filled.PlayArrow, primary = true, onClick = onResume, testTag = "resume_button")
        if (showRestart) {
          OverlayBtn(strings.resetRun, Icons.Filled.Refresh, primary = false, onClick = onRestart, testTag = "restart_button")
        }
        OverlayBtn(strings.settings, Icons.Filled.Settings, primary = false, onClick = onOpenSettings, testTag = "pause_settings_button")
        OverlayBtn(strings.mainMenu, Icons.Filled.Close, primary = false, onClick = onMainMenu, testTag = "menu_button")
      }
    }
  }
}

/**
 * Brief elimination overlay showing the automatic 2-second respawn countdown.
 */
@Composable
fun DefeatedOverlay(
  selectedDifficulty: EnemyDifficulty,
  enemiesDefeated: Int,
  respawnRemainingSec: Float,
  respawnDurationSec: Float,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val safeDuration = respawnDurationSec.coerceAtLeast(0.1f)
  val progress = (1f - (respawnRemainingSec / safeDuration)).coerceIn(0f, 1f)
  val secsLabel = String.format(Locale.US, "%.1f", respawnRemainingSec.coerceAtLeast(0f))

  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(ThreatCrimson.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 310.dp, max = 380.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface.copy(alpha = 0.92f))
          .border(1.5.dp, ThreatCrimson.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
          .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          strings.eliminatedBanner,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 21.sp,
          letterSpacing = tacticalSpacing(2.0.sp),
          color = ThreatCrimson,
          textAlign = TextAlign.Center,
        )
        Text(
          strings.koSummary(enemiesDefeated, strings.difficultyLabel(selectedDifficulty)),
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          color = BoneWhite,
        )
        LinearProgressIndicator(
          progress = { progress },
          color = SavannaAmber,
          trackColor = CharcoalVoid,
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        )
        Text(
          strings.respawningIn(secsLabel),
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          letterSpacing = tacticalSpacing(1.2.sp),
          color = SavannaAmber,
        )
      }
    }
  }
}

/**
 * Clean completion overlay when the player reaches the Parkour Finish line.
 */
@Composable
fun CourseCompleteOverlay(
  courseTimeSec: Float,
  bestTimeSec: Float,
  isNewBest: Boolean,
  onPlayAgain: () -> Unit,
  onMainMenu: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.80f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 310.dp, max = 380.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, OliveReady.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Filled.Flag, contentDescription = null, tint = OliveReady, modifier = Modifier.size(30.dp))
        Text(
          strings.courseClear,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 22.sp,
          letterSpacing = tacticalSpacing(2.2.sp),
          color = OliveReady,
          textAlign = TextAlign.Center,
        )
        Text(
          formatCourseTime(courseTimeSec, lang),
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 30.sp,
          letterSpacing = tacticalSpacing(1.6.sp),
          color = BoneWhite,
        )
        if (isNewBest) {
          Text(
            strings.newBestTime,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = tacticalSpacing(1.4.sp),
            color = CharcoalVoid,
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(SavannaAmber)
              .padding(horizontal = 10.dp, vertical = 3.dp),
          )
        } else if (bestTimeSec > 0f) {
          Text(
            strings.bestTimePrefix(formatCourseTime(bestTimeSec, lang)),
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = MutedSteel,
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        OverlayBtn(strings.playAgain, Icons.Filled.Refresh, primary = true, onClick = onPlayAgain, testTag = "parkour_retry_button")
        OverlayBtn(strings.mainMenu, Icons.Filled.Close, primary = false, onClick = onMainMenu, testTag = "course_complete_menu_button")
      }
    }
  }
}

/**
 * Localized loading overlay displayed briefly while OpenGL shaders & meshes initialize.
 */
@Composable
fun LoadingOverlay() {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.94f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 280.dp, max = 380.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, SavannaAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        CircularProgressIndicator(color = SavannaAmber, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
        Text(
          text = strings.loadingTitle,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 18.sp,
          letterSpacing = tacticalSpacing(1.5.sp),
          color = BoneWhite,
          textAlign = TextAlign.Center,
        )
        Text(
          text = strings.loadingSubtitle,
          fontFamily = monoFont,
          fontSize = 11.sp,
          color = MutedSteel,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

/**
 * Localized error overlay if 3D graphics initialization fails.
 */
@Composable
fun ErrorOverlay(
  errorDetail: String,
  onRetry: () -> Unit,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.94f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 300.dp, max = 420.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, ThreatCrimson.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
          .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = ThreatCrimson, modifier = Modifier.size(32.dp))
        Text(
          text = strings.errorTitle,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 19.sp,
          letterSpacing = tacticalSpacing(1.5.sp),
          color = ThreatCrimson,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "${strings.errorBodyPrefix}$errorDetail",
          fontFamily = monoFont,
          fontSize = 11.sp,
          color = BoneWhite,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        OverlayBtn(strings.retry, Icons.Filled.Refresh, primary = true, onClick = onRetry, testTag = "error_retry_button")
      }
    }
  }
}

/**
 * Lean Language, Graphics, Sensitivity, Controls & Audio Settings Modal
 */
@Composable
fun SettingsDialog(
  settings: GameSettings,
  onChange: (GameSettings) -> Unit,
  onClose: () -> Unit,
  onReplayShooterTutorial: () -> Unit = {},
  onReplayParkourTutorial: () -> Unit = {},
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.82f))
        .clickable(onClick = onClose),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 560.dp)
          .fillMaxWidth(0.84f)
          .height(310.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, TacticalBorder, RoundedCornerShape(8.dp))
          .clickable(enabled = false) {}
          .padding(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            strings.settings,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            letterSpacing = tacticalSpacing(1.6.sp),
            color = SavannaAmber,
          )
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_settings")) {
            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = BoneWhite)
          }
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(strings.languageLabel, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { entry ->
              val active = entry == settings.language
              Box(
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(if (active) SavannaAmber else GunmetalDark)
                  .border(1.dp, if (active) SavannaAmber else TacticalBorder, RoundedCornerShape(5.dp))
                  .clickable { onChange(settings.copy(language = entry)) }
                  .testTag("language_${entry.code}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  entry.nativeLabel,
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  color = if (active) CharcoalVoid else BoneWhite,
                )
              }
            }
          }

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          Text(strings.enemyDifficultyLabel, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
          DifficultySelector(
            selected = settings.difficulty,
            onSelect = { onChange(settings.copy(difficulty = it)) },
            itemWidth = 96.dp,
          )

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          Text(strings.graphicsLabel, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GraphicsPreset.entries.forEach { preset ->
              val active = preset == settings.graphicsPreset
              Box(
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(if (active) SavannaAmber else GunmetalDark)
                  .border(1.dp, if (active) SavannaAmber else TacticalBorder, RoundedCornerShape(5.dp))
                  .clickable { onChange(settings.copy(graphicsPreset = preset)) }
                  .testTag("preset_${preset.name.lowercase()}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  strings.presetLabel(preset),
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  color = if (active) CharcoalVoid else BoneWhite,
                )
              }
            }
          }

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          SliderSetting(strings.lookSensitivityLabel, settings.lookSensitivity, 0.35f..2.5f, lang) {
            onChange(settings.copy(lookSensitivity = it))
          }
          SliderSetting(strings.adsSensitivityLabel, settings.adsSensitivity, 0.25f..1.5f, lang) {
            onChange(settings.copy(adsSensitivity = it))
          }
          SliderSetting(strings.buttonScaleLabel, settings.buttonScale, 0.75f..1.35f, lang) {
            onChange(settings.copy(buttonScale = it))
          }
          SliderSetting(strings.hudOpacityLabel, settings.hudOpacity, 0.35f..1.0f, lang) {
            onChange(settings.copy(hudOpacity = it))
          }
          SliderSetting(strings.soundVolumeLabel, settings.masterVolume, 0f..1f, lang) {
            onChange(settings.copy(masterVolume = it, muted = it <= 0.01f))
          }

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          ToggleSetting(strings.showFpsLabel, settings.showFps) { onChange(settings.copy(showFps = it)) }
          ToggleSetting(strings.parkourTimerLabel, settings.showParkourTimer) { onChange(settings.copy(showParkourTimer = it)) }
          ToggleSetting(strings.invertYLabel, settings.invertY) { onChange(settings.copy(invertY = it)) }
          ToggleSetting(strings.hapticsLabel, settings.hapticsEnabled) { onChange(settings.copy(hapticsEnabled = it)) }

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          Text(strings.replayTutorialLabel, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(GunmetalDark)
                .border(1.dp, SavannaAmber.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                .clickable(onClick = onReplayShooterTutorial)
                .testTag("replay_shooter_tutorial_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                strings.shooterTitle,
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = tacticalSpacing(1.sp),
                color = SavannaAmber,
              )
            }
            Box(
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(GunmetalDark)
                .border(1.dp, OliveReady.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                .clickable(onClick = onReplayParkourTutorial)
                .testTag("replay_parkour_tutorial_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                strings.parkourTitle,
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = tacticalSpacing(1.sp),
                color = OliveReady,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SliderSetting(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  language: AppLanguage,
  onValueChange: (Float) -> Unit,
) {
  val monoFont = activeMonoFont()
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, fontFamily = monoFont, fontSize = 11.sp, color = BoneWhite)
      Text(formatPercent(value, language), fontFamily = monoFont, fontSize = 11.sp, color = SavannaAmber)
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = SavannaAmber,
        activeTrackColor = SavannaAmber,
        inactiveTrackColor = CharcoalVoid,
      ),
    )
  }
}

@Composable
private fun ToggleSetting(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
  val monoFont = activeMonoFont()
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, fontFamily = monoFont, fontSize = 11.sp, color = BoneWhite)
    Switch(
      checked = checked,
      onCheckedChange = onToggle,
      colors = SwitchDefaults.colors(
        checkedThumbColor = CharcoalVoid,
        checkedTrackColor = SavannaAmber,
        uncheckedTrackColor = CharcoalVoid,
      ),
    )
  }
}

@Composable
private fun OverlayBtn(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  primary: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val displayFont = activeDisplayFont()
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(48.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (primary) SavannaAmber else GunmetalElevated)
      .border(1.dp, if (primary) SavannaAmber else TacticalBorder, RoundedCornerShape(6.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = if (primary) CharcoalVoid else BoneWhite, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      fontFamily = displayFont,
      fontWeight = FontWeight.Bold,
      fontSize = 14.sp,
      letterSpacing = tacticalSpacing(1.4.sp),
      color = if (primary) CharcoalVoid else BoneWhite,
    )
  }
}
