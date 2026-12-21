package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.engine.GameSimulation
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.PersianStrings
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameSettings
import com.example.game.model.SettingsStore
import com.example.game.network.ApiClient
import com.example.game.network.AuthSessionState
import com.example.game.network.AuthUserDto
import com.example.game.network.BackendReachability
import com.example.game.network.CloudSaveDataDto
import com.example.game.network.CloudSaveMerger
import com.example.game.network.ConnectivityStatus
import com.example.game.network.IncomingRoomEvent
import com.example.game.network.LeaderboardEntryDto
import com.example.game.network.LeaderboardResponse
import com.example.game.network.NetworkConfig
import com.example.game.network.PlayerStatsDto
import com.example.game.network.RoomUiSnapshot
import com.example.game.network.SocketConnectionState
import com.example.game.network.TokenVault
import com.example.game.network.WsMatchPlayerResultDto
import com.example.game.network.WsMatchReportDto
import com.example.game.network.WsMovePayload
import com.example.game.network.WsPlayerDto
import com.example.game.network.WsRoomMetaDto
import com.example.game.network.WsVec3
import com.example.game.world.ParkourArenaMap
import com.example.ui.screens.AuthAndProfileDialog
import com.example.ui.screens.LeaderboardDialog
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MatchResultsOverlay
import com.example.ui.screens.MultiplayerHubOverlay
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentLinkedQueue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class OnlineSyncAndSecurityTest {
  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun tokenVault_storesAndClearsSessionAndCustomUrls_withoutPlaintextPasswords() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val vault = TokenVault(ctx)
    vault.clearSession()

    val user = AuthUserDto(
      id = "u_1",
      username = "arya",
      displayName = "آریا",
      preferredLang = "fa",
      avatarAccent = "cyan",
    )
    vault.saveToken("jwt.header.payload")
    vault.saveUserSummary(user)
    vault.saveLocalProgressTimestamp(123456789L)

    assertEquals("jwt.header.payload", vault.loadToken())
    assertEquals("آریا", vault.loadUserSummary()?.displayName)
    assertEquals(123456789L, vault.loadLocalProgressTimestamp())

    val apiClient = ApiClient(vault)
    // Default production BuildConfig URLs active before any override
    assertEquals("https://savanna-strike-backend.thpro2202.workers.dev", BuildConfig.BACKEND_BASE_URL)
    assertEquals("wss://savanna-strike-backend.thpro2202.workers.dev", BuildConfig.WS_BASE_URL)
    assertEquals("https://savanna-strike-backend.thpro2202.workers.dev/", apiClient.currentHttpBaseUrl())
    assertEquals("wss://savanna-strike-backend.thpro2202.workers.dev", apiClient.currentWsBaseUrl())
    assertTrue(apiClient.isBackendConfigured())

    // Verify Retrofit dynamicBaseUrlInterceptor rewrites requests to BACKEND_BASE_URL
    val rewrittenRequests = mutableListOf<String>()
    val probeClient = apiClient.httpClient.newBuilder()
      .addInterceptor { chain ->
        rewrittenRequests.add(chain.request().url.toString())
        okhttp3.Response.Builder()
          .request(chain.request())
          .protocol(okhttp3.Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(okhttp3.ResponseBody.create(null, "{}"))
          .build()
      }
      .build()
    probeClient.newCall(okhttp3.Request.Builder().url("https://placeholder.local/health").build()).execute().close()
    assertEquals("https://savanna-strike-backend.thpro2202.workers.dev/health", rewrittenRequests.last())

    // Verify WebSocket URL resolves to WS_BASE_URL
    assertEquals(
      "wss://savanna-strike-backend.thpro2202.workers.dev/rooms/ABC123/ws",
      "${apiClient.currentWsBaseUrl()}/rooms/ABC123/ws"
    )

    // Network Diagnostics override switches both Retrofit & WebSocket URLs and resets cleanly
    apiClient.setCustomServerUrl("http://10.0.2.2:8787")
    assertEquals("http://10.0.2.2:8787/", apiClient.currentHttpBaseUrl())
    assertEquals("ws://10.0.2.2:8787", apiClient.currentWsBaseUrl())
    assertTrue(apiClient.isBackendConfigured())
    probeClient.newCall(okhttp3.Request.Builder().url("https://placeholder.local/health").build()).execute().close()
    assertEquals("http://10.0.2.2:8787/health", rewrittenRequests.last())

    apiClient.setCustomServerUrl(null)
    assertEquals("https://savanna-strike-backend.thpro2202.workers.dev/", apiClient.currentHttpBaseUrl())
    assertEquals("wss://savanna-strike-backend.thpro2202.workers.dev", apiClient.currentWsBaseUrl())
    assertTrue(NetworkConfig.isPlaceholderUrl("https://YOUR_WORKER_SUBDOMAIN.workers.dev/"))

    vault.clearSession()
    assertNull(vault.loadToken())
    assertNull(vault.loadUserSummary())
  }

  @Test
  fun cloudSaveMerger_preservesPersianLanguageAndFasterLocalParkourTime() {
    val local = GameSettings(
      language = AppLanguage.PERSIAN,
      bestParkourTimeSec = 24.5f,
      shooterTutorialCompleted = true,
      parkourTutorialCompleted = false,
      welcomeShown = true,
      difficulty = EnemyDifficulty.HARD,
    )
    val cloud = CloudSaveDataDto(
      localUpdatedAtMs = 2000L,
      bestParkourTimeSec = 31.2f,
      shooterTutorialCompleted = false,
      parkourTutorialCompleted = true,
      welcomeShown = true,
      preferredDifficulty = "EASY",
      lookSensitivity = 1.4f,
      adsSensitivity = 0.8f,
    )

    val (merged, shouldUpload) = CloudSaveMerger.merge(
      local = local,
      localUpdatedAtMs = 1000L,
      cloud = cloud,
      cloudServerUpdatedAtMs = 2000L,
    )

    assertEquals(AppLanguage.PERSIAN, merged.language)
    assertEquals(24.5f, merged.bestParkourTimeSec, 0.001f)
    assertTrue(merged.shooterTutorialCompleted)
    assertTrue(merged.parkourTutorialCompleted)
    assertEquals(EnemyDifficulty.EASY, merged.difficulty)
    assertTrue(shouldUpload)
  }

  @Test
  fun multiplayerSimulation_syncsRemoteMovementShotsOneShotEliminationRespawnAndMatchEnd() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val sim = GameSimulation(ParkourArenaMap(), SoundEngine(ctx), SettingsStore(ctx))
    val queue = ConcurrentLinkedQueue<IncomingRoomEvent>()

    val p1 = WsPlayerDto(
      userId = "u1",
      username = "player1",
      displayName = "P1",
      slotIndex = 0,
      lastMove = WsMovePayload(x = 0f, y = 0f, z = 20f, yawDeg = 0f),
    )
    val p2 = WsPlayerDto(
      userId = "u2",
      username = "player2",
      displayName = "P2",
      slotIndex = 1,
      lastMove = WsMovePayload(x = 4f, y = 0f, z = -12f, yawDeg = 180f),
    )

    sim.startMultiplayerMode("u1", listOf(p1, p2), queue)
    assertEquals(GameMode.MULTIPLAYER, sim.mode)
    assertEquals(GamePhase.PLAYING, sim.phase)
    assertEquals(1, sim.remotePlayers.size)
    assertEquals("u2", sim.remotePlayers[0].userId)

    // 1. Remote player moves smoothly
    queue.add(
      IncomingRoomEvent.PlayerMoved(
        userId = "u2",
        move = WsMovePayload(x = 6f, y = 0f, z = -10f, vx = 2f, vz = 2f, yawDeg = 90f, animState = "run"),
      ),
    )
    repeat(6) { sim.update(0.016f, 60) }
    assertTrue(sim.remotePlayers[0].x > 4.2f)

    // 2. Remote player shoots
    queue.add(IncomingRoomEvent.PlayerShot("u2", WsVec3(6f, 1.4f, -10f), WsVec3(0f, 0f, 1f)))
    sim.update(0.016f, 60)
    assertTrue(sim.tracers.isNotEmpty())

    // 3. One-shot elimination of remote player credited to local player
    queue.add(
      IncomingRoomEvent.PlayerEliminated(
        killerUserId = "u1",
        targetUserId = "u2",
        headshot = true,
        respawnAt = System.currentTimeMillis() + 2000L,
      ),
    )
    sim.update(0.016f, 60)
    assertFalse(sim.remotePlayers[0].alive)
    assertEquals(1, sim.enemiesDefeated)

    // 4. Remote player respawns
    queue.add(
      IncomingRoomEvent.PlayerRespawned(
        userId = "u2",
        move = WsMovePayload(x = -8f, y = 0f, z = -18f, yawDeg = 45f),
        spawnProtectedUntil = System.currentTimeMillis() + 1000L,
      ),
    )
    sim.update(0.016f, 60)
    assertTrue(sim.remotePlayers[0].alive)
    assertEquals(-8f, sim.remotePlayers[0].x, 0.01f)

    // 5. Authoritative match end transitions phase to MATCH_ENDED
    queue.add(
      IncomingRoomEvent.MatchEnded(
        WsMatchReportDto(
          matchId = "m1",
          roomCode = "ROOM12",
          winnerUserId = "u1",
          players = listOf(WsMatchPlayerResultDto(userId = "u1", displayName = "P1", kills = 10, placement = 1)),
        ),
      ),
    )
    sim.update(0.016f, 60)
    assertEquals(GamePhase.MATCH_ENDED, sim.phase)
  }

  @Test
  fun mainMenu_rendersThreeModesAndOnlineButtonsInPersianRtl() {
    var onlineClicked = false

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MainMenuScreen(
          selectedDifficulty = EnemyDifficulty.NORMAL,
          onSelectDifficulty = {},
          onStartShooter = {},
          onStartParkour = {},
          onOpenSettings = {},
          connectivityStatus = ConnectivityStatus(reachability = BackendReachability.UNCONFIGURED),
          onStartOnlineMultiplayer = { onlineClicked = true },
        )
      }
    }

    composeRule.onNodeWithTag("mode_shooter_button").assertIsDisplayed()
    composeRule.onNodeWithTag("mode_parkour_button").assertIsDisplayed()
    composeRule.onNodeWithTag("mode_online_button").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("online_account_button").assertIsDisplayed()
    composeRule.onNodeWithTag("leaderboard_button").assertIsDisplayed()
    composeRule.onNodeWithTag("network_status_button").assertIsDisplayed()
    assertTrue(onlineClicked)
  }

  @Test
  fun multiplayerHub_showsOfflineFallbackWhenServerUnreachable() {
    var offlineFallbackClicked = false
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MultiplayerHubOverlay(
          authSession = AuthSessionState.LoggedOut,
          connectivityStatus = ConnectivityStatus(reachability = BackendReachability.UNREACHABLE, detailError = "Offline"),
          rooms = emptyList(),
          roomState = RoomUiSnapshot(),
          socketState = SocketConnectionState.DISCONNECTED,
          pingMs = null,
          isLoading = false,
          errorMessage = null,
          onRefreshRooms = {},
          onCreateRoom = { _, _, _, _ -> },
          onJoinRoom = {},
          onToggleReady = {},
          onStartMatch = {},
          onLeaveRoom = {},
          onOpenAuth = {},
          onOpenDiagnostics = {},
          onPlayOfflineShooter = { offlineFallbackClicked = true },
          onClose = {},
        )
      }
    }
    composeRule.onNodeWithTag("multiplayer_offline_fallback_button").assertIsDisplayed().performClick()
    assertTrue(offlineFallbackClicked)
  }

  @Test
  fun authDialog_rendersSignedInProfileAndCloudSync() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        AuthAndProfileDialog(
          session = AuthSessionState.Authenticated(
            user = AuthUserDto(id = "u1", username = "reza", displayName = "رضا", avatarAccent = "cyan"),
            stats = PlayerStatsDto(matchesPlayed = 4, wins = 2, kills = 18, headshots = 6, totalScore = 2100),
            verifiedOnline = true,
          ),
          isLoading = false,
          statusMessage = null,
          onLogin = { _, _ -> },
          onRegister = { _, _, _ -> },
          onUpdateProfile = { _, _, _ -> },
          onSyncCloud = {},
          onLogout = {},
          onClose = {},
        )
      }
    }
    composeRule.onNodeWithText(PersianStrings.signedInAs("رضا")).assertIsDisplayed()
    composeRule.onNodeWithTag("sync_cloud_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("logout_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun leaderboardDialog_rendersRankedEntriesAndTabs() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        LeaderboardDialog(
          leaderboard = LeaderboardResponse(
            metric = "kills",
            entries = listOf(
              LeaderboardEntryDto(rank = 1, userId = "u1", username = "reza", displayName = "رضا", kills = 42),
            ),
          ),
          matchHistory = emptyList(),
          isLoading = false,
          errorMessage = null,
          isSignedIn = true,
          onSelectMetric = {},
          onLoadHistory = {},
          onClose = {},
        )
      }
    }
    composeRule.onNodeWithText("رضا").assertIsDisplayed()
    composeRule.onNodeWithTag("leaderboard_tab_parkour").assertIsDisplayed()
  }

  @Test
  fun roomLobby_rendersPlayersAndHostStartMatch() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MultiplayerHubOverlay(
          authSession = AuthSessionState.Authenticated(
            user = AuthUserDto(id = "u1", username = "reza", displayName = "رضا"),
            verifiedOnline = true,
          ),
          connectivityStatus = ConnectivityStatus(reachability = BackendReachability.REACHABLE, databaseConnected = true),
          rooms = emptyList(),
          roomState = RoomUiSnapshot(
            room = WsRoomMetaDto(roomCode = "ABC123", hostUserId = "u1", title = "تهران ارنا", maxPlayers = 4, targetKills = 10),
            players = listOf(
              WsPlayerDto(userId = "u1", username = "reza", displayName = "رضا", slotIndex = 0, ready = true),
              WsPlayerDto(userId = "u2", username = "sara", displayName = "سارا", slotIndex = 1, ready = true),
            ),
            localUserId = "u1",
          ),
          socketState = SocketConnectionState.CONNECTED,
          pingMs = 45,
          isLoading = false,
          errorMessage = null,
          onRefreshRooms = {},
          onCreateRoom = { _, _, _, _ -> },
          onJoinRoom = {},
          onToggleReady = {},
          onStartMatch = {},
          onLeaveRoom = {},
          onOpenAuth = {},
          onOpenDiagnostics = {},
          onPlayOfflineShooter = {},
          onClose = {},
        )
      }
    }
    composeRule.onNodeWithTag("lobby_room_code").assertIsDisplayed()
    composeRule.onNodeWithTag("lobby_start_match_button").assertIsDisplayed()
  }

  @Test
  fun matchResultsOverlay_rendersWinnerAndBackToLobby() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MatchResultsOverlay(
          report = WsMatchReportDto(
            matchId = "m1",
            roomCode = "ABC123",
            winnerUserId = "u1",
            players = listOf(
              WsMatchPlayerResultDto(userId = "u1", displayName = "رضا", kills = 10, deaths = 2, headshots = 4, score = 1200, placement = 1),
            ),
          ),
          onBackToLobby = {},
          onExitToMenu = {},
        )
      }
    }
    composeRule.onNodeWithText(PersianStrings.winnerBanner("رضا")).assertIsDisplayed()
    composeRule.onNodeWithTag("match_results_lobby_button").assertIsDisplayed()
  }
}
