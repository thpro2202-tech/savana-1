package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.example.game.i18n.localizeDigits
import com.example.game.offline.CurrencyType
import com.example.game.offline.OfflineCatalog
import com.example.game.offline.PlayerSaveData
import com.example.game.offline.PurchaseResult
import com.example.game.offline.ShopCategory
import com.example.game.offline.ShopItem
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
fun ShopScreen(
  save: PlayerSaveData,
  inventoryOnly: Boolean = false,
  onBuyItem: (String) -> PurchaseResult,
  onEquipItem: (String) -> Unit,
  onToggleMode: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  var selectedCategory by remember { mutableStateOf(ShopCategory.WEAPON_FINISH) }
  var feedbackText by remember { mutableStateOf<String?>(null) }
  var feedbackError by remember { mutableStateOf(false) }

  val visibleItems = remember(selectedCategory, save.ownedItemIds, inventoryOnly) {
    val all = OfflineCatalog.itemsInCategory(selectedCategory)
    if (inventoryOnly) all.filter { it.id in save.ownedItemIds } else all
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CharcoalVoid)
      .testTag(if (inventoryOnly) "inventory_screen" else "shop_screen"),
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_shop_banner_1797840186076),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(CharcoalVoid.copy(alpha = 0.86f), CharcoalVoid.copy(alpha = 0.90f), CharcoalVoid.copy(alpha = 0.96f)),
          ),
        ),
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Header bar with Wallet + Toggle between Shop/Inventory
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
              .background(GunmetalDark.copy(alpha = 0.85f))
              .border(1.dp, TacticalBorder, RoundedCornerShape(8.dp))
              .testTag("shop_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isFa) "بازگشت" else "Back", tint = BoneWhite)
          }
          Text(
            text = if (inventoryOnly) {
              if (isFa) "کمد تجهیزات" else "INVENTORY"
            } else {
              if (isFa) "فروشگاه آفلاین" else "ARMORY SHOP"
            },
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = BoneWhite,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          WalletPill(coins = save.coins, tokens = save.tokens)
          Box(
            modifier = Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(GunmetalElevated)
              .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
              .clickable(onClick = onToggleMode)
              .padding(horizontal = 12.dp)
              .testTag("shop_toggle_inventory_button"),
            contentAlignment = Alignment.Center,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(
                if (inventoryOnly) Icons.Filled.ShoppingBag else Icons.Filled.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = if (inventoryOnly) {
                  if (isFa) "فروشگاه" else "SHOP"
                } else {
                  if (isFa) "کمد من (${localizeDigits("${save.ownedItemIds.size}", lang)})" else "OWNED (${save.ownedItemIds.size})"
                },
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = BoneWhite,
              )
            }
          }
        }
      }

      // Category tabs (all >= 48.dp tall!)
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(ShopCategory.entries) { cat ->
          val active = selectedCategory == cat
          Box(
            modifier = Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(if (active) MaterialTheme.colorScheme.primary else GunmetalDark.copy(alpha = 0.88f))
              .border(1.dp, if (active) MaterialTheme.colorScheme.primary else TacticalBorder, RoundedCornerShape(8.dp))
              .clickable {
                selectedCategory = cat
                feedbackText = null
              }
              .padding(horizontal = 14.dp)
              .testTag("shop_tab_${cat.name.lowercase()}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = cat.label(lang),
              fontFamily = displayFont,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              color = if (active) CharcoalVoid else BoneWhite,
            )
          }
        }
      }

      // Feedback banner on purchase/error
      feedbackText?.let { msg ->
        Text(
          text = msg,
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
          color = if (feedbackError) ThreatCrimson else OliveReady,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background((if (feedbackError) ThreatCrimson else OliveReady).copy(alpha = 0.14f))
            .border(1.dp, (if (feedbackError) ThreatCrimson else OliveReady).copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("shop_feedback_banner"),
        )
      }

      // Items grid
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 205.dp),
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
      ) {
        items(visibleItems, key = { it.id }) { item ->
          val owned = item.id in save.ownedItemIds
          val equipped = save.equippedByCategory[item.category.name] == item.id
          ShopItemCard(
            item = item,
            owned = owned,
            equipped = equipped,
            onAction = {
              if (owned) {
                onEquipItem(item.id)
                feedbackError = false
                feedbackText = if (isFa) "${item.name(lang)} فعال شد" else "${item.name(lang)} equipped"
              } else {
                when (val res = onBuyItem(item.id)) {
                  PurchaseResult.Success -> {
                    feedbackError = false
                    feedbackText = if (isFa) "${item.name(lang)} خریداری و فعال شد" else "${item.name(lang)} purchased & equipped"
                  }
                  is PurchaseResult.InsufficientFunds -> {
                    feedbackError = true
                    val curName = if (res.currency == CurrencyType.COINS) {
                      if (isFa) "سکه" else "Coins"
                    } else {
                      if (isFa) "توکن" else "Tokens"
                    }
                    feedbackText = if (isFa) "موجودی کافی نیست — ${localizeDigits("${res.needed}", lang)} $curName بیشتر لازم است"
                    else "Not enough $curName — need ${res.needed} more"
                  }
                  else -> Unit
                }
              }
            },
          )
        }
      }
    }
  }
}

@Composable
private fun ShopItemCard(
  item: ShopItem,
  owned: Boolean,
  equipped: Boolean,
  onAction: () -> Unit,
) {
  val lang = LocalAppLanguage.current
  val isFa = lang == AppLanguage.PERSIAN
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  val rarityColor = when (item.rarity) {
    3 -> HeadshotGold
    2 -> ArmorCyan
    else -> MutedSteel
  }

  Column(
    modifier = Modifier
      .clip(RoundedCornerShape(10.dp))
      .background(GunmetalDark.copy(alpha = 0.92f))
      .border(
        width = if (equipped) 1.5.dp else 1.dp,
        color = when {
          equipped -> OliveReady
          owned -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
          else -> TacticalBorder
        },
        shape = RoundedCornerShape(10.dp),
      )
      .padding(10.dp)
      .testTag("shop_item_${item.id}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    // Rich visual preview swatch using Canvas tailored per category
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(68.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(GunmetalElevated),
    ) {
      ShopItemVisualPreview(item = item, modifier = Modifier.fillMaxSize())
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(6.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(CharcoalVoid.copy(alpha = 0.8f))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Text(
          text = when (item.rarity) {
            3 -> if (isFa) "ویژه" else "ELITE"
            2 -> if (isFa) "کمیاب" else "RARE"
            else -> if (isFa) "عادی" else "STD"
          },
          fontFamily = monoFont,
          fontWeight = FontWeight.Bold,
          fontSize = 9.sp,
          color = rarityColor,
        )
      }
    }

    Text(
      text = item.name(lang),
      fontFamily = displayFont,
      fontWeight = FontWeight.Bold,
      fontSize = 14.sp,
      color = BoneWhite,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = item.desc(lang),
      fontFamily = monoFont,
      fontSize = 10.sp,
      color = MutedSteel,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    Button(
      onClick = onAction,
      enabled = !equipped,
      shape = RoundedCornerShape(7.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = when {
          equipped -> OliveReady.copy(alpha = 0.22f)
          owned -> MaterialTheme.colorScheme.primary
          item.currency == CurrencyType.TOKENS -> ArmorCyan
          else -> HeadshotGold
        },
        contentColor = if (equipped) OliveReady else CharcoalVoid,
        disabledContainerColor = OliveReady.copy(alpha = 0.18f),
        disabledContentColor = OliveReady,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .testTag("shop_action_${item.id}"),
    ) {
      when {
        equipped -> {
          Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(if (isFa) "فعال" else "EQUIPPED", fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        owned -> {
          Text(if (isFa) "استفاده" else "EQUIP", fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        else -> {
          Icon(
            if (item.currency == CurrencyType.TOKENS) Icons.Filled.Stars else Icons.Filled.MonetizationOn,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = localizeDigits("${item.price}", lang),
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun ShopItemVisualPreview(item: ShopItem, modifier: Modifier = Modifier) {
  val primary = Color(item.primaryRgb.first, item.primaryRgb.second, item.primaryRgb.third)
  val secondary = Color(item.secondaryRgb.first, item.secondaryRgb.second, item.secondaryRgb.third)

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(primary.copy(alpha = 0.30f), Color(0xFF14191F)),
        center = Offset(w * 0.5f, h * 0.5f),
        radius = w * 0.65f,
      ),
    )

    when (item.category) {
      ShopCategory.WEAPON_FINISH -> {
        // Stylized tactical pistol silhouette
        drawRoundRect(primary, Offset(w * 0.24f, h * 0.28f), Size(w * 0.52f, h * 0.20f), CornerRadius(6f, 6f))
        drawRoundRect(secondary, Offset(w * 0.30f, h * 0.48f), Size(w * 0.14f, h * 0.34f), CornerRadius(6f, 6f))
        drawRect(primary.copy(alpha = 0.85f), Offset(w * 0.38f, h * 0.20f), Size(w * 0.12f, h * 0.09f))
      }
      ShopCategory.SKIN -> {
        // Helmet & visor silhouette
        drawCircle(primary, radius = h * 0.28f, center = Offset(w * 0.5f, h * 0.46f))
        drawRoundRect(secondary, Offset(w * 0.34f, h * 0.40f), Size(w * 0.32f, h * 0.14f), CornerRadius(6f, 6f))
      }
      ShopCategory.OUTFIT -> {
        // Tactical plate carrier vest
        val path = Path().apply {
          moveTo(w * 0.34f, h * 0.16f)
          lineTo(w * 0.43f, h * 0.16f)
          lineTo(w * 0.50f, h * 0.28f)
          lineTo(w * 0.57f, h * 0.16f)
          lineTo(w * 0.66f, h * 0.16f)
          lineTo(w * 0.72f, h * 0.82f)
          lineTo(w * 0.28f, h * 0.82f)
          close()
        }
        drawPath(path, primary)
        drawRoundRect(secondary, Offset(w * 0.35f, h * 0.52f), Size(w * 0.30f, h * 0.18f), CornerRadius(4f, 4f))
      }
      ShopCategory.ACCESSORY -> {
        // Tactical gear goggles / badge
        drawRoundRect(secondary, Offset(w * 0.26f, h * 0.34f), Size(w * 0.48f, h * 0.32f), CornerRadius(12f, 12f))
        drawRoundRect(primary, Offset(w * 0.30f, h * 0.40f), Size(w * 0.18f, h * 0.20f), CornerRadius(6f, 6f))
        drawRoundRect(primary, Offset(w * 0.52f, h * 0.40f), Size(w * 0.18f, h * 0.20f), CornerRadius(6f, 6f))
      }
      ShopCategory.VFX -> {
        // Tracer streak + starburst impact
        drawLine(primary, Offset(w * 0.12f, h * 0.72f), Offset(w * 0.68f, h * 0.34f), strokeWidth = 8f)
        drawCircle(secondary, radius = h * 0.18f, center = Offset(w * 0.72f, h * 0.32f))
        drawCircle(primary, radius = h * 0.28f, center = Offset(w * 0.72f, h * 0.32f), alpha = 0.45f)
      }
      ShopCategory.THEME -> {
        // Mini UI color swatch bars
        drawRoundRect(primary, Offset(w * 0.18f, h * 0.24f), Size(w * 0.64f, h * 0.20f), CornerRadius(8f, 8f))
        drawRoundRect(secondary, Offset(w * 0.18f, h * 0.54f), Size(w * 0.40f, h * 0.18f), CornerRadius(8f, 8f))
        drawCircle(primary, radius = h * 0.10f, center = Offset(w * 0.72f, h * 0.63f))
      }
    }
  }
}

@Composable
fun WalletPill(
  coins: Int,
  tokens: Int,
  modifier: Modifier = Modifier,
) {
  val lang = LocalAppLanguage.current
  val monoFont = activeMonoFont()
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(24.dp))
      .background(GunmetalDark.copy(alpha = 0.88f))
      .border(1.dp, TacticalBorder, RoundedCornerShape(24.dp))
      .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      Box(
        modifier = Modifier.size(18.dp).clip(CircleShape).background(HeadshotGold.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = HeadshotGold, modifier = Modifier.size(14.dp))
      }
      Text(
        text = localizeDigits("$coins", lang),
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        color = HeadshotGold,
      )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      Box(
        modifier = Modifier.size(18.dp).clip(CircleShape).background(ArmorCyan.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Filled.Stars, contentDescription = null, tint = ArmorCyan, modifier = Modifier.size(14.dp))
      }
      Text(
        text = localizeDigits("$tokens", lang),
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        color = ArmorCyan,
      )
    }
  }
}
