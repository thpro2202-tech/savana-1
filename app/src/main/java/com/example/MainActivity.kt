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
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.model.SettingsStore
import com.example.game.network.OnlineViewModel
import com.example.game.offline.LocalSaveStore
import com.example.game.offline.OfflineCatalog
import com.example.game.offline.OfflineProgressionManager
import com.example.game.offline.PurchaseResult
import com.example.game.offline.RewardSummary
import com.example.game.offline.ShooterMissionDef
import com.example.game.tutorial.TutorialHighlight
import com.example.game.tutorial.TutorialStepInfo
import com.example.game.tutorial.TutorialTracker
import com.example.game.world.ParkourArenaMap
import com.example.ui.screens.AchievementsScreen
import com.example.ui.screens.CourseCompleteOverlay
import com.example.ui.screens.DefeatedOverlay
import com.example.ui.screens.ErrorOverlay
import com.example.ui.screens.HudOverlay
import com.example.ui.screens.LoadingOverlay
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MatchResultsOverlay
import com.example.ui.screens.MissionCompleteOverlay
import com.example.ui.screens.NetworkDiagnosticsDialog
import com.example.ui.screens.OfflineSplashScreen
import com.example.ui.screens.ParkourCourseSelectScreen
import com.example.ui.screens.ParkourHudOverlay
import com.example.ui.screens.PauseOverlay
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.ShooterMissionSelectScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.screens.TutorialCompleteOverlay
import com.example.ui.screens.TutorialPromptOverlay
import com.example.ui.theme.SavannaStrikeTheme
import kotlinx.coroutines.delay

private enum class MenuRoute {
  HOME,
  MISSION_SELECT,
  COURSE_SELECT,
  EXTREME_MODES,
  SHOP,
  INVENTORY,
  PROFILE,
  ACHIEVEMENTS,
}

class MainActivity : ComponentActivity() {
  private lateinit var settingsStore: SettingsStore
  private lateinit var saveStore: LocalSaveStore
  private lateinit var progressionManager: OfflineProgressionManager
  private lateinit var soundEngine: SoundEngine
  private lateinit var sim: GameSimulation
  private var glView: GLSurfaceView? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    hideSystemBars()

    settingsStore = SettingsStore(this)
    saveStore = LocalSaveStore(this)
    progressionManager = OfflineProgressionManager(saveStore)

    soundEngine = SoundEngine(this).also {
      val s = settingsStore.load()
      it.masterVolume = s.masterVolume
      it.muted = s.muted
      it.musicVolume = s.musicVolume
      it.musicMuted = s.musicMuted
      it.hapticsEnabled = s.hapticsEnabled
      it.warmup()
      it.setAmbientEnabled(true)
    }

    sim = GameSimulation(ParkourArenaMap(), soundEngine, settingsStore).also {
      it.activeCosmetics = progressionManager.activeCosmetics
    }

    setContent {
      val onlineViewModel: OnlineViewModel = viewModel()
      GameRoot(
        sim = sim,
        progressionManager = progressionManager,
        soundEngine = soundEngine,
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
    soundEngine.setAmbientEnabled(true)
    glView?.onResume()
  }

  override fun onPause() {
    soundEngine.setAmbientEnabled(false)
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
  progressionManager: OfflineProgressionManager,
  soundEngine: SoundEngine,
  onlineViewModel: OnlineViewModel,
  onAttachGlView: (GLSurfaceView) -> Unit,
) {
  var showSplash by remember { mutableStateOf(true) }
  var menuRoute by remember { mutableStateOf(MenuRoute.HOME) }
  var hud by remember { mutableStateOf(HudSnapshot()) }
  var settings by remember { mutableStateOf(sim.settings) }
  var showSettings by remember { mutableStateOf(false) }
  var showDiagnosticsDialog by remember { mutableStateOf(false) }
  var pendingReward by remember { mutableStateOf<RewardSummary?>(null) }
  var pendingExtremeResult by remember { mutableStateOf<com.example.game.modes.ExtremeMatchResult?>(null) }
  var lastExtremeMode by remember { mutableStateOf<com.example.game.modes.ExtremeGameMode?>(null) }
  var lastExtremeMap by remember { mutableStateOf(com.example.game.world.ArenaMapId.DESERT_OUTPOST) }
  var lastMission by remember { mutableStateOf<ShooterMissionDef?>(null) }
  var lastCourseId by remember { mutableStateOf(OfflineCatalog.parkourCourses.first().id) }

  val tutorialTracker = remember { TutorialTracker() }
  var tutorialStep by remember { mutableStateOf<TutorialStepInfo?>(null) }
  var tutorialCompleteMode by remember { mutableStateOf<GameMode?>(null) }
  var glReady by remember { mutableStateOf(false) }
  var glError by remember { mutableStateOf<String?>(null) }
  var glResetKey by remember { mutableIntStateOf(0) }

  val save by progressionManager.state.collectAsStateWithLifecycle()
  val cosmetics by progressionManager.cosmetics.collectAsStateWithLifecycle()

  // Optional diagnostics state (never fetched automatically on startup)
  val connectivityStatus by onlineViewModel.connectivityStatus.collectAsStateWithLifecycle()
  val usageSnapshot by onlineViewModel.usageSnapshot.collectAsStateWithLifecycle()
  val socketState by onlineViewModel.socketState.collectAsStateWithLifecycle()
  val pingMs by onlineViewModel.pingMs.collectAsStateWithLifecycle()
  val matchReport by onlineViewModel.matchReport.collectAsStateWithLifecycle()
  val customServerUrl by onlineViewModel.customServerUrl.collectAsStateWithLifecycle()

  // Keep 3D simulation cosmetics strictly in sync with equipped offline shop items
  LaunchedEffect(cosmetics) {
    sim.activeCosmetics = cosmetics
  }

  // Bind simulation callbacks to local offline progression (zero network dependency)
  LaunchedEffect(sim, progressionManager) {
    sim.onCombatStat = { killAdded, headshot, targetHit ->
      progressionManager.recordCombatStat(killAdded, headshot, targetHit)
    }
    sim.onMissionComplete = { missionId, elapsedSec, kills, targets ->
      val summary = progressionManager.completeShooterMission(missionId, elapsedSec, kills, targets)
      pendingReward = summary
      soundEngine.playVictory()
    }
    sim.onCourseComplete = { courseId, elapsedSec ->
      val summary = progressionManager.completeParkourCourse(courseId, elapsedSec)
      pendingReward = summary
      soundEngine.playVictory()
    }
    sim.onExtremeMatchComplete = { raw ->
      val updated = progressionManager.recordExtremeMatchResult(raw)
      pendingExtremeResult = updated
    }
  }

  fun updateSettings(next: GameSettings) {
    settings = next
    sim.applySettings(next)
    soundEngine.musicVolume = next.musicVolume
    soundEngine.musicMuted = next.musicMuted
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

  fun launchMission(mission: ShooterMissionDef) {
    soundEngine.playUiClick()
    showSettings = false
    pendingReward = null
    lastMission = mission
    menuRoute = MenuRoute.HOME
    tutorialTracker.clear()
    syncTutorialState()
    sim.startShooterMission(mission)
  }

  fun launchFreePlayShooter(forceTutorial: Boolean = false) {
    soundEngine.playUiClick()
    showSettings = false
    pendingReward = null
    lastMission = null
    menuRoute = MenuRoute.HOME
    if (forceTutorial || !settings.shooterTutorialCompleted) {
      tutorialTracker.start(GameMode.SHOOTER)
    } else {
      tutorialTracker.clear()
    }
    syncTutorialState()
    sim.startShooterMode()
  }

  fun launchParkourCourse(courseId: String, forceTutorial: Boolean = false) {
    soundEngine.playUiClick()
    showSettings = false
    pendingReward = null
    lastCourseId = courseId
    menuRoute = MenuRoute.HOME
    if (forceTutorial || !settings.parkourTutorialCompleted) {
      tutorialTracker.start(GameMode.PARKOUR)
    } else {
      tutorialTracker.clear()
    }
    syncTutorialState()
    sim.startParkourCourse(courseId)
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
        settings = sim.settings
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
    enabled = !showSplash && (
      hud.phase == GamePhase.PLAYING ||
        showSettings ||
        showDiagnosticsDialog ||
        tutorialCompleteMode != null ||
        (hud.phase == GamePhase.MENU && menuRoute != MenuRoute.HOME)
      ),
  ) {
    when {
      showSettings -> showSettings = false
      showDiagnosticsDialog -> { onlineViewModel.clearMessage(); showDiagnosticsDialog = false }
      tutorialCompleteMode != null -> {
        tutorialTracker.dismissComplete()
        syncTutorialState()
        sim.setPaused(false)
      }
      hud.phase == GamePhase.MENU && menuRoute != MenuRoute.HOME -> menuRoute = MenuRoute.HOME
      hud.phase == GamePhase.PLAYING -> sim.setPaused(true)
    }
  }

  val activeHighlight = tutorialStep?.highlight ?: TutorialHighlight.NONE

  SavannaStrikeTheme(
    language = settings.language,
    accentRgb = cosmetics.themeAccentRgb,
    secondaryRgb = cosmetics.themeSecondaryRgb,
  ) {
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

      if (showSplash) {
        OfflineSplashScreen(onFinished = { showSplash = false })
      } else {
        when (hud.phase) {
          GamePhase.MENU -> {
            when (menuRoute) {
              MenuRoute.HOME -> {
                MainMenuScreen(
                  selectedDifficulty = settings.difficulty,
                  onSelectDifficulty = { diff ->
                    updateSettings(settings.copy(difficulty = diff))
                  },
                  onStartShooter = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.MISSION_SELECT
                  },
                  onStartParkour = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.COURSE_SELECT
                  },
                  onOpenSettings = {
                    soundEngine.playUiClick()
                    showSettings = true
                  },
                  save = save,
                  unclaimedAchievements = progressionManager.unclaimedAchievementsCount(save),
                  onOpenShop = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.SHOP
                  },
                  onOpenInventory = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.INVENTORY
                  },
                  onOpenProfile = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.PROFILE
                  },
                  onOpenAchievements = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.ACHIEVEMENTS
                  },
                  onOpenExtremeModes = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.EXTREME_MODES
                  },
                  showOnlineStatusPill = false,
                  offlineHubMode = true,
                )
              }
              MenuRoute.EXTREME_MODES -> {
                com.example.ui.screens.ExtremeModeHubScreen(
                  settings = settings,
                  onUpdateSettings = { updateSettings(it) },
                  onLaunch = { mode, mapId ->
                    soundEngine.playUiClick()
                    lastMission = null
                    lastExtremeMode = mode
                    lastExtremeMap = mapId
                    pendingExtremeResult = null
                    tutorialTracker.clear()
                    syncTutorialState()
                    sim.startExtremeMode(mode, mapId)
                  },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
              MenuRoute.MISSION_SELECT -> {
                ShooterMissionSelectScreen(
                  save = save,
                  onStartMission = { mission -> launchMission(mission) },
                  onStartFreePlay = { launchFreePlayShooter(forceTutorial = false) },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
              MenuRoute.COURSE_SELECT -> {
                ParkourCourseSelectScreen(
                  save = save,
                  onStartCourse = { course -> launchParkourCourse(course.id, forceTutorial = false) },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
              MenuRoute.SHOP -> {
                ShopScreen(
                  save = save,
                  inventoryOnly = false,
                  onBuyItem = { itemId ->
                    val res = progressionManager.buyItem(itemId)
                    if (res is PurchaseResult.Success) {
                      soundEngine.playPurchase()
                    } else {
                      soundEngine.playUiClick()
                    }
                    res
                  },
                  onEquipItem = { itemId ->
                    soundEngine.playUiClick()
                    progressionManager.equipItem(itemId)
                  },
                  onToggleMode = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.INVENTORY
                  },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
              MenuRoute.INVENTORY -> {
                ShopScreen(
                  save = save,
                  inventoryOnly = true,
                  onBuyItem = { itemId -> progressionManager.buyItem(itemId) },
                  onEquipItem = { itemId ->
                    soundEngine.playUiClick()
                    progressionManager.equipItem(itemId)
                  },
                  onToggleMode = {
                    soundEngine.playUiClick()
                    menuRoute = MenuRoute.SHOP
                  },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
              MenuRoute.PROFILE -> {
                ProfileScreen(
                  save = save,
                  onSaveNickname = { raw ->
                    soundEngine.playUiClick()
                    progressionManager.updateNickname(raw)
                  },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
              MenuRoute.ACHIEVEMENTS -> {
                AchievementsScreen(
                  save = save,
                  progressOf = { def -> progressionManager.achievementProgress(def, save) },
                  onClaim = { achId ->
                    if (progressionManager.claimAchievement(achId)) {
                      soundEngine.playPurchase()
                    }
                  },
                  onBack = { menuRoute = MenuRoute.HOME },
                )
              }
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
                onSwitchWeapon = { sim.cycleTrainingWeapon() },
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
                onRestart = {
                  pendingReward = null
                  val activeM = lastMission
                  val activeExtreme = lastExtremeMode
                  if (hud.extremeModeId != null && activeExtreme != null) {
                    pendingExtremeResult = null
                    sim.startExtremeMode(activeExtreme, lastExtremeMap)
                  } else if (hud.mode == GameMode.SHOOTER && activeM != null) {
                    sim.startShooterMission(activeM)
                  } else if (hud.mode == GameMode.PARKOUR) {
                    sim.startParkourCourse(lastCourseId)
                  } else {
                    sim.startRun()
                  }
                },
                onOpenSettings = { showSettings = true },
                onMainMenu = {
                  tutorialTracker.clear()
                  syncTutorialState()
                  pendingReward = null
                  menuRoute = MenuRoute.HOME
                  sim.returnToMenu()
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
          GamePhase.MISSION_COMPLETE -> {
            val currentIdx = OfflineCatalog.shooterMissions.indexOfFirst { it.id == lastMission?.id }
            val nextMission = if (currentIdx >= 0 && currentIdx + 1 < OfflineCatalog.shooterMissions.size) {
              OfflineCatalog.shooterMissions[currentIdx + 1]
            } else {
              null
            }
            MissionCompleteOverlay(
              reward = pendingReward,
              hasNextMission = nextMission != null,
              onNextMission = {
                if (nextMission != null) {
                  launchMission(nextMission)
                } else {
                  menuRoute = MenuRoute.MISSION_SELECT
                  sim.returnToMenu()
                }
              },
              onReplay = {
                lastMission?.let { launchMission(it) } ?: launchFreePlayShooter()
              },
              onMainMenu = {
                pendingReward = null
                menuRoute = MenuRoute.HOME
                sim.returnToMenu()
              },
            )
          }
          GamePhase.COURSE_COMPLETE -> {
            CourseCompleteOverlay(
              courseTimeSec = hud.courseTimeSec,
              bestTimeSec = hud.bestCourseTimeSec,
              isNewBest = hud.isNewBestTime,
              reward = pendingReward,
              onPlayAgain = { launchParkourCourse(lastCourseId) },
              onMainMenu = {
                tutorialTracker.clear()
                syncTutorialState()
                pendingReward = null
                menuRoute = MenuRoute.HOME
                sim.returnToMenu()
              },
            )
          }
          GamePhase.MATCH_ENDED -> {
            val extRes = pendingExtremeResult
            if (extRes != null) {
              com.example.ui.screens.ExtremeMatchResultsOverlay(
                result = extRes,
                onPlayAgain = {
                  pendingExtremeResult = null
                  val m = lastExtremeMode ?: extRes.mode
                  sim.startExtremeMode(m, lastExtremeMap)
                },
                onModeHub = {
                  pendingExtremeResult = null
                  menuRoute = MenuRoute.EXTREME_MODES
                  sim.returnToMenu()
                },
                onMainMenu = {
                  pendingExtremeResult = null
                  menuRoute = MenuRoute.HOME
                  sim.returnToMenu()
                },
              )
            } else {
              MatchResultsOverlay(
                report = matchReport,
                onBackToLobby = {
                  onlineViewModel.returnFromMatchToLobby()
                  sim.returnToMenu()
                },
                onExitToMenu = {
                  onlineViewModel.exitMatchToMenu()
                  menuRoute = MenuRoute.HOME
                  sim.returnToMenu()
                },
              )
            }
          }
        }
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
            launchParkourCourse(OfflineCatalog.parkourCourses.first().id, forceTutorial = true)
          },
          onMainMenu = {
            tutorialTracker.dismissComplete()
            syncTutorialState()
            sim.returnToMenu()
          },
        )
      }

      if (!showSplash && !glReady && glError == null) {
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
            launchFreePlayShooter(forceTutorial = true)
          },
          onReplayParkourTutorial = {
            updateSettings(settings.copy(welcomeShown = true))
            launchParkourCourse(OfflineCatalog.parkourCourses.first().id, forceTutorial = true)
          },
          onOpenAdvancedDiagnostics = {
            showSettings = false
            onlineViewModel.clearMessage()
            onlineViewModel.refreshConnectivity()
            onlineViewModel.loadUsageSnapshot()
            showDiagnosticsDialog = true
          },
          onResetSave = {
            progressionManager.resetAllProgress()
            soundEngine.playUiClick()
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
          wsBaseUrl = onlineViewModel.apiClient.currentWsBaseUrl(),
          socketState = socketState,
          wsPingMs = pingMs,
        )
      }
    }
  }
}
