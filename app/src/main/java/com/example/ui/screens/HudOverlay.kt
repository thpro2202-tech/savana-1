package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.i18n.LocalAppLanguage
import com.example.game.i18n.LocalStrings
import com.example.game.i18n.localizeDigits
import com.example.game.input.SmartShootController
import com.example.game.model.GameMode
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.network.SocketConnectionState
import com.example.game.network.WsPlayerDto
import com.example.game.tutorial.TutorialHighlight
import com.example.ui.components.MinimalCrosshairOverlay
import com.example.ui.components.VirtualJoystick
import com.example.ui.theme.ArmorCyan
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CharcoalVoid
import com.example.ui.theme.GunmetalDark
import com.example.ui.theme.GunmetalElevated
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OliveReady
import com.example.ui.theme.SavannaAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.ThreatCrimson
import com.example.ui.theme.activeDisplayFont
import com.example.ui.theme.activeMonoFont
import com.example.ui.theme.tacticalSpacing

/**
 * Minimal professional Pistol Parkour FPS HUD:
 * - Crosshair + Reload progress arc + Hit marker
 * - Health bar
 * - Pistol Ammunition counter + Optic ADS indicator + Reload indicator
 * - Pause button
 * - Complete landscape mobile controls: Joystick (always-run), Right-side look, Dual-function Shoot/ADS, Jump, Slide, Reload
 */
@Composable
fun HudOverlay(
  hud: HudSnapshot,
  settings: GameSettings,
  onMove: (Float, Float) -> Unit,
  onLookDelta: (Float, Float) -> Unit,
  onShootDown: (Long) -> Unit,
  onShootUp: (Long) -> Unit,
  onShootCancel: (Long?) -> Unit,
  onReload: () -> Unit,
  onJump: () -> Unit,
  onSlide: () -> Unit,
  onPause: () -> Unit,
  modifier: Modifier = Modifier,
  tutorialHighlight: TutorialHighlight = TutorialHighlight.NONE,
  pingMs: Int? = null,
  socketState: SocketConnectionState = SocketConnectionState.DISCONNECTED,
  roomPlayers: List<WsPlayerDto> = emptyList(),
  onSwitchWeapon: () -> Unit = {},
) {
  val btnScale = settings.buttonScale.coerceIn(0.75f, 1.35f)
  val hudAlpha = settings.hudOpacity.coerceIn(0.35f, 1f)
  val currentOnLookDelta by rememberUpdatedState(onLookDelta)
  val currentIsAds by rememberUpdatedState(hud.isAds)
  val currentIsReloading by rememberUpdatedState(hud.reloading)
  val currentOnShootDown by rememberUpdatedState(onShootDown)
  val currentOnShootUp by rememberUpdatedState(onShootUp)
  val currentOnShootCancel by rememberUpdatedState(onShootCancel)
  var shootHeld by remember { mutableStateOf(false) }

  val lang = LocalAppLanguage.current
  val strings = LocalStrings.current
  val displayFont = activeDisplayFont()
  val monoFont = activeMonoFont()

  DisposableEffect(Unit) {
    onDispose {
      shootHeld = false
      currentOnShootCancel(null)
    }
  }

  // Keep functional HUD control layout LTR (joystick bottom-left, fire/jump/slide bottom-right)
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(modifier = modifier.fillMaxSize()) {
    // Independent multitouch camera look surface: never blocks or locks out when SHOOT/joystick are held
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
          awaitPointerEventScope {
            var activeLookPointerId: PointerId? = null
            while (true) {
              val ev = awaitPointerEvent()
              val activeId = activeLookPointerId
              if (activeId != null) {
                val ch = ev.changes.firstOrNull { it.id == activeId }
                if (ch == null || !ch.pressed || ch.isConsumed) {
                  activeLookPointerId = null
                } else {
                  val d = ch.positionChange()
                  ch.consume()
                  if (d.x != 0f || d.y != 0f) {
                    currentOnLookDelta(d.x, d.y)
                  }
                }
              }
              if (activeLookPointerId == null) {
                val nextDown = ev.changes.firstOrNull {
                  it.pressed &&
                    !it.previousPressed &&
                    !it.isConsumed &&
                    it.position.x >= size.width * 0.24f
                }
                if (nextDown != null) {
                  activeLookPointerId = nextDown.id
                  nextDown.consume()
                }
              }
            }
          }
        },
    )

    // Minimal crosshair + hitmarker + circular reload arc + directional lock-on arc
    MinimalCrosshairOverlay(hud = hud)

    // Subtle crimson edge wash when hit by enemy fire
    if (hud.damageFlashAlpha > 0.02f) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ThreatCrimson.copy(alpha = (hud.damageFlashAlpha * 0.28f).coerceAtMost(0.32f))),
      )
    }

    // Safe-area HUD chrome
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      // ---- TOP-LEFT: Mode / Mission Badge + HP + FPS + KO ----
      Column(
        modifier = Modifier
          .align(Alignment.TopStart)
          .alpha(hudAlpha),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (hud.activeMissionId != null || hud.extremeModeId != null) {
            val hpRatio = if (hud.playerMaxHp > 0) {
              (hud.playerHp.toFloat() / hud.playerMaxHp.toFloat()).coerceIn(0f, 1f)
            } else {
              1f
            }
            val hpColor = when {
              hpRatio > 0.55f -> OliveReady
              hpRatio > 0.25f -> SavannaAmber
              else -> ThreatCrimson
            }
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.80f))
                .border(1.dp, hpColor.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("hud_health_bar"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = if (lang == com.example.game.i18n.AppLanguage.PERSIAN) "سلامتی" else "HP",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = hpColor,
              )
              LinearProgressIndicator(
                progress = { hpRatio },
                color = hpColor,
                trackColor = CharcoalVoid,
                modifier = Modifier
                  .width(68.dp)
                  .height(6.dp)
                  .clip(RoundedCornerShape(3.dp)),
              )
              Text(
                text = localizeDigits("${hud.playerHp}", lang),
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = BoneWhite,
              )
            }
          } else {
            Text(
              text = strings.oneShotBadge,
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = ThreatCrimson,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.72f))
                .border(1.dp, ThreatCrimson.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }

          if (settings.showFps) {
            Text(
              text = strings.fpsSuffix(hud.fps),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (hud.fps >= 45) OliveReady else SavannaAmber,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.68f))
                .padding(horizontal = 7.dp, vertical = 4.dp),
            )
          }

          if (hud.activeMissionId == null) {
            Text(
              text = strings.koBadge(hud.enemiesDefeated),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = SavannaAmber,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.68f))
                .border(1.dp, TacticalBorder.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp),
            )
          }

          if (hud.spawnProtectionActive) {
            Text(
              text = strings.shieldBadge,
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = OliveReady,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.72f))
                .border(1.dp, OliveReady.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp),
            )
          }

          if (hud.mode == GameMode.MULTIPLAYER && pingMs != null) {
            Text(
              text = strings.pingLabel(pingMs),
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (pingMs <= 120) ArmorCyan else SavannaAmber,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(GunmetalDark.copy(alpha = 0.72f))
                .border(1.dp, ArmorCyan.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp)
                .testTag("hud_ping_badge"),
            )
          }
        }

        if (hud.activeMissionId != null) {
          val killsDone = hud.enemiesDefeated >= hud.missionGoalKills
          val targetsDone = hud.targetsHit >= hud.missionGoalTargets
          val isFa = lang == com.example.game.i18n.AppLanguage.PERSIAN
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(GunmetalDark.copy(alpha = 0.76f))
              .border(1.dp, SavannaAmber.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp)
              .testTag("hud_mission_objectives"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = if (isFa) {
                "حذف: ${localizeDigits("${hud.enemiesDefeated}/${hud.missionGoalKills}", lang)}"
              } else {
                "KO ${hud.enemiesDefeated}/${hud.missionGoalKills}"
              },
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (killsDone) OliveReady else SavannaAmber,
            )
            Text(
              text = if (isFa) {
                "سیبل: ${localizeDigits("${hud.targetsHit}/${hud.missionGoalTargets}", lang)}"
              } else {
                "TGT ${hud.targetsHit}/${hud.missionGoalTargets}"
              },
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = if (targetsDone) OliveReady else ArmorCyan,
            )
          }
        }

        // Extreme mode tactical telemetry row (Weapon tier, timer, score, wave, accuracy, zones)
        if (hud.extremeModeId != null) {
          val extMode = com.example.game.modes.ExtremeGameMode.byId(hud.extremeModeId)
          val isFa = lang == com.example.game.i18n.AppLanguage.PERSIAN
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(GunmetalDark.copy(alpha = 0.80f))
              .border(1.dp, Color(extMode?.accentHex ?: 0xFFF59E0B).copy(alpha = 0.6f), RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp)
              .testTag("hud_extreme_telemetry"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = if (hud.weaponTierTotal > 1) "${hud.activeWeaponName} [${hud.weaponTierIndex + 1}/${hud.weaponTierTotal}]" else hud.activeWeaponName,
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 9.sp,
              color = ArmorCyan,
            )
            if (hud.matchTimeRemainingSec > 0f) {
              val sec = hud.matchTimeRemainingSec.toInt()
              val m = sec / 60
              val s = sec % 60
              Text(
                text = localizeDigits(String.format(java.util.Locale.US, "%d:%02d", m, s), lang),
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = if (sec <= 15) ThreatCrimson else SavannaAmber,
              )
            }
            if (hud.scoreLimit > 0 && (extMode == com.example.game.modes.ExtremeGameMode.TEAM_DEATHMATCH || extMode == com.example.game.modes.ExtremeGameMode.DOMINATION)) {
              Text(
                text = localizeDigits("B ${hud.teamBlueScore} : ${hud.teamRedScore} R", lang),
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = BoneWhite,
              )
            }
            if (hud.waveTotal > 0) {
              Text(
                text = if (isFa) "موج ${localizeDigits("${hud.waveNumber}/${hud.waveTotal}", lang)}" else "W${hud.waveNumber}/${hud.waveTotal}",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = OliveReady,
              )
            }
            if (hud.zonesSummary.isNotEmpty()) {
              Text(
                text = hud.zonesSummary,
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = SavannaAmber,
              )
            }
            if (hud.shotsFired > 0) {
              Text(
                text = localizeDigits("${hud.accuracyPct}%", lang),
                fontFamily = monoFont,
                fontSize = 9.sp,
                color = MutedSteel,
              )
            }
          }
          // Compact tactical minimap
          if (hud.minimapDots.isNotEmpty()) {
            Box(
              modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(CharcoalVoid.copy(alpha = 0.72f))
                .border(1.dp, ArmorCyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .testTag("hud_tactical_minimap"),
            ) {
              Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawLine(Color(0x33FFFFFF), Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1f)
                drawLine(Color(0x33FFFFFF), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1f)
                for (dot in hud.minimapDots) {
                  val dx = cx + dot.relX * (size.width * 0.44f)
                  val dy = cy + dot.relZ * (size.height * 0.44f)
                  val col = when (dot.kind) {
                    0 -> Color(0xFF38BDF8) // ally
                    1 -> Color(0xFFEF4444) // enemy
                    3 -> Color(0xFFFBBF24) // neutral zone
                    4 -> Color(0xFF38BDF8) // blue zone
                    5 -> Color(0xFFEF4444) // red zone
                    6 -> Color(0xFFDC2626) // boss
                    else -> Color(0xFFE2E8F0)
                  }
                  val rad = when (dot.kind) {
                    6 -> 5.5f
                    3, 4, 5 -> 5f
                    else -> 3.5f
                  }
                  drawCircle(col, radius = rad, center = Offset(dx, dy))
                }
                val px = cx + hud.playerMinimapX * (size.width * 0.44f)
                val py = cy + hud.playerMinimapZ * (size.height * 0.44f)
                drawCircle(Color(0xFF22C55E), radius = 4.2f, center = Offset(px, py))
              }
            }
          }
          if (extMode == com.example.game.modes.ExtremeGameMode.TRAINING_RANGE) {
            Box(
              modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(GunmetalDark.copy(alpha = 0.86f))
                .border(1.dp, ArmorCyan.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                .clickable(onClick = onSwitchWeapon)
                .padding(horizontal = 10.dp)
                .testTag("hud_switch_weapon_button"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = if (isFa) "تعویض سلاح" else "SWITCH WEAPON",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = ArmorCyan,
              )
            }
          }
        }
      }

      // ---- TOP-CENTER: Subtle state feedback pill (TARGETED / OPTIC / SLIDE / VAULT / BULLSEYE / MULTIPLAYER) ----
      Column(
        modifier = Modifier.align(Alignment.TopCenter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (hud.mode == GameMode.MULTIPLAYER && roomPlayers.isNotEmpty()) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(GunmetalDark.copy(alpha = 0.76f))
              .border(1.dp, TacticalBorder.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            roomPlayers.sortedByDescending { it.kills }.take(4).forEach { p ->
              Text(
                text = "${p.displayName.take(8)}: ${localizeDigits("${p.kills}", lang)}",
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = if (p.alive) ArmorCyan else MutedSteel,
              )
            }
          }
        }
        if (hud.mode == GameMode.MULTIPLAYER &&
          (socketState == SocketConnectionState.RECONNECTING || socketState == SocketConnectionState.FAILED)
        ) {
          Text(
            text = if (socketState == SocketConnectionState.RECONNECTING) strings.reconnectingBanner else strings.disconnectedBanner,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = ThreatCrimson,
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(CharcoalVoid.copy(alpha = 0.85f))
              .border(1.dp, ThreatCrimson, RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp)
              .testTag("hud_connection_banner"),
          )
        }
        if (hud.isTargeted) {
          Text(
            text = strings.targetedBadge,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = tacticalSpacing(1.4.sp),
            color = ThreatCrimson,
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(CharcoalVoid.copy(alpha = 0.78f))
              .border(1.dp, ThreatCrimson.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
        if (hud.isAds) {
          Text(
            text = strings.opticBadge,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = tacticalSpacing(1.4.sp),
            color = SavannaAmber,
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(CharcoalVoid.copy(alpha = 0.72f))
              .border(1.dp, SavannaAmber.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
              .padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
        if (hud.bossMaxHp > 0) {
          val bossRatio = (hud.bossHp.toFloat() / hud.bossMaxHp.toFloat()).coerceIn(0f, 1f)
          Column(
            modifier = Modifier
              .width(220.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(CharcoalVoid.copy(alpha = 0.86f))
              .border(1.dp, ThreatCrimson, RoundedCornerShape(6.dp))
              .padding(horizontal = 10.dp, vertical = 5.dp)
              .testTag("hud_boss_hp_bar"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = if (lang == com.example.game.i18n.AppLanguage.PERSIAN) {
                "ساوانا تایتان — مرحله ${localizeDigits("${hud.bossStage}", lang)}"
              } else {
                "SAVANNA TITAN • PHASE ${hud.bossStage}"
              },
              fontFamily = monoFont,
              fontWeight = FontWeight.Bold,
              fontSize = 9.5.sp,
              color = ThreatCrimson,
            )
            LinearProgressIndicator(
              progress = { bossRatio },
              color = ThreatCrimson,
              trackColor = GunmetalDark,
              modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(3.dp)),
            )
          }
        }
        hud.statusHint?.let { hint ->
          Text(
            text = strings.localizeStatusHint(hint),
            fontFamily = displayFont,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = tacticalSpacing(1.2.sp),
            color = BoneWhite,
            modifier = Modifier
              .clip(RoundedCornerShape(3.dp))
              .background(CharcoalVoid.copy(alpha = 0.62f))
              .padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
      }

      // ---- TOP-RIGHT: Pause Button ----
      IconButton(
        onClick = onPause,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .clip(RoundedCornerShape(6.dp))
          .background(GunmetalDark.copy(alpha = 0.74f))
          .border(1.dp, TacticalBorder, RoundedCornerShape(6.dp))
          .testTag("pause_button"),
      ) {
        Icon(Icons.Filled.Pause, contentDescription = strings.descPause, tint = BoneWhite, modifier = Modifier.size(22.dp))
      }

      // ---- BOTTOM-LEFT: Virtual Joystick (Always-Run movement) ----
      VirtualJoystick(
        sizeDp = (128f * btnScale).dp,
        opacity = hudAlpha,
        isSprinting = hud.isSprinting,
        onMove = onMove,
        modifier = Modifier
          .align(Alignment.BottomStart)
          .tutorialHighlightRing(tutorialHighlight == TutorialHighlight.JOYSTICK, isCircle = true),
      )

      // ---- BOTTOM-RIGHT: Pistol Ammo + Reload Indicator + Action Buttons ----
      Column(
        modifier = Modifier.align(Alignment.BottomEnd),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Minimal Pistol Ammunition readout
        Column(
          modifier = Modifier
            .alpha(hudAlpha)
            .clip(RoundedCornerShape(5.dp))
            .background(GunmetalDark.copy(alpha = 0.76f))
            .border(1.dp, if (hud.reloading) SavannaAmber else TacticalBorder, RoundedCornerShape(5.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
          horizontalAlignment = Alignment.End,
        ) {
          Text(
            text = if (hud.reloading) strings.reloadingLabel else strings.weaponDisplayName,
            fontFamily = monoFont,
            fontSize = 9.sp,
            color = if (hud.reloading) SavannaAmber else MutedSteel,
            letterSpacing = tacticalSpacing(1.sp),
          )
          if (hud.reloading) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
              progress = { hud.reloadProgress },
              color = SavannaAmber,
              trackColor = CharcoalVoid,
              modifier = Modifier.width(84.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
            )
          } else {
            Row(verticalAlignment = Alignment.Bottom) {
              Text(
                text = localizeDigits("${hud.magAmmo}", lang),
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = if (hud.magAmmo == 0) ThreatCrimson else BoneWhite,
              )
              Text(
                text = localizeDigits(" / ${hud.reserveAmmo}", lang),
                fontFamily = monoFont,
                fontSize = 12.sp,
                color = MutedSteel,
                modifier = Modifier.padding(bottom = 3.dp),
              )
            }
          }
        }

        // Ergonomic thumb controls
        Row(
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TacticalCircleButton(
              icon = Icons.Filled.Refresh,
              label = strings.btnReload,
              sizeDp = (48f * btnScale).dp,
              active = hud.reloading,
              opacity = hudAlpha,
              onClick = onReload,
              testTag = "reload_button",
              highlighted = tutorialHighlight == TutorialHighlight.RELOAD,
            )
            TacticalCircleButton(
              icon = Icons.Filled.Bolt,
              label = strings.btnSlide,
              sizeDp = (54f * btnScale).dp,
              active = hud.isSliding,
              opacity = hudAlpha,
              onClick = onSlide,
              testTag = "slide_button",
              highlighted = tutorialHighlight == TutorialHighlight.SLIDE,
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TacticalCircleButton(
              icon = Icons.Filled.ArrowUpward,
              label = strings.btnJump,
              sizeDp = (54f * btnScale).dp,
              active = !hud.isGrounded,
              opacity = hudAlpha,
              onClick = onJump,
              testTag = "jump_button",
              highlighted = tutorialHighlight == TutorialHighlight.JUMP,
            )
          }

          // Smart dual-function SHOOT button: quick tap fires once, hold >= 200ms enters ADS and fires on release
          Box(
            modifier = Modifier
              .size((84f * btnScale).dp)
              .tutorialHighlightRing(tutorialHighlight == TutorialHighlight.SHOOT, isCircle = true)
              .alpha(hudAlpha.coerceAtLeast(0.70f))
              .clip(CircleShape)
              .background(
                if (hud.isAds || shootHeld) SavannaAmber.copy(alpha = 0.38f)
                else SavannaAmber.copy(alpha = 0.24f),
              )
              .border(
                width = if (hud.isAds) 3.dp else 2.5.dp,
                color = SavannaAmber,
                shape = CircleShape,
              )
              .testTag("shoot_button")
              .pointerInput(Unit) {
                awaitPointerEventScope {
                  var activeShootId: PointerId? = null
                  var downTimeNs = 0L
                  try {
                    while (true) {
                      val ev = awaitPointerEvent()
                      val trackedId = activeShootId
                      if (trackedId != null) {
                        val ch = ev.changes.firstOrNull { it.id == trackedId }
                        val elapsedMs = (System.nanoTime() - downTimeNs) / 1_000_000L
                        val singleFingerAdsActive =
                          !currentIsReloading &&
                            (currentIsAds || elapsedMs >= SmartShootController.DEFAULT_HOLD_TO_ADS_MS)
                        if (ch == null) {
                          // Touch interrupted / pointer lost without normal pointerup
                          activeShootId = null
                          shootHeld = false
                          currentOnShootCancel(trackedId.value)
                        } else if (ch.isConsumed && ch.pressed) {
                          // Stolen/canceled by another system gesture
                          activeShootId = null
                          shootHeld = false
                          currentOnShootCancel(trackedId.value)
                        } else if (!ch.pressed) {
                          // Apply final micro-aim delta before firing so shot matches exact last finger position
                          val wasCanceled = ch.isConsumed
                          if (!wasCanceled && singleFingerAdsActive) {
                            val d = ch.positionChange()
                            if (d.x != 0f || d.y != 0f) {
                              currentOnLookDelta(d.x, d.y)
                            }
                          }
                          ch.consume()
                          activeShootId = null
                          shootHeld = false
                          if (wasCanceled) {
                            currentOnShootCancel(trackedId.value)
                          } else {
                            currentOnShootUp(trackedId.value)
                          }
                        } else {
                          // Single-finger ADS: forward movement deltas seamlessly even outside button bounds
                          val d = ch.positionChange()
                          ch.consume()
                          if (singleFingerAdsActive && (d.x != 0f || d.y != 0f)) {
                            currentOnLookDelta(d.x, d.y)
                          }
                        }
                      } else {
                        val down = ev.changes.firstOrNull {
                          it.pressed && !it.previousPressed && !it.isConsumed
                        }
                        if (down != null) {
                          down.consume()
                          activeShootId = down.id
                          downTimeNs = System.nanoTime()
                          shootHeld = true
                          currentOnShootDown(down.id.value)
                        }
                      }
                    }
                  } finally {
                    val id = activeShootId
                    shootHeld = false
                    if (id != null) {
                      currentOnShootCancel(id.value)
                    }
                  }
                }
              },
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                Icons.Filled.GpsFixed,
                contentDescription = strings.descShootOrAds,
                tint = SavannaAmber,
                modifier = Modifier.size(30.dp),
              )
              Text(
                text = if (hud.isAds) strings.btnShootAds else strings.btnShootFire,
                fontFamily = displayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = tacticalSpacing(1.sp),
                color = BoneWhite,
              )
            }
          }
        }
      }
    }
    }
  }
}

@Composable
internal fun TacticalCircleButton(
  icon: ImageVector,
  label: String,
  sizeDp: Dp,
  active: Boolean,
  opacity: Float,
  onClick: () -> Unit,
  testTag: String,
  highlighted: Boolean = false,
  highlightColor: androidx.compose.ui.graphics.Color = SavannaAmber,
) {
  val monoFont = activeMonoFont()
  Box(
    modifier = Modifier
      .size(sizeDp.coerceAtLeast(48.dp))
      .tutorialHighlightRing(highlighted, color = highlightColor, isCircle = true)
      .alpha(opacity)
      .clip(CircleShape)
      .background(if (active) SavannaAmber.copy(alpha = 0.28f) else GunmetalElevated.copy(alpha = 0.72f))
      .border(1.5.dp, if (active) SavannaAmber else TacticalBorder, CircleShape)
      .clickable(onClick = onClick)
      .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(icon, contentDescription = label, tint = if (active) SavannaAmber else BoneWhite, modifier = Modifier.size(18.dp))
      Text(
        text = label,
        fontFamily = monoFont,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        color = if (active) SavannaAmber else MutedSteel,
      )
    }
  }
}
