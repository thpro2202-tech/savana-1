package com.example.game.entities

import com.example.game.engine.Math3D
import com.example.game.model.CharacterAnimState
import com.example.game.network.WsMovePayload
import com.example.game.network.WsPlayerDto
import kotlin.math.sqrt

/**
 * Smoothly interpolated remote human player rendered with CharacterRenderer.
 * Decouples 20 Hz network snapshots from 60 FPS OpenGL rendering with velocity-assisted interpolation.
 */
class RemotePlayerAgent(
  val userId: String,
  val username: String,
  val displayName: String,
  val slotIndex: Int,
  val accentColor: Triple<Float, Float, Float>,
) {
  var x: Float = 0f
  var y: Float = 0f
  var z: Float = 0f
  var yawDeg: Float = 0f
  var pitchDeg: Float = 0f

  private var targetX: Float = 0f
  private var targetY: Float = 0f
  private var targetZ: Float = 0f
  private var targetVx: Float = 0f
  private var targetVy: Float = 0f
  private var targetVz: Float = 0f
  private var targetYawDeg: Float = 0f
  private var timeSinceSnapshotSec: Float = 0f
  private var lastSeq: Int = -1

  var alive: Boolean = true
  var connected: Boolean = true
  var kills: Int = 0
  var deaths: Int = 0
  var score: Int = 0

  var animState: CharacterAnimState = CharacterAnimState.IDLE
  var isSliding: Boolean = false
  var isAds: Boolean = false
  var isGrounded: Boolean = true

  var animPhase: Float = 0f
  var runBlend: Float = 0f
  var jumpBlend: Float = 0f
  var landBlend: Float = 0f
  var slideBlend: Float = 0f
  var shootBlend: Float = 0f
  var muzzleFlashTimer: Float = 0f
  var shootAnimTimer: Float = 0f
  var hitFlashTimer: Float = 0f

  val headCenterY: Float get() = y + if (isSliding) 0.92f else 1.50f
  val headRadius: Float get() = 0.28f
  val bodyCenterY: Float get() = y + if (isSliding) 0.50f else 0.90f
  val bodyRadius: Float get() = 0.44f

  fun applyFullPlayerDto(dto: WsPlayerDto, snapImmediately: Boolean = false) {
    alive = dto.alive
    connected = dto.connected
    kills = dto.kills
    deaths = dto.deaths
    score = dto.score
    applyMoveSnapshot(dto.lastMove, snapImmediately = snapImmediately)
  }

  fun applyMoveSnapshot(move: WsMovePayload, snapImmediately: Boolean = false) {
    if (!snapImmediately && move.seq > 0 && move.seq < lastSeq) return
    if (move.seq > 0) lastSeq = move.seq

    targetX = move.x
    targetY = move.y
    targetZ = move.z
    targetVx = move.vx
    targetVy = move.vy
    targetVz = move.vz
    targetYawDeg = move.yawDeg
    pitchDeg = move.pitchDeg
    isSliding = move.isSliding
    isAds = move.isAds
    isGrounded = move.isGrounded
    timeSinceSnapshotSec = 0f

    animState = when (move.animState.lowercase()) {
      "run" -> CharacterAnimState.RUN
      "jump" -> CharacterAnimState.JUMP
      "slide" -> CharacterAnimState.SLIDE
      "shoot" -> CharacterAnimState.SHOOT
      "ads" -> CharacterAnimState.SHOOT
      else -> CharacterAnimState.IDLE
    }

    val dx = targetX - x
    val dy = targetY - y
    val dz = targetZ - z
    val distSq = dx * dx + dy * dy + dz * dz
    if (snapImmediately || distSq > 64f) {
      x = targetX
      y = targetY
      z = targetZ
      yawDeg = targetYawDeg
    }
  }

  fun triggerShotVisual() {
    shootAnimTimer = 0.22f
    muzzleFlashTimer = 0.08f
  }

  fun update(dt: Float) {
    timeSinceSnapshotSec = (timeSinceSnapshotSec + dt).coerceAtMost(0.14f)

    // Mild bounded dead-reckoning between 50ms network frames
    val predX = targetX + targetVx * timeSinceSnapshotSec
    val predY = targetY + targetVy * timeSinceSnapshotSec
    val predZ = targetZ + targetVz * timeSinceSnapshotSec

    val posFactor = Math3D.smoothFactor(18f, dt)
    x = Math3D.lerp(x, predX, posFactor)
    y = Math3D.lerp(y, predY, posFactor)
    z = Math3D.lerp(z, predZ, posFactor)
    yawDeg = lerpAngleDeg(yawDeg, targetYawDeg, Math3D.smoothFactor(18f, dt))

    if (muzzleFlashTimer > 0f) muzzleFlashTimer = (muzzleFlashTimer - dt).coerceAtLeast(0f)
    if (shootAnimTimer > 0f) shootAnimTimer = (shootAnimTimer - dt).coerceAtLeast(0f)
    if (hitFlashTimer > 0f) hitFlashTimer = (hitFlashTimer - dt).coerceAtLeast(0f)

    val horizSpeed = sqrt(targetVx * targetVx + targetVz * targetVz)
    val isRunning = alive && isGrounded && !isSliding && (horizSpeed > 0.6f || animState == CharacterAnimState.RUN)
    val isJumping = alive && !isGrounded && !isSliding

    runBlend = Math3D.lerp(runBlend, if (isRunning) (horizSpeed / 7f).coerceIn(0.6f, 1.15f) else 0f, Math3D.smoothFactor(14f, dt))
    jumpBlend = Math3D.lerp(jumpBlend, if (isJumping) 1f else 0f, Math3D.smoothFactor(14f, dt))
    slideBlend = Math3D.lerp(slideBlend, if (alive && isSliding) 1f else 0f, Math3D.smoothFactor(16f, dt))
    shootBlend = Math3D.lerp(shootBlend, if (alive && (shootAnimTimer > 0f || isAds)) 1f else 0f, Math3D.smoothFactor(18f, dt))
    landBlend = Math3D.lerp(landBlend, 0f, Math3D.smoothFactor(10f, dt))

    animPhase += dt * (if (isRunning) 11.5f else 2.2f)
  }

  private fun lerpAngleDeg(current: Float, target: Float, t: Float): Float {
    var diff = (target - current) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return current + diff * t
  }
}
