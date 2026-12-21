package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing
import kotlinx.coroutines.delay

/**
 * Brief, atmospheric offline splash screen showcasing desert outpost key art.
 * Makes zero network calls and advances straight to the main menu once local state is ready.
 */
@Composable
fun OfflineSplashScreen(
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  var started by remember { mutableStateOf(false) }
  val progress by animateFloatAsState(
    targetValue = if (started) 1f else 0.08f,
    animationSpec = tween(durationMillis = 1250),
    label = "splash_progress",
  )

  LaunchedEffect(Unit) {
    started = true
    delay(1350L)
    onFinished()
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CharcoalVoid)
      .testTag("offline_splash_screen"),
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_savanna_splash_1797840185593),
      contentDescription = strings.gameTitleFull,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops = arrayOf(
              0.0f to CharcoalVoid.copy(alpha = 0.55f),
              0.45f to Color.Transparent,
              0.82f to CharcoalVoid.copy(alpha = 0.88f),
              1.0f to CharcoalVoid.copy(alpha = 0.96f),
            ),
          ),
        ),
    )
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .padding(horizontal = 36.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = strings.gameTitleFull,
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        letterSpacing = tacticalSpacing(4.sp),
        color = BoneWhite,
      )
      Text(
        text = if (lang == AppLanguage.PERSIAN) "نسخه کامل آفلاین • بیابان ساوانا" else "OFFLINE 3D TACTICAL EDITION",
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = tacticalSpacing(2.5.sp),
        color = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.height(6.dp))
      LinearProgressIndicator(
        progress = { progress },
        color = MaterialTheme.colorScheme.primary,
        trackColor = CharcoalVoid.copy(alpha = 0.8f),
        modifier = Modifier
          .widthIn(max = 320.dp)
          .fillMaxWidth()
          .height(5.dp)
          .clip(RoundedCornerShape(3.dp)),
      )
    }
  }
}
