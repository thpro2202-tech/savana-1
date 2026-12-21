package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.content.ActiveLiveContent
import com.example.game.content.ContentManifestDto
import com.example.game.content.ContentSyncState
import com.example.game.content.PublishedAnnouncementDto
import com.example.game.content.PublishedMapDto
import com.example.game.content.RemoteContentManager
import com.example.game.content.RemoteGameConfigDto
import com.example.game.content.RemoteMapValidator
import com.example.game.engine.GameSimulation
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.EnglishStrings
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.PersianStrings
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.GameSettings
import com.example.game.model.SettingsStore
import com.example.game.network.ContentApi
import com.example.game.world.ParkourArenaMap
import com.example.game.world.ParkourCourseMap
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.example.ui.screens.AnnouncementsDialog
import com.example.ui.screens.MainMenuScreen
import com.example.ui.theme.SavannaStrikeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class RemoteContentAndMapTest {
  @get:Rule
  val composeRule = createComposeRule()

  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val validParkourJson = """
    {
      "schemaVersion": 1,
      "mapKey": "sky_dash",
      "mode": "parkour",
      "halfW": 32,
      "halfL": 40,
      "playerSpawn": { "x": 0, "y": 1.2, "z": 16, "yawDeg": 15 },
      "hasVoidFall": true,
      "voidFallY": -4.0,
      "includeGroundZero": false,
      "groundPlanes": [],
      "boxes": [
        { "minX": -4, "minY": 0, "minZ": 10, "maxX": 4, "maxY": 1.2, "maxZ": 22, "texId": "ARENA_FLOOR", "uvScale": 0.35 },
        { "minX": -3, "minY": 1.0, "minZ": -14, "maxX": 3, "maxY": 2.2, "maxZ": -2, "texId": "ROOF_DECK", "uvScale": 0.32 }
      ],
      "ramps": [
        { "minX": -2, "maxX": 2, "minZ": -2, "maxZ": 10, "startY": 1.2, "endY": 2.2, "axis": "Z-", "texId": "HAZARD_SLIDE" }
      ],
      "checkpoints": [
        { "index": 0, "label": "CP0", "section": "BEGINNER", "x": 0, "y": 1.2, "z": 16, "isFinish": false },
        { "index": 1, "label": "FINISH", "section": "MASTER", "x": 0, "y": 2.2, "z": -8, "isFinish": true }
      ]
    }
  """.trimIndent()

  private val validShooterJson = """
    {
      "schemaVersion": 1,
      "mapKey": "sand_yard",
      "mode": "shooter",
      "halfW": 28,
      "halfL": 28,
      "playerSpawn": { "x": 0, "y": 0, "z": 16, "yawDeg": 0 },
      "hasVoidFall": false,
      "includeGroundZero": true,
      "groundPlanes": [
        { "minX": -28, "minZ": -28, "maxX": 28, "maxZ": 28, "y": 0, "texId": "ARENA_FLOOR", "uvScale": 0.25 }
      ],
      "boxes": [
        { "minX": -4, "minY": 0, "minZ": -4, "maxX": 4, "maxY": 2.0, "maxZ": -2, "texId": "WALL_CONCRETE" }
      ],
      "targets": [
        { "id": 1, "x": 0, "y": 1.5, "z": -10, "facingYawDeg": 0 }
      ],
      "ammoPads": [
        { "x": 5, "y": 0.05, "z": 8 }
      ],
      "navGraph": {
        "nodes": [
          { "x": -6, "y": 0, "z": -6, "zone": "nw" },
          { "x": 6, "y": 0, "z": -6, "zone": "ne" },
          { "x": 0, "y": 0, "z": 4, "zone": "mid" }
        ],
        "edges": [
          { "from": 0, "to": 1, "move": "RUN" },
          { "from": 1, "to": 2, "move": "RUN" },
          { "from": 2, "to": 0, "move": "RUN" }
        ],
        "enemySpawnNodes": [0, 1]
      }
    }
  """.trimIndent()

  private val valid1x1PngBytes: ByteArray = Base64.getDecoder().decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
  )

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  @Test
  fun remoteMapValidator_acceptsValidAndRejectsUnsupportedBundles() {
    val parkourRes = RemoteMapValidator.parseAndValidate(validParkourJson, moshi)
    assertTrue(parkourRes.isSuccess)
    assertEquals("sky_dash", parkourRes.getOrThrow().mapKey)

    val shooterRes = RemoteMapValidator.parseAndValidate(validShooterJson, moshi)
    assertTrue(shooterRes.isSuccess)
    assertEquals("sand_yard", shooterRes.getOrThrow().mapKey)

    // Unsupported schemaVersion
    assertTrue(
      RemoteMapValidator.parseAndValidate(
        validParkourJson.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99"),
        moshi
      ).isFailure
    )
    // Reserved "default" mapKey
    assertTrue(
      RemoteMapValidator.parseAndValidate(
        validParkourJson.replace("\"mapKey\": \"sky_dash\"", "\"mapKey\": \"default\""),
        moshi
      ).isFailure
    )
    // Invalid TexId
    assertTrue(
      RemoteMapValidator.parseAndValidate(
        validShooterJson.replace("WALL_CONCRETE", "EXTERNAL_SHADER_TEX"),
        moshi
      ).isFailure
    )
    // Parkour map missing finish checkpoint
    assertTrue(
      RemoteMapValidator.parseAndValidate(
        validParkourJson.replace("\"isFinish\": true", "\"isFinish\": false"),
        moshi
      ).isFailure
    )
  }

  @Test
  fun worldMapsAndSimulation_swapRemoteMapsSafelyAndApplyConfigWithoutBreakingOneShot() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val parkourBundle = RemoteMapValidator.parseAndValidate(validParkourJson, moshi).getOrThrow()
    val shooterBundle = RemoteMapValidator.parseAndValidate(validShooterJson, moshi).getOrThrow()

    // Direct map swap & reset
    val pMap = ParkourCourseMap()
    pMap.setRemoteBundle(parkourBundle)
    assertEquals("sky_dash", pMap.courseId)
    assertEquals(15f, pMap.spawnYawDeg, 0.01f)
    assertEquals(2, pMap.checkpoints.size)
    assertTrue(pMap.ramps.isNotEmpty())
    assertTrue(pMap.colliders.isNotEmpty())

    pMap.setRemoteBundle(null)
    assertEquals("default", pMap.courseId)

    val sMap = ParkourArenaMap()
    sMap.setRemoteBundle(shooterBundle)
    assertEquals("sand_yard", sMap.mapKey)
    assertEquals(1, sMap.targets.size)
    assertEquals(1, sMap.ammoPads.size)
    sMap.setRemoteBundle(null)
    assertEquals("default", sMap.mapKey)

    // Simulation menu vs playing deferral + remote config + 1-shot lethality preserved
    val store = SettingsStore(ctx)
    store.save(GameSettings(difficulty = EnemyDifficulty.NORMAL))
    val sim = GameSimulation(ParkourArenaMap(), SoundEngine(ctx), store)
    sim.phase = GamePhase.PLAYING
    val customCfg = RemoteGameConfigDto(
      pistolFireIntervalSec = 0.14f,
      pistolMagSize = 20,
      pistolReloadTimeSec = 1.25f,
      playerMoveSpeedMult = 1.15f,
      playerJumpMult = 1.10f,
      enemyReactionMult = 0.85f,
      enemySpreadMult = 0.90f,
      activeParkourMapKey = "sky_dash",
      activeShooterMapKey = "sand_yard",
    )
    sim.queueRemoteContent(customCfg, parkourBundle, shooterBundle)
    // While PLAYING, map swap is deferred so active match isn't corrupted
    assertFalse(sim.consumePendingRemoteMaps(rebuildGlMeshes = false))
    assertEquals("default", sim.parkourMap.courseId)
    assertEquals("default", sim.map.mapKey)

    // Returning to MENU swaps maps & marks GL geometry dirty
    sim.phase = GamePhase.MENU
    assertTrue(sim.consumePendingRemoteMaps(rebuildGlMeshes = false))
    assertTrue(sim.worldGeometryDirty)
    assertEquals("sky_dash", sim.parkourMap.courseId)
    assertEquals("sand_yard", sim.map.mapKey)
    assertEquals(3, sim.navGraph.nodes.size)

    // Starting shooter run applies remote magazine size & preserves one-shot enemy elimination
    sim.startShooterMode()
    assertEquals(GameMode.SHOOTER, sim.mode)
    assertEquals(20, sim.magAmmo)
    assertTrue(sim.enemies.isNotEmpty())
    val targetEnemy = sim.enemies.first()
    targetEnemy.eliminate(EnemyDifficulty.NORMAL)
    assertFalse(targetEnemy.alive)
  }

  private class FakeContentApi(
    private val manifestProvider: (Int) -> Response<ContentManifestDto>,
    private val assetProvider: suspend (String) -> Response<ResponseBody>,
  ) : ContentApi {
    override suspend fun getManifest(clientVersion: Int): Response<ContentManifestDto> =
      manifestProvider(clientVersion)

    override suspend fun downloadAsset(assetId: String): Response<ResponseBody> =
      assetProvider(assetId)

    override suspend fun getPreviewManifest(
      clientVersion: Int,
      type: String?,
      id: String?,
    ): Response<ContentManifestDto> =
      Response.error(403, "Preview not allowed".toResponseBody("text/plain".toMediaType()))

    override suspend fun downloadPreviewAsset(assetId: String): Response<ResponseBody> =
      Response.error(403, "Preview not allowed".toResponseBody("text/plain".toMediaType()))
  }

  @Test
  fun remoteContentManager_verifiesSha256DeltaSyncRollbackFallbackAndCancellation() = runBlocking {
    val cacheDir = kotlin.io.path.createTempDirectory("savanna_cms_cache_test").toFile()
    try {
      val parkourBytes = validParkourJson.toByteArray(Charsets.UTF_8)
      val parkourSha = sha256Hex(parkourBytes)
      val shooterBytes = validShooterJson.toByteArray(Charsets.UTF_8)
      val shooterSha = sha256Hex(shooterBytes)
      val bannerSha = sha256Hex(valid1x1PngBytes)

      val downloadCounts = HashMap<String, AtomicInteger>()
      val corruptAssets = HashSet<String>()
      var failNetwork = false
      var delayBeforeAssetMs = 0L

      val manifestV1 = ContentManifestDto(
        releaseVersion = 5,
        minClientVersion = 1,
        publishedAt = 1000L,
        config = RemoteGameConfigDto(
          pistolMagSize = 19,
          activeParkourMapKey = "sky_dash",
          activeShooterMapKey = "sand_yard",
          maintenanceNoticeEn = "Season 1 Active",
        ),
        maps = listOf(
          PublishedMapDto(
            id = "map_p1",
            mapKey = "sky_dash",
            version = 1,
            mode = "parkour",
            displayNameFa = "دوی آسمان",
            displayNameEn = "Sky Dash",
            schemaVersion = 1,
            minClientVersion = 1,
            assetId = "asset_p1",
            downloadPath = "/content/assets/asset_p1",
            fileSize = parkourBytes.size.toLong(),
            sha256 = parkourSha,
          ),
          PublishedMapDto(
            id = "map_s1",
            mapKey = "sand_yard",
            version = 1,
            mode = "shooter",
            displayNameFa = "صحرا",
            displayNameEn = "Sand Yard",
            schemaVersion = 1,
            minClientVersion = 1,
            assetId = "asset_s1",
            downloadPath = "/content/assets/asset_s1",
            fileSize = shooterBytes.size.toLong(),
            sha256 = shooterSha,
          ),
          PublishedMapDto(
            id = "map_future",
            mapKey = "future_map",
            version = 1,
            mode = "shooter",
            displayNameEn = "Future V99",
            schemaVersion = 1,
            minClientVersion = 99,
            assetId = "asset_future",
            fileSize = 100,
            sha256 = parkourSha,
          ),
        ),
        announcements = listOf(
          PublishedAnnouncementDto(
            id = "ann_1",
            kind = "event",
            titleFa = "رویداد فصل ۱",
            titleEn = "Season 1 Event",
            bodyFa = "بیایید بازی کنیم",
            bodyEn = "Join now",
            bannerAssetId = "asset_banner1",
            bannerPath = "/content/assets/asset_banner1",
            bannerSha256 = bannerSha,
            bannerSize = valid1x1PngBytes.size.toLong(),
            minClientVersion = 1,
          ),
          PublishedAnnouncementDto(
            id = "ann_future",
            kind = "news",
            titleEn = "Future Client Only",
            bodyEn = "Hidden for v1",
            minClientVersion = 99,
          ),
        ),
      )

      var activeManifest = manifestV1

      val fakeApi = FakeContentApi(
        manifestProvider = {
          if (failNetwork) {
            Response.error(503, "Offline".toResponseBody("text/plain".toMediaType()))
          } else {
            Response.success(activeManifest)
          }
        },
        assetProvider = { assetId ->
          if (delayBeforeAssetMs > 0L) delay(delayBeforeAssetMs)
          downloadCounts.getOrPut(assetId) { AtomicInteger(0) }.incrementAndGet()
          val raw = when (assetId) {
            "asset_p1" -> if ("asset_p1" in corruptAssets) "tampered".toByteArray() else parkourBytes
            "asset_s1" -> if ("asset_s1" in corruptAssets) "tampered".toByteArray() else shooterBytes
            "asset_banner1" -> valid1x1PngBytes
            else -> return@FakeContentApi Response.error(404, "Not found".toResponseBody("text/plain".toMediaType()))
          }
          Response.success(raw.toResponseBody("application/octet-stream".toMediaType()))
        },
      )

      val manager = RemoteContentManager(fakeApi, moshi, cacheDir) { true }
      val firstResult = manager.syncBlocking(clientVersionCode = 1)
      assertEquals(5, firstResult.releaseVersion)
      assertEquals(19, firstResult.config.pistolMagSize)
      assertEquals("sky_dash", firstResult.activeParkourBundle?.mapKey)
      assertEquals("sand_yard", firstResult.activeShooterBundle?.mapKey)
      assertEquals(1, firstResult.announcements.size) // minClientVersion=99 filtered out
      assertTrue(manager.syncState.value is ContentSyncState.UpToDate)
      assertNotNull(firstResult.bannerPathsBySha[bannerSha]?.let { File(it) }?.takeIf { it.exists() })
      assertEquals(1, downloadCounts["asset_p1"]?.get())
      assertEquals(1, downloadCounts["asset_s1"]?.get())
      assertEquals(1, downloadCounts["asset_banner1"]?.get())

      // Delta sync with same SHAs must skip re-downloading cached assets
      manager.syncBlocking(clientVersionCode = 1)
      assertEquals(1, downloadCounts["asset_p1"]?.get())
      assertEquals(1, downloadCounts["asset_s1"]?.get())
      assertEquals(1, downloadCounts["asset_banner1"]?.get())

      // Corrupted SHA-256 on new release v6 aborts atomically & preserves v5 committed cache
      activeManifest = manifestV1.copy(
        releaseVersion = 6,
        maps = manifestV1.maps.map {
          if (it.assetId == "asset_p1") it.copy(sha256 = "0".repeat(64)) else it
        },
      )
      val failedCorrupt = manager.syncBlocking(clientVersionCode = 1)
      assertEquals(5, failedCorrupt.releaseVersion)
      assertTrue(manager.syncState.value is ContentSyncState.Error)

      // Offline fallback reads committed v5 cache cleanly
      failNetwork = true
      val freshManagerOffline = RemoteContentManager(fakeApi, moshi, cacheDir) { false }
      val cached = freshManagerOffline.loadCachedSync(clientVersionCode = 1)
      assertEquals(5, cached.releaseVersion)
      assertEquals("sky_dash", cached.activeParkourBundle?.mapKey)
      assertTrue(freshManagerOffline.syncState.value is ContentSyncState.OfflineCached)

      // Cancellation during asset download transitions cleanly to Cancelled
      failNetwork = false
      delayBeforeAssetMs = 2000L
      val dummyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
      activeManifest = manifestV1.copy(
        releaseVersion = 7,
        maps = manifestV1.maps.map {
          if (it.assetId == "asset_p1") it.copy(assetId = "asset_p1_v2", sha256 = sha256Hex(parkourBytes)) else it
        },
      )
      val tempCacheDir2 = kotlin.io.path.createTempDirectory("savanna_cms_cancel_test").toFile()
      try {
        val cancelMgr = RemoteContentManager(fakeApi, moshi, tempCacheDir2) { true }
        val job = cancelMgr.startSync(dummyScope, clientVersionCode = 1)
        delay(80)
        cancelMgr.cancelSync()
        runCatching { job.join() }
        assertTrue(cancelMgr.syncState.value is ContentSyncState.Cancelled || job.isCancelled)
      } finally {
        dummyScope.cancel()
        tempCacheDir2.deleteRecursively()
      }
    } finally {
      cacheDir.deleteRecursively()
    }
  }

  @Test
  fun mainMenuAndAnnouncementsDialog_renderRtlAndLtrProperly() {
    var openedAnnouncements = false
    var cancelledSync = false
    val liveContent = ActiveLiveContent(
      releaseVersion = 4,
      config = RemoteGameConfigDto(
        activeParkourMapKey = "sky_dash",
        activeShooterMapKey = "sand_yard",
        maintenanceNoticeFa = "رویداد شبانه فعال است",
        maintenanceNoticeEn = "Night Event Active",
      ),
      announcements = listOf(
        PublishedAnnouncementDto(
          id = "a1",
          kind = "event",
          titleFa = "مسابقه سرعت",
          titleEn = "Speed Event",
          bodyFa = "تا فردا ادامه دارد",
          bodyEn = "Runs until tomorrow",
          startsAt = System.currentTimeMillis() - 60_000L,
          endsAt = System.currentTimeMillis() + 3_600_000L,
        ),
      ),
    )

    // Persian RTL menu + maintenance banner + live map subtitle + cancel sync banner
    composeRule.setContent {
      SavannaStrikeTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides AppLanguage.PERSIAN,
          LocalStrings provides PersianStrings,
        ) {
          MainMenuScreen(
            selectedDifficulty = EnemyDifficulty.NORMAL,
            onSelectDifficulty = {},
            onStartShooter = {},
            onStartParkour = {},
            onOpenSettings = {},
            liveContent = liveContent,
            contentSyncState = ContentSyncState.Downloading(0.4f, 1, 3, "sky_dash"),
            onOpenAnnouncements = { openedAnnouncements = true },
            onCancelContentSync = { cancelledSync = true },
          )
        }
      }
    }

    composeRule.onNodeWithTag("announcements_button").assertIsDisplayed().performClick()
    assertTrue(openedAnnouncements)
    composeRule.onNodeWithTag("maintenance_notice_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("cancel_content_sync_button").assertIsDisplayed().performClick()
    assertTrue(cancelledSync)
  }

  @Test
  fun announcementsDialog_displaysLiveContentInEnglishLtr() {
    val liveContent = ActiveLiveContent(
      releaseVersion = 9,
      config = RemoteGameConfigDto(
        activeParkourMapKey = "sky_dash",
        activeShooterMapKey = "sand_yard",
      ),
      announcements = listOf(
        PublishedAnnouncementDto(
          id = "a1",
          kind = "event",
          titleFa = "رویداد شبانه",
          titleEn = "Night Raid",
          bodyFa = "توضیح",
          bodyEn = "Earn double speed runs this weekend.",
        ),
      ),
    )

    composeRule.setContent {
      SavannaStrikeTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides AppLanguage.ENGLISH,
          LocalStrings provides EnglishStrings,
        ) {
          AnnouncementsDialog(
            liveContent = liveContent,
            syncState = ContentSyncState.UpToDate(9),
            onRefresh = {},
            onCancelSync = {},
            onClose = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("announcements_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("Night Raid").assertIsDisplayed()
    composeRule.onNodeWithText("Earn double speed runs this weekend.").assertIsDisplayed()
  }
}
