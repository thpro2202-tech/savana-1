package com.example.game.offline

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fully offline player progression, wallet, shop, inventory, mission/course record,
 * and achievement manager backed by [LocalSaveStore].
 */
class OfflineProgressionManager(private val store: LocalSaveStore) {
  private val _state = MutableStateFlow(store.load())
  val state: StateFlow<PlayerSaveData> = _state.asStateFlow()

  private val _cosmetics = MutableStateFlow(computeCosmetics(_state.value))
  val cosmetics: StateFlow<ActiveCosmetics> = _cosmetics.asStateFlow()

  val current: PlayerSaveData get() = _state.value
  val activeCosmetics: ActiveCosmetics get() = _cosmetics.value

  private fun commit(next: PlayerSaveData) {
    val sanitized = LocalSaveStore.sanitize(next)
    store.save(sanitized)
    _state.value = sanitized
    _cosmetics.value = computeCosmetics(sanitized)
  }

  fun updateNickname(rawNickname: String) {
    val clean = LocalSaveStore.sanitizeNickname(rawNickname)
    if (clean == _state.value.nickname) return
    commit(_state.value.copy(nickname = clean))
  }

  fun buyItem(itemId: String): PurchaseResult {
    val item = OfflineCatalog.findItem(itemId) ?: return PurchaseResult.NotFound
    val s = _state.value
    if (item.id in s.ownedItemIds) return PurchaseResult.AlreadyOwned

    val next = when (item.currency) {
      CurrencyType.COINS -> {
        if (s.coins < item.price) {
          return PurchaseResult.InsufficientFunds(CurrencyType.COINS, item.price - s.coins)
        }
        s.copy(
          coins = s.coins - item.price,
          ownedItemIds = (s.ownedItemIds + item.id).distinct(),
          equippedByCategory = s.equippedByCategory + (item.category.name to item.id),
        )
      }
      CurrencyType.TOKENS -> {
        if (s.tokens < item.price) {
          return PurchaseResult.InsufficientFunds(CurrencyType.TOKENS, item.price - s.tokens)
        }
        s.copy(
          tokens = s.tokens - item.price,
          ownedItemIds = (s.ownedItemIds + item.id).distinct(),
          equippedByCategory = s.equippedByCategory + (item.category.name to item.id),
        )
      }
    }

    val withAch = unlockEligibleAchievements(next).first
    commit(withAch)
    return PurchaseResult.Success
  }

  fun equipItem(itemId: String): Boolean {
    val item = OfflineCatalog.findItem(itemId) ?: return false
    val s = _state.value
    if (item.id !in s.ownedItemIds) return false
    if (s.equippedByCategory[item.category.name] == item.id) return true
    commit(s.copy(equippedByCategory = s.equippedByCategory + (item.category.name to item.id)))
    return true
  }

  fun recordCombatStat(killAdded: Boolean, headshot: Boolean, targetHit: Boolean) {
    val s = _state.value
    val next = s.copy(
      totalKills = s.totalKills + if (killAdded) 1 else 0,
      totalHeadshots = s.totalHeadshots + if (headshot) 1 else 0,
      totalTargetsHit = s.totalTargetsHit + if (targetHit) 1 else 0,
    )
    val withAch = unlockEligibleAchievements(next).first
    commit(withAch)
  }

  fun completeShooterMission(
    missionId: String,
    elapsedSec: Float,
    killsInRun: Int,
    targetsInRun: Int,
  ): RewardSummary {
    val mission = OfflineCatalog.findMission(missionId) ?: OfflineCatalog.shooterMissions.first()
    val s = _state.value
    val firstClear = mission.id !in s.completedMissionIds
    val timeBonus = elapsedSec > 0f && elapsedSec <= mission.timeBonusSec
    val bonusCoins = (if (firstClear) mission.rewardCoins / 2 else 0) + (if (timeBonus) 60 else 0)
    val coinsEarned = mission.rewardCoins + bonusCoins
    val tokensEarned = mission.rewardTokens + (if (firstClear) 2 else 0)
    val xpEarned = mission.rewardXp + (if (firstClear) 60 else 0)

    val prevBest = s.missionBestTimesSec[mission.id] ?: 0f
    val isNewBest = elapsedSec > 0f && (prevBest <= 0f || elapsedSec < prevBest)
    val nextBestTimes = if (isNewBest) {
      s.missionBestTimesSec + (mission.id to elapsedSec)
    } else {
      s.missionBestTimesSec
    }

    val (nextLvl, nextXp, leveledUp) = applyXp(s.level, s.xp, xpEarned)
    val updated = s.copy(
      level = nextLvl,
      xp = nextXp,
      coins = s.coins + coinsEarned,
      tokens = s.tokens + tokensEarned,
      totalCoinsEarned = s.totalCoinsEarned + coinsEarned,
      totalRunsCompleted = s.totalRunsCompleted + 1,
      completedMissionIds = (s.completedMissionIds + mission.id).distinct(),
      missionBestTimesSec = nextBestTimes,
    )
    val (withAch, newlyUnlocked) = unlockEligibleAchievements(updated)
    commit(withAch)

    return RewardSummary(
      titleEn = mission.nameEn,
      titleFa = mission.nameFa,
      coinsEarned = coinsEarned,
      tokensEarned = tokensEarned,
      xpEarned = xpEarned,
      leveledUp = leveledUp,
      newLevel = nextLvl,
      newAchievementsCount = newlyUnlocked,
      isNewBestTime = isNewBest,
      completionTimeSec = elapsedSec,
    )
  }

  fun completeParkourCourse(courseId: String, elapsedSec: Float): RewardSummary {
    val course = OfflineCatalog.findCourse(courseId) ?: OfflineCatalog.parkourCourses.first()
    val s = _state.value
    val firstClear = course.id !in s.completedCourseIds
    val beatPar = elapsedSec > 0f && elapsedSec <= course.parTimeSec
    val coinsEarned = course.rewardCoins + (if (firstClear) 80 else 0) + (if (beatPar) 60 else 0)
    val tokensEarned = course.rewardTokens + (if (beatPar) 2 else 0)
    val xpEarned = course.rewardXp + (if (firstClear) 50 else 0)

    val prevBest = s.parkourBestTimesSec[course.id] ?: 0f
    val isNewBest = elapsedSec > 0f && (prevBest <= 0f || elapsedSec < prevBest)
    val nextBestTimes = if (isNewBest) {
      s.parkourBestTimesSec + (course.id to elapsedSec)
    } else {
      s.parkourBestTimesSec
    }

    val (nextLvl, nextXp, leveledUp) = applyXp(s.level, s.xp, xpEarned)
    val updated = s.copy(
      level = nextLvl,
      xp = nextXp,
      coins = s.coins + coinsEarned,
      tokens = s.tokens + tokensEarned,
      totalCoinsEarned = s.totalCoinsEarned + coinsEarned,
      totalRunsCompleted = s.totalRunsCompleted + 1,
      completedCourseIds = (s.completedCourseIds + course.id).distinct(),
      parkourBestTimesSec = nextBestTimes,
    )
    val (withAch, newlyUnlocked) = unlockEligibleAchievements(updated)
    commit(withAch)

    return RewardSummary(
      titleEn = course.nameEn,
      titleFa = course.nameFa,
      coinsEarned = coinsEarned,
      tokensEarned = tokensEarned,
      xpEarned = xpEarned,
      leveledUp = leveledUp,
      newLevel = nextLvl,
      newAchievementsCount = newlyUnlocked,
      isNewBestTime = isNewBest,
      completionTimeSec = elapsedSec,
    )
  }

  fun recordExtremeMatchResult(raw: com.example.game.modes.ExtremeMatchResult): com.example.game.modes.ExtremeMatchResult {
    val s = _state.value
    val medalMult = when (raw.medal) {
      com.example.game.modes.MatchMedal.GOLD -> 1.35f
      com.example.game.modes.MatchMedal.SILVER -> 1.15f
      com.example.game.modes.MatchMedal.BRONZE -> 1.0f
      com.example.game.modes.MatchMedal.NONE -> 0.5f
    }
    val coinsEarned = (raw.coinsEarned * medalMult).toInt().coerceAtLeast(25)
    val tokensEarned = if (raw.victory) raw.tokensEarned else (raw.tokensEarned / 3).coerceAtLeast(1)
    val xpEarned = (raw.xpEarned * (if (raw.victory) 1.0f else 0.55f)).toInt().coerceAtLeast(20)

    val (nextLvl, nextXp, leveledUp) = applyXp(s.level, s.xp, xpEarned)
    val updated = s.copy(
      level = nextLvl,
      xp = nextXp,
      coins = s.coins + coinsEarned,
      tokens = s.tokens + tokensEarned,
      totalCoinsEarned = s.totalCoinsEarned + coinsEarned,
      totalRunsCompleted = s.totalRunsCompleted + 1,
    )
    val (withAch, _) = unlockEligibleAchievements(updated)
    commit(withAch)
    return raw.copy(
      coinsEarned = coinsEarned,
      tokensEarned = tokensEarned,
      xpEarned = xpEarned,
      leveledUp = leveledUp,
      newLevel = nextLvl,
    )
  }

  fun claimAchievement(achievementId: String): Boolean {
    val ach = OfflineCatalog.achievements.firstOrNull { it.id == achievementId } ?: return false
    val s = _state.value
    if (achievementId !in s.unlockedAchievementIds || achievementId in s.claimedAchievementIds) {
      return false
    }
    val (nextLvl, nextXp, _) = applyXp(s.level, s.xp, ach.rewardXp)
    val updated = s.copy(
      level = nextLvl,
      xp = nextXp,
      coins = s.coins + ach.rewardCoins,
      tokens = s.tokens + ach.rewardTokens,
      totalCoinsEarned = s.totalCoinsEarned + ach.rewardCoins,
      claimedAchievementIds = (s.claimedAchievementIds + achievementId).distinct(),
    )
    val withMoreAch = unlockEligibleAchievements(updated).first
    commit(withMoreAch)
    return true
  }

  fun achievementProgress(def: AchievementDef, data: PlayerSaveData = _state.value): Int = when (def.metric) {
    AchievementMetric.TOTAL_KILLS -> data.totalKills
    AchievementMetric.TOTAL_HEADSHOTS -> data.totalHeadshots
    AchievementMetric.TOTAL_TARGETS -> data.totalTargetsHit
    AchievementMetric.MISSIONS_COMPLETED -> data.completedMissionIds.size
    AchievementMetric.COURSES_COMPLETED -> data.completedCourseIds.size
    AchievementMetric.ITEMS_OWNED -> data.ownedItemIds.size
    AchievementMetric.PLAYER_LEVEL -> data.level
    AchievementMetric.COINS_EARNED -> data.totalCoinsEarned
  }

  fun unclaimedAchievementsCount(data: PlayerSaveData = _state.value): Int =
    data.unlockedAchievementIds.count { it !in data.claimedAchievementIds }

  fun resetAllProgress() {
    val fresh = store.reset()
    _state.value = fresh
    _cosmetics.value = computeCosmetics(fresh)
  }

  private fun applyXp(currentLevel: Int, currentXp: Int, addedXp: Int): Triple<Int, Int, Boolean> {
    var lvl = currentLevel.coerceAtLeast(1)
    var xp = currentXp.coerceAtLeast(0) + addedXp.coerceAtLeast(0)
    var leveledUp = false
    while (xp >= OfflineCatalog.xpRequiredForLevel(lvl) && lvl < 999) {
      xp -= OfflineCatalog.xpRequiredForLevel(lvl)
      lvl++
      leveledUp = true
    }
    return Triple(lvl, xp, leveledUp)
  }

  private fun unlockEligibleAchievements(data: PlayerSaveData): Pair<PlayerSaveData, Int> {
    val unlocked = data.unlockedAchievementIds.toMutableSet()
    var newly = 0
    for (ach in OfflineCatalog.achievements) {
      if (ach.id in unlocked) continue
      if (achievementProgress(ach, data) >= ach.targetValue) {
        unlocked.add(ach.id)
        newly++
      }
    }
    return data.copy(unlockedAchievementIds = unlocked.toList()) to newly
  }

  companion object {
    fun computeCosmetics(data: PlayerSaveData): ActiveCosmetics {
      val weapon = OfflineCatalog.findItem(data.equippedByCategory[ShopCategory.WEAPON_FINISH.name])
      val skin = OfflineCatalog.findItem(data.equippedByCategory[ShopCategory.SKIN.name])
      val outfit = OfflineCatalog.findItem(data.equippedByCategory[ShopCategory.OUTFIT.name])
      val accessory = OfflineCatalog.findItem(data.equippedByCategory[ShopCategory.ACCESSORY.name])
      val vfx = OfflineCatalog.findItem(data.equippedByCategory[ShopCategory.VFX.name])
      val theme = OfflineCatalog.findItem(data.equippedByCategory[ShopCategory.THEME.name])

      return ActiveCosmetics(
        weaponTint = weapon?.primaryRgb ?: Triple(1f, 1f, 1f),
        weaponSpecBoost = weapon?.specBoost ?: 0f,
        skinTint = skin?.primaryRgb ?: Triple(0.88f, 0.72f, 0.48f),
        outfitTint = outfit?.primaryRgb ?: Triple(0.48f, 0.46f, 0.34f),
        accessoryTint = accessory?.primaryRgb ?: Triple(0.95f, 0.62f, 0.22f),
        vfxColor = vfx?.primaryRgb ?: Triple(1.0f, 0.76f, 0.30f),
        themeId = theme?.id ?: "theme_savanna_amber",
        themeAccentRgb = theme?.primaryRgb ?: Triple(0.95f, 0.61f, 0.22f),
        themeSecondaryRgb = theme?.secondaryRgb ?: Triple(0.56f, 0.68f, 0.38f),
      )
    }
  }
}
