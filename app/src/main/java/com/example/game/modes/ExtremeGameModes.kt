package com.example.game.modes

import com.example.game.i18n.AppLanguage

enum class MatchMedal(val labelEn: String, val labelFa: String) {
  NONE("NONE", "بدون مدال"),
  BRONZE("BRONZE", "برنز"),
  SILVER("SILVER", "نقره‌ای"),
  GOLD("GOLD", "طلایی");

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn
}

enum class EnemyVariant {
  STANDARD,
  ALLY,
  ZOMBIE_SHAMBLER,
  ZOMBIE_RUNNER,
  ZOMBIE_BRUTE,
  BOSS_TITAN,
}

enum class WeaponArchetype(
  val id: String,
  val labelEn: String,
  val labelFa: String,
  val fireIntervalSec: Float,
  val magSize: Int,
  val reserveSize: Int,
  val reloadTimeSec: Float,
  val damage: Int,
  val pellets: Int,
  val spreadDeg: Float,
  val adsFovDeg: Float,
  val recoilPitchDeg: Float,
  val rangeMeters: Float,
  val tintRgb: Triple<Float, Float, Float>,
  val tracerRgb: Triple<Float, Float, Float>,
  val barrelScale: Float,
) {
  PISTOL(
    "pistol", "P9X OPTIC", "تپانچه P9X",
    0.175f, 15, 90, 1.45f, 52, 1, 1.15f, 52f, 2.0f, 95f,
    Triple(1.0f, 1.0f, 1.0f), Triple(1.0f, 0.78f, 0.34f), 1.0f,
  ),
  SMG(
    "smg", "VEX-9 SMG", "مسلسل سبک VEX-9",
    0.088f, 32, 160, 1.65f, 34, 1, 2.4f, 56f, 1.25f, 65f,
    Triple(0.76f, 0.88f, 0.96f), Triple(0.45f, 0.92f, 1.0f), 1.12f,
  ),
  SHOTGUN(
    "shotgun", "BREACH-12", "شاتگان BREACH-12",
    0.58f, 8, 48, 1.95f, 28, 6, 6.2f, 62f, 4.6f, 36f,
    Triple(0.88f, 0.70f, 0.46f), Triple(1.0f, 0.56f, 0.22f), 1.24f,
  ),
  RIFLE(
    "rifle", "KSR-47 CARBINE", "تفنگ KSR-47",
    0.115f, 30, 150, 1.80f, 48, 1, 1.35f, 48f, 1.75f, 120f,
    Triple(0.68f, 0.78f, 0.62f), Triple(1.0f, 0.88f, 0.42f), 1.30f,
  ),
  SNIPER(
    "sniper", "HAWK-50 SNIPER", "تک‌تیرانداز HAWK-50",
    0.85f, 6, 36, 2.10f, 145, 1, 0.08f, 24f, 5.2f, 180f,
    Triple(0.92f, 0.92f, 0.96f), Triple(0.98f, 0.98f, 1.0f), 1.48f,
  ),
  RAILGUN(
    "railgun", "APEX RAILGUN", "ریل‌گان APEX",
    0.72f, 5, 30, 2.0f, 220, 1, 0.0f, 34f, 4.0f, 200f,
    Triple(0.32f, 0.94f, 1.0f), Triple(0.28f, 0.98f, 1.0f), 1.56f,
  );

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) labelFa else labelEn

  companion object {
    val gunGameLadder: List<WeaponArchetype> = listOf(PISTOL, SMG, SHOTGUN, RIFLE, SNIPER, RAILGUN)
  }
}

/**
 * All 12 genuinely playable offline game modes in Savanna Strike.
 */
enum class ExtremeGameMode(
  val id: String,
  val order: Int,
  val titleEn: String,
  val titleFa: String,
  val descEn: String,
  val descFa: String,
  val badgeEn: String,
  val badgeFa: String,
  val isParkourBased: Boolean,
  val matchDurationSec: Float,
  val scoreLimit: Int,
  val rewardCoins: Int,
  val rewardTokens: Int,
  val rewardXp: Int,
  val accentHex: Long,
  val recommendedMapId: String,
  val defaultWeapon: WeaponArchetype = WeaponArchetype.PISTOL,
  val hasMinimap: Boolean = true,
) {
  TEAM_DEATHMATCH(
    "team_deathmatch", 1,
    "TEAM DEATHMATCH", "نبرد تیمی",
    "4v4 squad skirmish. Coordinate with allies to reach the score limit first.",
    "نبرد ۴ به ۴ با یاران هوش مصنوعی. برای رسیدن به امتیاز هدف همکاری کنید.",
    "4v4 SQUAD", "۴ به ۴ تیمی",
    false, 180f, 25, 220, 4, 160, 0xFF38BDF8, "DESERT_OUTPOST", WeaponArchetype.RIFLE,
  ),
  FREE_FOR_ALL(
    "free_for_all", 2,
    "FREE FOR ALL", "همه علیه همه",
    "Every fighter for themselves. Outshoot 5 rival AI agents to claim victory.",
    "هر کس برای خودش! ۵ رقیب هوشمند را شکست دهید و نفر اول شوید.",
    "SOLO ARENA", "تک‌نفره",
    false, 180f, 15, 240, 4, 175, 0xFFF59E0B, "LOST_CITY", WeaponArchetype.SMG,
  ),
  DOMINATION(
    "domination", 3,
    "DOMINATION", "تسخیر مناطق",
    "Capture & hold strategic zones A, B and C to drain the rival squad.",
    "مناطق راهبردی A، B و C را تصرف و حفظ کنید تا تیم شما برنده شود.",
    "3 ZONES", "۳ منطقه",
    false, 210f, 100, 260, 5, 190, 0xFF10B981, "ABANDONED_BASE", WeaponArchetype.RIFLE,
  ),
  SURVIVAL(
    "survival", 4,
    "SURVIVAL", "بقا در موج‌ها",
    "Hold the outpost against escalating tactical waves with rewards per wave.",
    "در برابر موج‌های رو‌به‌رشد دشمنان مقاومت کنید و پس از هر موج پاداش بگیرید.",
    "WAVES", "موجی",
    false, 0f, 5, 280, 6, 210, 0xFFF97316, "MOUNTAIN_FORTRESS", WeaponArchetype.RIFLE,
  ),
  ZOMBIE_APOCALYPSE(
    "zombie_apocalypse", 5,
    "ZOMBIE APOCALYPSE", "هجوم زامبی‌ها",
    "Atmospheric night outbreak. Survive shamblers, runners & armored brutes.",
    "آخرالزمان شبانه! در برابر زامبی‌های عادی، سریع و سنگین‌وزن دوام بیاورید.",
    "NIGHT OUTBREAK", "شبانه",
    false, 0f, 6, 320, 7, 230, 0xFF84CC16, "UNDERGROUND_FACILITY", WeaponArchetype.SHOTGUN,
  ),
  SNIPER_CHALLENGE(
    "sniper_challenge", 6,
    "SNIPER CHALLENGE", "چالش تک‌تیرانداز",
    "Long-range moving targets & precision accuracy bonus under pressure.",
    "اهداف متحرک دوربرد و امتیاز دقت بالا با تفنگ تک‌تیرانداز.",
    "PRECISION", "دقت بالا",
    false, 90f, 14, 240, 5, 180, 0xFFE2E8F0, "DESERT_CANYON", WeaponArchetype.SNIPER,
  ),
  GUN_GAME(
    "gun_game", 7,
    "GUN GAME", "مسابقه سلاح",
    "Start with a pistol and upgrade through 6 weapons up to the Apex Railgun.",
    "با تپانچه شروع کنید و با هر ۲ حذف تا ریل‌گان APEX ارتقا یابید.",
    "6 WEAPONS", "۶ سلاح",
    false, 210f, 12, 300, 6, 220, 0xFFA855F7, "INDUSTRIAL_ZONE", WeaponArchetype.PISTOL,
  ),
  HARDCORE_SURVIVAL(
    "hardcore_survival", 8,
    "HARDCORE SURVIVAL", "بقای سخت‌گیرانه",
    "Limited ammo, tougher fast AI and reduced health. High payout for veterans.",
    "مهمات محدود، هوش مصنوعی تندتر و سلامتی کمتر با پاداش ویژه حرفه‌ای‌ها.",
    "HARDCORE", "سخت‌گیرانه",
    false, 0f, 4, 380, 9, 280, 0xFFEF4444, "ABANDONED_BASE", WeaponArchetype.PISTOL,
  ),
  TRAINING_RANGE(
    "training_range", 9,
    "TRAINING RANGE", "میدان تمرین",
    "Unlimited ammo, moving targets, live accuracy telemetry & weapon switcher.",
    "مهمات نامحدود، سیبل‌های متحرک، آمار دقت زنده و تعویض آزاد سلاح.",
    "SANDBOX", "آزاد",
    false, 0f, 0, 80, 1, 60, 0xFF22D3EE, "DESERT_OUTPOST", WeaponArchetype.RIFLE,
  ),
  PARKOUR_EXTREME(
    "parkour_extreme", 10,
    "PARKOUR EXTREME", "پارکور فوق‌سخت",
    "Moving sky platforms, high gaps & speed checkpoints with Gold/Silver/Bronze medals.",
    "سکوهای متحرک، پرش‌های بلند و چک‌پوینت‌های سرعتی با مدال طلا، نقره و برنز.",
    "MOVING DECKS", "سکوی متحرک",
    true, 120f, 0, 260, 6, 200, 0xFF34D399, "DESERT_CANYON", WeaponArchetype.PISTOL, hasMinimap = false,
  ),
  RACE_AGAINST_TIME(
    "race_against_time", 11,
    "RACE AGAINST TIME", "مسابقه با زمان",
    "Beat the countdown clock across obstacle checkpoints for Gold medal rewards.",
    "پیش از پایان زمان شمارش‌معکوس از تمام چک‌پوینت‌ها عبور کنید.",
    "TIME TRIAL", "ضد زمان",
    true, 65f, 0, 250, 5, 190, 0xFFFBBF24, "MOUNTAIN_FORTRESS", WeaponArchetype.PISTOL, hasMinimap = false,
  ),
  BOSS_CHALLENGE(
    "boss_challenge", 12,
    "BOSS CHALLENGE", "نبرد با باس",
    "3-stage duel against the armored Savanna Titan with shield phases & minions.",
    "نبرد سه‌مرحله‌ای با غول زرهی ساوانا تایتان و امواج محافظ.",
    "3-PHASE BOSS", "باس ۳ مرحله‌ای",
    false, 240f, 1, 500, 12, 360, 0xFFDC2626, "JUNGLE_RUINS", WeaponArchetype.RAILGUN,
  );

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) titleFa else titleEn
  fun desc(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) descFa else descEn
  fun badge(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) badgeFa else badgeEn

  companion object {
    fun byId(id: String?): ExtremeGameMode? = entries.firstOrNull { it.id == id }
  }
}

data class ControlZone(
  val id: String,
  val label: String,
  val x: Float,
  val y: Float,
  val z: Float,
  val radius: Float = 4.6f,
  var progress: Float = 0f, // -1 = Enemy owned, 0 = Neutral, +1 = Ally owned
  var ownerTeam: Int = -1,  // -1 neutral, 0 blue(ally), 1 red(enemy)
)

data class MovingPlatform(
  val id: Int,
  val baseX: Float,
  val baseY: Float,
  val baseZ: Float,
  val halfW: Float,
  val halfH: Float,
  val halfL: Float,
  val ampX: Float,
  val ampY: Float,
  val ampZ: Float,
  val speed: Float,
  val phase: Float = 0f,
  var x: Float = baseX,
  var y: Float = baseY,
  var z: Float = baseZ,
  var lastDeltaX: Float = 0f,
  var lastDeltaY: Float = 0f,
  var lastDeltaZ: Float = 0f,
) {
  fun update(timeSec: Float) {
    val prevX = x
    val prevY = y
    val prevZ = z
    val s = kotlin.math.sin(timeSec * speed + phase)
    x = baseX + ampX * s
    y = baseY + ampY * s
    z = baseZ + ampZ * s
    lastDeltaX = x - prevX
    lastDeltaY = y - prevY
    lastDeltaZ = z - prevZ
  }
}

data class ExtremeMatchResult(
  val mode: ExtremeGameMode,
  val victory: Boolean,
  val score: Int,
  val secondaryScore: Int,
  val kills: Int,
  val waveReached: Int,
  val accuracyPct: Int,
  val elapsedSec: Float,
  val medal: MatchMedal,
  val coinsEarned: Int,
  val tokensEarned: Int,
  val xpEarned: Int,
  val leveledUp: Boolean,
  val newLevel: Int,
)

data class DailyOfflineMission(
  val id: String,
  val titleEn: String,
  val titleFa: String,
  val targetCount: Int,
  val progress: Int,
  val rewardCoins: Int,
  val rewardTokens: Int,
  val modeId: String,
)
