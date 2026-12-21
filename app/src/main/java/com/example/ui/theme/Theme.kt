package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.stringsFor

@Composable
fun SavannaStrikeTheme(
  language: AppLanguage = AppLanguage.PERSIAN,
  accentRgb: Triple<Float, Float, Float>? = null,
  secondaryRgb: Triple<Float, Float, Float>? = null,
  content: @Composable () -> Unit,
) {
  val primaryCol = accentRgb?.let {
    Color(it.first.coerceIn(0f, 1f), it.second.coerceIn(0f, 1f), it.third.coerceIn(0f, 1f))
  } ?: SavannaAmber
  val secondaryCol = secondaryRgb?.let {
    Color(it.first.coerceIn(0f, 1f), it.second.coerceIn(0f, 1f), it.third.coerceIn(0f, 1f))
  } ?: OliveReady

  val scheme = darkColorScheme(
    primary = primaryCol,
    onPrimary = CharcoalVoid,
    primaryContainer = primaryCol.copy(alpha = 0.25f),
    onPrimaryContainer = BoneWhite,
    secondary = secondaryCol,
    onSecondary = CharcoalVoid,
    secondaryContainer = GunmetalElevated,
    onSecondaryContainer = BoneWhite,
    tertiary = ArmorCyan,
    onTertiary = CharcoalVoid,
    background = CharcoalVoid,
    onBackground = BoneWhite,
    surface = GunmetalSurface,
    onSurface = BoneWhite,
    surfaceVariant = GunmetalElevated,
    onSurfaceVariant = MutedSteel,
    outline = TacticalBorder,
    error = ThreatCrimson,
    onError = BoneWhite,
  )

  val isPersian = language == AppLanguage.PERSIAN
  CompositionLocalProvider(
    LocalAppLanguage provides language,
    LocalStrings provides stringsFor(language),
  ) {
    MaterialTheme(
      colorScheme = scheme,
      typography = typographyFor(isPersian),
      content = content,
    )
  }
}

@Composable
@ReadOnlyComposable
fun activeDisplayFont(): FontFamily =
  if (LocalAppLanguage.current == AppLanguage.PERSIAN) YekanFont else TacticalDisplayFont

@Composable
@ReadOnlyComposable
fun activeMonoFont(): FontFamily =
  if (LocalAppLanguage.current == AppLanguage.PERSIAN) YekanFont else TacticalMonoFont

@Composable
@ReadOnlyComposable
fun activeBodyFont(): FontFamily =
  if (LocalAppLanguage.current == AppLanguage.PERSIAN) YekanFont else TacticalBodyFont

@Composable
@ReadOnlyComposable
fun tacticalSpacing(englishSp: TextUnit): TextUnit =
  if (LocalAppLanguage.current == AppLanguage.PERSIAN) 0.sp else englishSp
