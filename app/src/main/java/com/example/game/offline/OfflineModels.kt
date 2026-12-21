package com.example.game.offline

import com.example.game.i18n.AppLanguage
import com.example.game.model.EnemyDifficulty
import com.squareup.moshi.JsonClass

enum class CurrencyType {
  COINS,
  TOKENS,
}

enum class ShopCategory(
  val titleEn: String,
  val titleFa: String,
) {
  WEAPON_FINISH("WEAPONS", "سلاح"),
  SKIN("SKINS", "پوسته"),
  OUTFIT("OUTFITS", "لباس"),
  ACCESSORY("GEAR", "تجهیزات"),
  VFX("EFFECTS", "جلوه‌ها"),
  THEME("THEMES", "تم منو");

  fun label(lang: AppLanguage): String =
    if (lang == AppLanguage.PERSIAN) titleFa else titleEn
}

data class ShopItem(
  val id: String,
  val category: ShopCategory,
  val nameEn: String,
  val nameFa: String,
  val descEn: String,
  val descFa: String,
  val price: Int,
  val currency: CurrencyType,
  val primaryRgb: Triple<Float, Float, Float>,
  val secondaryRgb: Triple<Float, Float, Float> = primaryRgb,
  val specBoost: Float = 0.0f,
  val isDefaultOwned: Boolean = false,
  val rarity: Int = 1, // 1=Common, 2=Rare, 3=Elite
) {
  fun name(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) nameFa else nameEn
  fun desc(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) descFa else descEn
}

data class ShooterMissionDef(
  val id: String,
  val order: Int,
  val nameEn: String,
  val nameFa: String,
  val briefingEn: String,
  val briefingFa: String,
  val difficulty: EnemyDifficulty,
  val targetKills: Int,
  val targetPlates: Int,
  val playerMaxHp: Int,
  val enemyDamage: Int,
  val enemyCount: Int,
  val rewardCoins: Int,
  val rewardTokens: Int,
  val rewardXp: Int,
  val timeBonusSec: Int,
) {
  fun name(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) nameFa else nameEn
  fun briefing(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) briefingFa else briefingEn
}

data class ParkourCourseDef(
  val id: String,
  val order: Int,
  val nameEn: String,
  val nameFa: String,
  val descEn: String,
  val descFa: String,
  val difficultyLabelEn: String,
  val difficultyLabelFa: String,
  val checkpointCount: Int,
  val parTimeSec: Float,
  val rewardCoins: Int,
  val rewardTokens: Int,
  val rewardXp: Int,
) {
  fun name(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) nameFa else nameEn
  fun desc(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) descFa else descEn
  fun difficultyLabel(lang: AppLanguage): String =
    if (lang == AppLanguage.PERSIAN) difficultyLabelFa else difficultyLabelEn
}

enum class AchievementMetric {
  TOTAL_KILLS,
  TOTAL_HEADSHOTS,
  TOTAL_TARGETS,
  MISSIONS_COMPLETED,
  COURSES_COMPLETED,
  ITEMS_OWNED,
  PLAYER_LEVEL,
  COINS_EARNED,
}

data class AchievementDef(
  val id: String,
  val nameEn: String,
  val nameFa: String,
  val descEn: String,
  val descFa: String,
  val metric: AchievementMetric,
  val targetValue: Int,
  val rewardCoins: Int,
  val rewardTokens: Int,
  val rewardXp: Int,
) {
  fun name(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) nameFa else nameEn
  fun desc(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) descFa else descEn
}

@JsonClass(generateAdapter = true)
data class PlayerSaveData(
  val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
  val nickname: String = DEFAULT_NICKNAME,
  val level: Int = 1,
  val xp: Int = 0,
  val coins: Int = STARTING_COINS,
  val tokens: Int = STARTING_TOKENS,
  val totalCoinsEarned: Int = STARTING_COINS,
  val totalKills: Int = 0,
  val totalHeadshots: Int = 0,
  val totalTargetsHit: Int = 0,
  val totalRunsCompleted: Int = 0,
  val completedMissionIds: List<String> = emptyList(),
  val missionBestTimesSec: Map<String, Float> = emptyMap(),
  val parkourBestTimesSec: Map<String, Float> = emptyMap(),
  val completedCourseIds: List<String> = emptyList(),
  val unlockedAchievementIds: List<String> = emptyList(),
  val claimedAchievementIds: List<String> = emptyList(),
  val ownedItemIds: List<String> = emptyList(),
  val equippedByCategory: Map<String, String> = emptyMap(),
) {
  companion object {
    const val CURRENT_SCHEMA_VERSION = 1
    const val DEFAULT_NICKNAME = "Ranger"
    const val STARTING_COINS = 250
    const val STARTING_TOKENS = 15
    const val MAX_NICKNAME_LENGTH = 18
  }
}

data class RewardSummary(
  val titleEn: String,
  val titleFa: String,
  val coinsEarned: Int,
  val tokensEarned: Int,
  val xpEarned: Int,
  val leveledUp: Boolean,
  val newLevel: Int,
  val newAchievementsCount: Int,
  val isNewBestTime: Boolean = false,
  val completionTimeSec: Float = 0f,
)

data class ActiveCosmetics(
  val weaponTint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
  val weaponSpecBoost: Float = 0f,
  val skinTint: Triple<Float, Float, Float> = Triple(0.84f, 0.72f, 0.54f),
  val outfitTint: Triple<Float, Float, Float> = Triple(0.36f, 0.40f, 0.30f),
  val accessoryTint: Triple<Float, Float, Float> = Triple(0.95f, 0.62f, 0.22f),
  val vfxColor: Triple<Float, Float, Float> = Triple(1.0f, 0.76f, 0.32f),
  val themeId: String = "theme_savanna_amber",
  val themeAccentRgb: Triple<Float, Float, Float> = Triple(0.95f, 0.61f, 0.22f),
  val themeSecondaryRgb: Triple<Float, Float, Float> = Triple(0.56f, 0.68f, 0.38f),
)

sealed class PurchaseResult {
  data object Success : PurchaseResult()
  data object AlreadyOwned : PurchaseResult()
  data object NotFound : PurchaseResult()
  data class InsufficientFunds(val currency: CurrencyType, val needed: Int) : PurchaseResult()
}
