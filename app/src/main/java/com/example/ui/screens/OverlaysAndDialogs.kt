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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stars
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.game.i18n.localizeDigits
import androidx.compose.foundation.horizontalScroll
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.game.model.QualityLevel
import com.example.game.model.TimeOfDayPreset
import com.example.game.model.ViewDistanceLevel
import com.example.game.model.WeatherType
import com.example.game.modes.ExtremeMatchResult
import com.example.game.modes.MatchMedal
import com.example.game.offline.RewardSummary
import com.example.ui.components.DifficultySelector
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.HeadshotGold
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
  reward: RewardSummary? = null,
) {
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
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
          .widthIn(min = 310.dp, max = 390.dp)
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
        reward?.let { r ->
          RewardSummaryRow(r, isFa)
        }
        Spacer(modifier = Modifier.height(2.dp))
        OverlayBtn(strings.playAgain, Icons.Filled.Refresh, primary = true, onClick = onPlayAgain, testTag = "parkour_retry_button")
        OverlayBtn(strings.mainMenu, Icons.Filled.Close, primary = false, onClick = onMainMenu, testTag = "course_complete_menu_button")
      }
    }
  }
}

/**
 * Victory overlay displayed when all objectives of an offline Shooter mission are cleared.
 */
@Composable
fun MissionCompleteOverlay(
  reward: RewardSummary?,
  hasNextMission: Boolean,
  onNextMission: () -> Unit,
  onReplay: () -> Unit,
  onMainMenu: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.82f))
        .testTag("mission_complete_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 320.dp, max = 410.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, HeadshotGold.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = HeadshotGold, modifier = Modifier.size(34.dp))
        Text(
          text = if (isFa) "مأموریت با موفقیت انجام شد!" else "MISSION COMPLETE",
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 21.sp,
          letterSpacing = tacticalSpacing(1.8.sp),
          color = HeadshotGold,
          textAlign = TextAlign.Center,
        )
        reward?.let { r ->
          Text(
            text = if (isFa) r.titleFa else r.titleEn,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = BoneWhite,
          )
          if (r.completionTimeSec > 0f) {
            Text(
              text = formatCourseTime(r.completionTimeSec, lang),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = ArmorCyan,
            )
          }
          RewardSummaryRow(r, isFa)
        }
        Spacer(modifier = Modifier.height(2.dp))
        if (hasNextMission) {
          OverlayBtn(
            label = if (isFa) "مأموریت بعدی" else "NEXT MISSION",
            icon = Icons.Filled.PlayArrow,
            primary = true,
            onClick = onNextMission,
            testTag = "mission_next_button",
          )
        }
        OverlayBtn(
          label = if (isFa) "تکرار مأموریت" else "REPLAY",
          icon = Icons.Filled.Refresh,
          primary = !hasNextMission,
          onClick = onReplay,
          testTag = "mission_replay_button",
        )
        OverlayBtn(
          label = if (isFa) "منوی اصلی" else "MAIN MENU",
          icon = Icons.Filled.Close,
          primary = false,
          onClick = onMainMenu,
          testTag = "mission_menu_button",
        )
      }
    }
  }
}

@Composable
private fun RewardSummaryRow(reward: RewardSummary, isFa: Boolean) {
  val lang = LocalAppLanguage.current
  val monoFont = activeMonoFont()
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .background(GunmetalDark)
      .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
      .padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      RewardChip(Icons.Filled.MonetizationOn, "+${localizeDigits("${reward.coinsEarned}", lang)}", HeadshotGold)
      RewardChip(Icons.Filled.Stars, "+${localizeDigits("${reward.tokensEarned}", lang)}", ArmorCyan)
      RewardChip(Icons.Filled.Bolt, "+${localizeDigits("${reward.xpEarned}", lang)} XP", OliveReady)
    }
    if (reward.leveledUp) {
      Text(
        text = if (isFa) "ارتقا به سطح ${localizeDigits("${reward.newLevel}", lang)}!" else "LEVEL UP! LV.${reward.newLevel}",
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = HeadshotGold,
      )
    }
    if (reward.newAchievementsCount > 0) {
      Text(
        text = if (isFa) {
          "${localizeDigits("${reward.newAchievementsCount}", lang)} دستاورد جدید باز شد!"
        } else {
          "${reward.newAchievementsCount} NEW ACHIEVEMENT(S)!"
        },
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        color = OliveReady,
      )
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
  onOpenAdvancedDiagnostics: () -> Unit = {},
  onResetSave: (() -> Unit)? = null,
) {
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  var confirmResetVisible by remember { mutableStateOf(false) }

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
                  .clickable { onChange(settings.withPreset(preset)) }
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

          // Independent Next-Gen Graphics Overrides
          QualityToggleRow(
            label = if (isFa) "کیفیت سایه‌ها" else "SHADOW QUALITY",
            options = QualityLevel.entries.map { it.label(lang) },
            selectedIndex = settings.shadowQuality.ordinal,
            testTagPrefix = "shadow_q",
          ) { idx -> onChange(settings.copy(shadowQuality = QualityLevel.entries[idx])) }

          QualityToggleRow(
            label = if (isFa) "کیفیت بافت‌ها" else "TEXTURE QUALITY",
            options = QualityLevel.entries.map { it.label(lang) },
            selectedIndex = settings.textureQuality.ordinal,
            testTagPrefix = "tex_q",
          ) { idx -> onChange(settings.copy(textureQuality = QualityLevel.entries[idx])) }

          QualityToggleRow(
            label = if (isFa) "کیفیت جلوه‌ها" else "EFFECTS QUALITY",
            options = QualityLevel.entries.map { it.label(lang) },
            selectedIndex = settings.effectsQuality.ordinal,
            testTagPrefix = "fx_q",
          ) { idx -> onChange(settings.copy(effectsQuality = QualityLevel.entries[idx])) }

          QualityToggleRow(
            label = if (isFa) "برد دید" else "VIEW DISTANCE",
            options = ViewDistanceLevel.entries.map { it.label(lang) },
            selectedIndex = settings.viewDistance.ordinal,
            testTagPrefix = "view_dist",
          ) { idx -> onChange(settings.copy(viewDistance = ViewDistanceLevel.entries[idx])) }

          SliderSetting(
            label = if (isFa) "مقیاس وضوح تصویر" else "RESOLUTION SCALE",
            value = settings.resolutionScale,
            range = 0.6f..1.0f,
            language = lang,
          ) { onChange(settings.copy(resolutionScale = it)) }

          ToggleSetting(
            label = if (isFa) "ضد پلکانی (AA)" else "ANTI-ALIASING",
            checked = settings.antiAliasing,
          ) { onChange(settings.copy(antiAliasing = it)) }

          Text(if (isFa) "زمان روز" else "TIME OF DAY", fontFamily = monoFont, fontSize = 10.sp, color = MutedSteel)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            TimeOfDayPreset.entries.forEach { tod ->
              val active = tod == settings.timeOfDay
              Box(
                modifier = Modifier
                  .height(48.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(if (active) SavannaAmber else GunmetalDark)
                  .border(1.dp, if (active) SavannaAmber else TacticalBorder, RoundedCornerShape(5.dp))
                  .clickable { onChange(settings.copy(timeOfDay = tod)) }
                  .padding(horizontal = 10.dp)
                  .testTag("tod_${tod.name.lowercase()}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(tod.label(lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = if (active) CharcoalVoid else BoneWhite)
              }
            }
          }

          Text(if (isFa) "آب‌وهوا" else "WEATHER", fontFamily = monoFont, fontSize = 10.sp, color = MutedSteel)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            WeatherType.entries.forEach { w ->
              val active = w == settings.weather
              Box(
                modifier = Modifier
                  .height(48.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(if (active) ArmorCyan else GunmetalDark)
                  .border(1.dp, if (active) ArmorCyan else TacticalBorder, RoundedCornerShape(5.dp))
                  .clickable { onChange(settings.copy(weather = w)) }
                  .padding(horizontal = 10.dp)
                  .testTag("weather_${w.name.lowercase()}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(w.label(lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = if (active) CharcoalVoid else BoneWhite)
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
          SliderSetting(
            label = if (isFa) "صدای محیط / موسیقی" else "AMBIENT / MUSIC",
            value = if (settings.musicMuted) 0f else settings.musicVolume,
            range = 0f..1f,
            language = lang,
          ) {
            onChange(settings.copy(musicVolume = it, musicMuted = it <= 0.01f))
          }

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          ToggleSetting(
            label = if (isFa) "قفل خودکار روی دشمن (ایم‌اسیست)" else "AIM ASSIST LOCK",
            checked = settings.aimAssistEnabled,
          ) { onChange(settings.copy(aimAssistEnabled = it)) }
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

          HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

          Text(strings.advancedDiagnosticsTitle, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .clip(RoundedCornerShape(5.dp))
              .background(GunmetalDark)
              .border(1.dp, ArmorCyan.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
              .clickable(onClick = onOpenAdvancedDiagnostics)
              .testTag("settings_advanced_diagnostics_button"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              strings.openAdvancedDiagnosticsButton,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              letterSpacing = tacticalSpacing(1.sp),
              color = ArmorCyan,
            )
          }

          if (onResetSave != null) {
            HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))
            if (!confirmResetVisible) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .clip(RoundedCornerShape(5.dp))
                  .background(GunmetalDark)
                  .border(1.dp, ThreatCrimson.copy(alpha = 0.72f), RoundedCornerShape(5.dp))
                  .clickable { confirmResetVisible = true }
                  .testTag("settings_reset_save_button"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = ThreatCrimson, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (isFa) "بازنشانی پیشرفت و ذخیره محلی" else "RESET LOCAL SAVE",
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  color = ThreatCrimson,
                )
              }
            } else {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(ThreatCrimson.copy(alpha = 0.14f))
                  .border(1.dp, ThreatCrimson, RoundedCornerShape(6.dp))
                  .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = if (isFa) "همه سکه‌ها، آیتم‌ها و رکوردها پاک شوند؟" else "Clear all coins, items, missions and records?",
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.sp,
                  color = BoneWhite,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(ThreatCrimson)
                      .clickable {
                        confirmResetVisible = false
                        onResetSave()
                      }
                      .testTag("settings_reset_save_confirm"),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = if (isFa) "تأیید حذف" else "CONFIRM RESET",
                      fontFamily = displayFont,
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp,
                      color = BoneWhite,
                    )
                  }
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .clip(RoundedCornerShape(5.dp))
                      .background(GunmetalDark)
                      .border(1.dp, TacticalBorder, RoundedCornerShape(5.dp))
                      .clickable { confirmResetVisible = false }
                      .testTag("settings_reset_save_cancel"),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = if (isFa) "انصراف" else "CANCEL",
                      fontFamily = displayFont,
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp,
                      color = BoneWhite,
                    )
                  }
                }
              }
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

@Composable
private fun QualityToggleRow(
  label: String,
  options: List<String>,
  selectedIndex: Int,
  testTagPrefix: String,
  onSelect: (Int) -> Unit,
) {
  val monoFont = activeMonoFont()
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, fontFamily = monoFont, fontSize = 10.sp, color = MutedSteel)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      options.forEachIndexed { idx, text ->
        val active = idx == selectedIndex
        Box(
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) ArmorCyan else GunmetalDark)
            .border(1.dp, if (active) ArmorCyan else TacticalBorder, RoundedCornerShape(5.dp))
            .clickable { onSelect(idx) }
            .testTag("${testTagPrefix}_$idx"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = text,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = if (active) CharcoalVoid else BoneWhite,
          )
        }
      }
    }
  }
}

/**
 * Cinematic match-end overlay for all 12 Extreme Game Modes with Gold/Silver/Bronze medal and offline rewards.
 */
@Composable
fun ExtremeMatchResultsOverlay(
  result: ExtremeMatchResult,
  onPlayAgain: () -> Unit,
  onModeHub: () -> Unit,
  onMainMenu: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  val accent = when (result.medal) {
    MatchMedal.GOLD -> HeadshotGold
    MatchMedal.SILVER -> ArmorCyan
    MatchMedal.BRONZE -> SavannaAmber
    MatchMedal.NONE -> ThreatCrimson
  }

  RtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.86f))
        .testTag("extreme_results_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(min = 340.dp, max = 440.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(GunmetalSurface)
          .border(2.dp, accent, RoundedCornerShape(12.dp))
          .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          Icons.Filled.EmojiEvents,
          contentDescription = result.medal.label(lang),
          tint = accent,
          modifier = Modifier.size(38.dp),
        )
        Text(
          text = if (result.victory) {
            if (isFa) "پیروزی!" else "VICTORY"
          } else {
            if (isFa) "پایان نبرد" else "MATCH OVER"
          },
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 24.sp,
          letterSpacing = tacticalSpacing(2.sp),
          color = accent,
        )
        Text(
          text = "${result.mode.title(lang)} • ${result.medal.label(lang)}",
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          color = BoneWhite,
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(GunmetalDark)
            .padding(vertical = 8.dp, horizontal = 12.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(localizeDigits("${result.kills}", lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SavannaAmber)
            Text(if (isFa) "حذف" else "KO", fontFamily = monoFont, fontSize = 9.sp, color = MutedSteel)
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(localizeDigits("${result.accuracyPct}%", lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ArmorCyan)
            Text(if (isFa) "دقت" else "ACC", fontFamily = monoFont, fontSize = 9.sp, color = MutedSteel)
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatCourseTime(result.elapsedSec, lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = OliveReady)
            Text(if (isFa) "زمان" else "TIME", fontFamily = monoFont, fontSize = 9.sp, color = MutedSteel)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = HeadshotGold, modifier = Modifier.size(16.dp))
            Text(localizeDigits("+${result.coinsEarned}", lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = HeadshotGold)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Stars, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(16.dp))
            Text(localizeDigits("+${result.tokensEarned}", lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ArmorCyan)
          }
          Text(
            localizeDigits("+${result.xpEarned} XP", lang),
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = OliveReady,
          )
        }
        if (result.leveledUp) {
          Text(
            text = if (isFa) "ارتقا به سطح ${localizeDigits("${result.newLevel}", lang)}!" else "LEVEL UP! LV ${result.newLevel}",
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = CharcoalVoid,
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(HeadshotGold)
              .padding(horizontal = 10.dp, vertical = 3.dp),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(modifier = Modifier.weight(1f)) {
            OverlayBtn(if (isFa) "تکرار" else "PLAY AGAIN", Icons.Filled.Refresh, primary = true, onClick = onPlayAgain, testTag = "extreme_replay_button")
          }
          Box(modifier = Modifier.weight(1f)) {
            OverlayBtn(if (isFa) "حالت‌ها" else "MODES", Icons.Filled.Bolt, primary = false, onClick = onModeHub, testTag = "extreme_modes_hub_button")
          }
        }
        OverlayBtn(if (isFa) "منوی اصلی" else "MAIN MENU", Icons.Filled.Close, primary = false, onClick = onMainMenu, testTag = "extreme_menu_button")
      }
    }
  }
}
