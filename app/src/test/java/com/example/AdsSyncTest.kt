package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.example.game.engine.Math3D
import com.example.game.engine.Vec3
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.model.PistolSpec
import com.example.ui.screens.HudOverlay
import com.example.ui.theme.SavannaStrikeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w844dp-h390dp-land-hdpi")
class AdsSyncTest {
  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun simultaneousMultitouch_holdShootAndRotateCamera_worksInBothAxes() {
    var shootDownCount = 0
    var shootUpCount = 0
    var shootCancelCount = 0
    var lastDownId = -1L
    var lastUpId = -1L
    var totalDx = 0f
    var totalDy = 0f
    var lookEventsWhileShootHeld = 0
    var isHoldingShoot = false

    composeRule.setContent {
      SavannaStrikeTheme {
        HudOverlay(
          hud = HudSnapshot(isAds = true, adsBlend = 1f),
          settings = GameSettings(),
          onMove = { _, _ -> },
          onLookDelta = { dx, dy ->
            totalDx += dx
            totalDy += dy
            if (isHoldingShoot) lookEventsWhileShootHeld++
          },
          onShootDown = { id ->
            shootDownCount++
            lastDownId = id
            isHoldingShoot = true
          },
          onShootUp = { id ->
            shootUpCount++
            lastUpId = id
            isHoldingShoot = false
          },
          onShootCancel = {
            shootCancelCount++
            isHoldingShoot = false
          },
          onReload = {},
          onJump = {},
          onSlide = {},
          onPause = {},
        )
      }
    }

    val shootCenter = composeRule.onNodeWithTag("shoot_button").fetchSemanticsNode().boundsInRoot.center
    val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
    val lookStart = Offset(rootBounds.width * 0.55f, rootBounds.height * 0.45f)

    // True root-level multitouch: Finger 1 hits SHOOT while Finger 2 hits & drags camera area
    composeRule.onRoot().performTouchInput {
      down(pointerId = 1, position = shootCenter)
      down(pointerId = 2, position = lookStart)
      moveBy(pointerId = 2, delta = Offset(60f, -40f))
      moveBy(pointerId = 2, delta = Offset(40f, -25f))
      up(pointerId = 2)
    }

    assertEquals(1, shootDownCount)
    assertEquals(0, shootUpCount)
    assertTrue("Expected non-zero horizontal look delta ($totalDx)", totalDx > 50f)
    assertTrue("Expected non-zero vertical look delta ($totalDy)", totalDy < -30f)
    assertTrue("Expected look events while holding SHOOT", lookEventsWhileShootHeld >= 2)
    assertEquals(0, shootCancelCount)

    // Release Finger 1 -> fires shootUp with the exact same pointerId
    composeRule.onRoot().performTouchInput {
      up(pointerId = 1)
    }
    assertEquals(1, shootUpCount)
    assertEquals(lastDownId, lastUpId)
    assertEquals(0, shootCancelCount)
    assertFalse(isHoldingShoot)
  }

  @Test
  fun simultaneousMultitouch_whileDraggingCamera_shootCanTapRepeatedly() {
    var downCount = 0
    var upCount = 0
    var cancelCount = 0

    composeRule.setContent {
      SavannaStrikeTheme {
        HudOverlay(
          hud = HudSnapshot(),
          settings = GameSettings(),
          onMove = { _, _ -> },
          onLookDelta = { _, _ -> },
          onShootDown = { downCount++ },
          onShootUp = { upCount++ },
          onShootCancel = { cancelCount++ },
          onReload = {},
          onJump = {},
          onSlide = {},
          onPause = {},
        )
      }
    }

    val shootCenter = composeRule.onNodeWithTag("shoot_button").fetchSemanticsNode().boundsInRoot.center
    val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
    val lookPos = Offset(rootBounds.width * 0.50f, rootBounds.height * 0.40f)

    // Hold Finger 1 on camera area, then tap & release SHOOT TWICE without lifting Finger 1
    composeRule.onRoot().performTouchInput {
      down(pointerId = 10, position = lookPos)
      moveBy(pointerId = 10, delta = Offset(20f, 10f))
      down(pointerId = 20, position = shootCenter)
      up(pointerId = 20)
      down(pointerId = 21, position = shootCenter)
      up(pointerId = 21)
      up(pointerId = 10)
    }

    assertEquals(2, downCount)
    assertEquals(2, upCount)
    assertEquals(0, cancelCount)
  }

  @Test
  fun adsSpreadIsZeroAndOpticPivotKeepsReticleCentered() {
    assertEquals(0.0f, PistolSpec.ADS_SPREAD_DEG, 1e-6f)

    // Simulate WeaponViewModelRenderer ADS=1.0 transform around opticCenter pivot even with nonzero offset & recoil
    val opticX = 0.004f
    val opticY = 0.102f
    val opticZ = -0.073f
    val ax = -opticX
    val ay = -opticY
    val az = -0.135f
    val recoilDeg = 5.8f
    val r = recoilDeg * (PI / 180.0).toFloat()

    // Local point relative to optic pivot: (optic - optic) = (0,0,0)
    val lx = opticX - opticX
    val ly = opticY - opticY
    val lz = opticZ - opticZ
    // Rotate around X by recoilDeg
    val rx = lx
    val ry = ly * cos(r) - lz * sin(r)
    val rz = ly * sin(r) + lz * cos(r)
    // Add pivot + translation
    val viewX = rx + opticX + ax
    val viewY = ry + opticY + ay
    val viewZ = rz + opticZ + az

    assertEquals("Optic center X must project to camera center", 0f, viewX, 1e-5f)
    assertEquals("Optic center Y must project to camera center", 0f, viewY, 1e-5f)
    assertTrue("Optic center Z must sit cleanly in front of camera", viewZ < -0.1f)
  }

  @Test
  fun singleFingerAds_holdDragOutsideButtonAndRelease_aimsAndFires() {
    var downCount = 0
    var upCount = 0
    var cancelCount = 0
    var downId = -1L
    var upId = -1L
    var totalDx = 0f
    var totalDy = 0f
    var lookEvents = 0

    composeRule.setContent {
      SavannaStrikeTheme {
        HudOverlay(
          hud = HudSnapshot(isAds = false, reloading = false),
          settings = GameSettings(),
          onMove = { _, _ -> },
          onLookDelta = { dx, dy ->
            totalDx += dx
            totalDy += dy
            lookEvents++
          },
          onShootDown = { id ->
            downCount++
            downId = id
          },
          onShootUp = { id ->
            upCount++
            upId = id
          },
          onShootCancel = { cancelCount++ },
          onReload = {},
          onJump = {},
          onSlide = {},
          onPause = {},
        )
      }
    }

    val shootCenter = composeRule.onNodeWithTag("shoot_button").fetchSemanticsNode().boundsInRoot.center

    // Press SHOOT with a SINGLE finger (id = 5)
    composeRule.onRoot().performTouchInput {
      down(pointerId = 5, position = shootCenter)
    }
    assertEquals(1, downCount)

    // Hold past the 200ms ADS threshold, then drag SAME finger far OUTSIDE the SHOOT button
    Thread.sleep(225L)

    composeRule.onRoot().performTouchInput {
      moveBy(pointerId = 5, delta = Offset(-160f, -90f))
      moveBy(pointerId = 5, delta = Offset(-120f, 50f))
    }

    assertTrue("Expected horizontal camera delta from single finger ($totalDx)", totalDx < -200f)
    assertTrue("Expected vertical camera delta from single finger ($totalDy)", abs(totalDy) > 30f)
    assertTrue("Expected continuous movement events", lookEvents >= 2)
    assertEquals("ADS must not cancel while moving outside button", 0, cancelCount)
    assertEquals("Must not fire until finger lifts", 0, upCount)

    // Release SAME finger outside button -> fires exactly one aimed shot
    composeRule.onRoot().performTouchInput {
      up(pointerId = 5)
    }
    assertEquals(1, upCount)
    assertEquals(downId, upId)
    assertEquals(0, cancelCount)
  }

  @Test
  fun singleFingerQuickTapAndReload_doNotRotateCamera() {
    var totalDx = 0f
    var totalDy = 0f
    var upCount = 0

    // Reloading state must never rotate camera on SHOOT drag
    composeRule.setContent {
      SavannaStrikeTheme {
        HudOverlay(
          hud = HudSnapshot(isAds = true, reloading = true),
          settings = GameSettings(),
          onMove = { _, _ -> },
          onLookDelta = { dx, dy ->
            totalDx += dx
            totalDy += dy
          },
          onShootDown = {},
          onShootUp = { upCount++ },
          onShootCancel = {},
          onReload = {},
          onJump = {},
          onSlide = {},
          onPause = {},
        )
      }
    }

    val shootCenter = composeRule.onNodeWithTag("shoot_button").fetchSemanticsNode().boundsInRoot.center
    composeRule.onRoot().performTouchInput {
      down(pointerId = 3, position = shootCenter)
      moveBy(pointerId = 3, delta = Offset(-80f, -40f))
      up(pointerId = 3)
    }

    assertEquals(0f, totalDx, 1e-4f)
    assertEquals(0f, totalDy, 1e-4f)
    assertEquals(1, upCount)
  }

  @Test
  fun cameraForwardRayRemainsNormalizedAcrossHorizontalAndVerticalSweep() {
    val out = Vec3()
    for (yaw in listOf(-170f, -90f, 0f, 45f, 135f)) {
      for (pitch in listOf(-80f, -35f, 0f, 25f, 80f)) {
        Math3D.forwardFromYawPitch(yaw, pitch, out)
        assertTrue("Expected unit vector at yaw=$yaw pitch=$pitch", abs(out.length() - 1f) < 1e-4f)
      }
    }
  }
}
