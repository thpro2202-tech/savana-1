package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.game.i18n.AppLanguage
import com.example.game.model.GameMode
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.model.SettingsStore
import com.example.game.tutorial.ParkourTutorialStep
import com.example.game.tutorial.ShooterTutorialStep
import com.example.game.tutorial.TutorialHighlight
import com.example.game.tutorial.TutorialTracker
import com.example.ui.screens.HudOverlay
import com.example.ui.screens.ParkourHudOverlay
import com.example.ui.screens.TutorialPromptOverlay
import com.example.ui.screens.WelcomeIntroOverlay
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class TutorialTest {
  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun shooterTutorial_advancesThroughEveryRequiredActionAndCompletes() {
    val tracker = TutorialTracker()
    tracker.start(GameMode.SHOOTER)

    // Step 1: MOVE
    assertEquals(TutorialHighlight.JOYSTICK, tracker.currentStepInfo()?.highlight)
    assertNull(tracker.onJump()) // wrong action must NOT skip ahead
    repeat(4) { tracker.onMove(0f, 1f) }
    assertEquals(1, tracker.stepIndex)

    // Step 2: JUMP
    assertEquals(TutorialHighlight.JUMP, tracker.currentStepInfo()?.highlight)
    assertNull(tracker.onSlide())
    assertNull(tracker.onJump())
    assertEquals(2, tracker.stepIndex)

    // Step 3: SLIDE
    assertEquals(TutorialHighlight.SLIDE, tracker.currentStepInfo()?.highlight)
    assertNull(tracker.onSlide())
    assertEquals(3, tracker.stepIndex)

    // Step 4: SHOOT & ADS
    assertEquals(TutorialHighlight.SHOOT, tracker.currentStepInfo()?.highlight)
    assertTrue(tracker.currentStepInfo()?.showAdsGuideChips == true)
    assertNull(tracker.onShootReleased())
    assertEquals(4, tracker.stepIndex)

    // Step 5: RELOAD -> completes Shooter tutorial
    assertEquals(TutorialHighlight.RELOAD, tracker.currentStepInfo()?.highlight)
    val completed = tracker.onReload()
    assertEquals(GameMode.SHOOTER, completed)
    assertTrue(tracker.isCompletedModalVisible)
    assertEquals(GameMode.SHOOTER, tracker.completedMode)
  }

  @Test
  fun parkourTutorial_hasZeroWeaponStepsAndAdvancesCleanly() {
    val tracker = TutorialTracker()
    tracker.start(GameMode.PARKOUR)

    // Ensure zero weapon/shooting/reload highlights exist in Parkour tutorial
    for (step in ParkourTutorialStep.entries) {
      assertNotEquals(TutorialHighlight.SHOOT, step.highlight)
      assertNotEquals(TutorialHighlight.RELOAD, step.highlight)
      assertFalse(step.instruction.contains("pistol", ignoreCase = true))
      assertFalse(step.instruction.contains("shoot", ignoreCase = true))
      assertFalse(step.instruction.contains("reload", ignoreCase = true))
    }

    // MOVE -> JUMP -> SLIDE -> RAMP (elevation climb) -> CHECKPOINT -> FINISH (NEXT)
    repeat(4) { tracker.onMove(0f, 1f) }
    tracker.onJump()
    tracker.onSlide()
    assertEquals(3, tracker.stepIndex) // RAMP
    assertNull(tracker.onHudSnapshot(HudSnapshot(mode = GameMode.PARKOUR, playerY = 0.0f)))
    assertNull(tracker.onHudSnapshot(HudSnapshot(mode = GameMode.PARKOUR, playerY = 0.65f)))
    assertEquals(4, tracker.stepIndex) // CHECKPOINT
    assertNull(tracker.onHudSnapshot(HudSnapshot(mode = GameMode.PARKOUR, checkpointIndex = 1)))
    assertEquals(5, tracker.stepIndex) // FINISH
    assertEquals(GameMode.PARKOUR, tracker.next())
    assertTrue(tracker.isCompletedModalVisible)
  }

  @Test
  fun tutorialFlagsPersistSeparatelyInSettingsStore() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val store = SettingsStore(ctx)
    store.save(
      GameSettings(
        welcomeShown = true,
        shooterTutorialCompleted = true,
        parkourTutorialCompleted = false,
      )
    )
    val loaded = store.load()
    assertTrue(loaded.welcomeShown)
    assertTrue(loaded.shooterTutorialCompleted)
    assertFalse(loaded.parkourTutorialCompleted)
  }

  @Test
  fun welcomeScreen_displaysBothModesAndStartTutorialWorks() {
    var started = false
    var skipped = false
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        WelcomeIntroOverlay(
          onStartTutorial = { started = true },
          onSkip = { skipped = true },
        )
      }
    }
    composeRule.onNodeWithText("SAVANNA STRIKE").assertIsDisplayed()
    composeRule.onNodeWithText("01  SHOOTER").assertIsDisplayed()
    composeRule.onNodeWithText("02  PARKOUR").assertIsDisplayed()
    composeRule.onNodeWithTag("start_tutorial_button").performClick()
    assertTrue(started)
    assertFalse(skipped)
  }

  @Test
  fun shooterHud_withTutorialOverlay_allowsTouchOnShootAndButtons() {
    val tracker = TutorialTracker().also { it.start(GameMode.SHOOTER) }
    var step by mutableStateOf(tracker.currentStepInfo())
    repeat(4) { tracker.onMove(0f, 1f) } // advance to JUMP
    step = tracker.currentStepInfo()

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        Box(modifier = Modifier.fillMaxSize()) {
          HudOverlay(
            hud = HudSnapshot(mode = GameMode.SHOOTER),
            settings = GameSettings(),
            onMove = { _, _ -> },
            onLookDelta = { _, _ -> },
            onShootDown = {},
            onShootUp = {
              tracker.onShootReleased()
              step = tracker.currentStepInfo()
            },
            onShootCancel = {},
            onReload = {
              tracker.onReload()
              step = tracker.currentStepInfo()
            },
            onJump = {
              tracker.onJump()
              step = tracker.currentStepInfo()
            },
            onSlide = {
              tracker.onSlide()
              step = tracker.currentStepInfo()
            },
            onPause = {},
            tutorialHighlight = step?.highlight ?: TutorialHighlight.NONE,
          )
          step?.let {
            TutorialPromptOverlay(
              step = it,
              onSkip = {
                tracker.skip()
                step = tracker.currentStepInfo()
              },
              onNext = {
                tracker.next()
                step = tracker.currentStepInfo()
              },
            )
          }
        }
      }
    }

    composeRule.onNodeWithText(ShooterTutorialStep.JUMP.title).assertIsDisplayed()
    composeRule.onNodeWithTag("jump_button").performClick()
    composeRule.onNodeWithText(ShooterTutorialStep.SLIDE.title).assertIsDisplayed()
    composeRule.onNodeWithTag("slide_button").performClick()
    composeRule.onNodeWithText(ShooterTutorialStep.SHOOT_ADS.title).assertIsDisplayed()

    val shootCenter = composeRule.onNodeWithTag("shoot_button").fetchSemanticsNode().boundsInRoot.center
    composeRule.onRoot().performTouchInput {
      down(pointerId = 1, position = shootCenter)
      up(pointerId = 1)
    }
    composeRule.onNodeWithText(ShooterTutorialStep.RELOAD.title).assertIsDisplayed()
    composeRule.onNodeWithTag("reload_button").performClick()
    assertTrue(tracker.isCompletedModalVisible)
  }

  @Test
  fun parkourHud_withTutorialOverlay_allowsJumpAndSlideAndSkip() {
    val tracker = TutorialTracker().also { it.start(GameMode.PARKOUR) }
    repeat(4) { tracker.onMove(0f, 1f) } // advance to JUMP
    var step by mutableStateOf(tracker.currentStepInfo())

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        Box(modifier = Modifier.fillMaxSize()) {
          ParkourHudOverlay(
            hud = HudSnapshot(mode = GameMode.PARKOUR),
            settings = GameSettings(),
            onMove = { _, _ -> },
            onLookDelta = { _, _ -> },
            onJump = {
              tracker.onJump()
              step = tracker.currentStepInfo()
            },
            onSlide = {
              tracker.onSlide()
              step = tracker.currentStepInfo()
            },
            onRespawnCheckpoint = {},
            onPause = {},
            tutorialHighlight = step?.highlight ?: TutorialHighlight.NONE,
          )
          step?.let {
            TutorialPromptOverlay(
              step = it,
              onSkip = {
                tracker.skip()
                step = tracker.currentStepInfo()
              },
              onNext = {
                tracker.next()
                step = tracker.currentStepInfo()
              },
            )
          }
        }
      }
    }

    composeRule.onNodeWithTag("jump_button").performClick()
    composeRule.onNodeWithText(ParkourTutorialStep.SLIDE.title).assertIsDisplayed()
    composeRule.onNodeWithTag("tutorial_skip_button").performClick()
    assertFalse(tracker.isActive)
    assertNull(step)
  }
}
