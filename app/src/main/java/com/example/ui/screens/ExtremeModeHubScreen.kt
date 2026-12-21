package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.localizeDigits
import com.example.game.model.GameSettings
import com.example.game.model.TimeOfDayPreset
import com.example.game.model.WeatherType
import com.example.game.modes.ExtremeGameMode
import com.example.game.world.ArenaMapId
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing

/**
 * Cinematic full-screen hub showcasing all 12 playable Extreme Game Modes,
 * 8 handcrafted 3D Maps, and live Time-of-Day / Weather environment overrides.
 */
@Composable
fun ExtremeModeHubScreen(
  settings: GameSettings,
  onUpdateSettings: (GameSettings) -> Unit,
  onLaunch: (ExtremeGameMode, ArenaMapId) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val layoutDir = if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  var selectedMode by remember { mutableStateOf(ExtremeGameMode.TEAM_DEATHMATCH) }
  var selectedMap by remember { mutableStateOf(ArenaMapId.byNameOrDefault(selectedMode.recommendedMapId)) }

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(CharcoalVoid)
        .testTag("extreme_hub_screen"),
    ) {
      // Atmospheric hero backdrop
      Image(
        painter = painterResource(id = R.drawable.img_maps_preview_1797840960142),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        alpha = 0.22f,
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                CharcoalVoid.copy(alpha = 0.88f),
                CharcoalVoid.copy(alpha = 0.78f),
                CharcoalVoid.copy(alpha = 0.94f),
              ),
            ),
          ),
      )

      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
              onClick = onBack,
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(GunmetalDark)
                .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
                .testTag("extreme_hub_back_button"),
            ) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = if (isFa) "بازگشت" else "Back",
                tint = BoneWhite,
              )
            }
            Column {
              Text(
                text = if (isFa) "۱۲ حالت بازی و ۸ نقشه سه‌بعدی" else "12 EXTREME MODES • 8 MAPS",
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                letterSpacing = tacticalSpacing(1.4.sp),
                color = SavannaAmber,
              )
              Text(
                text = if (isFa) "انتخاب حالت، نقشه، زمان روز و آب‌وهوای پویا (کاملاً آفلاین)" else "Pick mode, map, lighting & dynamic weather — 100% Offline",
                fontFamily = monoFont,
                fontSize = 10.sp,
                color = MutedSteel,
              )
            }
          }

          // Quick DEPLOY button
          Row(
            modifier = Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(Color(selectedMode.accentHex))
              .clickable { onLaunch(selectedMode, selectedMap) }
              .padding(horizontal = 18.dp)
              .testTag("extreme_deploy_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = CharcoalVoid, modifier = Modifier.size(20.dp))
            Text(
              text = if (isFa) "شروع نبرد" else "DEPLOY",
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              letterSpacing = tacticalSpacing(1.2.sp),
              color = CharcoalVoid,
            )
          }
        }

        // Main two-pane landscape layout
        Row(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // LEFT: 12 Modes list
          Column(
            modifier = Modifier
              .weight(1.25f)
              .fillMaxHeight()
              .clip(RoundedCornerShape(10.dp))
              .background(GunmetalSurface.copy(alpha = 0.85f))
              .border(1.dp, TacticalBorder, RoundedCornerShape(10.dp))
              .padding(10.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ExtremeGameMode.entries.chunked(2).forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                pair.forEach { mode ->
                  val active = mode == selectedMode
                  val accent = Color(mode.accentHex)
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .height(74.dp)
                      .clip(RoundedCornerShape(7.dp))
                      .background(if (active) accent.copy(alpha = 0.22f) else GunmetalDark.copy(alpha = 0.9f))
                      .border(if (active) 1.6.dp else 1.dp, if (active) accent else TacticalBorder.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                      .clickable {
                        selectedMode = mode
                        selectedMap = ArenaMapId.byNameOrDefault(mode.recommendedMapId)
                      }
                      .padding(horizontal = 10.dp, vertical = 7.dp)
                      .testTag("extreme_mode_${mode.id}"),
                    verticalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = mode.title(lang),
                        fontFamily = displayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (active) BoneWhite else BoneWhite.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Spacer(Modifier.width(4.dp))
                      Text(
                        text = mode.badge(lang),
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = accent,
                        modifier = Modifier
                          .clip(RoundedCornerShape(3.dp))
                          .background(CharcoalVoid.copy(alpha = 0.72f))
                          .padding(horizontal = 4.dp, vertical = 2.dp),
                      )
                    }
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = localizeDigits("+${mode.rewardCoins}", lang),
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = HeadshotGold,
                      )
                      Text(
                        text = localizeDigits("+${mode.rewardXp} XP", lang),
                        fontFamily = monoFont,
                        fontSize = 9.sp,
                        color = ArmorCyan,
                      )
                      Text(
                        text = mode.defaultWeapon.label(lang),
                        fontFamily = monoFont,
                        fontSize = 8.sp,
                        color = MutedSteel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
              }
            }
          }

          // RIGHT: Selected Mode Brief + 8 Maps + Time/Weather
          Column(
            modifier = Modifier
              .weight(1.0f)
              .fillMaxHeight()
              .clip(RoundedCornerShape(10.dp))
              .background(GunmetalSurface.copy(alpha = 0.88f))
              .border(1.dp, Color(selectedMode.accentHex).copy(alpha = 0.65f), RoundedCornerShape(10.dp))
              .padding(12.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            // Brief banner
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color(selectedMode.accentHex).copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_extreme_modes_banner_1797840946619),
                contentDescription = selectedMode.title(lang),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.horizontalGradient(
                      listOf(CharcoalVoid.copy(alpha = 0.92f), CharcoalVoid.copy(alpha = 0.55f)),
                    ),
                  )
                  .padding(10.dp),
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = selectedMode.title(lang),
                    fontFamily = displayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(selectedMode.accentHex),
                    maxLines = 1,
                  )
                  Text(
                    text = selectedMode.desc(lang),
                    fontFamily = monoFont,
                    fontSize = 9.5.sp,
                    color = BoneWhite.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                      Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = HeadshotGold, modifier = Modifier.size(12.dp))
                      Text(localizeDigits("${selectedMode.rewardCoins}", lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = HeadshotGold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                      Icon(Icons.Filled.Stars, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(12.dp))
                      Text(localizeDigits("${selectedMode.rewardTokens}", lang), fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = ArmorCyan)
                    }
                  }
                }
              }
            }

            // Map selector
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              Icon(Icons.Filled.Map, contentDescription = null, tint = SavannaAmber, modifier = Modifier.size(14.dp))
              Text(
                text = if (isFa) "انتخاب نقشه (۸ نقشه)" else "SELECT MAP (8 ARENAS)",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = SavannaAmber,
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ArenaMapId.entries.forEach { arena ->
                val active = arena == selectedMap
                val c = Color(arena.primaryColorHex)
                Column(
                  modifier = Modifier
                    .width(116.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (active) c.copy(alpha = 0.25f) else GunmetalDark)
                    .border(if (active) 1.5.dp else 1.dp, if (active) c else TacticalBorder, RoundedCornerShape(6.dp))
                    .clickable { selectedMap = arena }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("arena_map_${arena.name}"),
                  verticalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = arena.title(lang),
                    fontFamily = displayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (active) BoneWhite else BoneWhite.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${arena.defaultTimeOfDay.label(lang)} • ${arena.defaultWeather.label(lang)}",
                    fontFamily = monoFont,
                    fontSize = 7.5.sp,
                    color = c,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            // Time of day picker
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              Icon(Icons.Filled.WbSunny, contentDescription = null, tint = SavannaAmber, modifier = Modifier.size(13.dp))
              Text(
                text = if (isFa) "زمان روز" else "TIME OF DAY",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = MutedSteel,
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              TimeOfDayPreset.entries.forEach { tod ->
                val active = settings.timeOfDay == tod
                Box(
                  modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) SavannaAmber else GunmetalDark)
                    .border(1.dp, if (active) SavannaAmber else TacticalBorder, RoundedCornerShape(5.dp))
                    .clickable { onUpdateSettings(settings.copy(timeOfDay = tod)) }
                    .padding(horizontal = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = tod.label(lang),
                    fontFamily = monoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    color = if (active) CharcoalVoid else BoneWhite,
                  )
                }
              }
            }

            // Weather picker
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              Icon(Icons.Filled.Cloud, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(13.dp))
              Text(
                text = if (isFa) "آب‌وهوا" else "WEATHER",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = MutedSteel,
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              WeatherType.entries.forEach { w ->
                val active = settings.weather == w
                Box(
                  modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (active) ArmorCyan else GunmetalDark)
                    .border(1.dp, if (active) ArmorCyan else TacticalBorder, RoundedCornerShape(5.dp))
                    .clickable { onUpdateSettings(settings.copy(weather = w)) }
                    .padding(horizontal = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = w.label(lang),
                    fontFamily = monoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    color = if (active) CharcoalVoid else BoneWhite,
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
