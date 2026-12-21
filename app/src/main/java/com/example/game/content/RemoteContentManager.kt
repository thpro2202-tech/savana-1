package com.example.game.content

import com.example.game.network.ContentApi
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

class RemoteContentManager(
  private val contentApi: ContentApi,
  private val moshi: Moshi,
  cacheRootDir: File,
  private val isBackendConfigured: () -> Boolean = { true },
) {
  private val contentDir = File(cacheRootDir, "live_content")
  private val assetsDir = File(contentDir, "assets")
  private val stagingDir = File(contentDir, "staging")
  private val manifestFile = File(contentDir, "manifest.json")
  private val previewDir = File(cacheRootDir, "live_content_preview")
  private val previewAssetsDir = File(previewDir, "assets")
  private val previewStagingDir = File(previewDir, "staging")

  private val manifestAdapter = moshi.adapter(ContentManifestDto::class.java)

  private val _syncState = MutableStateFlow<ContentSyncState>(ContentSyncState.Idle)
  val syncState: StateFlow<ContentSyncState> = _syncState.asStateFlow()

  private val _liveContent = MutableStateFlow(ActiveLiveContent())
  val liveContent: StateFlow<ActiveLiveContent> = _liveContent.asStateFlow()

  private var activeSyncJob: Job? = null

  private data class DownloadTask(
    val assetId: String,
    val expectedSha256: String,
    val maxBytes: Long,
    val label: String,
    val isMapBundle: Boolean,
  )

  init {
    ensureDirectories()
  }

  private fun ensureDirectories() {
    if (!contentDir.exists()) contentDir.mkdirs()
    if (!assetsDir.exists()) assetsDir.mkdirs()
    if (!stagingDir.exists()) stagingDir.mkdirs()
    if (!previewDir.exists()) previewDir.mkdirs()
    if (!previewAssetsDir.exists()) previewAssetsDir.mkdirs()
    if (!previewStagingDir.exists()) previewStagingDir.mkdirs()
  }

  fun loadCachedSync(clientVersionCode: Int): ActiveLiveContent {
    ensureDirectories()
    val cached = readCommittedManifest() ?: return ActiveLiveContent()
    val resolved = resolveManifestFromCache(cached, clientVersionCode)
    _liveContent.value = resolved
    if (resolved.releaseVersion > 0 && _syncState.value is ContentSyncState.Idle) {
      _syncState.value = ContentSyncState.OfflineCached(resolved.releaseVersion)
    }
    return resolved
  }

  fun startSync(scope: CoroutineScope, clientVersionCode: Int): Job {
    activeSyncJob?.cancel()
    val job = scope.launch(Dispatchers.IO) {
      syncBlocking(clientVersionCode)
    }
    activeSyncJob = job
    return job
  }

  fun cancelSync() {
    activeSyncJob?.cancel()
    activeSyncJob = null
    if (_syncState.value is ContentSyncState.Checking || _syncState.value is ContentSyncState.Downloading) {
      _syncState.value = ContentSyncState.Cancelled
    }
  }

  /**
   * Loads the authenticated owner's private preview manifest and assets into an isolated
   * preview cache directory. Never overwrites the public cached manifest or assets.
   */
  suspend fun syncOwnerPreviewBlocking(
    clientVersionCode: Int,
    focusType: String? = null,
    focusId: String? = null,
  ): Pair<ActiveLiveContent, OwnerPreviewReport> = withContext(Dispatchers.IO) {
    ensureDirectories()
    val previousPublic = _liveContent.value.takeIf { !it.isPreview && it.releaseVersion > 0 }
      ?: readCommittedManifest()?.let { resolveManifestFromCache(it, clientVersionCode, assetsDir, isPreview = false) }
      ?: ActiveLiveContent()

    if (!isBackendConfigured()) {
      return@withContext previousPublic to OwnerPreviewReport(
        ok = false,
        downloadStatus = "FAILED",
        sha256Verified = false,
        compatibilityOk = false,
        mapLoadStatus = "N/A",
        assetValidationStatus = "FAILED",
        errorDetails = "Backend is not configured.",
      )
    }

    _syncState.value = ContentSyncState.Checking
    try {
      val response = contentApi.getPreviewManifest(clientVersionCode, focusType, focusId)
      if (!response.isSuccessful || response.body() == null) {
        val err = "Preview HTTP ${response.code()}"
        _syncState.value = ContentSyncState.Error(err)
        return@withContext previousPublic to OwnerPreviewReport(
          ok = false,
          downloadStatus = "FAILED",
          sha256Verified = false,
          compatibilityOk = false,
          mapLoadStatus = "N/A",
          assetValidationStatus = "FAILED",
          errorDetails = err,
        )
      }

      val manifest = response.body()!!
      val compatibleMaps = manifest.maps.filter {
        it.minClientVersion <= clientVersionCode &&
          it.schemaVersion == RemoteMapValidator.SUPPORTED_SCHEMA_VERSION &&
          (it.mode == "parkour" || it.mode == "shooter") &&
          it.fileSize in 1L..512L * 1024L &&
          isValidSha256Hex(it.sha256)
      }
      val compatOk = manifest.minClientVersion <= clientVersionCode &&
        manifest.maps.all { it.minClientVersion <= clientVersionCode && it.schemaVersion == RemoteMapValidator.SUPPORTED_SCHEMA_VERSION }

      val previewTasks = LinkedHashMap<String, DownloadTask>()
      for (m in compatibleMaps) {
        val sha = m.sha256.lowercase()
        if (!hasVerifiedAssetIn(sha, previewAssetsDir) && m.assetId.isNotBlank()) {
          previewTasks[sha] = DownloadTask(
            assetId = m.assetId,
            expectedSha256 = sha,
            maxBytes = 512L * 1024L,
            label = m.displayNameEn.ifBlank { m.mapKey },
            isMapBundle = true,
          )
        }
      }
      for (a in manifest.announcements.filter { it.minClientVersion <= clientVersionCode }) {
        val assetId = a.bannerAssetId
        val sha = a.bannerSha256?.lowercase()
        val size = a.bannerSize ?: 0L
        if (!assetId.isNullOrBlank() && !sha.isNullOrBlank() && isValidSha256Hex(sha) && size in 1L..768L * 1024L) {
          if (!hasVerifiedAssetIn(sha, previewAssetsDir)) {
            previewTasks[sha] = DownloadTask(
              assetId = assetId,
              expectedSha256 = sha,
              maxBytes = 768L * 1024L,
              label = a.titleEn.ifBlank { a.id },
              isMapBundle = false,
            )
          }
        }
      }

      val tasks = previewTasks.values.toList()
      var hasMapLoad = false
      for ((idx, task) in tasks.withIndex()) {
        coroutineContext.ensureActive()
        _syncState.value = ContentSyncState.Downloading(
          progress = idx.toFloat() / tasks.size.coerceAtLeast(1),
          completedItems = idx,
          totalItems = tasks.size,
          currentName = "[PREVIEW] ${task.label}",
        )
        val stageFile = File(previewStagingDir, "${task.expectedSha256}.part")
        if (stageFile.exists()) stageFile.delete()
        downloadAndVerifyAsset(
          assetId = task.assetId,
          expectedSha256 = task.expectedSha256,
          maxBytes = task.maxBytes,
          outStageFile = stageFile,
          usePreviewEndpoint = true,
        )
        if (task.isMapBundle) {
          hasMapLoad = true
          val validated = RemoteMapValidator.parseAndValidate(stageFile.readText(Charsets.UTF_8), moshi)
          if (validated.isFailure) {
            stageFile.delete()
            val err = validated.exceptionOrNull()?.message ?: "Invalid preview map bundle"
            _syncState.value = ContentSyncState.Error(err)
            return@withContext previousPublic to OwnerPreviewReport(
              ok = false,
              downloadStatus = "OK",
              sha256Verified = true,
              compatibilityOk = compatOk,
              mapLoadStatus = "FAILED",
              assetValidationStatus = "FAILED",
              errorDetails = err,
            )
          }
        }
        val finalFile = File(previewAssetsDir, "${task.expectedSha256}.bin")
        if (finalFile.exists()) finalFile.delete()
        if (!stageFile.renameTo(finalFile)) {
          stageFile.copyTo(finalFile, overwrite = true)
          stageFile.delete()
        }
      }

      val resolvedPreview = resolveManifestFromCache(
        manifest.copy(
          config = manifest.config.sanitized(),
          maps = compatibleMaps,
          announcements = manifest.announcements.filter { it.minClientVersion <= clientVersionCode },
          isPreview = true,
        ),
        clientVersionCode,
        previewAssetsDir,
        isPreview = true,
      )
      _liveContent.value = resolvedPreview
      _syncState.value = ContentSyncState.UpToDate(resolvedPreview.releaseVersion)
      resolvedPreview to OwnerPreviewReport(
        ok = true,
        downloadStatus = "OK",
        sha256Verified = true,
        compatibilityOk = compatOk,
        mapLoadStatus = if (hasMapLoad || compatibleMaps.isNotEmpty()) "OK" else "N/A",
        assetValidationStatus = "OK",
      )
    } catch (ce: CancellationException) {
      previewStagingDir.listFiles()?.forEach { it.delete() }
      _liveContent.value = previousPublic
      _syncState.value = ContentSyncState.Cancelled
      throw ce
    } catch (t: Throwable) {
      previewStagingDir.listFiles()?.forEach { it.delete() }
      _liveContent.value = previousPublic
      val err = t.message ?: "Preview load failed"
      _syncState.value = ContentSyncState.Error(err)
      previousPublic to OwnerPreviewReport(
        ok = false,
        downloadStatus = "FAILED",
        sha256Verified = false,
        compatibilityOk = false,
        mapLoadStatus = "FAILED",
        assetValidationStatus = "FAILED",
        errorDetails = err,
      )
    }
  }

  fun exitOwnerPreview(clientVersionCode: Int): ActiveLiveContent {
    ensureDirectories()
    previewStagingDir.listFiles()?.forEach { it.delete() }
    val restored = readCommittedManifest()
      ?.let { resolveManifestFromCache(it, clientVersionCode, assetsDir, isPreview = false) }
      ?: ActiveLiveContent()
    _liveContent.value = restored
    _syncState.value = if (restored.releaseVersion > 0) {
      ContentSyncState.UpToDate(restored.releaseVersion)
    } else {
      ContentSyncState.Idle
    }
    return restored
  }

  suspend fun syncBlocking(clientVersionCode: Int): ActiveLiveContent = withContext(Dispatchers.IO) {
    ensureDirectories()
    val previousResolved = _liveContent.value.takeIf { it.releaseVersion > 0 }
      ?: readCommittedManifest()?.let { resolveManifestFromCache(it, clientVersionCode) }
      ?: ActiveLiveContent()

    if (!isBackendConfigured()) {
      _liveContent.value = previousResolved
      if (previousResolved.releaseVersion > 0) {
        _syncState.value = ContentSyncState.OfflineCached(previousResolved.releaseVersion)
      }
      return@withContext previousResolved
    }

    _syncState.value = ContentSyncState.Checking
    try {
      val response = contentApi.getManifest(clientVersionCode)
      if (!response.isSuccessful || response.body() == null) {
        _liveContent.value = previousResolved
        _syncState.value = if (previousResolved.releaseVersion > 0) {
          ContentSyncState.OfflineCached(previousResolved.releaseVersion)
        } else {
          ContentSyncState.Error("HTTP ${response.code()}")
        }
        return@withContext previousResolved
      }

      val manifest = response.body()!!
      if (manifest.minClientVersion > clientVersionCode) {
        // Client APK is older than manifest minimum; safely preserve existing compatible cache.
        _liveContent.value = previousResolved
        _syncState.value = ContentSyncState.UpToDate(previousResolved.releaseVersion)
        return@withContext previousResolved
      }

      val compatibleMaps = manifest.maps.filter {
        it.minClientVersion <= clientVersionCode &&
          it.schemaVersion == RemoteMapValidator.SUPPORTED_SCHEMA_VERSION &&
          (it.mode == "parkour" || it.mode == "shooter") &&
          it.fileSize in 1L..512L * 1024L &&
          isValidSha256Hex(it.sha256)
      }

      val compatibleAnnouncements = manifest.announcements.filter {
        it.minClientVersion <= clientVersionCode
      }

      val neededTasks = LinkedHashMap<String, DownloadTask>()
      for (m in compatibleMaps) {
        val sha = m.sha256.lowercase()
        if (!hasVerifiedAsset(sha) && m.assetId.isNotBlank()) {
          neededTasks[sha] = DownloadTask(
            assetId = m.assetId,
            expectedSha256 = sha,
            maxBytes = 512L * 1024L,
            label = m.displayNameEn.ifBlank { m.mapKey },
            isMapBundle = true,
          )
        }
      }
      for (a in compatibleAnnouncements) {
        val assetId = a.bannerAssetId
        val sha = a.bannerSha256?.lowercase()
        val size = a.bannerSize ?: 0L
        if (!assetId.isNullOrBlank() && !sha.isNullOrBlank() && isValidSha256Hex(sha) && size in 1L..768L * 1024L) {
          if (!hasVerifiedAsset(sha)) {
            neededTasks[sha] = DownloadTask(
              assetId = assetId,
              expectedSha256 = sha,
              maxBytes = 768L * 1024L,
              label = a.titleEn.ifBlank { a.id },
              isMapBundle = false,
            )
          }
        }
      }

      val tasks = neededTasks.values.toList()
      val downloadedStageFiles = ArrayList<Pair<File, File>>(tasks.size)

      for ((index, task) in tasks.withIndex()) {
        coroutineContext.ensureActive()
        _syncState.value = ContentSyncState.Downloading(
          progress = index.toFloat() / tasks.size.coerceAtLeast(1),
          completedItems = index,
          totalItems = tasks.size,
          currentName = task.label,
        )

        val stageFile = File(stagingDir, "${task.expectedSha256}.part")
        if (stageFile.exists()) stageFile.delete()

        downloadAndVerifyAsset(
          assetId = task.assetId,
          expectedSha256 = task.expectedSha256,
          maxBytes = task.maxBytes,
          outStageFile = stageFile,
        )

        if (task.isMapBundle) {
          val text = stageFile.readText(Charsets.UTF_8)
          val validated = RemoteMapValidator.parseAndValidate(text, moshi)
          if (validated.isFailure) {
            stageFile.delete()
            throw validated.exceptionOrNull() ?: IllegalStateException("Invalid remote map bundle")
          }
        }

        val finalAssetFile = File(assetsDir, "${task.expectedSha256}.bin")
        downloadedStageFiles.add(stageFile to finalAssetFile)
      }

      // Promote all verified staging files atomically into assetsDir
      for ((stage, target) in downloadedStageFiles) {
        if (target.exists()) target.delete()
        if (!stage.renameTo(target)) {
          stage.copyTo(target, overwrite = true)
          stage.delete()
        }
      }

      val filteredManifest = manifest.copy(
        config = manifest.config.sanitized(),
        maps = compatibleMaps,
        announcements = compatibleAnnouncements,
      )

      // Atomic manifest swap preserving prior cache if write fails
      val tmpManifest = File(contentDir, "manifest.json.tmp")
      tmpManifest.writeText(manifestAdapter.toJson(filteredManifest), Charsets.UTF_8)
      if (!tmpManifest.renameTo(manifestFile)) {
        tmpManifest.copyTo(manifestFile, overwrite = true)
        tmpManifest.delete()
      }

      pruneUnreferencedAssets(filteredManifest)

      val resolved = resolveManifestFromCache(filteredManifest, clientVersionCode)
      _liveContent.value = resolved
      _syncState.value = ContentSyncState.UpToDate(resolved.releaseVersion)
      resolved
    } catch (ce: CancellationException) {
      cleanupStaging()
      _liveContent.value = previousResolved
      _syncState.value = ContentSyncState.Cancelled
      throw ce
    } catch (t: Throwable) {
      cleanupStaging()
      _liveContent.value = previousResolved
      _syncState.value = ContentSyncState.Error(t.message ?: "Content sync failed")
      previousResolved
    }
  }

  private suspend fun downloadAndVerifyAsset(
    assetId: String,
    expectedSha256: String,
    maxBytes: Long,
    outStageFile: File,
    usePreviewEndpoint: Boolean = false,
  ) {
    val res = if (usePreviewEndpoint) {
      contentApi.downloadPreviewAsset(assetId)
    } else {
      contentApi.downloadAsset(assetId)
    }
    if (!res.isSuccessful || res.body() == null) {
      throw IllegalStateException("Asset download failed ($assetId): HTTP ${res.code()}")
    }
    val body = res.body()!!
    val digest = MessageDigest.getInstance("SHA-256")
    var totalRead = 0L
    val buf = ByteArray(8192)

    body.byteStream().use { input ->
      FileOutputStream(outStageFile).use { output ->
        while (true) {
          coroutineContext.ensureActive()
          val n = input.read(buf)
          if (n <= 0) break
          totalRead += n
          if (totalRead > maxBytes) {
            throw IllegalStateException("Asset $assetId exceeded max size ($maxBytes bytes)")
          }
          digest.update(buf, 0, n)
          output.write(buf, 0, n)
        }
        output.flush()
      }
    }

    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
    if (!actualSha.equals(expectedSha256, ignoreCase = true)) {
      outStageFile.delete()
      throw SecurityException("Checksum mismatch for asset $assetId")
    }
  }

  private fun readCommittedManifest(): ContentManifestDto? {
    if (!manifestFile.exists()) return null
    return runCatching {
      manifestAdapter.fromJson(manifestFile.readText(Charsets.UTF_8))
    }.getOrNull()
  }

  private fun hasVerifiedAsset(sha256Lower: String): Boolean = hasVerifiedAssetIn(sha256Lower, assetsDir)

  private fun hasVerifiedAssetIn(sha256Lower: String, targetDir: File): Boolean {
    val file = File(targetDir, "$sha256Lower.bin")
    if (!file.exists() || file.length() <= 0L) return false
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(8192)
    file.inputStream().use { input ->
      while (true) {
        val n = input.read(buf)
        if (n <= 0) break
        digest.update(buf, 0, n)
      }
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it) }
    return actual.equals(sha256Lower, ignoreCase = true)
  }

  private fun resolveManifestFromCache(
    manifest: ContentManifestDto,
    clientVersionCode: Int,
    targetAssetsDir: File = assetsDir,
    isPreview: Boolean = false,
  ): ActiveLiveContent {
    if (manifest.minClientVersion > clientVersionCode) return ActiveLiveContent()

    val safeCfg = manifest.config.sanitized()
    val validMaps = ArrayList<PublishedMapDto>()
    val mapBundles = HashMap<String, RemoteMapBundleDto>()

    for (m in manifest.maps) {
      if (m.minClientVersion > clientVersionCode) continue
      val sha = m.sha256.lowercase()
      val file = File(targetAssetsDir, "$sha.bin")
      if (!file.exists() || !hasVerifiedAssetIn(sha, targetAssetsDir)) continue
      val parsed = RemoteMapValidator.parseAndValidate(file.readText(Charsets.UTF_8), moshi).getOrNull() ?: continue
      validMaps.add(m)
      mapBundles[m.mapKey] = parsed
    }

    val parkourMaps = validMaps.filter { it.mode == "parkour" }
    val shooterMaps = validMaps.filter { it.mode == "shooter" }

    val activeParkourMeta = if (safeCfg.activeParkourMapKey != "default") {
      parkourMaps.firstOrNull { it.mapKey == safeCfg.activeParkourMapKey }
    } else null
    val activeShooterMeta = if (safeCfg.activeShooterMapKey != "default") {
      shooterMaps.firstOrNull { it.mapKey == safeCfg.activeShooterMapKey }
    } else null

    val banners = HashMap<String, String>()
    for (ann in manifest.announcements) {
      val sha = ann.bannerSha256?.lowercase() ?: continue
      val f = File(targetAssetsDir, "$sha.bin")
      if (f.exists()) {
        banners[sha] = f.absolutePath
      }
    }

    return ActiveLiveContent(
      releaseVersion = manifest.releaseVersion,
      config = safeCfg,
      announcements = manifest.announcements.filter { it.minClientVersion <= clientVersionCode },
      availableParkourMaps = parkourMaps,
      availableShooterMaps = shooterMaps,
      activeParkourMapMeta = activeParkourMeta,
      activeParkourBundle = activeParkourMeta?.let { mapBundles[it.mapKey] },
      activeShooterMapMeta = activeShooterMeta,
      activeShooterBundle = activeShooterMeta?.let { mapBundles[it.mapKey] },
      bannerPathsBySha = banners,
      isPreview = isPreview,
    )
  }

  private fun pruneUnreferencedAssets(manifest: ContentManifestDto) {
    val keepFiles = HashSet<String>()
    manifest.maps.forEach { keepFiles.add("${it.sha256.lowercase()}.bin") }
    manifest.announcements.forEach { a ->
      a.bannerSha256?.let { keepFiles.add("${it.lowercase()}.bin") }
    }
    assetsDir.listFiles()?.forEach { f ->
      if (f.name !in keepFiles) f.delete()
    }
  }

  private fun cleanupStaging() {
    stagingDir.listFiles()?.forEach { it.delete() }
  }

  private fun isValidSha256Hex(sha: String): Boolean =
    sha.length == 64 && sha.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
}
