package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val TacticalDisplayFont = FontFamily(
  Font(R.font.chakra_petch, FontWeight.Normal),
  Font(R.font.chakra_petch, FontWeight.Medium),
  Font(R.font.chakra_petch, FontWeight.SemiBold),
  Font(R.font.chakra_petch, FontWeight.Bold),
)

val TacticalBodyFont = FontFamily(
  Font(R.font.inter, FontWeight.Normal),
  Font(R.font.inter, FontWeight.Medium),
  Font(R.font.inter, FontWeight.SemiBold),
  Font(R.font.inter, FontWeight.Bold),
)

val TacticalMonoFont = FontFamily(
  Font(R.font.jetbrains_mono, FontWeight.Normal),
  Font(R.font.jetbrains_mono, FontWeight.Medium),
  Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val YekanFont = FontFamily(
  Font(R.font.yekan, FontWeight.Normal),
  Font(R.font.yekan, FontWeight.Medium),
  Font(R.font.yekan, FontWeight.SemiBold),
  Font(R.font.yekan, FontWeight.Bold),
)

val VazirmatnFont = FontFamily(
  Font(R.font.vazirmatn, FontWeight.Normal),
  Font(R.font.vazirmatn, FontWeight.Medium),
  Font(R.font.vazirmatn, FontWeight.SemiBold),
  Font(R.font.vazirmatn, FontWeight.Bold),
)

val Typography = typographyFor(isPersian = false)

fun typographyFor(isPersian: Boolean): Typography {
  val display = if (isPersian) YekanFont else TacticalDisplayFont
  val body = if (isPersian) YekanFont else TacticalBodyFont
  val mono = if (isPersian) YekanFont else TacticalMonoFont
  // Non-zero letterSpacing breaks cursive Arabic/Persian glyph joining on Skia/HarfBuzz.
  return Typography(
    displayLarge =
      TextStyle(
        fontFamily = display,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = if (isPersian) 54.sp else 46.sp,
        letterSpacing = if (isPersian) 0.sp else 2.sp,
      ),
    displayMedium =
      TextStyle(
        fontFamily = display,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = if (isPersian) 38.sp else 34.sp,
        letterSpacing = if (isPersian) 0.sp else 1.5.sp,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = if (isPersian) 30.sp else 26.sp,
        letterSpacing = if (isPersian) 0.sp else 1.2.sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = if (isPersian) 22.sp else 20.sp,
        letterSpacing = if (isPersian) 0.sp else 1.sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = body,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = if (isPersian) 22.sp else 20.sp,
        letterSpacing = 0.sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = body,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = if (isPersian) 19.sp else 16.sp,
        letterSpacing = 0.sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = display,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = if (isPersian) 19.sp else 16.sp,
        letterSpacing = if (isPersian) 0.sp else 1.2.sp,
      ),
    labelSmall =
      TextStyle(
        fontFamily = mono,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = if (isPersian) 15.sp else 12.sp,
        letterSpacing = if (isPersian) 0.sp else 0.6.sp,
      ),
  )
}

