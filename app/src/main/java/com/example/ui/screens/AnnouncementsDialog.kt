package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.content.ActiveLiveContent
import com.example.game.content.ContentSyncState
import com.example.game.content.OwnerPreviewReport
import com.example.game.content.PublishedAnnouncementDto
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.localizeDigits
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AnnouncementsDialog(
  liveContent: ActiveLiveContent,
  syncState: ContentSyncState,
  onRefresh: () -> Unit,
  onCancelSync: () -> Unit,
  onClose: () -> Unit,
  isOwner: Boolean = false,
  ownerPreviewReport: OwnerPreviewReport? = null,
  onLoadOwnerPreview: () -> Unit = {},
  onExitOwnerPreview: () -> Unit = {},
) {
  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val dir = if (lang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  CompositionLocalProvider(LocalLayoutDirection provides dir) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(CharcoalVoid.copy(alpha = 0.84f))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .clickable(onClick = onClose),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 640.dp)
          .fillMaxWidth(0.88f)
          .heightIn(max = 336.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(GunmetalSurface)
          .border(1.5.dp, SavannaAmber.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
          .clickable(enabled = false) {}
          .padding(14.dp)
          .testTag("announcements_dialog"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Campaign, contentDescription = null, tint = SavannaAmber, modifier = Modifier.size(20.dp))
            Text(
              text = strings.announcementsTitle,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              letterSpacing = tacticalSpacing(1.4.sp),
              color = SavannaAmber,
            )
            if (liveContent.isPreview) {
              Text(
                text = strings.previewModeBadge,
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = CharcoalVoid,
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(HeadshotGold)
                  .padding(horizontal = 6.dp, vertical = 2.dp)
                  .testTag("owner_preview_mode_badge"),
              )
            } else if (liveContent.releaseVersion > 0) {
              Text(
                text = strings.contentUpToDate(liveContent.releaseVersion),
                fontFamily = monoFont,
                fontSize = 10.sp,
                color = OliveReady,
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(GunmetalDark)
                  .padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (syncState is ContentSyncState.Downloading || syncState is ContentSyncState.Checking) {
              Box(
                modifier = Modifier
                  .height(48.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .clickable(onClick = onCancelSync)
                  .padding(horizontal = 10.dp)
                  .testTag("announcements_cancel_sync_button"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = strings.cancelSync,
                  fontFamily = displayFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  color = SavannaAmber,
                )
              }
            } else {
              IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("announcements_refresh_button"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = strings.retrySync, tint = ArmorCyan)
              }
            }

            IconButton(
              onClick = onClose,
              modifier = Modifier.testTag("close_announcements_dialog"),
            ) {
              Icon(Icons.Filled.Close, contentDescription = strings.close, tint = BoneWhite)
            }
          }
        }

        if (syncState is ContentSyncState.Downloading) {
          Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(
              text = "${strings.contentSyncing} ${syncState.currentName}",
              fontFamily = monoFont,
              fontSize = 10.sp,
              color = ArmorCyan,
            )
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
              progress = { syncState.progress.coerceIn(0.05f, 1f) },
              modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
              color = ArmorCyan,
              trackColor = GunmetalDark,
            )
          }
        }

        if (isOwner) {
          OwnerPreviewBar(
            isPreviewActive = liveContent.isPreview,
            report = ownerPreviewReport,
            onLoadPreview = onLoadOwnerPreview,
            onExitPreview = onExitOwnerPreview,
          )
        }

        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (liveContent.activeParkourMapMeta != null || liveContent.activeShooterMapMeta != null) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalDark)
                .border(1.dp, ArmorCyan.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.Map, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(16.dp))
              val mapLabels = buildList {
                liveContent.activeShooterMapMeta?.let { m ->
                  val name = if (lang == AppLanguage.PERSIAN) m.displayNameFa else m.displayNameEn
                  add("${strings.shooterTitle}: $name")
                }
                liveContent.activeParkourMapMeta?.let { m ->
                  val name = if (lang == AppLanguage.PERSIAN) m.displayNameFa else m.displayNameEn
                  add("${strings.parkourTitle}: $name")
                }
              }.joinToString("  •  ")
              Text(
                text = "${strings.liveMapBadge}: $mapLabels",
                fontFamily = displayFont,
                fontSize = 12.sp,
                color = BoneWhite,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (liveContent.announcements.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalDark)
                .padding(18.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = strings.noAnnouncements,
                fontFamily = displayFont,
                fontSize = 13.sp,
                color = MutedSteel,
              )
            }
          } else {
            liveContent.announcements.forEach { ann ->
              AnnouncementCard(
                item = ann,
                bannerPath = ann.bannerSha256?.lowercase()?.let { liveContent.bannerPathsBySha[it] },
                language = lang,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun OwnerPreviewBar(
  isPreviewActive: Boolean,
  report: OwnerPreviewReport?,
  onLoadPreview: () -> Unit,
  onExitPreview: () -> Unit,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(bottom = 8.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(GunmetalDark)
      .border(1.dp, HeadshotGold.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp)
      .testTag("owner_preview_bar"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = strings.ownerPreviewHint,
        fontFamily = displayFont,
        fontSize = 11.sp,
        color = BoneWhite.copy(alpha = 0.85f),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .testTag("owner_load_preview_button")
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(HeadshotGold.copy(alpha = 0.18f))
            .border(1.dp, HeadshotGold.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
            .clickable(onClick = onLoadPreview)
            .padding(horizontal = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = strings.loadOwnerPreview,
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = HeadshotGold,
          )
        }

        if (isPreviewActive) {
          Box(
            modifier = Modifier
              .testTag("owner_exit_preview_button")
              .height(48.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(GunmetalSurface)
              .border(1.dp, ArmorCyan.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
              .clickable(onClick = onExitPreview)
              .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = strings.exitOwnerPreview,
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 11.sp,
              color = ArmorCyan,
            )
          }
        }
      }
    }

    if (report != null) {
      val statusColor = if (report.ok) OliveReady else SavannaAmber
      val summary = buildString {
        append("DL: ${report.downloadStatus}")
        append(" • SHA256: ${if (report.sha256Verified) "OK" else "FAIL"}")
        append(" • Compat: ${if (report.compatibilityOk) "OK" else "MISMATCH"}")
        append(" • Map: ${report.mapLoadStatus}")
        append(" • Assets: ${report.assetValidationStatus}")
        if (!report.errorDetails.isNullOrBlank()) {
          append(" • ${report.errorDetails}")
        }
      }
      Text(
        text = summary,
        fontFamily = monoFont,
        fontSize = 10.sp,
        color = statusColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("owner_preview_report_text"),
      )
    }
  }
}

@Composable
private fun AnnouncementCard(
  item: PublishedAnnouncementDto,
  bannerPath: String?,
  language: AppLanguage,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  val isEvent = item.kind.equals("event", ignoreCase = true)
  val isUpdate = item.kind.equals("update", ignoreCase = true)
  val accent = when {
    isEvent -> HeadshotGold
    isUpdate -> ArmorCyan
    else -> OliveReady
  }
  val kindLabel = when {
    isEvent -> strings.eventBadge
    isUpdate -> strings.updateBadge
    else -> strings.newsBadge
  }

  val title = if (language == AppLanguage.PERSIAN) item.titleFa.ifBlank { item.titleEn } else item.titleEn.ifBlank { item.titleFa }
  val body = if (language == AppLanguage.PERSIAN) item.bodyFa.ifBlank { item.bodyEn } else item.bodyEn.ifBlank { item.bodyFa }

  val bannerBitmap: ImageBitmap? = remember(bannerPath) {
    bannerPath?.let { decodeSampledBannerBitmap(it) }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(6.dp))
      .background(GunmetalDark)
      .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
      .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (bannerBitmap != null) {
      Image(
        bitmap = bannerBitmap,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp)
          .clip(RoundedCornerShape(4.dp)),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        if (isEvent) {
          Icon(Icons.Filled.Event, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
        }
        Text(
          text = title,
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          color = BoneWhite,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = kindLabel,
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        color = accent,
        modifier = Modifier
          .clip(RoundedCornerShape(4.dp))
          .background(accent.copy(alpha = 0.14f))
          .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      )
    }

    Text(
      text = body,
      fontFamily = displayFont,
      fontSize = 12.sp,
      lineHeight = 18.sp,
      color = BoneWhite.copy(alpha = 0.88f),
    )

    if (isEvent && (item.startsAt != null || item.endsAt != null)) {
      val df = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
      val startTxt = item.startsAt?.let { df.format(Date(it)) } ?: "-"
      val endTxt = item.endsAt?.let { df.format(Date(it)) } ?: "-"
      Text(
        text = localizeDigits("$startTxt -> $endTxt", language),
        fontFamily = monoFont,
        fontSize = 10.sp,
        color = MutedSteel,
      )
    }
  }
}

private fun decodeSampledBannerBitmap(path: String): ImageBitmap? {
  return runCatching {
    val file = File(path)
    if (!file.exists() || file.length() <= 0L) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 960 || bounds.outHeight / sample > 540) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
  }.getOrNull()
}
