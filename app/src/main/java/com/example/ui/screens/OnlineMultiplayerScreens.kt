package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.localizeDigits
import com.example.game.network.AuthSessionState
import com.example.game.network.BackendReachability
import com.example.game.network.ConnectivityStatus
import com.example.game.network.RoomSummaryDto
import com.example.game.network.RoomUiSnapshot
import com.example.game.network.SocketConnectionState
import com.example.game.network.WsMatchReportDto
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
private fun MultiplayerRtlScope(content: @Composable () -> Unit) {
  val dir = if (LocalAppLanguage.current.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
  CompositionLocalProvider(LocalLayoutDirection provides dir, content = content)
}

@Composable
fun MultiplayerHubOverlay(
  authSession: AuthSessionState,
  connectivityStatus: ConnectivityStatus,
  rooms: List<RoomSummaryDto>,
  roomState: RoomUiSnapshot,
  socketState: SocketConnectionState,
  pingMs: Int?,
  isLoading: Boolean,
  errorMessage: String?,
  onRefreshRooms: () -> Unit,
  onCreateRoom: (title: String, maxPlayers: Int, isPublic: Boolean, targetKills: Int) -> Unit,
  onJoinRoom: (roomCode: String) -> Unit,
  onToggleReady: () -> Unit,
  onStartMatch: () -> Unit,
  onLeaveRoom: () -> Unit,
  onOpenAuth: () -> Unit,
  onOpenDiagnostics: () -> Unit,
  onPlayOfflineShooter: () -> Unit,
  onClose: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  var roomTitle by remember { mutableStateOf("Savanna Room") }
  var maxPlayers by remember { mutableIntStateOf(4) }
  var targetKills by remember { mutableIntStateOf(10) }
  var isPublic by remember { mutableStateOf(true) }
  var joinCode by remember { mutableStateOf("") }

  LaunchedEffect(authSession, connectivityStatus.reachability) {
    if (authSession is AuthSessionState.Authenticated &&
      connectivityStatus.reachability == BackendReachability.REACHABLE &&
      roomState.room == null
    ) {
      onRefreshRooms()
    }
  }

  MultiplayerRtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.88f))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 860.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, ArmorCyan.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
              onClick = {
                if (roomState.room != null) onLeaveRoom()
                onClose()
              },
              modifier = Modifier.testTag("multiplayer_back_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = BoneWhite)
            }
            Icon(Icons.Filled.Groups, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(22.dp))
            Text(
              text = strings.multiplayerTitle,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = ArmorCyan,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                .background(GunmetalDark)
                .border(1.dp, statusColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenDiagnostics)
                .padding(horizontal = 10.dp)
                .testTag("multiplayer_diagnostics_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(9.dp)
                  .clip(CircleShape)
                  .background(statusColor),
              )
              Column(verticalArrangement = Arrangement.Center) {
                Text(
                  text = strings.serverBrandName,
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.sp,
                  color = BoneWhite,
                  maxLines = 1,
                )
                Text(
                  text = if (shownPingMs != null && isConnected) {
                    "$statusText • ${strings.pingLabel(shownPingMs)}"
                  } else {
                    statusText
                  },
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 9.sp,
                  color = statusColor,
                  maxLines = 1,
                )
              }
            }
            if (authSession !is AuthSessionState.Authenticated) {
              TacticalActionButton(
                label = strings.signIn,
                onClick = onOpenAuth,
                testTag = "multiplayer_signin_button",
                accent = ArmorCyan,
              )
            }
          }
        }

        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            fontFamily = monoFont,
            fontSize = 11.sp,
            color = ThreatCrimson,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(4.dp))
              .background(GunmetalDark)
              .border(1.dp, ThreatCrimson.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }

        // Body content
        val activeRoom = roomState.room
        when {
          activeRoom != null -> {
            // Active Room Lobby
            RoomLobbyBody(
              roomState = roomState,
              socketState = socketState,
              localUserId = roomState.localUserId ?: (authSession as? AuthSessionState.Authenticated)?.user?.id,
              onToggleReady = onToggleReady,
              onStartMatch = onStartMatch,
              onLeaveRoom = onLeaveRoom,
              modifier = Modifier.weight(1f),
            )
          }

          connectivityStatus.reachability != BackendReachability.REACHABLE -> {
            // Clear graceful offline fallback
            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GunmetalDark)
                .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
                .padding(20.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(Icons.Filled.WifiOff, contentDescription = null, tint = ThreatCrimson, modifier = Modifier.size(34.dp))
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = strings.serverBrandName,
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = BoneWhite,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "${strings.serviceStatusLabel}: ${strings.serviceStatusOffline} • ${strings.multiplayerStatusLabel}: ${strings.multiplayerUnavailableLabel}",
                fontFamily = monoFont,
                fontSize = 10.sp,
                color = ThreatCrimson,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = strings.serverUnavailableHint,
                fontFamily = displayFont,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = MutedSteel,
              )
              Spacer(modifier = Modifier.height(14.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TacticalActionButton(
                  label = strings.playOfflineButton,
                  onClick = onPlayOfflineShooter,
                  testTag = "multiplayer_offline_fallback_button",
                  accent = SavannaAmber,
                )
                TacticalActionButton(
                  label = strings.serverBrandName,
                  onClick = onOpenDiagnostics,
                  testTag = "multiplayer_open_diagnostics_button",
                  accent = ArmorCyan,
                  filled = false,
                )
              }
            }
          }

          authSession !is AuthSessionState.Authenticated -> {
            Column(
              modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(GunmetalDark)
                .border(1.dp, ArmorCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .padding(20.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(Icons.Filled.Person, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(34.dp))
              Spacer(modifier = Modifier.height(8.dp))
              Text(strings.authRequiredOnline, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = BoneWhite)
              Spacer(modifier = Modifier.height(14.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TacticalActionButton(
                  label = strings.signIn,
                  onClick = onOpenAuth,
                  testTag = "multiplayer_auth_cta_button",
                  accent = ArmorCyan,
                )
                TacticalActionButton(
                  label = strings.playOfflineButton,
                  onClick = onPlayOfflineShooter,
                  testTag = "multiplayer_offline_cta_button",
                  accent = SavannaAmber,
                  filled = false,
                )
              }
            }
          }

          else -> {
            // Split two-column landscape room browser & creator
            Row(
              modifier = Modifier.weight(1f).fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              // Left column: Join by code + Create room
              Column(
                modifier = Modifier
                  .weight(0.46f)
                  .clip(RoundedCornerShape(8.dp))
                  .background(GunmetalDark)
                  .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
                  .padding(10.dp)
                  .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(strings.joinByCode, fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = ArmorCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  TacticalTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.uppercase().take(6) },
                    label = strings.roomCodeLabel,
                    testTag = "join_room_code_input",
                    modifier = Modifier.weight(1f),
                  )
                  TacticalActionButton(
                    label = strings.joinRoom,
                    onClick = { onJoinRoom(joinCode) },
                    testTag = "join_room_by_code_button",
                    accent = ArmorCyan,
                    enabled = !isLoading && joinCode.trim().length >= 4,
                  )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(strings.createRoom, fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = SavannaAmber)

                TacticalTextField(
                  value = roomTitle,
                  onValueChange = { roomTitle = it.take(28) },
                  label = strings.roomTitleLabel,
                  testTag = "create_room_title_input",
                )

                // Capacity + Visibility + Target kills chips
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  listOf(2, 3, 4).forEach { cap ->
                    val active = maxPlayers == cap
                    TacticalActionButton(
                      label = "${localizeDigits("$cap", lang)}P",
                      onClick = { maxPlayers = cap },
                      testTag = "room_cap_$cap",
                      accent = ArmorCyan,
                      filled = active,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  TacticalActionButton(
                    label = if (isPublic) strings.publicRoomLabel else strings.privateRoomLabel,
                    onClick = { isPublic = !isPublic },
                    testTag = "room_visibility_toggle",
                    accent = SavannaAmber,
                    filled = false,
                    modifier = Modifier.weight(1.4f),
                  )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(strings.targetKillsLabel, fontFamily = monoFont, fontSize = 10.sp, color = MutedSteel)
                  listOf(5, 10, 15).forEach { kills ->
                    val active = targetKills == kills
                    TacticalActionButton(
                      label = localizeDigits("$kills", lang),
                      onClick = { targetKills = kills },
                      testTag = "room_kills_$kills",
                      accent = OliveReady,
                      filled = active,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }

                TacticalActionButton(
                  label = strings.createRoom,
                  onClick = { onCreateRoom(roomTitle.ifBlank { "Savanna Room" }, maxPlayers, isPublic, targetKills) },
                  testTag = "create_room_submit_button",
                  accent = SavannaAmber,
                  enabled = !isLoading,
                  modifier = Modifier.fillMaxWidth(),
                )
              }

              // Right column: Public rooms list
              Column(
                modifier = Modifier
                  .weight(0.54f)
                  .clip(RoundedCornerShape(8.dp))
                  .background(GunmetalDark)
                  .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
                  .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(strings.publicRoomsHeading, fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = OliveReady)
                  TacticalActionButton(
                    label = strings.refresh,
                    onClick = onRefreshRooms,
                    testTag = "refresh_rooms_button",
                    accent = ArmorCyan,
                    filled = false,
                    enabled = !isLoading,
                  )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                  when {
                    isLoading && rooms.isEmpty() -> {
                      CircularProgressIndicator(color = ArmorCyan, modifier = Modifier.align(Alignment.Center).size(28.dp))
                    }
                    rooms.isEmpty() -> {
                      Text(
                        text = strings.noPublicRooms,
                        fontFamily = monoFont,
                        fontSize = 11.sp,
                        color = MutedSteel,
                        modifier = Modifier.align(Alignment.Center),
                      )
                    }
                    else -> {
                      LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(rooms) { room ->
                          Row(
                            modifier = Modifier
                              .fillMaxWidth()
                              .clip(RoundedCornerShape(6.dp))
                              .background(GunmetalElevated)
                              .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
                              .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            Column(modifier = Modifier.weight(1f)) {
                              Text(
                                text = room.title,
                                fontFamily = displayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = BoneWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                              )
                              Text(
                                text = "${room.roomCode} • ${room.hostDisplayName} • ${localizeDigits("${room.currentPlayers}/${room.maxPlayers}", lang)}",
                                fontFamily = monoFont,
                                fontSize = 10.sp,
                                color = MutedSteel,
                              )
                            }
                            TacticalActionButton(
                              label = strings.joinRoom,
                              onClick = { onJoinRoom(room.roomCode) },
                              testTag = "join_room_${room.roomCode}",
                              accent = ArmorCyan,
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
    }
  }
}

@Composable
private fun RoomLobbyBody(
  roomState: RoomUiSnapshot,
  socketState: SocketConnectionState,
  localUserId: String?,
  onToggleReady: () -> Unit,
  onStartMatch: () -> Unit,
  onLeaveRoom: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val room = roomState.room ?: return
  val isHost = localUserId != null && localUserId == room.hostUserId
  val me = roomState.players.firstOrNull { it.userId == localUserId }
  val connectedCount = roomState.players.count { it.connected }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .background(GunmetalDark)
      .border(1.dp, ArmorCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(room.title, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = BoneWhite)
        Text(
          text = "${strings.targetKillsLabel}: ${localizeDigits("${room.targetKills}", lang)} • ${localizeDigits("${roomState.players.size}/${room.maxPlayers}", lang)}",
          fontFamily = monoFont,
          fontSize = 11.sp,
          color = MutedSteel,
        )
      }
      Text(
        text = room.roomCode,
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        letterSpacing = tacticalSpacing(2.sp),
        color = CharcoalVoid,
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(SavannaAmber)
          .padding(horizontal = 12.dp, vertical = 6.dp)
          .testTag("lobby_room_code"),
      )
    }

    if (socketState == SocketConnectionState.RECONNECTING) {
      Text(strings.reconnectingBanner, fontFamily = monoFont, fontSize = 11.sp, color = SavannaAmber)
    }

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      items(roomState.players) { p ->
        val pIsHost = p.userId == room.hostUserId
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(GunmetalElevated)
            .border(1.dp, if (p.ready || pIsHost) OliveReady.copy(alpha = 0.65f) else TacticalBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (p.connected) OliveReady else ThreatCrimson),
            )
            Text(p.displayName.ifBlank { p.username }, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = BoneWhite)
            if (pIsHost) {
              Text(
                text = strings.hostBadge,
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = CharcoalVoid,
                modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(SavannaAmber).padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.ready) {
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OliveReady, modifier = Modifier.size(16.dp))
                Text(strings.readyBadge, fontFamily = monoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = OliveReady)
              }
            }
            Text(
              text = if (p.connected) strings.connectedBadge else strings.disconnectedBadge,
              fontFamily = monoFont,
              fontSize = 10.sp,
              color = if (p.connected) ArmorCyan else ThreatCrimson,
            )
          }
        }
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      TacticalActionButton(
        label = if (me?.ready == true) strings.notReadyButton else strings.readyButton,
        onClick = onToggleReady,
        testTag = "lobby_ready_button",
        accent = OliveReady,
        filled = me?.ready != true,
        modifier = Modifier.weight(1f),
      )

      if (isHost) {
        TacticalActionButton(
          label = if (connectedCount >= 2) strings.startMatchButton else strings.needTwoPlayers,
          onClick = onStartMatch,
          testTag = "lobby_start_match_button",
          accent = SavannaAmber,
          enabled = connectedCount >= 2 && socketState == SocketConnectionState.CONNECTED,
          modifier = Modifier.weight(1.3f),
        )
      } else {
        Text(
          text = strings.waitingForHost,
          fontFamily = monoFont,
          fontSize = 11.sp,
          color = MutedSteel,
          modifier = Modifier.weight(1.3f),
        )
      }

      TacticalActionButton(
        label = strings.leaveRoomButton,
        onClick = onLeaveRoom,
        testTag = "lobby_leave_button",
        accent = ThreatCrimson,
        filled = false,
        modifier = Modifier.weight(0.8f),
      )
    }
  }
}

@Composable
fun MatchResultsOverlay(
  report: WsMatchReportDto?,
  onBackToLobby: () -> Unit,
  onExitToMenu: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  val winnerName = report?.players?.firstOrNull { it.userId == report.winnerUserId }?.displayName
    ?: report?.players?.firstOrNull()?.displayName.orEmpty()

  MultiplayerRtlScope {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.88f)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 580.dp)
          .fillMaxWidth(0.86f)
          .height(318.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, HeadshotGold.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = HeadshotGold, modifier = Modifier.size(22.dp))
            Text(strings.matchResultsTitle, fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HeadshotGold)
          }
          if (winnerName.isNotBlank()) {
            Text(
              text = strings.winnerBanner(winnerName),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 11.sp,
              color = CharcoalVoid,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(OliveReady)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(report?.players.orEmpty()) { row ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalDark)
                .border(1.dp, (if (row.placement == 1) HeadshotGold else TacticalBorder).copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "#${localizeDigits("${row.placement}", lang)}",
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  color = if (row.placement == 1) HeadshotGold else MutedSteel,
                )
                Text(
                  text = row.displayName.ifBlank { row.username },
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  color = BoneWhite,
                )
              }
              Text(
                text = "${strings.killsLabel}: ${localizeDigits("${row.kills}", lang)} | ${strings.deathsLabel}: ${localizeDigits("${row.deaths}", lang)} | ${strings.headshotsLabel}: ${localizeDigits("${row.headshots}", lang)} | ${strings.scoreLabel}: ${localizeDigits("${row.score}", lang)}",
                fontFamily = monoFont,
                fontSize = 11.sp,
                color = ArmorCyan,
              )
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          TacticalActionButton(
            label = strings.playAgainLobby,
            onClick = onBackToLobby,
            testTag = "match_results_lobby_button",
            accent = ArmorCyan,
            modifier = Modifier.weight(1f),
          )
          TacticalActionButton(
            label = strings.exitToMenu,
            onClick = onExitToMenu,
            testTag = "match_results_menu_button",
            accent = SavannaAmber,
            filled = false,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}
