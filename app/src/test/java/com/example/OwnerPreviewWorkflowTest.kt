package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.game.content.ActiveLiveContent
import com.example.game.content.ContentManifestDto
import com.example.game.content.ContentSyncState
import com.example.game.content.OwnerPreviewReport
import com.example.game.content.PublishedAnnouncementDto
import com.example.game.content.PublishedMapDto
import com.example.game.content.RemoteContentManager
import com.example.game.content.RemoteGameConfigDto
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.EnglishStrings
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.network.ContentApi
import com.example.ui.screens.AnnouncementsDialog
import com.example.ui.theme.SavannaStrikeTheme
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class OwnerPreviewWorkflowTest {
  @get:Rule
  val composeRule = createComposeRule()

  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val parkourMapJson = """
    {
      "schemaVersion": 1,
      "mapKey": "draft_ridge",
      "mode": "parkour",
      "halfW": 30,
      "halfL": 36,
      "playerSpawn": { "x": 0, "y": 1.2, "z": 16, "yawDeg": 0 },
      "hasVoidFall": true,
      "voidFallY": -4.0,
      "includeGroundZero": false,
      "groundPlanes": [],
      "boxes": [
        { "minX": -4, "minY": 0, "minZ": 10, "maxX": 4, "maxY": 1.2, "maxZ": 22, "texId": "ARENA_FLOOR" },
        { "minX": -4, "minY": 1.2, "minZ": -12, "maxX": 4, "maxY": 2.4, "maxZ": 0, "texId": "ROOF_DECK" }
      ],
      "ramps": [
        { "minX": -2, "maxX": 2, minZ: 0, maxZ: 10, "startY": 1.2, "endY": 2.4, "axis": "Z-", "texId": "HAZARD_SLIDE" }
      ],
      "checkpoints": [
        { "index": 0, "label": "START", "section": "BEGINNER", "x": 0, "y": 1.2, "z": 16, "isFinish": false },
        { "index": 1, "label": "FINISH", "section": "MASTER", "x": 0, "y": 2.4, "z": -6, "isFinish": true }
      ]
    }
  """.trimIndent().replace("minZ:", "\"minZ\":").replace("maxZ:", "\"maxZ\":")

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private class TrackingContentApi(
    private val publicManifest: () -> Response<ContentManifestDto>,
    private val publicAsset: suspend (String) -> Response<ResponseBody>,
    private val previewManifest: () -> Response<ContentManifestDto>,
    private val previewAsset: suspend (String) -> Response<ResponseBody>,
  ) : ContentApi {
    val publicManifestCalls = AtomicInteger(0)
    val publicAssetCalls = AtomicInteger(0)
    val previewManifestCalls = AtomicInteger(0)
    val previewAssetCalls = AtomicInteger(0)

    override suspend fun getManifest(clientVersion: Int): Response<ContentManifestDto> {
      publicManifestCalls.incrementAndGet()
      return publicManifest()
    }

    override suspend fun downloadAsset(assetId: String): Response<ResponseBody> {
      publicAssetCalls.incrementAndGet()
      return publicAsset(assetId)
    }

    override suspend fun getPreviewManifest(
      clientVersion: Int,
      type: String?,
      id: String?,
    ): Response<ContentManifestDto> {
      previewManifestCalls.incrementAndGet()
      return previewManifest()
    }

    override suspend fun downloadPreviewAsset(assetId: String): Response<ResponseBody> {
      previewAssetCalls.incrementAndGet()
      return previewAsset(assetId)
    }
  }

  @Test
  fun normalSync_neverCallsPreviewEndpoints_andOwnerPreview_isolatesCacheAndPreservesPublicRelease() = runBlocking {
    val cacheRoot = kotlin.io.path.createTempDirectory("savanna_owner_preview_test").toFile()
    try {
      val draftBytes = parkourMapJson.toByteArray(Charsets.UTF_8)
      val draftSha = sha256Hex(draftBytes)

      val pubManifest = ContentManifestDto(
        releaseVersion = 3,
        minClientVersion = 1,
        config = RemoteGameConfigDto(pistolMagSize = 15, maintenanceNoticeEn = "Public Release"),
        announcements = listOf(
          PublishedAnnouncementDto(
            id = "pub-ann-1",
            kind = "news",
            titleEn = "Public News",
            titleFa = "خبر عمومی",
            bodyEn = "Live for everyone",
            bodyFa = "فعال برای همه",
          ),
        ),
        isPreview = false,
      )

      val prevManifest = ContentManifestDto(
        releaseVersion = 3,
        minClientVersion = 1,
        config = RemoteGameConfigDto(pistolMagSize = 20, activeParkourMapKey = "draft_ridge"),
        maps = listOf(
          PublishedMapDto(
            id = "draft-map-1",
            mapKey = "draft_ridge",
            version = 1,
            mode = "parkour",
            displayNameEn = "Draft Ridge",
            displayNameFa = "مسیر پیش‌نویس",
            schemaVersion = 1,
            minClientVersion = 1,
            assetId = "draft-asset-1",
            downloadPath = "/content/preview/assets/draft-asset-1",
            fileSize = draftBytes.size.toLong(),
            sha256 = draftSha,
          ),
        ),
        announcements = listOf(
          PublishedAnnouncementDto(
            id = "draft-ann-1",
            kind = "event",
            titleEn = "Private Draft Event",
            titleFa = "رویداد خصوصی",
            bodyEn = "Owner only preview",
            bodyFa = "فقط برای مالک",
          ),
        ),
        isPreview = true,
      )

      var failPreview = false
      val api = TrackingContentApi(
        publicManifest = { Response.success(pubManifest) },
        publicAsset = { Response.error(404, "missing".toResponseBody("text/plain".toMediaType())) },
        previewManifest = {
          if (failPreview) Response.error(403, "Forbidden".toResponseBody("text/plain".toMediaType()))
          else Response.success(prevManifest)
        },
        previewAsset = { id ->
          if (id == "draft-asset-1") Response.success(draftBytes.toResponseBody("application/json".toMediaType()))
          else Response.error(404, "missing".toResponseBody("text/plain".toMediaType()))
        },
      )

      val manager = RemoteContentManager(api, moshi, cacheRoot)

      // 1. Public sync only hits public manifest/assets, never preview endpoints
      val syncedPublic = manager.syncBlocking(clientVersionCode = 1)
      assertEquals(1, api.publicManifestCalls.get())
      assertEquals(0, api.previewManifestCalls.get())
      assertEquals(0, api.previewAssetCalls.get())
      assertFalse(syncedPublic.isPreview)
      assertEquals(15, syncedPublic.config.pistolMagSize)
      assertEquals("Public News", syncedPublic.announcements.first().titleEn)

      // 2. Owner preview fetches preview manifest + preview assets into isolated folder
      val (previewContent, report) = manager.syncOwnerPreviewBlocking(clientVersionCode = 1)
      assertTrue(report.ok)
      assertTrue(report.sha256Verified)
      assertTrue(report.compatibilityOk)
      assertEquals("OK", report.downloadStatus)
      assertEquals("OK", report.mapLoadStatus)
      assertEquals(1, api.previewManifestCalls.get())
      assertEquals(1, api.previewAssetCalls.get())
      assertTrue(previewContent.isPreview)
      assertEquals(20, previewContent.config.pistolMagSize)
      assertEquals("draft_ridge", previewContent.activeParkourMapMeta?.mapKey)

      // Preview assets live strictly under live_content_preview/, NOT live_content/assets/
      assertTrue(File(cacheRoot, "live_content_preview/assets/$draftSha.bin").exists())
      assertFalse(File(cacheRoot, "live_content/assets/$draftSha.bin").exists())

      // 3. Exiting owner preview restores the untouched public cached release
      val restored = manager.exitOwnerPreview(clientVersionCode = 1)
      assertFalse(restored.isPreview)
      assertEquals(3, restored.releaseVersion)
      assertEquals(15, restored.config.pistolMagSize)
      assertEquals("Public News", restored.announcements.first().titleEn)

      // 4. Failed preview call preserves the existing public cached release
      failPreview = true
      val (afterFail, failReport) = manager.syncOwnerPreviewBlocking(clientVersionCode = 1)
      assertFalse(failReport.ok)
      assertEquals("FAILED", failReport.downloadStatus)
      assertFalse(afterFail.isPreview)
      assertEquals(15, afterFail.config.pistolMagSize)
      assertEquals("Public News", afterFail.announcements.first().titleEn)
    } finally {
      cacheRoot.deleteRecursively()
    }
  }

  @Test
  fun announcementsDialog_hidesOwnerPreviewForPlayers() {
    val publicContent = ActiveLiveContent(releaseVersion = 2, isPreview = false)

    // Normal player: owner preview bar must NOT exist
    composeRule.setContent {
      SavannaStrikeTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides AppLanguage.ENGLISH,
          LocalStrings provides EnglishStrings,
        ) {
          AnnouncementsDialog(
            liveContent = publicContent,
            syncState = ContentSyncState.UpToDate(2),
            onRefresh = {},
            onCancelSync = {},
            onClose = {},
            isOwner = false,
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("owner_preview_bar").assertDoesNotExist()
    composeRule.onNodeWithTag("owner_load_preview_button").assertDoesNotExist()
    composeRule.onNodeWithTag("owner_preview_mode_badge").assertDoesNotExist()
  }

  @Test
  fun announcementsDialog_ownerPreviewActive_showsBadgeReportAndTriggersCallbacks() {
    var loadClicks = 0
    var exitClicks = 0
    val previewContent = ActiveLiveContent(releaseVersion = 4, isPreview = true)
    val report = OwnerPreviewReport(
      ok = true,
      downloadStatus = "OK",
      sha256Verified = true,
      compatibilityOk = true,
      mapLoadStatus = "OK",
      assetValidationStatus = "OK",
    )

    composeRule.setContent {
      SavannaStrikeTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides AppLanguage.ENGLISH,
          LocalStrings provides EnglishStrings,
        ) {
          AnnouncementsDialog(
            liveContent = previewContent,
            syncState = ContentSyncState.UpToDate(4),
            onRefresh = {},
            onCancelSync = {},
            onClose = {},
            isOwner = true,
            ownerPreviewReport = report,
            onLoadOwnerPreview = { loadClicks++ },
            onExitOwnerPreview = { exitClicks++ },
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("owner_preview_bar", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("owner_preview_mode_badge", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("owner_preview_report_text", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("owner_load_preview_button").performClick()
    composeRule.onNodeWithTag("owner_exit_preview_button").performClick()
    assertEquals(1, loadClicks)
    assertEquals(1, exitClicks)
  }
}
