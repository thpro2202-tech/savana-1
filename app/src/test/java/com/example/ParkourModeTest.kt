package com.example

import com.example.game.world.ParkourCourseMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParkourModeTest {
  private fun buildCourse(): ParkourCourseMap {
    return ParkourCourseMap().also { it.buildCollisionOnly() }
  }

  @Test
  fun courseDefinesFourCheckpointsAndOneFinishLine() {
    val course = buildCourse()
    val regularCheckpoints = course.checkpoints.filter { !it.isFinish }
    val finishes = course.checkpoints.filter { it.isFinish }

    assertEquals(4, regularCheckpoints.size)
    assertEquals(1, finishes.size)
    assertTrue(course.hasVoidFall)
    assertEquals(-3.8f, course.voidFallY, 0.01f)
  }

  @Test
  fun finalRampAscendsCleanlyFromLaunchDeckToFinishElevation() {
    val course = buildCourse()
    val lowEnd = course.sampleFloorHeight(22.5f, -17.9f, 5.5f)
    val mid = course.sampleFloorHeight(22.5f, -14.9f, 6.6f)
    val highEnd = course.sampleFloorHeight(22.5f, -12.0f, 7.3f)

    assertEquals(5.4f, lowEnd, 0.1f)
    assertTrue("Mid ramp ($mid) should sit between 5.4 and 7.2", mid in 6.0f..6.6f)
    assertEquals(7.2f, highEnd, 0.12f)
  }

  @Test
  fun allThreeSlideTunnelsReportLowCeiling() {
    val course = buildCourse()
    // Slide Tunnel #1 (Beginner)
    assertTrue(course.hasLowCeiling(0f, 1.8f, 15.6f, 0.35f))
    // Slide Tunnel #2 (Intermediate East Route)
    assertTrue(course.hasLowCeiling(6.5f, 3.4f, -11.6f, 0.35f))
    // Slide Tunnel #3 (Advanced East Deck)
    assertTrue(course.hasLowCeiling(22.5f, 5.4f, -30.6f, 0.35f))
    // Open launch deck has no low ceiling
    assertFalse(course.hasLowCeiling(0f, 0f, 38f, 0.35f))
  }

  @Test
  fun voidGapsDropBelowVoidThreshold() {
    val course = buildCourse()
    // Between Beginner Deck A (Z=21.5) and Slide Tunnel Runway (Z=18.9)
    val gapY = course.sampleFloorHeight(0f, 20.2f, 1.8f)
    assertTrue("Gap floor ($gapY) should fall below void threshold", gapY < course.voidFallY)
  }

  @Test
  fun everyCheckpointDeckAndSkybridgeHasSolidFloor() {
    val course = buildCourse()
    for (cp in course.checkpoints) {
      val floorY = course.sampleFloorHeight(cp.x, cp.z, cp.y + 0.5f)
      assertEquals("Checkpoint ${cp.label} deck height mismatch", cp.y, floorY, 0.05f)
    }
    // Narrow high skybridge (X: 11.4 -> 18.8, Z: -35.5, Y: 5.4)
    val bridgeY = course.sampleFloorHeight(13.0f, -35.5f, 5.5f)
    assertEquals(5.4f, bridgeY, 0.05f)
  }
}
