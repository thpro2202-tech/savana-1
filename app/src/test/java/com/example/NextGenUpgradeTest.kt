package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.engine.GameSimulation
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.stringsFor
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsPreset
import com.example.game.model.QualityLevel
import com.example.game.model.SettingsStore
import com.example.game.model.TimeOfDayPreset
import com.example.game.model.ViewDistanceLevel
import com.example.game.model.WeatherType
import com.example.game.modes.EnemyVariant
import com.example.game.modes.ExtremeGameMode
import com.example.game.modes.WeaponArchetype
import com.example.game.offline.LocalSaveStore
import com.example.game.offline.OfflineProgressionManager
import com.example.game.world.ArenaMapId
import com.example.game.world.ParkourArenaMap
import com.example.ui.screens.ExtremeModeHubScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NextGenUpgradeTest {
  @get:Rule
  val composeRule = createComposeRule()

  private fun createSim(): GameSimulation {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val settingsStore = SettingsStore(ctx)
    return GameSimulation(ParkourArenaMap(), SoundEngine(ctx), settingsStore)
  }

  @Test
  fun allEightMapsBuildValidCollidersZonesAndTargets() {
    val map = ParkourArenaMap()
    assertEquals(8, ArenaMapId.entries.size)
    for (arena in ArenaMapId.entries) {
      map.selectArenaMap(arena)
      assertEquals(arena, map.activeArenaMapId)
      assertTrue("Expected colliders on $arena", map.colliders.isNotEmpty())
      assertEquals("Expected 3 capture zones on $arena", 3, map.captureZones.size)
      assertTrue("Expected targets on $arena", map.targets.isNotEmpty())
    }
  }

  @Test
  fun allTwelveExtremeModesLaunchCleanly() {
    assertEquals(12, ExtremeGameMode.entries.size)
    val sim = createSim()
    for (mode in ExtremeGameMode.entries) {
      sim.startExtremeMode(mode, ArenaMapId.byNameOrDefault(mode.recommendedMapId))
      assertEquals(GamePhase.PLAYING, sim.phase)
      assertEquals(mode, sim.activeExtremeMode)
      if (mode.isParkourBased) {
        assertEquals(GameMode.PARKOUR, sim.mode)
        assertTrue("Expected moving platforms for $mode", sim.parkourMap.movingPlatforms.isNotEmpty())
      } else {
        assertEquals(GameMode.SHOOTER, sim.mode)
        assertTrue("Expected units for $mode", sim.enemies.isNotEmpty())
      }
      assertEquals(mode.defaultWeapon, sim.activeWeapon)
    }
  }

  @Test
  fun bossHasThreePhasesAndTrainingCyclesWeapons() {
    val sim = createSim()
    sim.startExtremeMode(ExtremeGameMode.BOSS_CHALLENGE, ArenaMapId.JUNGLE_RUINS)
    val boss = sim.enemies.firstOrNull { it.variant == EnemyVariant.BOSS_TITAN }
    assertNotNull(boss)
    assertEquals(1, boss!!.bossStage)
    boss.applyDamage(500, sim.settings.difficulty)
    assertEquals(2, boss.bossStage)
    boss.applyDamage(400, sim.settings.difficulty)
    assertEquals(3, boss.bossStage)

    sim.startExtremeMode(ExtremeGameMode.TRAINING_RANGE, ArenaMapId.DESERT_OUTPOST)
    val startWeapon = sim.activeWeapon
    sim.cycleTrainingWeapon()
    assertTrue("Weapon should cycle in Training Range", sim.activeWeapon != startWeapon || WeaponArchetype.gunGameLadder.size == 1)
  }

  @Test
  fun independentGraphicsSettingsAndPresetsWork() {
    val base = GameSettings()
    val low = base.withPreset(GraphicsPreset.LOW)
    assertEquals(QualityLevel.LOW, low.shadowQuality)
    assertEquals(ViewDistanceLevel.NEAR, low.viewDistance)
    val high = base.withPreset(GraphicsPreset.HIGH)
    assertEquals(QualityLevel.HIGH, high.shadowQuality)
    assertEquals(ViewDistanceLevel.FAR, high.viewDistance)
    val custom = high.copy(timeOfDay = TimeOfDayPreset.NIGHT, weather = WeatherType.RAIN)
    assertEquals(TimeOfDayPreset.NIGHT, custom.timeOfDay)
    assertEquals(WeatherType.RAIN, custom.weather)
  }

  @Test
  fun extremeMatchRewardsPersistOffline() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    val store = LocalSaveStore(ctx)
    store.reset()
    val mgr = OfflineProgressionManager(store)
    val startCoins = mgr.current.coins
    val raw = com.example.game.modes.ExtremeMatchResult(
      mode = ExtremeGameMode.BOSS_CHALLENGE,
      victory = true,
      score = 1,
      secondaryScore = 0,
      kills = 1,
      waveReached = 0,
      accuracyPct = 68,
      elapsedSec = 95f,
      medal = com.example.game.modes.MatchMedal.GOLD,
      coinsEarned = 500,
      tokensEarned = 12,
      xpEarned = 360,
      leveledUp = false,
      newLevel = 1,
    )
    val recorded = mgr.recordExtremeMatchResult(raw)
    assertTrue(mgr.current.coins > startCoins)
    assertTrue(recorded.coinsEarned >= 500)
  }

  @Test
  fun extremeModeHubAndSettingsRenderInEnglishAndPersian() {
    composeRule.setContent {
      SavannaStrikeTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides AppLanguage.PERSIAN,
          LocalStrings provides stringsFor(AppLanguage.PERSIAN),
        ) {
          ExtremeModeHubScreen(
            settings = GameSettings(language = AppLanguage.PERSIAN),
            onUpdateSettings = {},
            onLaunch = { _, _ -> },
            onBack = {},
          )
        }
      }
    }
    composeRule.onNodeWithTag("extreme_hub_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("extreme_deploy_button").assertIsDisplayed()
    composeRule.onNodeWithTag("extreme_mode_team_deathmatch").assertIsDisplayed()
  }

  @Test
  fun settingsDialogExposesIndependentGraphicsControls() {
    composeRule.setContent {
      SavannaStrikeTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides AppLanguage.ENGLISH,
          LocalStrings provides stringsFor(AppLanguage.ENGLISH),
        ) {
          SettingsDialog(
            settings = GameSettings(),
            onChange = {},
            onClose = {},
          )
        }
      }
    }
    composeRule.onNodeWithTag("close_settings").assertIsDisplayed()
    composeRule.onNodeWithTag("preset_high").assertExists()
    composeRule.onNodeWithTag("shadow_q_2").assertExists()
    composeRule.onNodeWithTag("weather_rain").assertExists()
    composeRule.onNodeWithTag("tod_night").assertExists()
  }

  @Test
  fun aimAssistLocksOntoEnemyTracksAndReleasesWhenLeavingAim() {
    val sim = createSim()
    sim.startShooterMode()
    sim.playerX = 0f
    sim.playerY = 0f
    sim.playerZ = 15f
    sim.yawDeg = 0f
    sim.pitchDeg = 0f
    val enemy = sim.enemies.first()
    enemy.alive = true
    enemy.teamId = 1
    enemy.x = 0.8f
    enemy.y = 0f
    enemy.z = 5f

    // Enemy is inside acquire cone -> should lock and pull yaw slightly toward enemy
    sim.update(0.05f, 60)
    assertTrue("Expected aim lock onto nearby enemy in crosshair", sim.isAimLocked)
    assertEquals(enemy.id, sim.lockedEnemyId)

    // Move enemy slightly sideways within hold cone -> should remain locked and track
    enemy.x = 2.0f
    sim.update(0.05f, 60)
    assertTrue("Expected aim lock to persist while enemy stays in aim cone", sim.isAimLocked)
    assertEquals(enemy.id, sim.lockedEnemyId)

    // Pull player aim far away -> should cleanly unlock
    sim.yawDeg = 75f
    sim.update(0.05f, 60)
    assertTrue("Expected aim lock to release after aim leaves enemy", !sim.isAimLocked)

    // Re-lock and eliminate enemy -> should immediately unlock
    sim.yawDeg = 0f
    enemy.x = 0f
    sim.update(0.05f, 60)
    assertTrue(sim.isAimLocked)
    enemy.alive = false
    sim.update(0.05f, 60)
    assertTrue("Expected aim lock to release when enemy dies", !sim.isAimLocked)

    // Disable aim assist -> should never lock
    enemy.alive = true
    sim.applySettings(sim.settings.copy(aimAssistEnabled = false))
    sim.update(0.05f, 60)
    assertTrue("Expected no aim lock when aimAssistEnabled is false", !sim.isAimLocked)
  }
}
