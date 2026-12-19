package com.example

import com.example.game.input.SmartShootController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartShootControllerTest {

  private class FakeClock(var ms: Long = 1_000L) {
    fun now(): Long = ms
    fun advance(deltaMs: Long) { ms += deltaMs }
  }

  @Test
  fun quickTap_firesOneShot_andNeverEntersAds() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    assertTrue(ctrl.onDown(1L))
    clock.advance(100L)
    val mid = ctrl.step()
    assertFalse(mid.fireShot)
    assertFalse(mid.isAiming)
    assertTrue(mid.pointerDown)

    assertTrue(ctrl.onUp(1L))
    val shot = ctrl.step()
    assertTrue(shot.fireShot)
    assertFalse(shot.firedWhileAiming)
    assertFalse(shot.isAiming)
    assertFalse(shot.pointerDown)
    assertTrue(shot.shotTriggered)

    // Next frame must NOT duplicate the shot
    val next = ctrl.step()
    assertFalse(next.fireShot)
    assertFalse(next.isAiming)
  }

  @Test
  fun hold1SecondThenRelease_firesOneAimedShot_andExitsAds() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    assertTrue(ctrl.onDown(7L))
    clock.advance(200L)
    val entered = ctrl.step()
    assertTrue(entered.isAiming)
    assertFalse(entered.fireShot)
    assertFalse(entered.shotTriggered)

    clock.advance(800L) // total 1,000ms held
    val holding = ctrl.step()
    assertTrue(holding.isAiming)
    assertFalse(holding.fireShot)

    // Release after 1s -> exactly ONE aimed shot, then ADS ends
    assertTrue(ctrl.onUp(7L))
    val release = ctrl.step()
    assertTrue(release.fireShot)
    assertTrue(release.firedWhileAiming)
    assertFalse(release.isAiming)
    assertFalse(release.pointerDown)

    // No duplicate shot on subsequent ticks
    assertFalse(ctrl.step().fireShot)
  }

  @Test
  fun hold3SecondsThenRelease_firesExactlyOneAimedShot() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    assertTrue(ctrl.onDown(3L))
    var shotsDuringHold = 0
    repeat(30) { // 30 * 100ms = 3,000ms
      clock.advance(100L)
      val s = ctrl.step()
      if (s.fireShot) shotsDuringHold++
      if (it >= 1) assertTrue("Expected ADS after 200ms", s.isAiming)
    }
    assertEquals(0, shotsDuringHold)

    assertTrue(ctrl.onUp(3L))
    val release = ctrl.step()
    assertTrue(release.fireShot)
    assertTrue(release.firedWhileAiming)
    assertFalse(release.isAiming)

    // Extra ticks must NOT fire again
    repeat(5) {
      clock.advance(50L)
      assertFalse(ctrl.step().fireShot)
    }
  }

  @Test
  fun releaseAfterThresholdWithoutIntermediateStep_firesOneAimedShot() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    ctrl.onDown(5L)
    clock.advance(250L)
    assertTrue(ctrl.onUp(5L))

    val action = ctrl.step()
    assertTrue(action.fireShot)
    assertTrue(action.firedWhileAiming)
    assertFalse(action.isAiming)
  }

  @Test
  fun multitouch_ignoresOtherPointerIds() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    assertTrue(ctrl.onDown(10L))
    assertFalse(ctrl.onDown(11L)) // secondary touch ignored
    clock.advance(250L)
    assertTrue(ctrl.step().isAiming)

    assertFalse(ctrl.onUp(11L)) // secondary release does NOT end ADS or shoot
    assertTrue(ctrl.isAdsActive)
    ctrl.onCancel(11L) // secondary cancel does NOT cancel primary pointer
    assertTrue(ctrl.isAdsActive)

    assertTrue(ctrl.onUp(10L)) // primary release fires ONE aimed shot
    val release = ctrl.step()
    assertTrue(release.fireShot)
    assertTrue(release.firedWhileAiming)
    assertFalse(release.isAiming)
  }

  @Test
  fun pointerCancel_clearsAdsAndNeverFires() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    ctrl.onDown(2L)
    clock.advance(400L)
    assertTrue(ctrl.step().isAiming)

    ctrl.onCancel(2L)
    val action = ctrl.step()
    assertFalse(action.isAiming)
    assertFalse(action.fireShot)
    assertFalse(action.pointerDown)
    assertFalse(action.shotTriggered)
  }

  @Test
  fun repeatedTaps_fireOneShotPerTap() {
    val clock = FakeClock()
    val ctrl = SmartShootController(holdToAdsMs = 200L, nowMs = clock::now)

    var totalShots = 0
    repeat(5) { idx ->
      assertTrue(ctrl.onDown(idx.toLong()))
      clock.advance(80L)
      assertFalse(ctrl.step().isAiming)
      assertTrue(ctrl.onUp(idx.toLong()))
      val s = ctrl.step()
      if (s.fireShot) totalShots++
      assertFalse(s.isAiming)
      assertFalse(ctrl.step().fireShot) // no duplicate
      clock.advance(100L)
    }
    assertEquals(5, totalShots)
  }
}
