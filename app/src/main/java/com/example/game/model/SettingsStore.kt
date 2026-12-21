package com.example.game.model

import android.content.Context
import android.content.SharedPreferences
import com.example.game.i18n.AppLanguage

class SettingsStore(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences("pistol_parkour_prefs", Context.MODE_PRIVATE)

  fun load(): GameSettings {
    val language = AppLanguage.fromCode(prefs.getString("app_language", AppLanguage.PERSIAN.code))
    val presetName = prefs.getString("graphics_preset", GraphicsPreset.MEDIUM.name)
    val preset =
      GraphicsPreset.entries.firstOrNull { it.name == presetName } ?: GraphicsPreset.MEDIUM
    val diffName = prefs.getString("enemy_difficulty", EnemyDifficulty.NORMAL.name)
    val diff =
      EnemyDifficulty.entries.firstOrNull { it.name == diffName } ?: EnemyDifficulty.NORMAL
    return GameSettings(
      language = language,
      graphicsPreset = preset,
      difficulty = diff,
      lookSensitivity = prefs.getFloat("look_sens", 1.0f).coerceIn(0.35f, 2.5f),
      adsSensitivity = prefs.getFloat("ads_sens", 0.65f).coerceIn(0.25f, 1.5f),
      buttonScale = prefs.getFloat("button_scale", 1.0f).coerceIn(0.75f, 1.35f),
      hudOpacity = prefs.getFloat("hud_opacity", 0.90f).coerceIn(0.35f, 1.0f),
      masterVolume = prefs.getFloat("master_vol", 0.85f).coerceIn(0f, 1f),
      muted = prefs.getBoolean("muted", false),
      showFps = prefs.getBoolean("show_fps", true),
      showParkourTimer = prefs.getBoolean("show_parkour_timer", true),
      bestParkourTimeSec = prefs.getFloat("best_parkour_time", 0f).coerceAtLeast(0f),
      welcomeShown = prefs.getBoolean("welcome_shown", false),
      shooterTutorialCompleted = prefs.getBoolean("shooter_tutorial_completed", false),
      parkourTutorialCompleted = prefs.getBoolean("parkour_tutorial_completed", false),
      autoSprint = prefs.getBoolean("auto_sprint", false),
      invertY = prefs.getBoolean("invert_y", false),
      hapticsEnabled = prefs.getBoolean("haptics", true),
      aimAssistEnabled = prefs.getBoolean("aim_assist_enabled", true),
    )
  }

  fun save(settings: GameSettings) {
    prefs
      .edit()
      .putString("app_language", settings.language.code)
      .putString("graphics_preset", settings.graphicsPreset.name)
      .putString("enemy_difficulty", settings.difficulty.name)
      .putFloat("look_sens", settings.lookSensitivity)
      .putFloat("ads_sens", settings.adsSensitivity)
      .putFloat("button_scale", settings.buttonScale)
      .putFloat("hud_opacity", settings.hudOpacity)
      .putFloat("master_vol", settings.masterVolume)
      .putBoolean("muted", settings.muted)
      .putBoolean("show_fps", settings.showFps)
      .putBoolean("show_parkour_timer", settings.showParkourTimer)
      .putFloat("best_parkour_time", settings.bestParkourTimeSec)
      .putBoolean("welcome_shown", settings.welcomeShown)
      .putBoolean("shooter_tutorial_completed", settings.shooterTutorialCompleted)
      .putBoolean("parkour_tutorial_completed", settings.parkourTutorialCompleted)
      .putBoolean("auto_sprint", settings.autoSprint)
      .putBoolean("invert_y", settings.invertY)
      .putBoolean("haptics", settings.hapticsEnabled)
      .putBoolean("aim_assist_enabled", settings.aimAssistEnabled)
      .apply()
  }
}
