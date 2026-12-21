package com.example.game.content

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RemoteGameConfigDto(
  val pistolFireIntervalSec: Float = 0.175f,
  val pistolMagSize: Int = 15,
  val pistolReloadTimeSec: Float = 1.55f,
  val playerMoveSpeedMult: Float = 1.0f,
  val playerJumpMult: Float = 1.0f,
  val enemyReactionMult: Float = 1.0f,
  val enemySpreadMult: Float = 1.0f,
  val activeParkourMapKey: String = "default",
  val activeShooterMapKey: String = "default",
  val maintenanceNoticeFa: String = "",
  val maintenanceNoticeEn: String = "",
) {
  fun sanitized(): RemoteGameConfigDto = copy(
    pistolFireIntervalSec = pistolFireIntervalSec.takeIf { it.isFinite() }?.coerceIn(0.10f, 0.40f) ?: 0.175f,
    pistolMagSize = pistolMagSize.coerceIn(8, 24),
    pistolReloadTimeSec = pistolReloadTimeSec.takeIf { it.isFinite() }?.coerceIn(0.90f, 2.50f) ?: 1.55f,
    playerMoveSpeedMult = playerMoveSpeedMult.takeIf { it.isFinite() }?.coerceIn(0.80f, 1.35f) ?: 1.0f,
    playerJumpMult = playerJumpMult.takeIf { it.isFinite() }?.coerceIn(0.85f, 1.25f) ?: 1.0f,
    enemyReactionMult = enemyReactionMult.takeIf { it.isFinite() }?.coerceIn(0.70f, 1.50f) ?: 1.0f,
    enemySpreadMult = enemySpreadMult.takeIf { it.isFinite() }?.coerceIn(0.60f, 1.60f) ?: 1.0f,
    activeParkourMapKey = activeParkourMapKey.trim().ifBlank { "default" },
    activeShooterMapKey = activeShooterMapKey.trim().ifBlank { "default" },
    maintenanceNoticeFa = maintenanceNoticeFa.trim().take(160),
    maintenanceNoticeEn = maintenanceNoticeEn.trim().take(160),
  )
}

@JsonClass(generateAdapter = true)
data class PublishedMapDto(
  val id: String = "",
  val mapKey: String = "",
  val version: Int = 1,
  val mode: String = "parkour",
  val displayNameFa: String = "",
  val displayNameEn: String = "",
  val descriptionFa: String = "",
  val descriptionEn: String = "",
  val schemaVersion: Int = 1,
  val minClientVersion: Int = 1,
  val assetId: String = "",
  val downloadPath: String = "",
  val fileSize: Long = 0L,
  val sha256: String = "",
  val publishedAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class PublishedAnnouncementDto(
  val id: String = "",
  val kind: String = "news",
  val titleFa: String = "",
  val titleEn: String = "",
  val bodyFa: String = "",
  val bodyEn: String = "",
  val bannerAssetId: String? = null,
  val bannerPath: String? = null,
  val bannerSha256: String? = null,
  val bannerSize: Long? = null,
  val startsAt: Long? = null,
  val endsAt: Long? = null,
  val priority: Int = 0,
  val minClientVersion: Int = 1,
  val publishedAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class ContentManifestDto(
  val releaseVersion: Int = 0,
  val minClientVersion: Int = 1,
  val publishedAt: Long = 0L,
  val config: RemoteGameConfigDto = RemoteGameConfigDto(),
  val maps: List<PublishedMapDto> = emptyList(),
  val announcements: List<PublishedAnnouncementDto> = emptyList(),
  val isPreview: Boolean = false,
)

sealed interface ContentSyncState {
  data object Idle : ContentSyncState
  data object Checking : ContentSyncState
  data class Downloading(
    val progress: Float,
    val completedItems: Int,
    val totalItems: Int,
    val currentName: String,
  ) : ContentSyncState
  data class UpToDate(val releaseVersion: Int) : ContentSyncState
  data class OfflineCached(val releaseVersion: Int) : ContentSyncState
  data object Cancelled : ContentSyncState
  data class Error(val message: String) : ContentSyncState
}

data class ActiveLiveContent(
  val releaseVersion: Int = 0,
  val config: RemoteGameConfigDto = RemoteGameConfigDto(),
  val announcements: List<PublishedAnnouncementDto> = emptyList(),
  val availableParkourMaps: List<PublishedMapDto> = emptyList(),
  val availableShooterMaps: List<PublishedMapDto> = emptyList(),
  val activeParkourMapMeta: PublishedMapDto? = null,
  val activeParkourBundle: RemoteMapBundleDto? = null,
  val activeShooterMapMeta: PublishedMapDto? = null,
  val activeShooterBundle: RemoteMapBundleDto? = null,
  val bannerPathsBySha: Map<String, String> = emptyMap(),
  val isPreview: Boolean = false,
)

data class OwnerPreviewReport(
  val ok: Boolean,
  val downloadStatus: String,
  val sha256Verified: Boolean,
  val compatibilityOk: Boolean,
  val mapLoadStatus: String,
  val assetValidationStatus: String,
  val errorDetails: String? = null,
)
