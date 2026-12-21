package com.example.game.world

import com.example.game.i18n.AppLanguage
import com.example.game.model.TimeOfDayPreset
import com.example.game.model.WeatherType

/**
 * Eight distinct, handcrafted 3D maps in Savanna Strike — each with its own
 * lighting theme, weather preset, architectural silhouette, and gameplay layout.
 */
enum class ArenaMapId(
  val titleEn: String,
  val titleFa: String,
  val descEn: String,
  val descFa: String,
  val defaultTimeOfDay: TimeOfDayPreset,
  val defaultWeather: WeatherType,
  val primaryColorHex: Long,
  val secondaryColorHex: Long,
  val isIndoor: Boolean = false,
) {
  DESERT_OUTPOST(
    "DESERT OUTPOST", "پاسگاه بیابانی",
    "Sun-drenched military compound with watchtowers, containers & acacia trees.",
    "پایگاه نظامی آفتابی با برج‌های دیدبانی، کانتینرها و درختان اقاقیا.",
    TimeOfDayPreset.GOLDEN_HOUR, WeatherType.DUSTY, 0xFFF59E0B, 0xFF84A98C,
  ),
  ABANDONED_BASE(
    "ABANDONED BASE", "پایگاه متروکه",
    "Overcast concrete hangars, sandbag bunkers, radar dish & rusted fuel drums.",
    "آشیانه‌های بتنی متروکه، سنگرهای کیسه‌شن، رادار و بشکه‌های سوخت.",
    TimeOfDayPreset.SUNSET, WeatherType.FOG, 0xFF94A3B8, 0xFF475569,
  ),
  LOST_CITY(
    "LOST CITY", "شهر گمشده",
    "Ancient sandstone plazas, ruined archways, colonnades & rubble ramps at sunset.",
    "میدان‌های ماسه‌سنگی باستانی، طاق‌های ویران و ستون‌ها در غروب خورشید.",
    TimeOfDayPreset.SUNSET, WeatherType.DUSTY, 0xFFEA580C, 0xFF7C2D12,
  ),
  MOUNTAIN_FORTRESS(
    "MOUNTAIN FORTRESS", "قلعه کوهستانی",
    "Crisp alpine stone bastions, elevated bridges & soaring mountain ridge ring.",
    "دژ سنگی مرتفع، پل‌های هوایی و رشته‌کوه بلند پیرامون.",
    TimeOfDayPreset.SUNRISE, WeatherType.CLEAR, 0xFF38BDF8, 0xFF1E3A8A,
  ),
  INDUSTRIAL_ZONE(
    "INDUSTRIAL ZONE", "منطقه صنعتی",
    "Rain-slick steel factory yard with silos, elevated catwalks & cargo frames.",
    "کارخانه فولاد بارانی با سیلوها، سکوهای مرتفع و محوطه خیس.",
    TimeOfDayPreset.NOON, WeatherType.RAIN, 0xFF64748B, 0xFF0EA5E9,
  ),
  JUNGLE_RUINS(
    "JUNGLE RUINS", "ویرانه‌های جنگل",
    "Misty ancient temple terraces surrounded by dense emerald jungle canopies.",
    "معبد باستانی مه‌آلود احاطه‌شده با درختان انبوه جنگلی.",
    TimeOfDayPreset.SUNRISE, WeatherType.FOG, 0xFF22C55E, 0xFF14532D,
  ),
  DESERT_CANYON(
    "DESERT CANYON", "دره بیابانی",
    "Red-rock canyon passes swept by sandstorms with sniper mesas & bridge lanes.",
    "گذرگاه‌های سرخ‌رنگ دره‌ای در طوفان شن با صخره‌های مرتفع.",
    TimeOfDayPreset.GOLDEN_HOUR, WeatherType.SANDSTORM, 0xFFD97706, 0xFF78350F,
  ),
  UNDERGROUND_FACILITY(
    "UNDERGROUND FACILITY", "تأسیسات زیرزمینی",
    "Night-lit subterranean bunker with armored pillars, ceiling trusses & beacons.",
    "پناهگاه زیرزمینی با ستون‌های زرهی، سازه سقفی و چراغ‌های اضطراری.",
    TimeOfDayPreset.NIGHT, WeatherType.FOG, 0xFF06B6D4, 0xFF1E293B, isIndoor = true,
  );

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) titleFa else titleEn
  fun desc(lang: AppLanguage): String = if (lang == AppLanguage.PERSIAN) descFa else descEn

  companion object {
    fun byNameOrDefault(name: String?): ArenaMapId =
      entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DESERT_OUTPOST
  }
}
