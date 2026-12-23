package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.formatCourseTime
import com.example.game.i18n.localizeDigits
import com.example.game.network.AuthSessionState
import com.example.game.network.BackendReachability
import com.example.game.network.ConnectivityStatus
import com.example.game.network.LeaderboardResponse
import com.example.game.network.MatchHistoryItemDto
import com.example.game.network.SocketConnectionState
import com.example.game.network.UsageSnapshotResponse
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

@Composable
private fun OnlineRtlScope(content: @Composable () -> Unit) {
  val dir = if (LocalAppLanguage.current.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
  CompositionLocalProvider(LocalLayoutDirection provides dir, content = content)
}

internal fun accentColorFor(name: String): Color = when (name.lowercase()) {
  "amber" -> SavannaAmber
  "olive", "green" -> OliveReady
  "crimson", "red" -> ThreatCrimson
  "gold" -> HeadshotGold
  else -> ArmorCyan
}

@Composable
internal fun TacticalTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  testTag: String,
  modifier: Modifier = Modifier,
  isPassword: Boolean = false,
  singleLine: Boolean = true,
) {
  val monoFont = activeMonoFont()
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    label = { Text(label, fontFamily = monoFont, fontSize = 11.sp) },
    singleLine = singleLine,
    visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
    colors = OutlinedTextFieldDefaults.colors(
      focusedTextColor = BoneWhite,
      unfocusedTextColor = BoneWhite,
      focusedBorderColor = ArmorCyan,
      unfocusedBorderColor = TacticalBorder,
      focusedLabelColor = ArmorCyan,
      unfocusedLabelColor = MutedSteel,
      cursorColor = ArmorCyan,
      focusedContainerColor = GunmetalDark,
      unfocusedContainerColor = GunmetalDark,
    ),
    modifier = modifier.fillMaxWidth().testTag(testTag),
  )
}

@Composable
internal fun TacticalActionButton(
  label: String,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
  accent: Color = ArmorCyan,
  filled: Boolean = true,
  enabled: Boolean = true,
) {
  val displayFont = activeDisplayFont()
  Box(
    modifier = modifier
      .height(48.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(
        when {
          !enabled -> GunmetalDark.copy(alpha = 0.65f)
          filled -> accent
          else -> GunmetalElevated
        },
      )
      .border(
        1.dp,
        if (enabled) accent.copy(alpha = if (filled) 1f else 0.7f) else TacticalBorder.copy(alpha = 0.4f),
        RoundedCornerShape(6.dp),
      )
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 14.dp)
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      fontFamily = displayFont,
      fontWeight = FontWeight.Bold,
      fontSize = 13.sp,
      letterSpacing = tacticalSpacing(1.sp),
      color = when {
        !enabled -> MutedSteel
        filled -> CharcoalVoid
        else -> BoneWhite
      },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun AuthAndProfileDialog(
  session: AuthSessionState,
  isLoading: Boolean,
  statusMessage: String?,
  onLogin: (username: String, password: String) -> Unit,
  onRegister: (username: String, password: String, displayName: String) -> Unit,
  onUpdateProfile: (displayName: String, avatarAccent: String, bio: String) -> Unit,
  onSyncCloud: () -> Unit,
  onLogout: () -> Unit,
  onClose: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  var isRegisterTab by remember { mutableStateOf(false) }
  var username by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var displayName by remember { mutableStateOf("") }

  var editDisplayName by remember(session) {
    mutableStateOf((session as? AuthSessionState.Authenticated)?.user?.displayName.orEmpty())
  }
  var editAccent by remember(session) {
    mutableStateOf((session as? AuthSessionState.Authenticated)?.user?.avatarAccent ?: "cyan")
  }
  var editBio by remember { mutableStateOf("") }

  OnlineRtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.84f))
        .clickable(onClick = onClose),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 580.dp)
          .fillMaxWidth(0.86f)
          .heightIn(max = 330.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, ArmorCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .clickable(enabled = false) {}
          .padding(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(20.dp))
            Text(
              text = strings.accountTitle,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              letterSpacing = tacticalSpacing(1.5.sp),
              color = ArmorCyan,
            )
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_account_dialog")) {
            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = BoneWhite)
          }
        }

        if (!statusMessage.isNullOrBlank()) {
          Text(
            text = statusMessage,
            fontFamily = monoFont,
            fontSize = 11.sp,
            color = SavannaAmber,
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(GunmetalDark)
              .padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }

        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          when (session) {
            is AuthSessionState.LoggedOut -> {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalActionButton(
                  label = strings.signIn,
                  onClick = { isRegisterTab = false },
                  testTag = "auth_tab_signin",
                  modifier = Modifier.weight(1f),
                  accent = ArmorCyan,
                  filled = !isRegisterTab,
                )
                TacticalActionButton(
                  label = strings.register,
                  onClick = { isRegisterTab = true },
                  testTag = "auth_tab_register",
                  modifier = Modifier.weight(1f),
                  accent = SavannaAmber,
                  filled = isRegisterTab,
                )
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalTextField(
                  value = username,
                  onValueChange = { username = it },
                  label = strings.usernameLabel,
                  testTag = "auth_username_input",
                  modifier = Modifier.weight(1f),
                )
                TacticalTextField(
                  value = password,
                  onValueChange = { password = it },
                  label = strings.passwordLabel,
                  testTag = "auth_password_input",
                  isPassword = true,
                  modifier = Modifier.weight(1f),
                )
              }

              if (isRegisterTab) {
                TacticalTextField(
                  value = displayName,
                  onValueChange = { displayName = it },
                  label = strings.displayNameLabel,
                  testTag = "auth_displayname_input",
                )
              }

              TacticalActionButton(
                label = if (isLoading) "..." else if (isRegisterTab) strings.register else strings.signIn,
                onClick = {
                  if (isRegisterTab) {
                    onRegister(username, password, displayName)
                  } else {
                    onLogin(username, password)
                  }
                },
                testTag = "auth_submit_button",
                accent = if (isRegisterTab) SavannaAmber else ArmorCyan,
                enabled = !isLoading && username.trim().length >= 3 && password.length >= (if (isRegisterTab) 8 else 6),
                modifier = Modifier.fillMaxWidth(),
              )
            }

            is AuthSessionState.Authenticated -> {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(6.dp))
                  .background(GunmetalDark)
                  .border(1.dp, accentColorFor(session.user.avatarAccent).copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                  .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = strings.signedInAs(session.user.displayName),
                    fontFamily = displayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = BoneWhite,
                  )
                  Text(
                    text = "@${session.user.username}",
                    fontFamily = monoFont,
                    fontSize = 11.sp,
                    color = ArmorCyan,
                  )
                }
                Text(
                  text = if (session.verifiedOnline) strings.onlineStatusOnline else strings.offlineSessionBadge,
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.sp,
                  color = if (session.verifiedOnline) OliveReady else SavannaAmber,
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(GunmetalElevated)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }

              // Stats summary bar
              Text(strings.statsSummaryHeading, fontFamily = monoFont, fontSize = 10.sp, color = MutedSteel)
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatMiniCard(strings.matchesPlayedLabel, localizeDigits("${session.stats.matchesPlayed}", lang), Modifier.weight(1f))
                StatMiniCard(strings.winsLabel, localizeDigits("${session.stats.wins}", lang), Modifier.weight(1f))
                StatMiniCard(strings.killsLabel, localizeDigits("${session.stats.kills}", lang), Modifier.weight(1f))
                StatMiniCard(strings.headshotsLabel, localizeDigits("${session.stats.headshots}", lang), Modifier.weight(1f))
                StatMiniCard(strings.scoreLabel, localizeDigits("${session.stats.totalScore}", lang), Modifier.weight(1f))
              }

              HorizontalDivider(color = TacticalBorder.copy(alpha = 0.45f))

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalTextField(
                  value = editDisplayName,
                  onValueChange = { editDisplayName = it },
                  label = strings.displayNameLabel,
                  testTag = "profile_displayname_input",
                  modifier = Modifier.weight(1f),
                )
                TacticalTextField(
                  value = editBio,
                  onValueChange = { editBio = it },
                  label = strings.bioLabel,
                  testTag = "profile_bio_input",
                  modifier = Modifier.weight(1f),
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(strings.avatarAccentLabel, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
                listOf("cyan", "amber", "olive", "crimson", "gold").forEach { accentKey ->
                  val color = accentColorFor(accentKey)
                  val selected = editAccent == accentKey
                  Box(
                    modifier = Modifier
                      .size(48.dp)
                      .clip(CircleShape)
                      .clickable { editAccent = accentKey }
                      .testTag("accent_$accentKey"),
                    contentAlignment = Alignment.Center,
                  ) {
                    Box(
                      modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(if (selected) 3.dp else 1.dp, if (selected) BoneWhite else CharcoalVoid, CircleShape),
                    )
                  }
                }
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalActionButton(
                  label = strings.saveProfile,
                  onClick = { onUpdateProfile(editDisplayName, editAccent, editBio) },
                  testTag = "save_profile_button",
                  accent = ArmorCyan,
                  enabled = !isLoading && editDisplayName.trim().length >= 2,
                  modifier = Modifier.weight(1f),
                )
                TacticalActionButton(
                  label = strings.syncCloudSave,
                  onClick = onSyncCloud,
                  testTag = "sync_cloud_button",
                  accent = OliveReady,
                  filled = false,
                  enabled = !isLoading,
                  modifier = Modifier.weight(1f),
                )
                TacticalActionButton(
                  label = strings.logout,
                  onClick = onLogout,
                  testTag = "logout_button",
                  accent = ThreatCrimson,
                  filled = false,
                  enabled = !isLoading,
                  modifier = Modifier.weight(0.9f),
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
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
  val monoFont = activeMonoFont()
  val displayFont = activeDisplayFont()
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(5.dp))
      .background(GunmetalDark)
      .border(1.dp, TacticalBorder.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
      .padding(vertical = 6.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(value, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = SavannaAmber)
    Text(label, fontFamily = monoFont, fontSize = 9.sp, color = MutedSteel, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
fun LeaderboardDialog(
  leaderboard: LeaderboardResponse?,
  matchHistory: List<MatchHistoryItemDto>,
  isLoading: Boolean,
  errorMessage: String?,
  isSignedIn: Boolean,
  onSelectMetric: (String) -> Unit,
  onLoadHistory: () -> Unit,
  onClose: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  var selectedTab by remember { mutableStateOf("kills") }

  LaunchedEffect(Unit) {
    onSelectMetric("kills")
  }

  OnlineRtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.84f))
        .clickable(onClick = onClose),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 620.dp)
          .fillMaxWidth(0.88f)
          .height(324.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, HeadshotGold.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
          .clickable(enabled = false) {}
          .padding(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = HeadshotGold, modifier = Modifier.size(20.dp))
            Text(
              text = strings.leaderboardTitle,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = HeadshotGold,
            )
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_leaderboard_dialog")) {
            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = BoneWhite)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val tabs = listOf(
            "kills" to strings.tabKills,
            "wins" to strings.tabWins,
            "score" to strings.tabScore,
            "parkour" to strings.tabParkour,
            "history" to strings.tabMatchHistory,
          )
          tabs.forEach { (key, title) ->
            val active = selectedTab == key
            Box(
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (active) HeadshotGold else GunmetalDark)
                .border(1.dp, if (active) HeadshotGold else TacticalBorder, RoundedCornerShape(5.dp))
                .clickable {
                  selectedTab = key
                  if (key == "history") onLoadHistory() else onSelectMetric(key)
                }
                .testTag("leaderboard_tab_$key"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = title,
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (active) CharcoalVoid else BoneWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when {
            isLoading -> {
              CircularProgressIndicator(
                color = HeadshotGold,
                modifier = Modifier.align(Alignment.Center).size(30.dp),
              )
            }
            !errorMessage.isNullOrBlank() -> {
              Text(
                text = errorMessage,
                fontFamily = monoFont,
                fontSize = 11.sp,
                color = SavannaAmber,
                modifier = Modifier.align(Alignment.Center),
              )
            }
            selectedTab == "history" -> {
              if (!isSignedIn) {
                Text(strings.authRequiredOnline, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel, modifier = Modifier.align(Alignment.Center))
              } else if (matchHistory.isEmpty()) {
                Text(strings.noDataYet, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel, modifier = Modifier.align(Alignment.Center))
              } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(matchHistory) { item ->
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(GunmetalDark)
                        .border(1.dp, (if (item.won) OliveReady else TacticalBorder).copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                          text = if (item.won) strings.winBadge else strings.lossBadge,
                          fontFamily = monoFont,
                          fontWeight = FontWeight.Bold,
                          fontSize = 10.sp,
                          color = CharcoalVoid,
                          modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (item.won) OliveReady else MutedSteel)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                        Text(
                          text = "#${localizeDigits("${item.placement}", lang)} • ${item.roomCode}",
                          fontFamily = monoFont,
                          fontSize = 11.sp,
                          color = BoneWhite,
                        )
                      }
                      Text(
                        text = "${strings.killsLabel}: ${localizeDigits("${item.kills}", lang)} | ${strings.deathsLabel}: ${localizeDigits("${item.deaths}", lang)} | ${strings.scoreLabel}: ${localizeDigits("${item.score}", lang)}",
                        fontFamily = monoFont,
                        fontSize = 11.sp,
                        color = SavannaAmber,
                      )
                    }
                  }
                }
              }
            }
            else -> {
              val entries = leaderboard?.entries.orEmpty()
              if (entries.isEmpty()) {
                Text(strings.noDataYet, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel, modifier = Modifier.align(Alignment.Center))
              } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(entries) { row ->
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(GunmetalDark)
                        .border(1.dp, accentColorFor(row.avatarAccent).copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                          text = "#${localizeDigits("${row.rank}", lang)}",
                          fontFamily = displayFont,
                          fontWeight = FontWeight.Bold,
                          fontSize = 14.sp,
                          color = if (row.rank <= 3) HeadshotGold else MutedSteel,
                        )
                        Box(
                          modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColorFor(row.avatarAccent)),
                        )
                        Text(
                          text = row.displayName.ifBlank { row.username },
                          fontFamily = displayFont,
                          fontWeight = FontWeight.Bold,
                          fontSize = 13.sp,
                          color = BoneWhite,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }

                      val metricValue = when (selectedTab) {
                        "parkour" -> row.bestTimeMs?.let { formatCourseTime(it / 1000f, lang) } ?: "--"
                        "wins" -> "${localizeDigits("${row.wins}", lang)} ${strings.winsLabel}"
                        "score" -> "${localizeDigits("${row.totalScore}", lang)} ${strings.scoreLabel}"
                        else -> "${localizeDigits("${row.kills}", lang)} ${strings.killsLabel}"
                      }
                      Text(
                        text = metricValue,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = ArmorCyan,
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
}

/**
 * Player-facing server connection modal displaying ONLY Savanna Strike Online identity,
 * colored status indicator (Green/Yellow/Red), ping, service & multiplayer availability.
 * Contains zero hosting-provider or technical database branding.
 */
@Composable
fun ServerStatusDialog(
  connectivityStatus: ConnectivityStatus,
  socketState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
  pingMs: Int? = null,
  onTestConnection: () -> Unit,
  onClose: () -> Unit,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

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
  val connectionText = when {
    isConnected -> strings.connectionConnected
    isConnecting -> strings.connectionConnecting
    else -> strings.connectionDisconnected
  }
  val serviceText = if (connectivityStatus.reachability == BackendReachability.REACHABLE) {
    strings.serviceStatusOnline
  } else {
    strings.serviceStatusOffline
  }
  val multiplayerText = if (connectivityStatus.reachability == BackendReachability.REACHABLE) {
    strings.multiplayerAvailableLabel
  } else {
    strings.multiplayerUnavailableLabel
  }
  val shownPingMs = pingMs ?: connectivityStatus.latencyMs?.toInt()

  OnlineRtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.84f))
        .clickable(onClick = onClose),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 460.dp)
          .fillMaxWidth(0.82f)
          .heightIn(max = 320.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, statusColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .clickable(enabled = false) {}
          .padding(16.dp)
          .testTag("server_status_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
              modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(statusColor),
            )
            Text(
              strings.serverBrandName,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 17.sp,
              color = BoneWhite,
            )
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_server_status_dialog")) {
            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = BoneWhite)
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(GunmetalDark)
            .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StatusDetailRow(strings.serviceStatusLabel, serviceText, if (connectivityStatus.reachability == BackendReachability.REACHABLE) OliveReady else ThreatCrimson)
          StatusDetailRow(strings.connectionStatusLabel, connectionText, statusColor)
          StatusDetailRow(
            strings.multiplayerStatusLabel,
            multiplayerText,
            if (connectivityStatus.reachability == BackendReachability.REACHABLE) OliveReady else ThreatCrimson,
          )
          StatusDetailRow(
            if (LocalAppLanguage.current == AppLanguage.PERSIAN) "پینگ" else "Ping",
            if (shownPingMs != null && isConnected) strings.pingLabel(shownPingMs) else "—",
            if (shownPingMs != null && isConnected) ArmorCyan else MutedSteel,
          )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TacticalActionButton(
            label = strings.testConnection,
            onClick = onTestConnection,
            testTag = "server_status_refresh_button",
            accent = OliveReady,
            modifier = Modifier.weight(1f),
          )
          TacticalActionButton(
            label = strings.close,
            onClick = onClose,
            testTag = "server_status_close_button",
            accent = TacticalBorder,
            filled = false,
            modifier = Modifier.weight(0.75f),
          )
        }
      }
    }
  }
}

@Composable
private fun StatusDetailRow(label: String, value: String, valueColor: Color) {
  val monoFont = activeMonoFont()
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      value,
      fontFamily = monoFont,
      fontWeight = FontWeight.Bold,
      fontSize = 11.sp,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
  }
}

@Composable
fun NetworkDiagnosticsDialog(
  connectivityStatus: ConnectivityStatus,
  usageSnapshot: UsageSnapshotResponse?,
  customServerUrl: String,
  onTestHealth: () -> Unit,
  onApplyServerUrl: (String) -> Unit,
  onResetServerUrl: () -> Unit,
  onClose: () -> Unit,
  wsBaseUrl: String = "",
  socketState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
  wsPingMs: Int? = null,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  var urlInput by remember(customServerUrl, connectivityStatus.serverUrl) {
    mutableStateOf(customServerUrl.ifBlank { connectivityStatus.serverUrl })
  }

  OnlineRtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.84f))
        .clickable(onClick = onClose),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 580.dp)
          .fillMaxWidth(0.86f)
          .heightIn(max = 330.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, ArmorCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .clickable(enabled = false) {}
          .padding(14.dp)
          .testTag("advanced_diagnostics_dialog"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.NetworkCheck, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(20.dp))
            Text(strings.advancedDiagnosticsTitle, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ArmorCyan)
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("close_diagnostics_dialog")) {
            Icon(Icons.Filled.Close, contentDescription = strings.close, tint = BoneWhite)
          }
        }

        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val reachable = connectivityStatus.reachability == BackendReachability.REACHABLE
          val apiHealthText = when (connectivityStatus.reachability) {
            BackendReachability.REACHABLE -> "OK${connectivityStatus.apiVersion?.let { " (v$it)" }.orEmpty()}"
            BackendReachability.UNKNOWN -> strings.connectionConnecting
            BackendReachability.UNCONFIGURED -> strings.onlineStatusUnconfigured
            else -> strings.serviceStatusOffline
          }
          val wsStatusText = when (socketState) {
            SocketConnectionState.CONNECTED -> strings.connectionConnected
            SocketConnectionState.CONNECTING,
            SocketConnectionState.RECONNECTING -> strings.connectionConnecting
            SocketConnectionState.DISCONNECTED,
            SocketConnectionState.FAILED -> strings.connectionDisconnected
          }
          val wsStatusColor = when (socketState) {
            SocketConnectionState.CONNECTED -> OliveReady
            SocketConnectionState.CONNECTING,
            SocketConnectionState.RECONNECTING -> HeadshotGold
            SocketConnectionState.DISCONNECTED -> MutedSteel
            SocketConnectionState.FAILED -> ThreatCrimson
          }

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalDark)
              .border(1.dp, (if (reachable) OliveReady else ThreatCrimson).copy(alpha = 0.65f), RoundedCornerShape(6.dp))
              .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            StatusDetailRow(strings.hostingProviderLabel, strings.hostingProviderValue, ArmorCyan)
            StatusDetailRow(strings.apiHealthLabel, apiHealthText, if (reachable) OliveReady else ThreatCrimson)
            StatusDetailRow(
              if (lang == AppLanguage.PERSIAN) "وضعیت دیتابیس D1" else "D1 Database Status",
              if (connectivityStatus.databaseConnected) strings.dbConnectedLabel else strings.dbDisconnectedLabel,
              if (connectivityStatus.databaseConnected) OliveReady else ThreatCrimson,
            )
            StatusDetailRow(strings.wsConnectionStatusLabel, wsStatusText, wsStatusColor)
            val latencyText = buildString {
              connectivityStatus.latencyMs?.let { append("HTTP ${strings.pingLabel(it.toInt())}") }
              wsPingMs?.let {
                if (isNotEmpty()) append(" • ")
                append("WS ${strings.pingLabel(it)}")
              }
              if (isEmpty()) append("—")
            }
            StatusDetailRow(
              if (lang == AppLanguage.PERSIAN) "پینگ / تأخیر" else "Ping / Latency",
              latencyText,
              ArmorCyan,
            )
            StatusDetailRow(strings.serverUrlLabel, connectivityStatus.serverUrl.ifBlank { "—" }, BoneWhite)
            StatusDetailRow(strings.wsUrlLabel, wsBaseUrl.ifBlank { "—" }, BoneWhite)
          }

          connectivityStatus.detailError?.let { err ->
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark)
                .border(1.dp, ThreatCrimson.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .padding(8.dp),
            ) {
              Text(strings.lastConnectionErrorLabel, fontFamily = monoFont, fontSize = 9.sp, color = MutedSteel)
              Text(err, fontFamily = monoFont, fontSize = 10.sp, color = ThreatCrimson)
            }
          }

          TacticalTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = strings.serverUrlLabel,
            testTag = "diagnostics_server_url_input",
          )

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TacticalActionButton(
              label = strings.applyServerUrl,
              onClick = { onApplyServerUrl(urlInput) },
              testTag = "diagnostics_apply_url_button",
              accent = ArmorCyan,
              modifier = Modifier.weight(1f),
            )
            TacticalActionButton(
              label = strings.testConnection,
              onClick = onTestHealth,
              testTag = "diagnostics_test_button",
              accent = OliveReady,
              filled = false,
              modifier = Modifier.weight(1f),
            )
            TacticalActionButton(
              label = strings.resetServerUrl,
              onClick = onResetServerUrl,
              testTag = "diagnostics_reset_url_button",
              accent = SavannaAmber,
              filled = false,
              modifier = Modifier.weight(0.75f),
            )
          }

          usageSnapshot?.let { usage ->
            HorizontalDivider(color = TacticalBorder.copy(alpha = 0.4f))
            Text(strings.freeTierUsageLabel, fontFamily = monoFont, fontSize = 10.sp, color = MutedSteel)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StatMiniCard("HTTP", localizeDigits("${usage.counters.httpRequests}", lang), Modifier.weight(1f))
              StatMiniCard("D1 R", localizeDigits("${usage.counters.d1Reads}", lang), Modifier.weight(1f))
              StatMiniCard("D1 W", localizeDigits("${usage.counters.d1Writes}", lang), Modifier.weight(1f))
              StatMiniCard("ROOMS", localizeDigits("${usage.counters.roomsCreated}", lang), Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}
