package com.example

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.game.audio.SoundEngine
import com.example.game.engine.FpsRenderer
import com.example.game.engine.GameSimulation
import com.example.game.i18n.LocalStrings
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.HudSnapshot
import com.example.game.model.SettingsStore
import com.example.game.network.AuthSessionState
import com.example.game.network.OnlineViewModel
import com.example.game.tutorial.TutorialHighlight
import com.example.game.tutorial.TutorialStepInfo
import com.example.game.tutorial.TutorialTracker
import com.example.game.world.ParkourArenaMap
import com.example.ui.screens.AuthAndProfileDialog
import com.example.ui.screens.CourseCompleteOverlay
import com.example.ui.screens.DefeatedOverlay
import com.example.ui.screens.ErrorOverlay
import com.example.ui.screens.HudOverlay
import com.example.ui.screens.LeaderboardDialog
import com.example.ui.screens.LoadingOverlay
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MatchResultsOverlay
import com.example.ui.screens.MultiplayerHubOverlay
import com.example.ui.screens.NetworkDiagnosticsDialog
import com.example.ui.screens.ParkourHudOverlay
import com.example.ui.screens.PauseOverlay
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.TutorialCompleteOverlay
import com.example.ui.screens.TutorialPromptOverlay
import com.example.ui.screens.WelcomeIntroOverlay
import com.example.ui.theme.SavannaStrikeTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
  private lateinit var settingsStore: SettingsStore
  private lateinit var soundEngine: SoundEngine
  private lateinit var sim: GameSimulation
  private var glView: GLSurfaceView? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    hideSystemBars()

    settingsStore = SettingsStore(this)
    soundEngine = SoundEngine(this).also {
      val s = settingsStore.load()
      it.masterVolume = s.masterVolume
      it.muted = s.muted
      it.hapticsEnabled = s.hapticsEnabled
      it.warmup()
    }
    sim = GameSimulation(ParkourArenaMap(), soundEngine, settingsStore)

    setContent {
      val onlineViewModel: OnlineViewModel = viewModel()
      GameRoot(
        sim = sim,
        onlineViewModel = onlineViewModel,
        onAttachGlView = { glView = it },
      )
    }
  }

  private fun hideSystemBars() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) hideSystemBars()
  }

  override fun onResume() {
    super.onResume()
    glView?.onResume()
  }

  override fun onPause() {
    // Only pause offline solo modes; keep live multiplayer simulation ticking when paused/resuming briefly
    if (sim.mode != GameMode.MULTIPLAYER) {
      sim.setPaused(true)
    }
    glView?.onPause()
    super.onPause()
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (
      keyCode == KeyEvent.KEYCODE_R &&
      event?.repeatCount == 0 &&
      sim.phase == GamePhase.PLAYING &&
      (sim.mode == GameMode.SHOOTER || sim.mode == GameMode.MULTIPLAYER)
    ) {
      sim.triggerReload()
      return true
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onDestroy() {
    soundEngine.release()
    super.onDestroy()
  }
}

@Composable
private fun GameRoot(
  sim: GameSimulation,
  onlineViewModel: OnlineViewModel,
  onAttachGlView: (GLSurfaceView) -> Unit,
) {
  var hud by remember { mutableStateOf(HudSnapshot()) }
  var settings by remember { mutableStateOf(sim.settings) }
  var showSettings by remember { mutableStateOf(false) }
  var showAccountDialog by remember { mutableStateOf(false) }
  var showLeaderboardDialog by remember { mutableStateOf(false) }
  var showDiagnosticsDialog by remember { mutableStateOf(false) }
  var showMultiplayerHub by remember { mutableStateOf(false) }
  var uploadedCourseRunKey by remember { mutableStateOf<String?>(null) }

  val tutorialTracker = remember { TutorialTracker() }
  var tutorialStep by remember { mutableStateOf<TutorialStepInfo?>(null) }
  var tutorialCompleteMode by remember { mutableStateOf<GameMode?>(null) }
  var glReady by remember { mutableStateOf(false) }
  var glError by remember { mutableStateOf<String?>(null) }
  var glResetKey by remember { mutableIntStateOf(0) }

  val authSession by onlineViewModel.authSession.collectAsStateWithLifecycle()
  val connectivityStatus by onlineViewModel.connectivityStatus.collectAsStateWithLifecycle()
  val leaderboard by onlineViewModel.leaderboard.collectAsStateWithLifecycle()
  val matchHistory by onlineViewModel.matchHistory.collectAsStateWithLifecycle()
  val usageSnapshot by onlineViewModel.usageSnapshot.collectAsStateWithLifecycle()
  val rooms by onlineViewModel.rooms.collectAsStateWithLifecycle()
  val roomState by onlineViewModel.roomState.collectAsStateWithLifecycle()
  val socketState by onlineViewModel.socketState.collectAsStateWithLifecycle()
  val pingMs by onlineViewModel.pingMs.collectAsStateWithLifecycle()
  val matchReport by onlineViewModel.matchReport.collectAsStateWithLifecycle()
  val isOnlineLoading by onlineViewModel.isLoading.collectAsStateWithLifecycle()
  val uiMessage by onlineViewModel.uiMessage.collectAsStateWithLifecycle()
  val socketError by onlineViewModel.socketError.collectAsStateWithLifecycle()
  val customServerUrl by onlineViewModel.customServerUrl.collectAsStateWithLifecycle()

  fun updateSettings(next: com.example.game.model.GameSettings, syncCloud: Boolean = true) {
    settings = next
    sim.applySettings(next)
    if (syncCloud) {
      onlineViewModel.onLocalProgressChanged(next)
    }
  }

  LaunchedEffect(sim, onlineViewModel) {
    onlineViewModel.bindSimulation(sim)
    onlineViewModel.restoreAndSync(settings) { merged ->
      settings = merged
      sim.applySettings(merged)
    }
  }

  fun markTutorialCompleted(mode: GameMode?) {
    if (mode == null) return
    val next = if (mode == GameMode.PARKOUR) {
      if (settings.parkourTutorialCompleted) return
      settings.copy(parkourTutorialCompleted = true)
    } else {
      if (settings.shooterTutorialCompleted) return
      settings.copy(shooterTutorialCompleted = true)
    }
    updateSettings(next)
  }

  fun syncTutorialState() {
    tutorialStep = tutorialTracker.currentStepInfo()
    tutorialCompleteMode = if (tutorialTracker.isCompletedModalVisible) tutorialTracker.completedMode else null
  }

  fun launchShooter(forceTutorial: Boolean = false) {
    showSettings = false
    showMultiplayerHub = false
    if (forceTutorial || !settings.shooterTutorialCompleted) {
      tutorialTracker.start(GameMode.SHOOTER)
    } else {
      tutorialTracker.clear()
    }
    syncTutorialState()
    sim.startShooterMode()
  }

  fun launchParkour(forceTutorial: Boolean = false) {
    showSettings = false
    showMultiplayerHub = false
    uploadedCourseRunKey = null
    if (forceTutorial || !settings.parkourTutorialCompleted) {
      tutorialTracker.start(GameMode.PARKOUR)
    } else {
      tutorialTracker.clear()
    }
    syncTutorialState()
    sim.startParkourMode()
  }

  LaunchedEffect(sim) {
    while (true) {
      val snap = sim.snapshot
      hud = snap
      if (snap.phase == GamePhase.COURSE_COMPLETE) {
        if (tutorialTracker.activeMode == GameMode.PARKOUR) {
          markTutorialCompleted(GameMode.PARKOUR)
          tutorialTracker.clear()
          syncTutorialState()
        }
        val runKey = "${snap.courseTimeSec}:${snap.checkpointIndex}"
        if (uploadedCourseRunKey != runKey && snap.courseTimeSec > 0.5f) {
          uploadedCourseRunKey = runKey
          val updated = sim.settings
          settings = updated
          onlineViewModel.onParkourCourseCompleted(snap.courseTimeSec, snap.checkpointIndex, updated)
        }
      } else if (snap.phase == GamePhase.PLAYING && snap.mode != GameMode.MULTIPLAYER) {
        val finished = tutorialTracker.onHudSnapshot(snap)
        if (finished != null) {
          markTutorialCompleted(finished)
          sim.setPaused(true)
        }
        syncTutorialState()
      }
      delay(33L)
    }
  }

  BackHandler(
    enabled = hud.phase == GamePhase.PLAYING ||
      showSettings ||
      showAccountDialog ||
      showLeaderboardDialog ||
      showDiagnosticsDialog ||
      showMultiplayerHub ||
      tutorialCompleteMode != null,
  ) {
    when {
      showSettings -> showSettings = false
      showAccountDialog -> { onlineViewModel.clearMessage(); showAccountDialog = false }
      showLeaderboardDialog -> { onlineViewModel.clearMessage(); showLeaderboardDialog = false }
      showDiagnosticsDialog -> { onlineViewModel.clearMessage(); showDiagnosticsDialog = false }
      showMultiplayerHub && hud.phase == GamePhase.MENU -> {
        onlineViewModel.leaveRoom()
        showMultiplayerHub = false
      }
      tutorialCompleteMode != null -> {
        tutorialTracker.dismissComplete()
        syncTutorialState()
        sim.setPaused(false)
      }
      hud.phase == GamePhase.PLAYING -> sim.setPaused(true)
    }
  }

  val activeHighlight = tutorialStep?.highlight ?: TutorialHighlight.NONE

  SavannaStrikeTheme(language = settings.language) {
    val strings = LocalStrings.current
    Box(modifier = Modifier.fillMaxSize()) {
      key(glResetKey) {
        AndroidView(
          factory = { context ->
            GLSurfaceView(context).apply {
              setEGLContextClientVersion(3)
              preserveEGLContextOnPause = true
              setRenderer(
                FpsRenderer(
                  sim = sim,
                  assets = context.assets,
                  onReadyChanged = { ready -> glReady = ready },
                  onError = { err -> glError = err },
                ),
              )
              renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
              onAttachGlView(this)
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }

    when (hud.phase) {
      GamePhase.MENU -> {
        if (!settings.welcomeShown) {
          WelcomeIntroOverlay(
            onStartTutorial = {
              updateSettings(settings.copy(welcomeShown = true))
              launchShooter(forceTutorial = true)
            },
            onSkip = {
              updateSettings(settings.copy(welcomeShown = true))
            },
          )
        } else {
          MainMenuScreen(
            selectedDifficulty = settings.difficulty,
            onSelectDifficulty = { diff ->
              updateSettings(settings.copy(difficulty = diff))
            },
            onStartShooter = { launchShooter(forceTutorial = false) },
            onStartParkour = { launchParkour(forceTutorial = false) },
            onOpenSettings = { showSettings = true },
            authUser = (authSession as? AuthSessionState.Authenticated)?.user,
            connectivityStatus = connectivityStatus,
            onStartOnlineMultiplayer = {
              onlineViewModel.clearMessage()
              onlineViewModel.refreshConnectivity()
              showMultiplayerHub = true
            },
            onOpenAccount = {
              onlineViewModel.clearMessage()
              showAccountDialog = true
            },
            onOpenLeaderboard = {
              onlineViewModel.clearMessage()
              showLeaderboardDialog = true
            },
            onOpenDiagnostics = {
              onlineViewModel.clearMessage()
              onlineViewModel.refreshConnectivity()
              onlineViewModel.loadUsageSnapshot()
              showDiagnosticsDialog = true
            },
          )
        }
      }
      GamePhase.PLAYING -> {
        if (hud.mode == GameMode.PARKOUR) {
          ParkourHudOverlay(
            hud = hud,
            settings = settings,
            onMove = { mx, my ->
              sim.moveX = mx; sim.moveY = my
              val done = tutorialTracker.onMove(mx, my)
              if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
              syncTutorialState()
            },
            onLookDelta = { dx, dy -> sim.addLookDelta(dx, dy) },
            onJump = {
              sim.triggerJump()
              val done = tutorialTracker.onJump()
              if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
              syncTutorialState()
            },
            onSlide = {
              sim.triggerSlide()
              val done = tutorialTracker.onSlide()
              if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
              syncTutorialState()
            },
            onRespawnCheckpoint = { sim.respawnAtCheckpoint() },
            onPause = { sim.setPaused(true) },
            tutorialHighlight = activeHighlight,
          )
        } else {
          HudOverlay(
            hud = hud,
            settings = settings,
            onMove = { mx, my ->
              sim.moveX = mx; sim.moveY = my
              if (hud.mode != GameMode.MULTIPLAYER) {
                val done = tutorialTracker.onMove(mx, my)
                if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
                syncTutorialState()
              }
            },
            onLookDelta = { dx, dy -> sim.addLookDelta(dx, dy) },
            onShootDown = { id -> sim.onShootDown(id) },
            onShootUp = { id ->
              sim.onShootUp(id)
              if (hud.mode != GameMode.MULTIPLAYER) {
                val done = tutorialTracker.onShootReleased()
                if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
                syncTutorialState()
              }
            },
            onShootCancel = { id ->
              if (id != null) sim.onShootCancel(id) else sim.onShootCancel()
            },
            onReload = {
              sim.triggerReload()
              if (hud.mode != GameMode.MULTIPLAYER) {
                val done = tutorialTracker.onReload()
                if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
                syncTutorialState()
              }
            },
            onJump = {
              sim.triggerJump()
              if (hud.mode != GameMode.MULTIPLAYER) {
                val done = tutorialTracker.onJump()
                if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
                syncTutorialState()
              }
            },
            onSlide = {
              sim.triggerSlide()
              if (hud.mode != GameMode.MULTIPLAYER) {
                val done = tutorialTracker.onSlide()
                if (done != null) { markTutorialCompleted(done); sim.setPaused(true) }
                syncTutorialState()
              }
            },
            onPause = { sim.setPaused(true) },
            tutorialHighlight = activeHighlight,
            pingMs = pingMs,
            socketState = socketState,
            roomPlayers = roomState.players,
          )
        }

        if (hud.mode != GameMode.MULTIPLAYER) {
          tutorialStep?.let { step ->
            if (step.mode == hud.mode) {
              TutorialPromptOverlay(
                step = step,
                onSkip = {
                  markTutorialCompleted(tutorialTracker.skip())
                  syncTutorialState()
                },
                onNext = {
                  val done = tutorialTracker.next()
                  if (done != null) {
                    markTutorialCompleted(done)
                    sim.setPaused(true)
                  }
                  syncTutorialState()
                },
              )
            }
          }
        }
      }
      GamePhase.PAUSED -> {
        if (tutorialCompleteMode == null) {
          PauseOverlay(
            onResume = { sim.setPaused(false) },
            onRestart = { sim.startRun() },
            onOpenSettings = { showSettings = true },
            onMainMenu = {
              tutorialTracker.clear()
              syncTutorialState()
              if (hud.mode == GameMode.MULTIPLAYER) {
                onlineViewModel.exitMatchToMenu()
                showMultiplayerHub = false
              } else {
                sim.returnToMenu()
              }
            },
            showRestart = hud.mode != GameMode.MULTIPLAYER,
          )
        }
      }
      GamePhase.DEFEATED -> {
        DefeatedOverlay(
          selectedDifficulty = settings.difficulty,
          enemiesDefeated = hud.enemiesDefeated,
          respawnRemainingSec = hud.playerRespawnRemainingSec,
          respawnDurationSec = hud.playerRespawnDurationSec,
        )
      }
      GamePhase.COURSE_COMPLETE -> {
        CourseCompleteOverlay(
          courseTimeSec = hud.courseTimeSec,
          bestTimeSec = hud.bestCourseTimeSec,
          isNewBest = hud.isNewBestTime,
          onPlayAgain = {
            uploadedCourseRunKey = null
            sim.startParkourMode()
          },
          onMainMenu = {
            tutorialTracker.clear()
            syncTutorialState()
            sim.returnToMenu()
          },
        )
      }
      GamePhase.MATCH_ENDED -> {
        MatchResultsOverlay(
          report = matchReport,
          onBackToLobby = {
            onlineViewModel.returnFromMatchToLobby()
            showMultiplayerHub = true
          },
          onExitToMenu = {
            onlineViewModel.exitMatchToMenu()
            showMultiplayerHub = false
          },
        )
      }
    }

    if (showMultiplayerHub && hud.phase == GamePhase.MENU) {
      MultiplayerHubOverlay(
        authSession = authSession,
        connectivityStatus = connectivityStatus,
        rooms = rooms,
        roomState = roomState,
        socketState = socketState,
        pingMs = pingMs,
        isLoading = isOnlineLoading,
        errorMessage = socketError ?: uiMessage,
        onRefreshRooms = { onlineViewModel.refreshRooms() },
        onCreateRoom = { title, maxP, isPub, kills -> onlineViewModel.createRoom(title, maxP, isPub, kills) },
        onJoinRoom = { code -> onlineViewModel.joinRoom(code) },
        onToggleReady = { onlineViewModel.toggleReady() },
        onStartMatch = { onlineViewModel.startMatch() },
        onLeaveRoom = { onlineViewModel.leaveRoom() },
        onOpenAuth = {
          onlineViewModel.clearMessage()
          showAccountDialog = true
        },
        onOpenDiagnostics = {
          onlineViewModel.clearMessage()
          onlineViewModel.refreshConnectivity()
          onlineViewModel.loadUsageSnapshot()
          showDiagnosticsDialog = true
        },
        onPlayOfflineShooter = { launchShooter(forceTutorial = false) },
        onClose = {
          onlineViewModel.leaveRoom()
          showMultiplayerHub = false
        },
      )
    }

    tutorialCompleteMode?.let { completed ->
      TutorialCompleteOverlay(
        completedMode = completed,
        showTryParkourTutorial = completed == GameMode.SHOOTER && !settings.parkourTutorialCompleted,
        onPlayMode = {
          tutorialTracker.dismissComplete()
          syncTutorialState()
          sim.setPaused(false)
        },
        onTryOtherTutorial = {
          tutorialTracker.dismissComplete()
          syncTutorialState()
          launchParkour(forceTutorial = true)
        },
        onMainMenu = {
          tutorialTracker.dismissComplete()
          syncTutorialState()
          sim.returnToMenu()
        },
      )
    }

    if (!glReady && glError == null) {
      LoadingOverlay()
    }

    glError?.let { err ->
      ErrorOverlay(
        errorDetail = err,
        onRetry = {
          glError = null
          glReady = false
          glResetKey++
        },
      )
    }

    if (showSettings) {
      SettingsDialog(
        settings = settings,
        onChange = { next -> updateSettings(next) },
        onClose = { showSettings = false },
        onReplayShooterTutorial = {
          updateSettings(settings.copy(welcomeShown = true))
          launchShooter(forceTutorial = true)
        },
        onReplayParkourTutorial = {
          updateSettings(settings.copy(welcomeShown = true))
          launchParkour(forceTutorial = true)
        },
      )
    }

    if (showAccountDialog) {
      AuthAndProfileDialog(
        session = authSession,
        isLoading = isOnlineLoading,
        statusMessage = uiMessage,
        onLogin = { u, p ->
          onlineViewModel.login(u, p, settings, onSettingsMerged = { updateSettings(it, syncCloud = false) }) {
            onlineViewModel.clearMessage()
          }
        },
        onRegister = { u, p, d ->
          onlineViewModel.register(u, p, d, settings, onSettingsMerged = { updateSettings(it, syncCloud = false) }) {
            onlineViewModel.clearMessage()
          }
        },
        onUpdateProfile = { d, acc, bio ->
          onlineViewModel.updateProfile(d, acc, bio, settings.language.code, strings.cloudSyncedMsg)
        },
        onSyncCloud = {
          onlineViewModel.syncCloud(
            localSettings = settings,
            onSettingsMerged = { updateSettings(it, syncCloud = false) },
            syncedMessage = strings.cloudSyncedMsg,
          )
        },
        onLogout = { onlineViewModel.logout() },
        onClose = {
          onlineViewModel.clearMessage()
          showAccountDialog = false
        },
      )
    }

    if (showLeaderboardDialog) {
      LeaderboardDialog(
        leaderboard = leaderboard,
        matchHistory = matchHistory,
        isLoading = isOnlineLoading,
        errorMessage = uiMessage,
        isSignedIn = authSession is AuthSessionState.Authenticated,
        onSelectMetric = { metric -> onlineViewModel.loadLeaderboard(metric) },
        onLoadHistory = { onlineViewModel.loadMatchHistory() },
        onClose = {
          onlineViewModel.clearMessage()
          showLeaderboardDialog = false
        },
      )
    }

    if (showDiagnosticsDialog) {
      NetworkDiagnosticsDialog(
        connectivityStatus = connectivityStatus,
        usageSnapshot = usageSnapshot,
        customServerUrl = customServerUrl,
        onTestHealth = {
          onlineViewModel.refreshConnectivity()
          onlineViewModel.loadUsageSnapshot()
        },
        onApplyServerUrl = { onlineViewModel.applyCustomServerUrl(it) },
        onResetServerUrl = { onlineViewModel.resetServerUrl() },
        onClose = {
          onlineViewModel.clearMessage()
          showDiagnosticsDialog = false
        },
      )
    }
    }
  }
}
