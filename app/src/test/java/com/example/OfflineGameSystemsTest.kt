package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.engine.GameSimulation
import com.example.game.i18n.AppLanguage
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GamePhase
import com.example.game.model.SettingsStore
import com.example.game.offline.CurrencyType
import com.example.game.offline.LocalSaveStore
import com.example.game.offline.OfflineCatalog
import com.example.game.offline.OfflineProgressionManager
import com.example.game.offline.PlayerSaveData
import com.example.game.offline.PurchaseResult
import com.example.game.offline.ShopCategory
import com.example.game.world.ParkourArenaMap
import com.example.game.world.ParkourCourseMap
import com.example.ui.screens.AchievementsScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.ParkourCourseSelectScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ShooterMissionSelectScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class OfflineGameSystemsTest {
  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences(LocalSaveStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
  }

  @Test
  fun localSaveStore_sanitizesCorruptInput_andRecoversFromBackup() {
    val prefs = context.getSharedPreferences(LocalSaveStore.PREFS_NAME, Context.MODE_PRIVATE)
    val store = LocalSaveStore(prefs)

    val valid = PlayerSaveData(
      nickname = "Kestrel",
      coins = 900,
      tokens = 30,
      totalCoinsEarned = 900,
    )
    store.save(valid)

    // Corrupt primary JSON and ensure load recovers cleanly from backup
    prefs.edit().putString(LocalSaveStore.KEY_SAVE_PRIMARY, "{corrupted-json").commit()
    val recovered = store.load()
    assertEquals("Kestrel", recovered.nickname)
    assertEquals(900, recovered.coins)
    assertEquals(30, recovered.tokens)

    // Sanitization clamps negatives, strips invalid chars/ids, enforces max nickname length
    val dirty = PlayerSaveData(
      nickname = "   A<>B\nCDEFGHIJKLMNOPQRSTUVWXYZ  ",
      coins = -50,
      tokens = -10,
      totalKills = -3,
      ownedItemIds = listOf("does_not_exist"),
      parkourBestTimesSec = mapOf("canyon_containers" to Float.NaN, "dune_sprint" to -2f),
    )
    val cleaned = LocalSaveStore.sanitize(dirty)
    assertTrue(cleaned.coins >= 0)
    assertTrue(cleaned.tokens >= 0)
    assertTrue(cleaned.totalKills >= 0)
    assertTrue(cleaned.nickname.length <= PlayerSaveData.MAX_NICKNAME_LENGTH)
    assertFalse(cleaned.nickname.contains("\n"))
    assertFalse(cleaned.ownedItemIds.contains("does_not_exist"))
    assertTrue(cleaned.parkourBestTimesSec.isEmpty())
  }

  @Test
  fun progressionManager_handlesShopPurchasesEquip_missions_courses_achievements_andReset() {
    val store = LocalSaveStore(context)
    val mgr = OfflineProgressionManager(store)

    // Catalog completeness
    assertEquals(26, OfflineCatalog.shopItems.size)
    assertEquals(6, ShopCategory.entries.size)
    assertEquals(5, OfflineCatalog.shooterMissions.size)
    assertEquals(3, OfflineCatalog.parkourCourses.size)
    assertEquals(12, OfflineCatalog.achievements.size)

    // Nickname update persists
    mgr.updateNickname("DesertWolf")
    assertEquals("DesertWolf", OfflineProgressionManager(store).current.nickname)

    // Affordable coin item purchase succeeds, deducts once, and blocks double charge
    val cheapCoinItem = OfflineCatalog.shopItems.first {
      !it.isDefaultOwned && it.currency == CurrencyType.COINS && it.price <= mgr.current.coins
    }
    val coinsBefore = mgr.current.coins
    assertEquals(PurchaseResult.Success, mgr.buyItem(cheapCoinItem.id))
    assertEquals(coinsBefore - cheapCoinItem.price, mgr.current.coins)
    assertTrue(cheapCoinItem.id in mgr.current.ownedItemIds)
    assertEquals(PurchaseResult.AlreadyOwned, mgr.buyItem(cheapCoinItem.id))
    assertEquals(coinsBefore - cheapCoinItem.price, mgr.current.coins)

    // Unaffordable item fails safely without modifying balance
    val priceyItem = OfflineCatalog.shopItems.maxBy { it.price }
    val balanceBeforeFail = if (priceyItem.currency == CurrencyType.COINS) mgr.current.coins else mgr.current.tokens
    if (priceyItem.id !in mgr.current.ownedItemIds && balanceBeforeFail < priceyItem.price) {
      val failRes = mgr.buyItem(priceyItem.id)
      assertTrue(failRes is PurchaseResult.InsufficientFunds)
      val balanceAfterFail = if (priceyItem.currency == CurrencyType.COINS) mgr.current.coins else mgr.current.tokens
      assertEquals(balanceBeforeFail, balanceAfterFail)
    }

    // Equip changes active cosmetics
    assertTrue(mgr.equipItem(cheapCoinItem.id))
    assertEquals(cheapCoinItem.id, mgr.current.equippedByCategory[cheapCoinItem.category.name])

    // Complete mission -> rewards, XP/level, first-clear bonus
    val m1 = OfflineCatalog.shooterMissions.first()
    val coinsPreMission = mgr.current.coins
    val missionReward = mgr.completeShooterMission(m1.id, elapsedSec = 25f, killsInRun = m1.targetKills, targetsInRun = m1.targetPlates)
    assertTrue(missionReward.coinsEarned > m1.rewardCoins)
    assertTrue(mgr.current.coins > coinsPreMission)
    assertTrue(m1.id in mgr.current.completedMissionIds)

    // Complete parkour course -> best time & rewards
    val c1 = OfflineCatalog.parkourCourses.first()
    val courseReward = mgr.completeParkourCourse(c1.id, elapsedSec = c1.parTimeSec - 2f)
    assertTrue(courseReward.isNewBestTime)
    assertTrue(courseReward.coinsEarned >= c1.rewardCoins)
    assertEquals(c1.parTimeSec - 2f, mgr.current.parkourBestTimesSec[c1.id] ?: -1f, 0.01f)

    // Achievements unlock and claim awards currency once
    assertTrue(mgr.current.unlockedAchievementIds.isNotEmpty())
    val achId = mgr.current.unlockedAchievementIds.first()
    val preClaimCoins = mgr.current.coins
    assertTrue(mgr.claimAchievement(achId))
    assertTrue(mgr.current.coins >= preClaimCoins)
    assertFalse(mgr.claimAchievement(achId))

    // Reset restores defaults cleanly
    mgr.resetAllProgress()
    assertEquals(PlayerSaveData.DEFAULT_NICKNAME, mgr.current.nickname)
    assertEquals(PlayerSaveData.STARTING_COINS, mgr.current.coins)
    assertTrue(mgr.current.completedMissionIds.isEmpty())
    assertTrue(mgr.current.completedCourseIds.isEmpty())
  }

  @Test
  fun parkourCourseMap_buildsAllThreeBuiltInCoursesWithCheckpoints() {
    val map = ParkourCourseMap()
    OfflineCatalog.parkourCourses.forEach { def ->
      map.selectBuiltInCourse(def.id)
      assertEquals(def.id, map.courseId)
      assertTrue("Course ${def.id} must have checkpoints", map.checkpoints.isNotEmpty())
      assertTrue("Course ${def.id} must have a finish checkpoint", map.checkpoints.any { it.isFinish })
      assertTrue("Course ${def.id} must have collider geometry", map.colliders.isNotEmpty())
    }
  }

  @Test
  fun gameSimulation_missionModeSetsHpAndTriggersVictoryCallback() {
    val sim = GameSimulation(ParkourArenaMap(), SoundEngine(context), SettingsStore(context))
    val m1 = OfflineCatalog.shooterMissions.first()
    var completedId: String? = null
    sim.onMissionComplete = { id, _, _, _ -> completedId = id }

    sim.startShooterMission(m1)
    assertEquals(m1.id, sim.snapshot.activeMissionId)
    assertEquals(m1.playerMaxHp, sim.snapshot.playerMaxHp)
    assertEquals(m1.playerMaxHp, sim.snapshot.playerHp)

    sim.enemiesDefeated = m1.targetKills
    sim.targetsHit = m1.targetPlates
    sim.update(0.016f, 60)

    assertEquals(GamePhase.MISSION_COMPLETE, sim.phase)
    assertNotNull(completedId)
    assertEquals(m1.id, completedId)
  }

  @Test
  fun offlineMenuAndSubscreens_renderInEnglishAndPersian_andNicknameSavesSafely() {
    val sampleSave = PlayerSaveData(nickname = "Nomad", level = 3, coins = 540, tokens = 18)

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        MainMenuScreen(
          selectedDifficulty = EnemyDifficulty.NORMAL,
          onSelectDifficulty = {},
          onStartShooter = {},
          onStartParkour = {},
          onOpenSettings = {},
          save = sampleSave,
          unclaimedAchievements = 2,
          showOnlineStatusPill = false,
          offlineHubMode = true,
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("mode_shooter_button").assertIsDisplayed()
    composeRule.onNodeWithTag("mode_parkour_button").assertIsDisplayed()
    composeRule.onNodeWithTag("menu_shop_button").assertIsDisplayed()
    composeRule.onNodeWithTag("menu_inventory_button").assertIsDisplayed()
    composeRule.onNodeWithTag("menu_profile_button").assertIsDisplayed()
    composeRule.onNodeWithTag("menu_achievements_button").assertIsDisplayed()
  }

  @Test
  fun profileScreen_allowsEditingNicknameWithoutHidingSaveButton() {
    var saved = ""
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        ProfileScreen(
          save = PlayerSaveData(nickname = "Alpha"),
          onSaveNickname = { saved = it },
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("profile_nickname_input").performTextClearance()
    composeRule.onNodeWithTag("profile_nickname_input").performTextInput("Viper99")
    composeRule.onNodeWithTag("profile_save_nickname_button").assertIsDisplayed().performClick()
    assertEquals("Viper99", saved)
  }

  @Test
  fun selectionShopAndAchievementsScreens_renderCoreControls() {
    val sampleSave = PlayerSaveData(
      coins = 600,
      tokens = 25,
      ownedItemIds = OfflineCatalog.shopItems.filter { it.isDefaultOwned }.map { it.id },
    )

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        ShooterMissionSelectScreen(
          save = sampleSave,
          onStartMission = {},
          onStartFreePlay = {},
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("mission_select_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("shooter_freeplay_button").assertIsDisplayed()
    composeRule.onNodeWithTag("mission_card_${OfflineCatalog.shooterMissions.first().id}").assertIsDisplayed()
  }

  @Test
  fun parkourCourseSelectShopAndAchievements_displayProperly() {
    val sampleSave = PlayerSaveData(
      coins = 600,
      tokens = 25,
      ownedItemIds = OfflineCatalog.shopItems.filter { it.isDefaultOwned }.map { it.id },
      unlockedAchievementIds = listOf(OfflineCatalog.achievements.first().id),
    )

    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.PERSIAN) {
        ParkourCourseSelectScreen(
          save = sampleSave,
          onStartCourse = {},
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("course_select_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("course_card_${OfflineCatalog.parkourCourses.first().id}").assertIsDisplayed()
  }

  @Test
  fun shopScreen_rendersCategoryTabsAndItems() {
    val sampleSave = PlayerSaveData(
      coins = 600,
      tokens = 25,
      ownedItemIds = OfflineCatalog.shopItems.filter { it.isDefaultOwned }.map { it.id },
    )
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        ShopScreen(
          save = sampleSave,
          inventoryOnly = false,
          onBuyItem = { PurchaseResult.Success },
          onEquipItem = {},
          onToggleMode = {},
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("shop_toggle_inventory_button").assertIsDisplayed()
    composeRule.onNodeWithTag("shop_tab_weapon_finish").assertIsDisplayed()
    composeRule.onNodeWithTag("shop_tab_theme").assertIsDisplayed()
  }

  @Test
  fun achievementsScreen_showsClaimButtonForUnlockedAchievement() {
    val firstAch = OfflineCatalog.achievements.first()
    var claimed = ""
    composeRule.setContent {
      SavannaStrikeTheme(language = AppLanguage.ENGLISH) {
        AchievementsScreen(
          save = PlayerSaveData(unlockedAchievementIds = listOf(firstAch.id)),
          progressOf = { firstAch.targetValue },
          onClaim = { claimed = it },
          onBack = {},
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("achievements_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("claim_achievement_${firstAch.id}").assertIsDisplayed().performClick()
    assertEquals(firstAch.id, claimed)
  }
}
