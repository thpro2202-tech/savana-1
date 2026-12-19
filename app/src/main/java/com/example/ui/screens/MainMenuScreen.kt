package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.model.EnemyDifficulty
import com.example.game.network.AuthUserDto
import com.example.game.network.BackendReachability
import com.example.game.network.ConnectivityStatus
import com.example.ui.components.DifficultySelector
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.SavannaAmberBright
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing

/**
 * Clean minimal three-mode menu floating over the live animated 3D world:
 * SHOOTER, PARKOUR, and ONLINE MULTIPLAYER, plus top-end Account, Leaderboard, Diagnostics, and Settings.
 */
@Composable
fun MainMenuScreen(
  selectedDifficulty: EnemyDifficulty,
  onSelectDifficulty: (EnemyDifficulty) -> Unit,
  onStartShooter: () -> Unit,
  onStartParkour: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
  authUser: AuthUserDto? = null,
  connectivityStatus: ConnectivityStatus = ConnectivityStatus(),
  onStartOnlineMultiplayer: () -> Unit = {},
  onOpenAccount: () -> Unit = {},
  onOpenLeaderboard: () -> Unit = {},
  onOpenDiagnostics: () -> Unit = {},
) {
  var showShooterSetup by remember { mutableStateOf(false) }
  val language = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val layoutDir = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  BackHandler(enabled = showShooterSetup) {
    showShooterSetup = false
  }

  val gradientColors = if (language.isRtl) {
    listOf(
      CharcoalVoid.copy(alpha = 0.12f),
      CharcoalVoid.copy(alpha = 0.44f),
      CharcoalVoid.copy(alpha = 0.86f),
    )
  } else {
    listOf(
      CharcoalVoid.copy(alpha = 0.84f),
      CharcoalVoid.copy(alpha = 0.42f),
      CharcoalVoid.copy(alpha = 0.12f),
    )
  }

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(Brush.horizontalGradient(colors = gradientColors)),
    ) {
      // Top-end Account, Leaderboard, Network Status & Settings inside safe area
      Box(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 20.dp, vertical = 14.dp),
      ) {
        Row(
          modifier = Modifier.align(Alignment.TopEnd),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val isReachable = connectivityStatus.reachability == BackendReachability.REACHABLE
          Row(
            modifier = Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.84f))
              .border(1.dp, (if (isReachable) OliveReady else TacticalBorder).copy(alpha = 0.75f), RoundedCornerShape(6.dp))
              .clickable(onClick = onOpenDiagnostics)
              .padding(horizontal = 10.dp)
              .testTag("network_status_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              if (isReachable) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
              contentDescription = strings.serverDiagnosticsTitle,
              tint = if (isReachable) OliveReady else MutedSteel,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = when (connectivityStatus.reachability) {
                BackendReachability.REACHABLE -> strings.onlineStatusOnline
                BackendReachability.UNCONFIGURED -> strings.onlineStatusUnconfigured
                BackendReachability.UNKNOWN -> strings.onlineStatusChecking
                else -> strings.onlineStatusOffline
              },
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (isReachable) OliveReady else MutedSteel,
            )
          }

          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.84f))
              .border(1.dp, HeadshotGold.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
              .clickable(onClick = onOpenLeaderboard)
              .testTag("leaderboard_button"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Filled.EmojiEvents,
              contentDescription = strings.leaderboardTitle,
              tint = HeadshotGold,
              modifier = Modifier.size(21.dp),
            )
          }

          Row(
            modifier = Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.84f))
              .border(1.dp, if (authUser != null) ArmorCyan.copy(alpha = 0.75f) else TacticalBorder, RoundedCornerShape(6.dp))
              .clickable(onClick = onOpenAccount)
              .padding(horizontal = 12.dp)
              .testTag("online_account_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Filled.Person,
              contentDescription = strings.accountTitle,
              tint = if (authUser != null) ArmorCyan else BoneWhite,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = authUser?.displayName ?: strings.signIn,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              color = if (authUser != null) ArmorCyan else BoneWhite,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.82f))
              .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
              .clickable(onClick = onOpenSettings)
              .testTag("settings_button"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Filled.Settings,
              contentDescription = strings.settings,
              tint = BoneWhite,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(width = 4.dp, height = 14.dp)
              .background(if (showShooterSetup) SavannaAmber else OliveReady),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (showShooterSetup) strings.modeOneHeader else strings.selectGameMode,
            fontFamily = monoFont,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = tacticalSpacing(1.6.sp),
            color = if (showShooterSetup) SavannaAmber else MutedSteel,
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (!showShooterSetup) {
          Text(
            text = strings.gameTitleFirstWord,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = if (language.isRtl) 46.sp else 40.sp,
            letterSpacing = tacticalSpacing(4.sp),
            color = BoneWhite,
          )
          Text(
            text = strings.gameTitleSecondWord,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = if (language.isRtl) 46.sp else 38.sp,
            letterSpacing = tacticalSpacing(4.sp),
            color = SavannaAmberBright,
          )

          Spacer(modifier = Modifier.height(18.dp))

          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ModeCardButton(
              title = strings.shooterTitle,
              subtitle = strings.shooterSubtitle,
              accent = SavannaAmber,
              icon = Icons.Filled.GpsFixed,
              onClick = { showShooterSetup = true },
              testTag = "mode_shooter_button",
            )
            ModeCardButton(
              title = strings.parkourTitle,
              subtitle = strings.parkourSubtitle,
              accent = OliveReady,
              icon = Icons.AutoMirrored.Filled.DirectionsRun,
              onClick = onStartParkour,
              testTag = "mode_parkour_button",
            )
            ModeCardButton(
              title = strings.onlineTitle,
              subtitle = strings.onlineSubtitle,
              accent = ArmorCyan,
              icon = Icons.Filled.Groups,
              onClick = onStartOnlineMultiplayer,
              testTag = "mode_online_button",
            )
          }
        } else {
          Text(
            text = strings.shooterTitle,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = if (language.isRtl) 46.sp else 42.sp,
            letterSpacing = tacticalSpacing(4.sp),
            color = BoneWhite,
          )
          Text(
            text = strings.difficultyHeading,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = if (language.isRtl) 40.sp else 36.sp,
            letterSpacing = tacticalSpacing(3.sp),
            color = SavannaAmberBright,
          )

          Spacer(modifier = Modifier.height(18.dp))

          DifficultySelector(
            selected = selectedDifficulty,
            onSelect = onSelectDifficulty,
          )

          Spacer(modifier = Modifier.height(16.dp))

          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier
                .height(54.dp)
                .width(196.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.horizontalGradient(listOf(SavannaAmber, SavannaAmberBright)))
                .clickable(onClick = onStartShooter)
                .testTag("play_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = CharcoalVoid,
                modifier = Modifier.size(26.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = strings.play,
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                letterSpacing = tacticalSpacing(2.sp),
                color = CharcoalVoid,
              )
            }

            Row(
              modifier = Modifier
                .height(54.dp)
                .width(120.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalDark.copy(alpha = 0.84f))
                .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
                .clickable { showShooterSetup = false }
                .testTag("shooter_back_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = strings.back,
                tint = BoneWhite,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = strings.back,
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
}

@Composable
private fun ModeCardButton(
  title: String,
  subtitle: String,
  accent: Color,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
) {
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  Column(
    modifier = Modifier
      .width(184.dp)
      .height(102.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(GunmetalDark.copy(alpha = 0.86f))
      .border(1.8.dp, accent.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp)
      .testTag(testTag),
    verticalArrangement = Arrangement.SpaceBetween,
    horizontalAlignment = Alignment.Start,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .size(32.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(accent.copy(alpha = 0.18f))
          .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      }
      Text(
        text = title,
        fontFamily = displayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        letterSpacing = tacticalSpacing(1.2.sp),
        color = BoneWhite,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Text(
      text = subtitle,
      fontFamily = monoFont,
      fontWeight = FontWeight.Bold,
      fontSize = 10.sp,
      letterSpacing = tacticalSpacing(0.8.sp),
      color = accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
