package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.EnglishStrings
import com.example.game.i18n.PersianStrings
import com.example.game.i18n.formatCourseTime
import com.example.game.i18n.formatPercent
import com.example.game.i18n.localizeDigits
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameMode
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.game.model.HudSnapshot
import com.example.game.model.SettingsStore
import com.example.game.tutorial.ParkourTutorialStep
import com.example.game.tutorial.ShooterTutorialStep
import com.example.game.tutorial.TutorialTracker
import com.example.ui.screens.CourseCompleteOverlay
import com.example.ui.screens.DefeatedOverlay
import com.example.ui.screens.ErrorOverlay
import com.example.ui.screens.HudOverlay
import com.example.ui.screens.LoadingOverlay
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.ParkourHudOverlay
import com.example.ui.screens.PauseOverlay
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.TutorialCompleteOverlay
import com.example.ui.screens.TutorialPromptOverlay
import com.example.ui.screens.WelcomeIntroOverlay
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class LocalizationTest {
  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun defaultLanguage_isPersianOnFirstInstall_andPersistsAcrossRestarts() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    ctx.getSharedPreferences("pistol_parkour_prefs", Context.MODE_PRIVATE).edit().clear().commit()

    val defaults = GameSettings()
    assertEquals(AppLanguage.PERSIAN, defaults.language)

    val store = SettingsStore(ctx)
    assertEquals(AppLanguage.PERSIAN, store.load().language)

    store.save(defaults.copy(language = AppLanguage.ENGLISH))
    assertEquals(AppLanguage.ENGLISH, SettingsStore(ctx).load().language)

    store.save(defaults.copy(language = AppLanguage.PERSIAN))
    assertEquals(AppLanguage.PERSIAN, SettingsStore(ctx).load().language)
  }

  @Test
  fun persianNumerals_andFormatting_workCleanly() {
    assertEquals("۰۱:۲۳.۴۵", formatCourseTime(83.45f, AppLanguage.PERSIAN))
    assertEquals("01:23.45", formatCourseTime(83.45f, AppLanguage.ENGLISH))
    assertEquals("۸۵%", formatPercent(0.85f, AppLanguage.PERSIAN))
    assertEquals("۱۵ / ۹۰", localizeDigits("15 / 90", AppLanguage.PERSIAN))
    assertEquals("تپانچه P9X اپتیک", PersianStrings.weaponDisplayName)
  }

  @Test
  fun persianTranslations_coverAllStepsSectionsHintsAndLabels() {
    for (diff in EnemyDifficulty.entries) {
      assertTrue(PersianStrings.difficultyLabel(diff).isNotBlank())
      assertTrue(EnglishStrings.difficultyLabel(diff).isNotBlank())
    }
    for (preset in GraphicsPreset.entries) {
      assertTrue(PersianStrings.presetLabel(preset).isNotBlank())
      assertTrue(EnglishStrings.presetLabel(preset).isNotBlank())
    }
    for (step in ShooterTutorialStep.entries) {
      val fa = PersianStrings.shooterStep(step)
      assertTrue(fa.title.isNotBlank() && fa.instruction.isNotBlank() && fa.actionHint.isNotBlank())
    }
    for (step in ParkourTutorialStep.entries) {
      val fa = PersianStrings.parkourStep(step)
      assertTrue(fa.title.isNotBlank() && fa.instruction.isNotBlank() && fa.actionHint.isNotBlank())
    }
    assertEquals("حذف با اصابت به سر", PersianStrings.localizeStatusHint("HEADSHOT KO"))
    assertEquals("دشمن حذف شد", PersianStrings.localizeStatusHint("ELIMINATED"))
    assertEquals("ایستگاه ۲ // متوسط", PersianStrings.localizeStatusHint("CP 2 // INTERMEDIATE"))
    assertEquals("خط پایان // پایان مسیر", PersianStrings.localizeStatusHint("FINISH // COMPLETE"))
    assertEquals("پیشرفته", PersianStrings.localizeCourseSection("ADVANCED"))
  }

  @Test
  fun mainMenu_andWelcome_renderInPersianRtlByDefault() {
    var welcomeDir: LayoutDirection? = null
    composeRule.setContent {
      SavannaStrikeTheme {
        WelcomeIntroOverlay(
          onStartTutorial = {},
          onSkip = {},
        )
        welcomeDir = LocalLayoutDirection.current
      }
    }
    // Theme defaults to PERSIAN; WelcomeIntroOverlay uses RTL inside
    assertEquals(LayoutDirection.Ltr, welcomeDir)
    composeRule.onNodeWithText(PersianStrings.gameTitleFull).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.startTutorial).assertIsDisplayed()
    composeRule.onNodeWithText("۰۱  ${PersianStrings.shooterTitle}").assertIsDisplayed()
    composeRule.onNodeWithText("۰۲  ${PersianStrings.parkourTitle}").assertIsDisplayed()
  }

  @Test
  fun mainMenu_shooterDifficultyFlow_displaysPersianLabels() {
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MainMenuScreen(
          selectedDifficulty = EnemyDifficulty.NORMAL,
          onSelectDifficulty = {},
          onStartShooter = {},
          onStartParkour = {},
          onOpenSettings = {},
        )
      }
    }
    composeRule.onNodeWithText(PersianStrings.gameTitleFirstWord).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.gameTitleSecondWord).assertIsDisplayed()
    composeRule.onNodeWithTag("mode_shooter_button").performClick()
    composeRule.onNodeWithText(PersianStrings.difficultyHeading).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.difficultyEasy).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.difficultyNormal).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.difficultyHard).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.play).assertIsDisplayed()
  }

  @Test
  fun settingsDialog_switchesBetweenPersianAndEnglishImmediately() {
    var currentSettings by mutableStateOf(GameSettings(language = AppLanguage.PERSIAN))
    composeRule.setContent {
      SavannaStrikeTheme(language = currentSettings.language) {
        SettingsDialog(
          settings = currentSettings,
          onChange = { currentSettings = it },
          onClose = {},
        )
      }
    }
    composeRule.onNodeWithText(PersianStrings.settings).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.languageLabel).assertIsDisplayed()

    composeRule.onNodeWithTag("language_en").performClick()
    assertEquals(AppLanguage.ENGLISH, currentSettings.language)
    composeRule.onNodeWithText(EnglishStrings.settings).assertIsDisplayed()
    composeRule.onNodeWithText(EnglishStrings.languageLabel).assertIsDisplayed()

    composeRule.onNodeWithTag("language_fa").performClick()
    assertEquals(AppLanguage.PERSIAN, currentSettings.language)
    composeRule.onNodeWithText(PersianStrings.settings).assertIsDisplayed()
  }

  @Test
  fun shooterAndParkourHuds_renderPersianLabelsWithoutBreakingLtrControlPlacement() {
    var hudDir: LayoutDirection? = null
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        HudOverlay(
          hud = HudSnapshot(
            mode = GameMode.SHOOTER,
            magAmmo = 12,
            reserveAmmo = 75,
            enemiesDefeated = 3,
            isTargeted = true,
            statusHint = "HEADSHOT KO",
          ),
          settings = GameSettings(language = AppLanguage.PERSIAN),
          onMove = { _, _ -> },
          onLookDelta = { _, _ -> },
          onShootDown = {},
          onShootUp = {},
          onShootCancel = {},
          onReload = {},
          onJump = {},
          onSlide = {},
          onPause = {},
        )
        hudDir = LocalLayoutDirection.current
      }
    }
    assertEquals(LayoutDirection.Ltr, hudDir)
    composeRule.onNodeWithText(PersianStrings.oneShotBadge).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.targetedBadge).assertIsDisplayed()
    composeRule.onNodeWithText("حذف با اصابت به سر").assertIsDisplayed()
    composeRule.onNodeWithText("۱۲").assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.btnShootFire).assertIsDisplayed()

    // Ensure joystick stays on the left side and shoot button stays on the right side
    val joyBounds = composeRule.onNodeWithTag("virtual_joystick").fetchSemanticsNode().boundsInRoot
    val shootBounds = composeRule.onNodeWithTag("shoot_button").fetchSemanticsNode().boundsInRoot
    assertTrue(joyBounds.center.x < shootBounds.center.x)
    assertFalse(joyBounds.overlaps(shootBounds))
  }

  @Test
  fun allOverlaysAndParkourHud_renderCleanlyInPersian() {
    val tracker = TutorialTracker().also { it.start(GameMode.SHOOTER) }
    val step = tracker.currentStepInfo()!!

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        ParkourHudOverlay(
          hud = HudSnapshot(
            mode = GameMode.PARKOUR,
            checkpointIndex = 2,
            checkpointTotal = 4,
            courseSection = "INTERMEDIATE",
            courseTimeSec = 14.25f,
            courseTimerStarted = true,
            statusHint = "CP 2 // INTERMEDIATE",
          ),
          settings = GameSettings(language = AppLanguage.PERSIAN),
          onMove = { _, _ -> },
          onLookDelta = { _, _ -> },
          onJump = {},
          onSlide = {},
          onRespawnCheckpoint = {},
          onPause = {},
        )
        PauseOverlay(onResume = {}, onRestart = {}, onOpenSettings = {}, onMainMenu = {})
        DefeatedOverlay(
          selectedDifficulty = EnemyDifficulty.HARD,
          enemiesDefeated = 5,
          respawnRemainingSec = 1.4f,
          respawnDurationSec = 2.0f,
        )
        CourseCompleteOverlay(
          courseTimeSec = 32.10f,
          bestTimeSec = 32.10f,
          isNewBest = true,
          onPlayAgain = {},
          onMainMenu = {},
        )
        TutorialPromptOverlay(step = step, onSkip = {}, onNext = {})
        TutorialCompleteOverlay(
          completedMode = GameMode.SHOOTER,
          showTryParkourTutorial = true,
          onPlayMode = {},
          onTryOtherTutorial = {},
          onMainMenu = {},
        )
        LoadingOverlay()
        ErrorOverlay(errorDetail = "GL_ERR", onRetry = {})
      }
    }

    composeRule.onNodeWithText(PersianStrings.paused).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.eliminatedBanner).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.courseClear).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.tutorialCompleteTitle).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.loadingTitle).assertIsDisplayed()
    composeRule.onNodeWithText(PersianStrings.errorTitle).assertIsDisplayed()
  }
}
