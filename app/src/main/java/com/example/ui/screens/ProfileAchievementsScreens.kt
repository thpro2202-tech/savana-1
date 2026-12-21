package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.AppLanguage
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.formatCourseTime
import com.example.game.i18n.localizeDigits
import com.example.game.offline.AchievementDef
import com.example.game.offline.OfflineCatalog
import com.example.game.offline.PlayerSaveData
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.HeadshotGold
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont

@Composable
fun ProfileScreen(
  save: PlayerSaveData,
  onSaveNickname: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()
  val focusManager = LocalFocusManager.current

  var nicknameDraft by remember(save.nickname) { mutableStateOf(save.nickname) }
  var savedBadge by remember { mutableStateOf(false) }

  val xpNeed = OfflineCatalog.xpRequiredForLevel(save.level).coerceAtLeast(1)
  val xpProgress = (save.xp.toFloat() / xpNeed.toFloat()).coerceIn(0f, 1f)

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CharcoalVoid)
      .imePadding()
      .testTag("profile_screen"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
              .background(GunmetalDark)
              .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
              .testTag("profile_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isFa) "بازگشت" else "Back", tint = BoneWhite)
          }
          Text(
            text = if (isFa) "پروفایل و کیف پول" else "PROFILE & WALLET",
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = BoneWhite,
          )
        }
        WalletPill(coins = save.coins, tokens = save.tokens)
      }

      Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Left card: Nickname editor + Level/XP
        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(GunmetalDark)
            .border(1.dp, TacticalBorder, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isFa) "سطح ${localizeDigits("${save.level}", lang)}" else "LEVEL ${save.level}",
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = BoneWhite,
              )
              Text(
                text = "${localizeDigits("${save.xp}", lang)} / ${localizeDigits("$xpNeed", lang)} XP",
                fontFamily = monoFont,
                fontSize = 11.sp,
                color = MutedSteel,
              )
            }
          }

          LinearProgressIndicator(
            progress = { xpProgress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = GunmetalElevated,
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )

          OutlinedTextField(
            value = nicknameDraft,
            onValueChange = {
              nicknameDraft = it.take(PlayerSaveData.MAX_NICKNAME_LENGTH)
              savedBadge = false
            },
            label = {
              Text(if (isFa) "نام مستعار بازیکن" else "PLAYER NICKNAME", fontFamily = monoFont, fontSize = 11.sp)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
              onSaveNickname(nicknameDraft)
              savedBadge = true
              focusManager.clearFocus()
            }),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = TacticalBorder,
              focusedTextColor = BoneWhite,
              unfocusedTextColor = BoneWhite,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_nickname_input"),
          )

          Button(
            onClick = {
              onSaveNickname(nicknameDraft)
              savedBadge = true
              focusManager.clearFocus()
            },
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = CharcoalVoid),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("profile_save_nickname_button"),
          ) {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (savedBadge) {
                if (isFa) "ذخیره شد" else "SAVED"
              } else {
                if (isFa) "ذخیره نام" else "SAVE NAME"
              },
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
          }
        }

        // Right card: Stats & Parkour best records
        Column(
          modifier = Modifier
            .weight(1.1f)
            .clip(RoundedCornerShape(12.dp))
            .background(GunmetalDark)
            .border(1.dp, TacticalBorder, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = if (isFa) "آمار و رکوردها" else "COMBAT & RECORDS",
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.primary,
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(label = if (isFa) "حذف‌ها" else "KILLS", value = localizeDigits("${save.totalKills}", lang), modifier = Modifier.weight(1f))
            StatTile(label = if (isFa) "هدشات" else "HEADSHOTS", value = localizeDigits("${save.totalHeadshots}", lang), modifier = Modifier.weight(1f))
            StatTile(label = if (isFa) "اهداف" else "TARGETS", value = localizeDigits("${save.totalTargetsHit}", lang), modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
              label = if (isFa) "مأموریت" else "MISSIONS",
              value = localizeDigits("${save.completedMissionIds.size}/${OfflineCatalog.shooterMissions.size}", lang),
              modifier = Modifier.weight(1f),
            )
            StatTile(
              label = if (isFa) "آیتم‌ها" else "ITEMS",
              value = localizeDigits("${save.ownedItemIds.size}/${OfflineCatalog.shopItems.size}", lang),
              modifier = Modifier.weight(1f),
            )
            StatTile(
              label = if (isFa) "کل سکه" else "EARNED",
              value = localizeDigits("${save.totalCoinsEarned}", lang),
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = if (isFa) "بهترین زمان‌های پارکور" else "PARKOUR BEST TIMES",
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = OliveReady,
          )
          OfflineCatalog.parkourCourses.forEach { course ->
            val best = save.parkourBestTimesSec[course.id] ?: 0f
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalElevated)
                .padding(horizontal = 10.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(course.name(lang), fontFamily = monoFont, fontSize = 11.sp, color = BoneWhite)
              Text(
                text = if (best > 0f) formatCourseTime(best, lang) else "—",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (best > 0f) OliveReady else MutedSteel,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(GunmetalElevated)
      .padding(horizontal = 8.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(value, fontFamily = activeDisplayFont(), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = BoneWhite)
    Text(label, fontFamily = activeMonoFont(), fontSize = 9.sp, color = MutedSteel)
  }
}

@Composable
fun AchievementsScreen(
  save: PlayerSaveData,
  progressOf: (AchievementDef) -> Int,
  onClaim: (String) -> Unit,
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
      .testTag("achievements_screen"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
              .background(GunmetalDark)
              .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
              .testTag("achievements_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isFa) "بازگشت" else "Back", tint = BoneWhite)
          }
          Column {
            Text(
              text = if (isFa) "دستاوردها" else "ACHIEVEMENTS",
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 20.sp,
              color = BoneWhite,
            )
            Text(
              text = if (isFa) "${localizeDigits("${save.unlockedAchievementIds.size}", lang)} از ${localizeDigits("${OfflineCatalog.achievements.size}", lang)} باز شده"
              else "${save.unlockedAchievementIds.size} / ${OfflineCatalog.achievements.size} UNLOCKED",
              fontFamily = monoFont,
              fontSize = 11.sp,
              color = HeadshotGold,
            )
          }
        }
        WalletPill(coins = save.coins, tokens = save.tokens)
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp),
      ) {
        items(OfflineCatalog.achievements, key = { it.id }) { ach ->
          val current = progressOf(ach).coerceAtMost(ach.targetValue)
          val unlocked = ach.id in save.unlockedAchievementIds
          val claimed = ach.id in save.claimedAchievementIds
          val ratio = (current.toFloat() / ach.targetValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(GunmetalDark)
              .border(
                width = if (unlocked && !claimed) 1.5.dp else 1.dp,
                color = when {
                  unlocked && !claimed -> HeadshotGold
                  claimed -> OliveReady.copy(alpha = 0.5f)
                  else -> TacticalBorder
                },
                shape = RoundedCornerShape(10.dp),
              )
              .padding(12.dp)
              .testTag("achievement_row_${ach.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              if (claimed) Icons.Filled.CheckCircle else Icons.Filled.EmojiEvents,
              contentDescription = null,
              tint = when {
                claimed -> OliveReady
                unlocked -> HeadshotGold
                else -> MutedSteel
              },
              modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(ach.name(lang), fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = BoneWhite)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  RewardChip(Icons.Filled.MonetizationOn, localizeDigits("${ach.rewardCoins}", lang), HeadshotGold)
                  RewardChip(Icons.Filled.Stars, localizeDigits("${ach.rewardTokens}", lang), ArmorCyan)
                }
              }
              Text(ach.desc(lang), fontFamily = monoFont, fontSize = 11.sp, color = MutedSteel)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                  progress = { ratio },
                  color = if (unlocked) OliveReady else MaterialTheme.colorScheme.primary,
                  trackColor = GunmetalElevated,
                  modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Text(
                  text = "${localizeDigits("$current", lang)}/${localizeDigits("${ach.targetValue}", lang)}",
                  fontFamily = monoFont,
                  fontSize = 10.sp,
                  color = BoneWhite,
                )
              }
            }

            if (unlocked && !claimed) {
              Button(
                onClick = { onClaim(ach.id) },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HeadshotGold, contentColor = CharcoalVoid),
                modifier = Modifier.height(48.dp).testTag("claim_achievement_${ach.id}"),
              ) {
                Text(if (isFa) "دریافت" else "CLAIM", fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}
