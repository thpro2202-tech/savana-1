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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.example.game.content.ActiveLiveContent
import com.example.game.content.ContentSyncState
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.localizeDigits
import com.example.game.model.EnemyDifficulty
import com.example.game.network.AuthUserDto
import com.example.game.network.BackendReachability
import com.example.game.network.ConnectivityStatus
import com.example.game.network.SocketConnectionState
import com.example.game.offline.OfflineCatalog
import com.example.game.offline.PlayerSaveData
import com.example.ui.components.DifficultySelector
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.SavannaAmberBright
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.ThreatCrimson
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing

/**
 * Commercial dark-tactical Main Menu hub floating over the live animated 3D savanna world.
 * In [offlineHubMode] (used by MainActivity), displays the pure 100% offline hero hub with
 * artwork cards, wallet, profile chip, Shop, Inventory, Profile, and Achievements.
 * When [offlineHubMode] is false, preserves full legacy online/announcements/difficulty flows.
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
  liveContent: ActiveLiveContent = ActiveLiveContent(),
  contentSyncState: ContentSyncState = ContentSyncState.Idle,
  onOpenAnnouncements: () -> Unit = {},
  onCancelContentSync: () -> Unit = {},
  socketState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
  pingMs: Int? = null,
  save: PlayerSaveData = PlayerSaveData(),
  unclaimedAchievements: Int = 0,
  onOpenShop: () -> Unit = {},
  onOpenInventory: () -> Unit = {},
  onOpenProfile: () -> Unit = {},
  onOpenAchievements: () -> Unit = {},
  onOpenExtremeModes: () -> Unit = {},
  showOnlineStatusPill: Boolean = true,
  offlineHubMode: Boolean = false,
) {
  if (offlineHubMode) {
    OfflineMainMenuHub(
      save = save,
      unclaimedAchievements = unclaimedAchievements,
      onStartShooter = onStartShooter,
      onStartParkour = onStartParkour,
      onOpenExtremeModes = onOpenExtremeModes,
      onOpenShop = onOpenShop,
      onOpenInventory = onOpenInventory,
      onOpenProfile = onOpenProfile,
      onOpenAchievements = onOpenAchievements,
      onOpenSettings = onOpenSettings,
      modifier = modifier,
    )
    return
  }

  LegacyCompatibleMainMenu(
    selectedDifficulty = selectedDifficulty,
    onSelectDifficulty = onSelectDifficulty,
    onStartShooter = onStartShooter,
    onStartParkour = onStartParkour,
    onOpenSettings = onOpenSettings,
    modifier = modifier,
    authUser = authUser,
    connectivityStatus = connectivityStatus,
    onStartOnlineMultiplayer = onStartOnlineMultiplayer,
    onOpenAccount = onOpenAccount,
    onOpenLeaderboard = onOpenLeaderboard,
    onOpenDiagnostics = onOpenDiagnostics,
    liveContent = liveContent,
    contentSyncState = contentSyncState,
    onOpenAnnouncements = onOpenAnnouncements,
    onCancelContentSync = onCancelContentSync,
    socketState = socketState,
    pingMs = pingMs,
    showOnlineStatusPill = showOnlineStatusPill,
  )
}

@Composable
private fun OfflineMainMenuHub(
  save: PlayerSaveData,
  unclaimedAchievements: Int,
  onStartShooter: () -> Unit,
  onStartParkour: () -> Unit,
  onOpenExtremeModes: () -> Unit,
  onOpenShop: () -> Unit,
  onOpenInventory: () -> Unit,
  onOpenProfile: () -> Unit,
  onOpenAchievements: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val language = LocalAppLanguage.current
  val isFa = language == AppLanguage.PERSIAN
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val layoutDir = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  val xpNeed = OfflineCatalog.xpRequiredForLevel(save.level).coerceAtLeast(1)
  val xpProgress = (save.xp.toFloat() / xpNeed.toFloat()).coerceIn(0f, 1f)

  CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops = arrayOf(
              0.0f to CharcoalVoid.copy(alpha = 0.72f),
              0.50f to CharcoalVoid.copy(alpha = 0.34f),
              1.0f to CharcoalVoid.copy(alpha = 0.86f),
            ),
          ),
        ),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Top bar: Profile chip | Wallet | Settings
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(GunmetalDark.copy(alpha = 0.88f))
              .border(1.dp, primaryColor.copy(alpha = 0.58f), RoundedCornerShape(8.dp))
              .clickable(onClick = onOpenProfile)
              .padding(horizontal = 10.dp)
              .testTag("menu_profile_chip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(primaryColor.copy(alpha = 0.22f))
                .border(1.dp, primaryColor, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.Filled.Person,
                contentDescription = if (isFa) "پروفایل" else "Profile",
                tint = primaryColor,
                modifier = Modifier.size(18.dp),
              )
            }
            Column(verticalArrangement = Arrangement.Center) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = save.nickname,
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  color = BoneWhite,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (isFa) "سطح ${localizeDigits("${save.level}", language)}" else "LV.${save.level}",
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.sp,
                  color = primaryColor,
                )
              }
              LinearProgressIndicator(
                progress = { xpProgress },
                color = primaryColor,
                trackColor = CharcoalVoid,
                modifier = Modifier
                  .width(96.dp)
                  .height(3.dp)
                  .clip(RoundedCornerShape(2.dp)),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            WalletPill(coins = save.coins, tokens = save.tokens)
            Box(
              modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(GunmetalDark.copy(alpha = 0.88f))
                .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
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

        // Center Hero
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = strings.gameTitleFirstWord,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 30.sp,
              letterSpacing = tacticalSpacing(3.sp),
              color = BoneWhite,
            )
            Text(
              text = strings.gameTitleSecondWord,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 30.sp,
              letterSpacing = tacticalSpacing(3.sp),
              color = primaryColor,
            )
            Box(
              modifier = Modifier
                .padding(bottom = 5.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.82f))
                .border(1.dp, OliveReady.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Text(
                text = if (isFa) "کاملاً آفلاین" else "100% OFFLINE",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = OliveReady,
              )
            }
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(140.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            HeroModeCard(
              title = strings.shooterTitle,
              subtitle = if (isFa) {
                "${localizeDigits("${save.completedMissionIds.size}/${OfflineCatalog.shooterMissions.size}", language)} مأموریت تکمیل‌شده"
              } else {
                "${save.completedMissionIds.size}/${OfflineCatalog.shooterMissions.size} MISSIONS CLEARED"
              },
              badgeText = if (isFa) "۵ مأموریت + تمرین آزاد" else "5 MISSIONS • FREE PLAY",
              accent = primaryColor,
              imageResId = R.drawable.img_mode_shooter_1797840185580,
              icon = Icons.Filled.GpsFixed,
              onClick = onStartShooter,
              testTag = "mode_shooter_button",
              modifier = Modifier.weight(1f),
            )
            HeroModeCard(
              title = strings.parkourTitle,
              subtitle = if (isFa) {
                "${localizeDigits("${save.completedCourseIds.size}/${OfflineCatalog.parkourCourses.size}", language)} مسیر تکمیل‌شده"
              } else {
                "${save.completedCourseIds.size}/${OfflineCatalog.parkourCourses.size} COURSES CLEARED"
              },
              badgeText = if (isFa) "۳ مسیر سرعتی آفلاین" else "3 TIMED COURSES",
              accent = secondaryColor,
              imageResId = R.drawable.img_mode_parkour_1797840185636,
              icon = Icons.AutoMirrored.Filled.DirectionsRun,
              onClick = onStartParkour,
              testTag = "mode_parkour_button",
              modifier = Modifier.weight(1f),
            )
          }

          // Compact Next-Gen banner to launch all 12 Extreme Modes & 8 Maps
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .clip(RoundedCornerShape(10.dp))
              .border(1.5.dp, ArmorCyan.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenExtremeModes)
              .testTag("menu_extreme_modes_button"),
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_extreme_modes_banner_1797840946619),
              contentDescription = if (isFa) "۱۲ حالت بازی و ۸ نقشه" else "12 Extreme Modes and 8 Maps",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
            Row(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.horizontalGradient(
                    listOf(CharcoalVoid.copy(alpha = 0.90f), CharcoalVoid.copy(alpha = 0.56f), CharcoalVoid.copy(alpha = 0.88f)),
                  ),
                )
                .padding(horizontal = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text(
                  text = if (isFa) "۱۲ حالت اکستریم • ۸ نقشه سه‌بعدی" else "12 EXTREME MODES • 8 3D MAPS",
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  color = ArmorCyan,
                )
                Text(
                  text = if (isFa) "تیمی، زامبی، باس ۳ مرحله‌ای، تک‌تیرانداز، ریل‌گان، پارکور متحرک" else "TDM • ZOMBIES • 3-PHASE BOSS • SNIPER • GUN GAME • MOVING PARKOUR",
                  fontFamily = monoFont,
                  fontSize = 8.5.sp,
                  color = BoneWhite.copy(alpha = 0.86f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(22.dp))
            }
          }
        }

        // Bottom nav
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          HubNavTile(
            label = if (isFa) "فروشگاه" else "SHOP",
            icon = Icons.Filled.ShoppingBag,
            accent = HeadshotGold,
            badgeCount = 0,
            onClick = onOpenShop,
            testTag = "menu_shop_button",
          )
          HubNavTile(
            label = if (isFa) "تجهیزات من" else "INVENTORY",
            icon = Icons.Filled.Inventory2,
            accent = ArmorCyan,
            badgeCount = save.ownedItemIds.size,
            onClick = onOpenInventory,
            testTag = "menu_inventory_button",
          )
          HubNavTile(
            label = if (isFa) "پروفایل" else "PROFILE",
            icon = Icons.Filled.Person,
            accent = primaryColor,
            badgeCount = 0,
            onClick = onOpenProfile,
            testTag = "menu_profile_button",
          )
          HubNavTile(
            label = if (isFa) "دستاوردها" else "ACHIEVEMENTS",
            icon = Icons.Filled.EmojiEvents,
            accent = OliveReady,
            badgeCount = unclaimedAchievements,
            highlightBadge = unclaimedAchievements > 0,
            onClick = onOpenAchievements,
            testTag = "menu_achievements_button",
          )
        }
      }
    }
  }
}

@Composable
private fun HeroModeCard(
  title: String,
  subtitle: String,
  badgeText: String,
  accent: Color,
  imageResId: Int,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  Box(
    modifier = modifier
      .fillMaxSize()
      .clip(RoundedCornerShape(12.dp))
      .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Image(
      painter = painterResource(id = imageResId),
      contentDescription = title,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops = arrayOf(
              0.0f to CharcoalVoid.copy(alpha = 0.30f),
              0.48f to CharcoalVoid.copy(alpha = 0.56f),
              1.0f to CharcoalVoid.copy(alpha = 0.94f),
            ),
          ),
        ),
    )
    Box(
      modifier = Modifier
        .align(Alignment.TopStart)
        .padding(12.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(CharcoalVoid.copy(alpha = 0.78f))
        .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(5.dp))
        .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      Text(
        text = badgeText,
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        color = accent,
        maxLines = 1,
      )
    }
    Row(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .fillMaxWidth()
        .padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
          Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
          Text(
            text = title,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            letterSpacing = tacticalSpacing(1.4.sp),
            color = BoneWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          color = BoneWhite.copy(alpha = 0.82f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(accent),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Filled.PlayArrow,
          contentDescription = null,
          tint = CharcoalVoid,
          modifier = Modifier.size(26.dp),
        )
      }
    }
  }
}

@Composable
private fun HubNavTile(
  label: String,
  icon: ImageVector,
  accent: Color,
  badgeCount: Int,
  highlightBadge: Boolean = false,
  onClick: () -> Unit,
  testTag: String,
) {
  val lang = LocalAppLanguage.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  Row(
    modifier = Modifier
      .height(48.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(GunmetalElevated.copy(alpha = 0.90f))
      .border(1.dp, if (highlightBadge) accent else TacticalBorder, RoundedCornerShape(8.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(19.dp))
    Text(
      text = label,
      fontFamily = displayFont,
      fontWeight = FontWeight.Bold,
      fontSize = 12.sp,
      letterSpacing = tacticalSpacing(1.sp),
      color = BoneWhite,
      maxLines = 1,
    )
    if (badgeCount > 0) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(if (highlightBadge) accent else CharcoalVoid.copy(alpha = 0.85f))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = localizeDigits("$badgeCount", lang),
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp,
          color = if (highlightBadge) CharcoalVoid else accent,
        )
      }
    }
  }
}

@Composable
private fun LegacyCompatibleMainMenu(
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
  liveContent: ActiveLiveContent = ActiveLiveContent(),
  contentSyncState: ContentSyncState = ContentSyncState.Idle,
  onOpenAnnouncements: () -> Unit = {},
  onCancelContentSync: () -> Unit = {},
  socketState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
  pingMs: Int? = null,
  showOnlineStatusPill: Boolean = true,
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
          if (showOnlineStatusPill) {
            val isConnecting = connectivityStatus.reachability == BackendReachability.UNKNOWN ||
              socketState == SocketConnectionState.CONNECTING ||
              socketState == SocketConnectionState.RECONNECTING
            val isConnected = connectivityStatus.reachability == BackendReachability.REACHABLE &&
              socketState != SocketConnectionState.CONNECTING &&
              socketState != SocketConnectionState.RECONNECTING
            val statusColor = when {
              isConnected -> OliveReady
              isConnecting -> HeadshotGold
              else -> ThreatCrimson
            }
            val statusText = when {
              isConnected -> strings.connectionConnected
              isConnecting -> strings.connectionConnecting
              else -> strings.connectionDisconnected
            }
            val shownPingMs = pingMs ?: connectivityStatus.latencyMs?.toInt()
            Row(
              modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalDark.copy(alpha = 0.88f))
                .border(1.dp, statusColor.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenDiagnostics)
                .padding(horizontal = 10.dp)
                .testTag("network_status_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(statusColor))
              Column(verticalArrangement = Arrangement.Center) {
                Text(
                  text = strings.serverBrandName,
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.sp,
                  color = BoneWhite,
                  maxLines = 1,
                  lineHeight = 11.sp,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Text(
                    text = statusText,
                    fontFamily = monoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = statusColor,
                    maxLines = 1,
                    lineHeight = 10.sp,
                  )
                  if (shownPingMs != null && isConnected) {
                    Text(
                      text = "• ${strings.pingLabel(shownPingMs)}",
                      fontFamily = monoFont,
                      fontSize = 9.sp,
                      color = MutedSteel,
                      maxLines = 1,
                      lineHeight = 10.sp,
                    )
                  }
                }
              }
            }
          }

          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.84f))
              .border(
                if (liveContent.isPreview) 1.5.dp else 1.dp,
                if (liveContent.isPreview) HeadshotGold else SavannaAmber.copy(alpha = 0.65f),
                RoundedCornerShape(6.dp),
              )
              .clickable(onClick = onOpenAnnouncements)
              .testTag("announcements_button"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Filled.Campaign,
              contentDescription = strings.announcementsTitle,
              tint = if (liveContent.isPreview) HeadshotGold else SavannaAmber,
              modifier = Modifier.size(21.dp),
            )
            if (liveContent.isPreview) {
              Box(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(3.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(HeadshotGold)
                  .padding(horizontal = 3.dp, vertical = 1.dp)
                  .testTag("main_menu_preview_badge"),
              ) {
                Text("P", fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 8.sp, color = CharcoalVoid)
              }
            } else if (liveContent.announcements.isNotEmpty()) {
              Box(
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(4.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(HeadshotGold)
                  .padding(horizontal = 4.dp, vertical = 1.dp),
              ) {
                Text(
                  text = localizeDigits(liveContent.announcements.size.toString(), language),
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 8.sp,
                  color = CharcoalVoid,
                )
              }
            }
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
            Icon(Icons.Filled.EmojiEvents, contentDescription = strings.leaderboardTitle, tint = HeadshotGold, modifier = Modifier.size(21.dp))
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
            Icon(Icons.Filled.Settings, contentDescription = strings.settings, tint = BoneWhite, modifier = Modifier.size(22.dp))
          }
        }

        if (contentSyncState is ContentSyncState.Downloading) {
          Row(
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .height(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark.copy(alpha = 0.88f))
              .border(1.dp, ArmorCyan.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
              .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "${strings.contentSyncing} ${contentSyncState.currentName}",
              fontFamily = monoFont,
              fontSize = 10.sp,
              color = ArmorCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Box(
              modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(SavannaAmber.copy(alpha = 0.18f))
                .clickable(onClick = onCancelContentSync)
                .padding(horizontal = 8.dp)
                .testTag("cancel_content_sync_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(strings.cancelSync, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = SavannaAmber)
            }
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

          val notice = if (language == AppLanguage.PERSIAN) {
            liveContent.config.maintenanceNoticeFa.ifBlank { liveContent.config.maintenanceNoticeEn }
          } else {
            liveContent.config.maintenanceNoticeEn.ifBlank { liveContent.config.maintenanceNoticeFa }
          }
          if (notice.isNotBlank()) {
            Text(
              text = notice,
              fontFamily = displayFont,
              fontSize = 11.sp,
              color = HeadshotGold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.85f))
                .border(1.dp, HeadshotGold.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("maintenance_notice_banner"),
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          val activeShooterLabel = liveContent.activeShooterMapMeta?.let { meta ->
            val name = if (language == AppLanguage.PERSIAN) meta.displayNameFa else meta.displayNameEn
            "${strings.liveMapBadge}: $name"
          } ?: strings.shooterSubtitle
          val activeParkourLabel = liveContent.activeParkourMapMeta?.let { meta ->
            val name = if (language == AppLanguage.PERSIAN) meta.displayNameFa else meta.displayNameEn
            "${strings.liveMapBadge}: $name"
          } ?: strings.parkourSubtitle

          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ModeCardButton(strings.shooterTitle, activeShooterLabel, SavannaAmber, Icons.Filled.GpsFixed, { showShooterSetup = true }, "mode_shooter_button")
            ModeCardButton(strings.parkourTitle, activeParkourLabel, OliveReady, Icons.AutoMirrored.Filled.DirectionsRun, onStartParkour, "mode_parkour_button")
            ModeCardButton(strings.onlineTitle, strings.onlineSubtitle, ArmorCyan, Icons.Filled.Groups, onStartOnlineMultiplayer, "mode_online_button")
          }
        } else {
          Text(strings.shooterTitle, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = BoneWhite)
          Text(strings.difficultyHeading, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = SavannaAmberBright)
          Spacer(modifier = Modifier.height(18.dp))
          DifficultySelector(selected = selectedDifficulty, onSelect = onSelectDifficulty)
          Spacer(modifier = Modifier.height(16.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
              Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = CharcoalVoid, modifier = Modifier.size(26.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(strings.play, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = CharcoalVoid)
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
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = BoneWhite, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(strings.back, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = BoneWhite)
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
      Text(title, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = BoneWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(subtitle, fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}
