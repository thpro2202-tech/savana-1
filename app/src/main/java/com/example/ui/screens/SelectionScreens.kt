package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.formatCourseTime
import com.example.game.i18n.localizeDigits
import com.example.game.model.EnemyDifficulty
import com.example.game.offline.OfflineCatalog
import com.example.game.offline.ParkourCourseDef
import com.example.game.offline.PlayerSaveData
import com.example.game.offline.ShooterMissionDef
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.ThreatCrimson
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont

@Composable
fun ShooterMissionSelectScreen(
  save: PlayerSaveData,
  onStartMission: (ShooterMissionDef) -> Unit,
  onStartFreePlay: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CharcoalVoid)
      .testTag("mission_select_screen"),
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_mode_shooter_1797840185580),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            colors = listOf(CharcoalVoid.copy(alpha = 0.92f), CharcoalVoid.copy(alpha = 0.72f), CharcoalVoid.copy(alpha = 0.90f)),
          ),
        ),
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 20.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top header bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(GunmetalDark.copy(alpha = 0.82f))
              .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
              .testTag("mission_select_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isFa) "بازگشت" else "Back", tint = BoneWhite)
          }
          Column {
            Text(
              text = if (isFa) "مأموریت‌های تیراندازی" else "SHOOTER MISSIONS",
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 22.sp,
              color = BoneWhite,
            )
            Text(
              text = if (isFa) "${localizeDigits("${save.completedMissionIds.size}", lang)} از ${localizeDigits("${OfflineCatalog.shooterMissions.size}", lang)} مأموریت تکمیل شده"
              else "${save.completedMissionIds.size} / ${OfflineCatalog.shooterMissions.size} COMPLETED",
              fontFamily = monoFont,
              fontSize = 11.sp,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        Button(
          onClick = onStartFreePlay,
          shape = RoundedCornerShape(8.dp),
          colors = ButtonDefaults.buttonColors(containerColor = GunmetalElevated, contentColor = BoneWhite),
          modifier = Modifier
            .height(48.dp)
            .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
            .testTag("shooter_freeplay_button"),
        ) {
          Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isFa) "تمرین آزاد" else "FREE PLAY",
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
      }

      // Horizontal mission cards deck
      LazyRow(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        items(OfflineCatalog.shooterMissions, key = { it.id }) { mission ->
          val completed = mission.id in save.completedMissionIds
          val diffColor = when (mission.difficulty) {
            EnemyDifficulty.EASY -> OliveReady
            EnemyDifficulty.NORMAL -> MaterialTheme.colorScheme.primary
            EnemyDifficulty.HARD -> ThreatCrimson
          }
          val bestTime = save.missionBestTimesSec[mission.id] ?: 0f

          Column(
            modifier = Modifier
              .width(232.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(GunmetalDark.copy(alpha = 0.90f))
              .border(
                width = if (completed) 1.5.dp else 1.dp,
                color = if (completed) OliveReady.copy(alpha = 0.7f) else TacticalBorder,
                shape = RoundedCornerShape(12.dp),
              )
              .clickable { onStartMission(mission) }
              .padding(14.dp)
              .testTag("mission_card_${mission.id}"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isFa) "مأموریت ${localizeDigits("${mission.order}", lang)}" else "MISSION ${mission.order}",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = MutedSteel,
              )
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (completed) {
                  Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OliveReady, modifier = Modifier.size(16.dp))
                }
                Text(
                  text = when (mission.difficulty) {
                    EnemyDifficulty.EASY -> if (isFa) "آسان" else "EASY"
                    EnemyDifficulty.NORMAL -> if (isFa) "متوسط" else "NORMAL"
                    EnemyDifficulty.HARD -> if (isFa) "سخت" else "HARD"
                  },
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.sp,
                  color = diffColor,
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(diffColor.copy(alpha = 0.16f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }

            Text(
              text = mission.name(lang),
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 17.sp,
              color = BoneWhite,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = mission.briefing(lang),
              fontFamily = monoFont,
              fontSize = 11.sp,
              color = MutedSteel,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )

            // Objectives summary
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalElevated.copy(alpha = 0.85f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = if (isFa) "${localizeDigits("${mission.targetKills}", lang)} حذف" else "${mission.targetKills} KILLS",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = BoneWhite,
              )
              Text(
                text = if (isFa) "${localizeDigits("${mission.targetPlates}", lang)} هدف" else "${mission.targetPlates} TARGETS",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
              )
            }

            // Rewards row
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
              RewardChip(icon = Icons.Filled.MonetizationOn, value = localizeDigits("${mission.rewardCoins}", lang), tint = HeadshotGold)
              RewardChip(icon = Icons.Filled.Stars, value = localizeDigits("${mission.rewardTokens}", lang), tint = ArmorCyan)
              if (bestTime > 0f) {
                Text(
                  text = formatCourseTime(bestTime, lang),
                  fontFamily = monoFont,
                  fontSize = 10.sp,
                  color = OliveReady,
                )
              }
            }

            Button(
              onClick = { onStartMission(mission) },
              shape = RoundedCornerShape(8.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = CharcoalVoid,
              ),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = if (isFa) "شروع" else "DEPLOY",
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun ParkourCourseSelectScreen(
  save: PlayerSaveData,
  onStartCourse: (ParkourCourseDef) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CharcoalVoid)
      .testTag("course_select_screen"),
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_mode_parkour_1797840185636),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            colors = listOf(CharcoalVoid.copy(alpha = 0.90f), CharcoalVoid.copy(alpha = 0.68f), CharcoalVoid.copy(alpha = 0.90f)),
          ),
        ),
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 20.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(GunmetalDark.copy(alpha = 0.82f))
            .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
            .testTag("course_select_back_button"),
        ) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isFa) "بازگشت" else "Back", tint = BoneWhite)
        }
        Column {
          Text(
            text = if (isFa) "مسیرهای پارکور" else "PARKOUR COURSES",
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = BoneWhite,
          )
          Text(
            text = if (isFa) "${localizeDigits("${save.completedCourseIds.size}", lang)} از ${localizeDigits("${OfflineCatalog.parkourCourses.size}", lang)} مسیر تکمیل شده"
            else "${save.completedCourseIds.size} / ${OfflineCatalog.parkourCourses.size} COMPLETED",
            fontFamily = monoFont,
            fontSize = 11.sp,
            color = OliveReady,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OfflineCatalog.parkourCourses.forEach { course ->
          val completed = course.id in save.completedCourseIds
          val bestTime = save.parkourBestTimesSec[course.id] ?: 0f
          val badgeColor = when (course.difficultyLabelEn) {
            "EASY" -> OliveReady
            "HARD" -> ThreatCrimson
            else -> MaterialTheme.colorScheme.primary
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .background(GunmetalDark.copy(alpha = 0.90f))
              .border(
                width = if (completed) 1.5.dp else 1.dp,
                color = if (completed) OliveReady.copy(alpha = 0.72f) else TacticalBorder,
                shape = RoundedCornerShape(12.dp),
              )
              .clickable { onStartCourse(course) }
              .padding(14.dp)
              .testTag("course_card_${course.id}"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Filled.DirectionsRun, contentDescription = null, tint = OliveReady, modifier = Modifier.size(22.dp))
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (completed) {
                  Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OliveReady, modifier = Modifier.size(16.dp))
                }
                Text(
                  text = course.difficultyLabel(lang),
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 10.sp,
                  color = badgeColor,
                  modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }

            Text(
              text = course.name(lang),
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = BoneWhite,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = course.desc(lang),
              fontFamily = monoFont,
              fontSize = 11.sp,
              color = MutedSteel,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalElevated.copy(alpha = 0.85f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Flag, contentDescription = null, tint = OliveReady, modifier = Modifier.size(14.dp))
                Text(
                  text = localizeDigits("${course.checkpointCount}", lang),
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.sp,
                  color = BoneWhite,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(
                  text = if (bestTime > 0f) formatCourseTime(bestTime, lang) else formatCourseTime(course.parTimeSec, lang),
                  fontFamily = monoFont,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.sp,
                  color = if (bestTime > 0f) OliveReady else MutedSteel,
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
              RewardChip(icon = Icons.Filled.MonetizationOn, value = localizeDigits("${course.rewardCoins}", lang), tint = HeadshotGold)
              RewardChip(icon = Icons.Filled.Stars, value = localizeDigits("${course.rewardTokens}", lang), tint = ArmorCyan)
            }

            Button(
              onClick = { onStartCourse(course) },
              shape = RoundedCornerShape(8.dp),
              colors = ButtonDefaults.buttonColors(containerColor = OliveReady, contentColor = CharcoalVoid),
              modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = if (isFa) "دویدن" else "RUN COURSE",
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun RewardChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  value: String,
  tint: Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
    Text(
      text = value,
      fontFamily = activeMonoFont(),
      fontWeight = FontWeight.Bold,
      fontSize = 12.sp,
      color = tint,
    )
  }
}
