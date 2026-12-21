package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.EnglishStrings
import com.example.game.i18n.PersianStrings
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameSettings
import com.example.game.network.AuthSessionState
import com.example.game.network.BackendReachability
import com.example.game.network.ConnectivityStatus
import com.example.game.network.RoomUiSnapshot
import com.example.game.network.SocketConnectionState
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MultiplayerHubOverlay
import com.example.ui.screens.NetworkDiagnosticsDialog
import com.example.ui.screens.ServerStatusDialog
import com.example.ui.screens.SettingsDialog
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class ServerBrandingTest {
  @get:Rule
  val composeRule = createComposeRule()

  private fun assertNoProviderBrandingLeak() {
    assertEquals(0, composeRule.onAllNodesWithText("Cloudflare", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("workers.dev", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("D1 DATABASE", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("دیتابیس D1", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
    assertEquals(0, composeRule.onAllNodesWithText("Worker", substring = true, ignoreCase = true).fetchSemanticsNodes().size)
  }

  @Test
  fun mainMenu_showsSavannaStrikeOnlineAndPing_withoutProviderBranding_inEnglishAndPersian() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        MainMenuScreen(
          selectedDifficulty = EnemyDifficulty.NORMAL,
          onSelectDifficulty = {},
          onStartShooter = {},
          onStartParkour = {},
          onOpenSettings = {},
          connectivityStatus = ConnectivityStatus(
            reachability = BackendReachability.REACHABLE,
            serverUrl = "https://savanna-strike-backend.thpro2202.workers.dev",
            databaseConnected = true,
            latencyMs = 42,
          ),
          socketState = SocketConnectionState.CONNECTED,
          pingMs = 37,
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Savanna Strike Online").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.connectionConnected).assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.pingLabel(37), substring = true).assertIsDisplayed()
    assertNoProviderBrandingLeak()
  }

  @Test
  fun mainMenu_showsConnectingAndDisconnectedStates_inPersian() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MainMenuScreen(
          selectedDifficulty = EnemyDifficulty.NORMAL,
          onSelectDifficulty = {},
          onStartShooter = {},
          onStartParkour = {},
          onOpenSettings = {},
          connectivityStatus = ConnectivityStatus(
            reachability = BackendReachability.UNREACHABLE,
            serverUrl = "https://savanna-strike-backend.thpro2202.workers.dev",
            detailError = "Cloudflare worker timeout",
          ),
          socketState = SocketConnectionState.DISCONNECTED,
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Savanna Strike Online").assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.connectionDisconnected).assertIsDisplayed()
    assertNoProviderBrandingLeak()
  }

  @Test
  fun mainMenu_showsConnectingState_whenSocketIsConnecting() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        MainMenuScreen(
          selectedDifficulty = EnemyDifficulty.NORMAL,
          onSelectDifficulty = {},
          onStartShooter = {},
          onStartParkour = {},
          onOpenSettings = {},
          connectivityStatus = ConnectivityStatus(
            reachability = BackendReachability.UNKNOWN,
          ),
          socketState = SocketConnectionState.CONNECTING,
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Savanna Strike Online").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.connectionConnecting).assertIsDisplayed()
    assertNoProviderBrandingLeak()
  }

  @Test
  fun serverStatusDialog_showsBrandServiceConnectionMultiplayerPing_withoutProviderBranding() {
    var refreshed = false
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        ServerStatusDialog(
          connectivityStatus = ConnectivityStatus(
            reachability = BackendReachability.REACHABLE,
            serverUrl = "https://savanna-strike-backend.thpro2202.workers.dev",
            databaseConnected = true,
            latencyMs = 55,
            detailError = null,
          ),
          socketState = SocketConnectionState.CONNECTED,
          pingMs = 48,
          onTestConnection = { refreshed = true },
          onClose = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("server_status_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("Savanna Strike Online").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.serviceStatusOnline).assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.connectionConnected).assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.multiplayerAvailableLabel).assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.pingLabel(48)).assertIsDisplayed()
    assertNoProviderBrandingLeak()

    composeRule.onNodeWithTag("server_status_refresh_button").performClick()
    assertTrue(refreshed)
  }

  @Test
  fun settingsDialog_exposesAdvancedNetworkDiagnosticsButton() {
    var opened = false
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        SettingsDialog(
          settings = GameSettings(language = AppLanguage.PERSIAN),
          onChange = {},
          onClose = {},
          onOpenAdvancedDiagnostics = { opened = true },
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_advanced_diagnostics_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(opened)
  }

  @Test
  fun advancedNetworkDiagnostics_displaysCloudflareUrlsD1HealthWsPingAndLastError() {
    val backendUrl = "https://savanna-strike-backend.thpro2202.workers.dev"
    val wsUrl = "wss://savanna-strike-backend.thpro2202.workers.dev"
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        NetworkDiagnosticsDialog(
          connectivityStatus = ConnectivityStatus(
            reachability = BackendReachability.REACHABLE,
            serverUrl = backendUrl,
            databaseConnected = true,
            apiVersion = "1.2",
            latencyMs = 61,
            detailError = "Socket reset during reconnect",
          ),
          usageSnapshot = null,
          customServerUrl = "",
          onTestHealth = {},
          onApplyServerUrl = {},
          onResetServerUrl = {},
          onClose = {},
          wsBaseUrl = wsUrl,
          socketState = SocketConnectionState.CONNECTED,
          wsPingMs = 44,
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("advanced_diagnostics_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("Cloudflare").assertIsDisplayed()
    assertTrue(composeRule.onAllNodesWithText(backendUrl).fetchSemanticsNodes().size >= 2)
    composeRule.onAllNodesWithText(backendUrl).onFirst().assertIsDisplayed()
    composeRule.onNodeWithText(wsUrl).assertIsDisplayed()
    composeRule.onNodeWithText("D1 Database Status").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.dbConnectedLabel).assertIsDisplayed()
    composeRule.onNodeWithText("OK (v1.2)").assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.connectionConnected).assertIsDisplayed()
    composeRule.onNodeWithText("HTTP 61 ms • WS 44 ms").assertIsDisplayed()
    composeRule.onNodeWithText("Socket reset during reconnect").assertExists()
  }

  @Test
  fun multiplayerHubOfflineFallback_showsSavannaStrikeOnline_withoutRawErrorOrProviderBranding() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        MultiplayerHubOverlay(
          authSession = AuthSessionState.LoggedOut,
          connectivityStatus = ConnectivityStatus(
            reachability = BackendReachability.UNREACHABLE,
            serverUrl = "https://savanna-strike-backend.thpro2202.workers.dev",
            detailError = "Cloudflare D1 error 1101",
          ),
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
          onPlayOfflineShooter = {},
          onClose = {},
        )
      }
    }
    composeRule.waitForIdle()
    assertTrue(
      composeRule.onAllNodesWithText("Savanna Strike Online").fetchSemanticsNodes().size >= 2,
    )
    composeRule.onNodeWithText("Service Status: Offline • Multiplayer: Unavailable").assertIsDisplayed()
    assertEquals(0, composeRule.onAllNodesWithText("1101", substring = true).fetchSemanticsNodes().size)
    assertNoProviderBrandingLeak()
  }
}
