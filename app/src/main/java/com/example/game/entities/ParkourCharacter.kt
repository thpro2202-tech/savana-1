package com.example.game.entities

import com.example.game.engine.Vec3
import com.example.game.model.CharacterAnimState
import kotlin.math.atan2

/**
 * Stylized Roblox-inspired articulated runner/training character moving through
 * parkour lanes demonstrating IDLE, RUN, JUMP, and SLIDE animations — also acts as a
 * crisp reactive shooting dummy on the arena (headshot + body hitboxes, smooth reset).
 */
class ParkourCharacter(
  val id: Int,
  val waypoints: List<WpNode>,
  val speed: Float = 5.4f,
  val accentColor: Triple<Float, Float, Float>,
) {
  data class WpNode(
    val x: Float,
    val y: Float,
    val z: Float,
    val anim: CharacterAnimState,
    val waitSec: Float = 0f,
  )

  var x = waypoints.first().x
  var y = waypoints.first().y
  var z = waypoints.first().z
  var yawDeg = 0f
  var animState = CharacterAnimState.IDLE
  var animPhase = 0f
  var hitFlashTimer = 0f
  var knockedDown = false
  var resetTimer = 0f

  private var wpIdx = 0
  private var waitTimer = 0f

  val headCenterY get() = y + 1.56f
  val headRadius = 0.25f
  val bodyCenterY get() = y + 0.88f
  val bodyRadius = 0.42f

  fun update(dt: Float) {
    if (hitFlashTimer > 0f) hitFlashTimer -= dt
    if (knockedDown) {
      resetTimer -= dt
      if (resetTimer <= 0f) knockedDown = false
      return
    }
    if (waypoints.size < 2) {
      animState = CharacterAnimState.IDLE
      animPhase += dt * 2.2f
      return
    }

    if (waitTimer > 0f) {
      waitTimer -= dt
      animState = CharacterAnimState.IDLE
      animPhase += dt * 2.2f
      return
    }

    val target = waypoints[wpIdx]
    val dx = target.x - x
    val dy = target.y - y
    val dz = target.z - z
    val dist = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)

    if (dist < 0.28f) {
      x = target.x; y = target.y; z = target.z
      if (target.waitSec > 0f) waitTimer = target.waitSec
      wpIdx = (wpIdx + 1) % waypoints.size
      return
    }

    animState = target.anim
    val spd = when (animState) {
      CharacterAnimState.SLIDE -> speed * 1.38f
      CharacterAnimState.JUMP -> speed * 1.15f
      CharacterAnimState.RUN -> speed
      CharacterAnimState.LAND -> speed * 0.65f
      CharacterAnimState.SHOOT -> speed * 0.55f
      CharacterAnimState.IDLE -> 0f
    }

    val step = minOf(dist, spd * dt)
    x += (dx / dist) * step
    z += (dz / dist) * step
    val baseY = y + (dy / dist) * step
    // Parabolic hop arc on jump segments
    y = if (animState == CharacterAnimState.JUMP) {
      baseY + kotlin.math.sin(animPhase * 4.5f).coerceAtLeast(0f) * 0.25f
    } else baseY

    val targetYaw = atan2(-dx, -dz) * (180f / Math.PI.toFloat())
    var diff = targetYaw - yawDeg
    while (diff > 180f) diff -= 360f
    while (diff < -180f) diff += 360f
    yawDeg += diff * (10f * dt).coerceAtMost(1f)

    animPhase += dt * when (animState) {
      CharacterAnimState.RUN -> 10.5f
      CharacterAnimState.IDLE -> 2.4f
      CharacterAnimState.JUMP -> 3.0f
      CharacterAnimState.LAND -> 6.0f
      CharacterAnimState.SHOOT -> 8.0f
      CharacterAnimState.SLIDE -> 4.0f
    }
  }

  fun onShot(isHeadshot: Boolean): Boolean {
    if (knockedDown) return false
    hitFlashTimer = 0.16f
    if (isHeadshot) {
      knockedDown = true
      resetTimer = 2.8f
      return true
    }
    return false
  }
}
