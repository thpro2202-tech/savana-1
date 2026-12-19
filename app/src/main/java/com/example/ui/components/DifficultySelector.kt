package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.LocalStrings
import com.example.game.model.EnemyDifficulty
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.ThreatCrimson
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.tacticalSpacing

/**
 * Compact segmented difficulty selector: EASY | NORMAL | HARD (or Persian equivalents).
 * Enforces 48.dp touch targets and matches the minimal tactical arena aesthetic.
 */
@Composable
fun DifficultySelector(
  selected: EnemyDifficulty,
  onSelect: (EnemyDifficulty) -> Unit,
  modifier: Modifier = Modifier,
  itemWidth: Dp = 84.dp,
) {
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .background(GunmetalDark.copy(alpha = 0.86f))
      .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
      .padding(3.dp),
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    EnemyDifficulty.entries.forEach { diff ->
      val active = diff == selected
      val activeColor = when (diff) {
        EnemyDifficulty.EASY -> OliveReady
        EnemyDifficulty.NORMAL -> SavannaAmber
        EnemyDifficulty.HARD -> ThreatCrimson
      }
      Box(
        modifier = Modifier
          .width(itemWidth)
          .height(48.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(if (active) activeColor else CharcoalVoid.copy(alpha = 0.55f))
          .clickable { onSelect(diff) }
          .testTag("difficulty_${diff.name.lowercase()}"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = strings.difficultyLabel(diff),
          fontFamily = displayFont,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
          letterSpacing = tacticalSpacing(1.1.sp),
          maxLines = 1,
          color = if (active) CharcoalVoid else BoneWhite.copy(alpha = 0.80f),
        )
      }
    }
  }
}
