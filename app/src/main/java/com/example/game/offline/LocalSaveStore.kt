package com.example.game.offline

import android.content.Context
import android.content.SharedPreferences
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Versioned, corruption-safe local JSON save store.
 * Writes to both a primary and backup key so unexpected exits or corrupted payloads
 * recover cleanly without losing offline player progress.
 */
class LocalSaveStore(private val prefs: SharedPreferences) {

  constructor(context: Context) : this(
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
  )

  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val adapter = moshi.adapter(PlayerSaveData::class.java)

  fun load(): PlayerSaveData {
    val primary = prefs.getString(KEY_SAVE_PRIMARY, null)
    parseAndSanitize(primary)?.let { return it }

    val backup = prefs.getString(KEY_SAVE_BACKUP, null)
    parseAndSanitize(backup)?.let { recovered ->
      save(recovered)
      return recovered
    }

    val fresh = createDefaultSave()
    save(fresh)
    return fresh
  }

  fun save(data: PlayerSaveData) {
    val clean = sanitize(data)
    val json = adapter.toJson(clean)
    prefs.edit()
      .putString(KEY_SAVE_PRIMARY, json)
      .putString(KEY_SAVE_BACKUP, json)
      .apply()
  }

  fun reset(): PlayerSaveData {
    val fresh = createDefaultSave()
    save(fresh)
    return fresh
  }

  fun parseAndSanitize(rawJson: String?): PlayerSaveData? {
    if (rawJson.isNullOrBlank()) return null
    return runCatching {
      val parsed = adapter.fromJson(rawJson) ?: return null
      sanitize(parsed)
    }.getOrNull()
  }

  companion object {
    const val PREFS_NAME = "savanna_strike_offline_save"
    const val KEY_SAVE_PRIMARY = "player_save_v1"
    const val KEY_SAVE_BACKUP = "player_save_v1_backup"

    fun createDefaultSave(): PlayerSaveData = sanitize(PlayerSaveData())

    fun sanitizeNickname(raw: String): String {
      val cleaned = raw
        .trim()
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .take(PlayerSaveData.MAX_NICKNAME_LENGTH)
      return if (cleaned.isBlank()) PlayerSaveData.DEFAULT_NICKNAME else cleaned
    }

    fun sanitize(raw: PlayerSaveData): PlayerSaveData {
      val validItemIds = OfflineCatalog.shopItems.map { it.id }.toSet()
      val defaults = OfflineCatalog.defaultOwnedItemIds()
      val mergedOwned = LinkedHashSet<String>()
      mergedOwned.addAll(defaults)
      raw.ownedItemIds.forEach { id ->
        if (id in validItemIds) mergedOwned.add(id)
      }

      val defaultEquip = OfflineCatalog.defaultEquippedByCategory()
      val cleanEquipped = LinkedHashMap<String, String>()
      for (cat in ShopCategory.entries) {
        val candidate = raw.equippedByCategory[cat.name]
        val candidateItem = OfflineCatalog.findItem(candidate)
        cleanEquipped[cat.name] = if (
          candidateItem != null &&
          candidateItem.category == cat &&
          candidateItem.id in mergedOwned
        ) {
          candidateItem.id
        } else {
          defaultEquip.getValue(cat.name)
        }
      }

      val validMissions = OfflineCatalog.shooterMissions.map { it.id }.toSet()
      val cleanCompletedMissions = raw.completedMissionIds.filter { it in validMissions }.distinct()
      val cleanMissionTimes = raw.missionBestTimesSec
        .filter { (k, v) -> k in validMissions && v.isFinite() && v > 0f }

      val validCourses = OfflineCatalog.parkourCourses.map { it.id }.toSet()
      val cleanCompletedCourses = raw.completedCourseIds.filter { it in validCourses }.distinct()
      val cleanCourseTimes = raw.parkourBestTimesSec
        .filter { (k, v) -> k in validCourses && v.isFinite() && v > 0f }

      val validAch = OfflineCatalog.achievements.map { it.id }.toSet()
      val cleanUnlocked = raw.unlockedAchievementIds.filter { it in validAch }.distinct()
      val cleanClaimed = raw.claimedAchievementIds.filter { it in validAch && it in cleanUnlocked }.distinct()

      val safeCoins = raw.coins.coerceIn(0, 99_999_999)
      val safeTokens = raw.tokens.coerceIn(0, 9_999_999)
      val safeTotalCoins = raw.totalCoinsEarned.coerceIn(safeCoins, 999_999_999)

      return PlayerSaveData(
        schemaVersion = PlayerSaveData.CURRENT_SCHEMA_VERSION,
        nickname = sanitizeNickname(raw.nickname),
        level = raw.level.coerceIn(1, 999),
        xp = raw.xp.coerceIn(0, 9_999_999),
        coins = safeCoins,
        tokens = safeTokens,
        totalCoinsEarned = safeTotalCoins,
        totalKills = raw.totalKills.coerceAtLeast(0),
        totalHeadshots = raw.totalHeadshots.coerceAtLeast(0),
        totalTargetsHit = raw.totalTargetsHit.coerceAtLeast(0),
        totalRunsCompleted = raw.totalRunsCompleted.coerceAtLeast(0),
        completedMissionIds = cleanCompletedMissions,
        missionBestTimesSec = cleanMissionTimes,
        parkourBestTimesSec = cleanCourseTimes,
        completedCourseIds = cleanCompletedCourses,
        unlockedAchievementIds = cleanUnlocked,
        claimedAchievementIds = cleanClaimed,
        ownedItemIds = mergedOwned.toList(),
        equippedByCategory = cleanEquipped,
      )
    }
  }
}
