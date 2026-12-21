package com.example.game.network

import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure conflict-free merge helper for Cloud Save synchronization:
 * - Always preserves local language preference (e.g. Persian default).
 * - Never overwrites newer local progress or faster local parkour times with older cloud data.
 */
object CloudSaveMerger {
  fun toCloudPayload(settings: GameSettings, localUpdatedAtMs: Long): CloudSaveDataDto {
    return CloudSaveDataDto(
      localUpdatedAtMs = localUpdatedAtMs,
      bestParkourTimeSec = settings.bestParkourTimeSec,
      shooterTutorialCompleted = settings.shooterTutorialCompleted,
      parkourTutorialCompleted = settings.parkourTutorialCompleted,
      welcomeShown = settings.welcomeShown,
      preferredDifficulty = settings.difficulty.name,
      lookSensitivity = settings.lookSensitivity,
      adsSensitivity = settings.adsSensitivity,
      invertY = settings.invertY,
      hapticsEnabled = settings.hapticsEnabled,
    )
  }

  fun merge(
    local: GameSettings,
    localUpdatedAtMs: Long,
    cloud: CloudSaveDataDto,
    cloudServerUpdatedAtMs: Long,
  ): Pair<GameSettings, Boolean> {
    val cloudEffectiveTs = maxOf(cloud.localUpdatedAtMs, cloudServerUpdatedAtMs)
    val cloudIsNewer = cloudEffectiveTs > localUpdatedAtMs

    val mergedBestParkour = when {
      local.bestParkourTimeSec > 0f && cloud.bestParkourTimeSec > 0f ->
        minOf(local.bestParkourTimeSec, cloud.bestParkourTimeSec)
      local.bestParkourTimeSec > 0f -> local.bestParkourTimeSec
      else -> cloud.bestParkourTimeSec
    }

    val mergedDifficulty = if (cloudIsNewer) {
      EnemyDifficulty.entries.firstOrNull { it.name == cloud.preferredDifficulty } ?: local.difficulty
    } else {
      local.difficulty
    }

    val merged = local.copy(
      // Preserve local Persian/English language choice strictly
      language = local.language,
      bestParkourTimeSec = mergedBestParkour,
      shooterTutorialCompleted = local.shooterTutorialCompleted || cloud.shooterTutorialCompleted,
      parkourTutorialCompleted = local.parkourTutorialCompleted || cloud.parkourTutorialCompleted,
      welcomeShown = local.welcomeShown || cloud.welcomeShown,
      difficulty = mergedDifficulty,
      lookSensitivity = if (cloudIsNewer) cloud.lookSensitivity.coerceIn(0.35f, 2.5f) else local.lookSensitivity,
      adsSensitivity = if (cloudIsNewer) cloud.adsSensitivity.coerceIn(0.25f, 1.5f) else local.adsSensitivity,
      invertY = if (cloudIsNewer) cloud.invertY else local.invertY,
      hapticsEnabled = if (cloudIsNewer) cloud.hapticsEnabled else local.hapticsEnabled,
    )

    val shouldUploadMerged =
      merged.bestParkourTimeSec > 0f &&
        (cloud.bestParkourTimeSec <= 0f || merged.bestParkourTimeSec < cloud.bestParkourTimeSec) ||
        merged.shooterTutorialCompleted != cloud.shooterTutorialCompleted ||
        merged.parkourTutorialCompleted != cloud.parkourTutorialCompleted ||
        localUpdatedAtMs > cloudEffectiveTs

    return merged to shouldUploadMerged
  }
}

class OnlineRepository(
  private val apiClient: ApiClient,
  private val tokenVault: TokenVault,
  private val authRepository: AuthRepository,
) {
  suspend fun fetchProfile(): RepoResult<ProfileResponse> = withContext(Dispatchers.IO) {
    runCatching {
      val res = apiClient.profileApi.getProfile()
      if (res.isSuccessful && res.body() != null) {
        val body = res.body()!!
        authRepository.updateCachedUser(body.profile, body.stats)
        RepoResult.Success(body)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun updateProfile(
    displayName: String,
    avatarAccent: String,
    bio: String,
    preferredLang: String,
  ): RepoResult<ProfileDto> = withContext(Dispatchers.IO) {
    runCatching {
      val res = apiClient.profileApi.updateProfile(
        UpdateProfileRequest(
          displayName = displayName.trim(),
          avatarAccent = avatarAccent,
          bio = bio.trim(),
          preferredLang = preferredLang,
        )
      )
      if (res.isSuccessful && res.body() != null) {
        val profile = res.body()!!.profile
        authRepository.updateCachedUser(profile)
        RepoResult.Success(profile)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun syncCloudSave(localSettings: GameSettings): RepoResult<GameSettings> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured() || authRepository.currentToken().isNullOrBlank()) {
      return@withContext RepoResult.Success(localSettings)
    }
    runCatching {
      val localTs = tokenVault.loadLocalProgressTimestamp()
      val getRes = apiClient.cloudSaveApi.getCloudSave()
      if (!getRes.isSuccessful || getRes.body() == null) {
        return@runCatching RepoResult.Error(apiClient.parseErrorMessage(getRes))
      }
      val cloudResp = getRes.body()!!
      val cloudData = cloudResp.saveData
      if (!cloudResp.hasSave || cloudData == null) {
        val uploadTs = maxOf(localTs, System.currentTimeMillis())
        tokenVault.saveLocalProgressTimestamp(uploadTs)
        apiClient.cloudSaveApi.putCloudSave(
          PutCloudSaveRequest(
            saveVersion = 1,
            saveData = CloudSaveMerger.toCloudPayload(localSettings, uploadTs),
          )
        )
        return@runCatching RepoResult.Success(localSettings)
      }

      val (merged, shouldUpload) = CloudSaveMerger.merge(
        local = localSettings,
        localUpdatedAtMs = localTs,
        cloud = cloudData,
        cloudServerUpdatedAtMs = cloudResp.updatedAt ?: 0L,
      )
      if (shouldUpload) {
        val uploadTs = System.currentTimeMillis()
        tokenVault.saveLocalProgressTimestamp(uploadTs)
        apiClient.cloudSaveApi.putCloudSave(
          PutCloudSaveRequest(
            saveVersion = maxOf(1, cloudResp.saveVersion + 1),
            saveData = CloudSaveMerger.toCloudPayload(merged, uploadTs),
          )
        )
      }
      RepoResult.Success(merged)
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun uploadCloudSave(localSettings: GameSettings): RepoResult<Long> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured() || authRepository.currentToken().isNullOrBlank()) {
      return@withContext RepoResult.Error("Not signed in.", isNetworkError = false)
    }
    val now = System.currentTimeMillis()
    tokenVault.saveLocalProgressTimestamp(now)
    runCatching {
      val res = apiClient.cloudSaveApi.putCloudSave(
        PutCloudSaveRequest(
          saveVersion = 1,
          saveData = CloudSaveMerger.toCloudPayload(localSettings, now),
        )
      )
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!.updatedAt)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun submitParkourRecord(
    timeSec: Float,
    checkpointsCleared: Int,
    courseId: String = "default",
  ): RepoResult<SubmitParkourRecordResponse> =
    withContext(Dispatchers.IO) {
      if (!apiClient.isBackendConfigured() || authRepository.currentToken().isNullOrBlank()) {
        return@withContext RepoResult.Error("Not signed in.")
      }
      val ms = (timeSec * 1000f).toLong().coerceAtLeast(1_000L)
      val cleanCourse = courseId.trim().ifBlank { "default" }
      runCatching {
        val res = apiClient.leaderboardApi.submitParkourRecord(
          SubmitParkourRecordRequest(
            courseId = cleanCourse,
            bestTimeMs = ms,
            checkpointsCleared = checkpointsCleared.coerceIn(0, 100),
          )
        )
        if (res.isSuccessful && res.body() != null) {
          RepoResult.Success(res.body()!!)
        } else {
          RepoResult.Error(apiClient.parseErrorMessage(res))
        }
      }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
    }

  suspend fun fetchLeaderboard(metric: String, courseId: String = "default"): RepoResult<LeaderboardResponse> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL not configured.", isNetworkError = true)
    }
    val cleanCourse = courseId.trim().ifBlank { "default" }
    runCatching {
      val res = apiClient.leaderboardApi.getLeaderboard(metric = metric, courseId = cleanCourse, limit = 50)
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun fetchMatchHistory(): RepoResult<List<MatchHistoryItemDto>> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured() || authRepository.currentToken().isNullOrBlank()) {
      return@withContext RepoResult.Success(emptyList())
    }
    runCatching {
      val res = apiClient.leaderboardApi.getMatchHistory(limit = 20)
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!.matches)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun fetchUsageSnapshot(): RepoResult<UsageSnapshotResponse> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL not configured.", isNetworkError = true)
    }
    runCatching {
      val res = apiClient.authApi.usage()
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun listRooms(): RepoResult<List<RoomSummaryDto>> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL not configured.", isNetworkError = true)
    }
    runCatching {
      val res = apiClient.roomApi.listRooms()
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!.rooms)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun createRoom(
    title: String,
    maxPlayers: Int,
    isPublic: Boolean,
    targetKills: Int,
  ): RepoResult<CreateRoomResponse> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL not configured.", isNetworkError = true)
    }
    runCatching {
      val res = apiClient.roomApi.createRoom(
        CreateRoomRequest(
          title = title.trim(),
          mode = "shooter",
          maxPlayers = maxPlayers.coerceIn(2, 4),
          isPublic = isPublic,
          targetKills = targetKills.coerceIn(3, 30),
          matchDurationSec = 180,
        )
      )
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }

  suspend fun joinRoom(roomCode: String): RepoResult<JoinRoomResponse> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL not configured.", isNetworkError = true)
    }
    val cleaned = roomCode.trim().uppercase()
    runCatching {
      val res = apiClient.roomApi.joinRoom(cleaned)
      if (res.isSuccessful && res.body() != null) {
        RepoResult.Success(res.body()!!)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { RepoResult.Error(it.message ?: "Network error", isNetworkError = true) }
  }
}
