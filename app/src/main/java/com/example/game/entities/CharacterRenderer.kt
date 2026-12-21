package com.example.game.entities

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.game.engine.Mesh
import com.example.game.engine.MeshBuilder
import com.example.game.engine.TexId
import com.example.game.engine.TextureAtlas
import com.example.game.model.CharacterAnimState
import kotlin.math.abs
import kotlin.math.sin

/**
 * Stylized Roblox-inspired articulated character renderer.
 * Balanced proportions with chamfered head + visor, tactical jacket torso + harness,
 * articulated arms holding a compact optical pistol, and legs with sneakers & knee pads.
 * Smooth procedural poses for IDLE, RUN, JUMP, and SLIDE!
 */
class CharacterRenderer {
  private lateinit var headMesh: Mesh
  private lateinit var visorMesh: Mesh
  private lateinit var torsoMesh: Mesh
  private lateinit var armMesh: Mesh
  private lateinit var legMesh: Mesh
  private lateinit var pistolPropMesh: Mesh
  private lateinit var muzzleFlashMesh: Mesh

  private val modelMat = FloatArray(16)
  private val partMat = FloatArray(16)
  private val mvpMat = FloatArray(16)
  private val normMat = FloatArray(9)

  fun init() {
    headMesh = MeshBuilder().apply {
      addCenteredBox(0f, 0.15f, 0f, 0.31f, 0.30f, 0.30f, 0.94f, 0.78f, 0.62f)
      // Stylised sleek hair/cap shell
      addCenteredBox(0f, 0.27f, 0.015f, 0.33f, 0.12f, 0.33f, 0.18f, 0.22f, 0.28f)
      addCenteredBox(0f, 0.24f, -0.185f, 0.26f, 0.03f, 0.10f, 0.14f, 0.17f, 0.22f)
    }.build()

    visorMesh = MeshBuilder().apply {
      // Modern sporty tactical visor goggles
      addCenteredBox(0f, 0.17f, -0.158f, 0.28f, 0.078f, 0.035f, 1.0f, 1.0f, 1.0f)
    }.build()

    torsoMesh = MeshBuilder().apply {
      // Fitted stylized runner jacket
      addCenteredBox(0f, 0.29f, 0f, 0.45f, 0.56f, 0.25f, 0.20f, 0.24f, 0.30f)
      // Crisp chest harness straps
      addCenteredBox(-0.12f, 0.30f, -0.132f, 0.06f, 0.48f, 0.03f, 0.94f, 0.96f, 0.98f)
      addCenteredBox(0.12f, 0.30f, -0.132f, 0.06f, 0.48f, 0.03f, 0.94f, 0.96f, 0.98f)
      // Back slim pack
      addCenteredBox(0f, 0.32f, 0.165f, 0.26f, 0.30f, 0.09f, 0.15f, 0.18f, 0.22f)
      // Waist belt
      addCenteredBox(0f, 0.03f, 0f, 0.46f, 0.07f, 0.27f, 0.14f, 0.16f, 0.19f)
    }.build()

    armMesh = MeshBuilder().apply {
      addCenteredBox(0f, -0.21f, 0f, 0.16f, 0.46f, 0.16f, 0.22f, 0.26f, 0.32f)
      addCenteredBox(0f, -0.02f, 0f, 0.18f, 0.11f, 0.18f, 0.92f, 0.94f, 0.96f)
      addCenteredBox(0f, -0.47f, 0f, 0.14f, 0.12f, 0.15f, 0.16f, 0.18f, 0.20f)
    }.build()

    legMesh = MeshBuilder().apply {
      addCenteredBox(0f, -0.31f, 0f, 0.19f, 0.60f, 0.20f, 0.18f, 0.21f, 0.25f)
      // Knee pad
      addCenteredBox(0f, -0.33f, -0.11f, 0.14f, 0.12f, 0.04f, 0.92f, 0.94f, 0.96f)
      // Athletic sneaker
      addCenteredBox(0f, -0.65f, -0.045f, 0.20f, 0.13f, 0.30f, 0.92f, 0.94f, 0.96f)
      addCenteredBox(0f, -0.70f, -0.045f, 0.205f, 0.04f, 0.305f, 1.0f, 0.54f, 0.16f)
    }.build()

    // Compact tactical pistol prop held by character
    pistolPropMesh = MeshBuilder().apply {
      addCenteredBox(0f, 0.02f, -0.14f, 0.04f, 0.055f, 0.22f, 0.72f, 0.76f, 0.80f)
      addCenteredBox(0f, -0.04f, -0.05f, 0.036f, 0.09f, 0.045f, 0.18f, 0.20f, 0.24f)
      // Mini optical reflex block on top
      addCenteredBox(0f, 0.062f, -0.08f, 0.036f, 0.032f, 0.052f, 0.16f, 0.18f, 0.20f)
    }.build()

    // Stylized compact energy muzzle flash burst
    muzzleFlashMesh = MeshBuilder().apply {
      addCenteredBox(0f, 0f, 0f, 0.20f, 0.05f, 0.05f, 1.0f, 0.74f, 0.28f)
      addCenteredBox(0f, 0f, 0f, 0.05f, 0.20f, 0.05f, 1.0f, 0.90f, 0.52f)
    }.build()
  }

  fun release() {
    listOf(headMesh, visorMesh, torsoMesh, armMesh, legMesh, pistolPropMesh, muzzleFlashMesh).forEach { it.release() }
  }

  fun drawEnemy(
    e: com.example.game.ai.EnemyAgent,
    vpMatrix: FloatArray,
    atlas: TextureAtlas,
    uMVP: Int, uModel: Int, uNormalMat: Int,
    uTint: Int, uAlbedo: Int, uSpec: Int, uShin: Int, uEmissive: Int,
  ) {
    val variantTint: Triple<Float, Float, Float> = when (e.variant) {
      com.example.game.modes.EnemyVariant.ALLY -> Triple(0.28f, 0.56f, 0.96f)
      com.example.game.modes.EnemyVariant.ZOMBIE_SHAMBLER -> Triple(0.36f, 0.62f, 0.34f)
      com.example.game.modes.EnemyVariant.ZOMBIE_RUNNER -> Triple(0.48f, 0.80f, 0.28f)
      com.example.game.modes.EnemyVariant.ZOMBIE_BRUTE -> Triple(0.22f, 0.48f, 0.28f)
      com.example.game.modes.EnemyVariant.BOSS_TITAN -> when (e.bossStage) {
        3 -> Triple(0.92f, 0.18f, 0.18f)
        2 -> Triple(0.86f, 0.36f, 0.14f)
        else -> Triple(0.32f, 0.16f, 0.24f)
      }
      com.example.game.modes.EnemyVariant.STANDARD -> Triple(1f, 1f, 1f)
    }
    drawArticulated(
      x = e.x, y = e.y, z = e.z,
      yawDeg = e.yawDeg,
      animState = e.animState,
      phase = e.animPhase,
      knockedDown = !e.alive,
      hitFlash = e.hitFlashTimer > 0f,
      isShooting = e.shootAnimTimer > 0f,
      muzzleFlash = e.muzzleFlashTimer > 0f && e.alive,
      accentColor = e.accentColor,
      useBlendedPose = true,
      runBlend = e.runBlend,
      jumpBlend = e.jumpBlend,
      landBlend = e.landBlend,
      slideBlend = e.slideBlend,
      shootBlend = e.shootBlend,
      leanRollDeg = e.leanRollDeg,
      strafeFactor = e.strafeFactor,
      upperTwistDeg = e.upperTwistDeg,
      scaleMult = e.scaleMult,
      bodyTint = variantTint,
      vpMatrix = vpMatrix, atlas = atlas,
      uMVP = uMVP, uModel = uModel, uNormalMat = uNormalMat,
      uTint = uTint, uAlbedo = uAlbedo, uSpec = uSpec, uShin = uShin, uEmissive = uEmissive,
    )
  }

  fun drawRemotePlayer(
    r: RemotePlayerAgent,
    vpMatrix: FloatArray,
    atlas: TextureAtlas,
    uMVP: Int, uModel: Int, uNormalMat: Int,
    uTint: Int, uAlbedo: Int, uSpec: Int, uShin: Int, uEmissive: Int,
  ) {
    drawArticulated(
      x = r.x, y = r.y, z = r.z,
      yawDeg = r.yawDeg,
      animState = r.animState,
      phase = r.animPhase,
      knockedDown = !r.alive,
      hitFlash = r.hitFlashTimer > 0f,
      isShooting = r.shootAnimTimer > 0f,
      muzzleFlash = r.muzzleFlashTimer > 0f && r.alive,
      accentColor = r.accentColor,
      useBlendedPose = true,
      runBlend = r.runBlend,
      jumpBlend = r.jumpBlend,
      landBlend = r.landBlend,
      slideBlend = r.slideBlend,
      shootBlend = r.shootBlend,
      vpMatrix = vpMatrix, atlas = atlas,
      uMVP = uMVP, uModel = uModel, uNormalMat = uNormalMat,
      uTint = uTint, uAlbedo = uAlbedo, uSpec = uSpec, uShin = uShin, uEmissive = uEmissive,
    )
  }

  fun drawCharacter(
    c: ParkourCharacter,
    vpMatrix: FloatArray,
    atlas: TextureAtlas,
    uMVP: Int, uModel: Int, uNormalMat: Int,
    uTint: Int, uAlbedo: Int, uSpec: Int, uShin: Int, uEmissive: Int,
  ) {
    drawArticulated(
      x = c.x, y = c.y, z = c.z,
      yawDeg = c.yawDeg,
      animState = c.animState,
      phase = c.animPhase,
      knockedDown = c.knockedDown,
      hitFlash = c.hitFlashTimer > 0f,
      isShooting = false,
      muzzleFlash = false,
      accentColor = c.accentColor,
      vpMatrix = vpMatrix, atlas = atlas,
      uMVP = uMVP, uModel = uModel, uNormalMat = uNormalMat,
      uTint = uTint, uAlbedo = uAlbedo, uSpec = uSpec, uShin = uShin, uEmissive = uEmissive,
    )
  }

  private fun drawArticulated(
    x: Float, y: Float, z: Float,
    yawDeg: Float,
    animState: CharacterAnimState,
    phase: Float,
    knockedDown: Boolean,
    hitFlash: Boolean,
    isShooting: Boolean,
    muzzleFlash: Boolean,
    accentColor: Triple<Float, Float, Float>,
    vpMatrix: FloatArray,
    atlas: TextureAtlas,
    uMVP: Int, uModel: Int, uNormalMat: Int,
    uTint: Int, uAlbedo: Int, uSpec: Int, uShin: Int, uEmissive: Int,
    useBlendedPose: Boolean = false,
    runBlend: Float = 0f,
    jumpBlend: Float = 0f,
    landBlend: Float = 0f,
    slideBlend: Float = 0f,
    shootBlend: Float = 0f,
    leanRollDeg: Float = 0f,
    strafeFactor: Float = 0f,
    upperTwistDeg: Float = 0f,
    scaleMult: Float = 1f,
    bodyTint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
  ) {
    var bodyBob = sin(phase) * 0.022f
    var torsoPitch = 0f
    var lLegRx = 0f; var rLegRx = 0f
    var lLegRz = 0f; var rLegRz = 0f
    var lArmRx = 16f + sin(phase) * 3f
    var rArmRx = 56f + sin(phase) * 3f

    if (useBlendedPose) {
      val runR = runBlend.coerceIn(0f, 1.2f)
      val runClamped = runR.coerceIn(0f, 1f)
      val stride = sin(phase)
      // Blend RUN + lateral STRAFE seamlessly
      bodyBob += (abs(stride) * 0.068f - bodyBob) * runClamped
      torsoPitch += (14f * runClamped - torsoPitch) * runClamped
      val strafeLegSpread = strafeFactor * stride * 12f
      lLegRx += (stride * 44f * runR) * runClamped
      rLegRx += (-stride * 44f * runR) * runClamped
      lLegRz = -strafeFactor * 7f + strafeLegSpread * 0.35f
      rLegRz = -strafeFactor * 7f - strafeLegSpread * 0.35f
      lArmRx = lArmRx + (-stride * 38f + 12f - lArmRx) * runClamped
      rArmRx = rArmRx + (62f + stride * 7f - rArmRx) * runClamped

      // Blend JUMP
      if (jumpBlend > 0.01f) {
        val j = jumpBlend.coerceIn(0f, 1f)
        bodyBob += (0.08f - bodyBob) * j
        torsoPitch += (10f - torsoPitch) * j
        lLegRx += (34f - lLegRx) * j
        rLegRx += (-24f - rLegRx) * j
        lArmRx += (68f - lArmRx) * j
        rArmRx += (74f - rArmRx) * j
      }

      // Blend LAND knee-cushion
      if (landBlend > 0.01f) {
        val l = landBlend.coerceIn(0f, 1f)
        bodyBob += (-0.22f - bodyBob) * l
        torsoPitch += (20f - torsoPitch) * l
        lLegRx += (-30f - lLegRx) * l
        rLegRx += (26f - rLegRx) * l
        lArmRx += (32f - lArmRx) * l
        rArmRx += (66f - rArmRx) * l
      }

      // Blend SLIDE
      if (slideBlend > 0.01f) {
        val s = slideBlend.coerceIn(0f, 1f)
        bodyBob += (-0.58f - bodyBob) * s
        torsoPitch += (-48f - torsoPitch) * s
        lLegRx += (78f - lLegRx) * s
        rLegRx += (35f - rLegRx) * s
        lArmRx += (-20f - lArmRx) * s
        rArmRx += (82f - rArmRx) * s
      }

      // Layer raised shooting stance cleanly while running, strafing, or jumping
      if (shootBlend > 0.01f) {
        val sh = shootBlend.coerceIn(0f, 1f)
        lArmRx += (74f - lArmRx) * sh * 0.65f
        rArmRx += (88f - rArmRx) * sh
      }
    } else {
      when (animState) {
        CharacterAnimState.IDLE -> {
          bodyBob = sin(phase) * 0.022f
          torsoPitch = 0f
          lLegRx = 0f; rLegRx = 0f
          lArmRx = 16f + sin(phase) * 3f
          rArmRx = 56f + sin(phase) * 3f
        }
        CharacterAnimState.RUN -> {
          bodyBob = abs(sin(phase)) * 0.065f
          torsoPitch = 14f
          lLegRx = sin(phase) * 44f
          rLegRx = -lLegRx
          lArmRx = -sin(phase) * 38f + 12f
          rArmRx = 58f + sin(phase) * 8f
        }
        CharacterAnimState.JUMP -> {
          bodyBob = 0.08f
          torsoPitch = 10f
          lLegRx = 34f
          rLegRx = -24f
          lArmRx = 68f
          rArmRx = 72f
        }
        CharacterAnimState.LAND -> {
          bodyBob = -0.22f
          torsoPitch = 20f
          lLegRx = -30f
          rLegRx = 26f
          lArmRx = 32f
          rArmRx = 64f
        }
        CharacterAnimState.SLIDE -> {
          bodyBob = -0.58f
          torsoPitch = -48f
          lLegRx = 78f
          rLegRx = 35f
          lArmRx = -20f
          rArmRx = 82f
        }
        CharacterAnimState.SHOOT -> {
          bodyBob = abs(sin(phase)) * 0.025f
          torsoPitch = 6f
          lLegRx = 10f
          rLegRx = -10f
          lArmRx = 76f
          rArmRx = 88f
        }
      }
    }

    // Layer raised recoil arm & shooting aim cleanly even while running/jumping/sliding
    val shootKick = if (isShooting) 10f else 0f
    if (isShooting) {
      rArmRx = maxOf(rArmRx, 84f) + shootKick
    }

    Matrix.setIdentityM(modelMat, 0)
    Matrix.translateM(modelMat, 0, x, y + bodyBob * scaleMult, z)
    Matrix.rotateM(modelMat, 0, yawDeg, 0f, 1f, 0f)
    if (scaleMult != 1f) {
      Matrix.scaleM(modelMat, 0, scaleMult, scaleMult, scaleMult)
    }
    if (knockedDown) {
      Matrix.translateM(modelMat, 0, 0f, 0.16f, 0f)
      Matrix.rotateM(modelMat, 0, 88f, 1f, 0f, 0f)
    } else {
      if (leanRollDeg != 0f) {
        Matrix.rotateM(modelMat, 0, leanRollDeg, 0f, 0f, 1f)
      }
      if (torsoPitch != 0f) {
        Matrix.rotateM(modelMat, 0, torsoPitch, 1f, 0f, 0f)
      }
      if (upperTwistDeg != 0f) {
        Matrix.rotateM(modelMat, 0, upperTwistDeg, 0f, 1f, 0f)
      }
    }

    val flash = if (hitFlash) 0.72f else 0f
    GLES30.glUniform1f(uEmissive, flash)
    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.WHITE))
    GLES30.glUniform1i(uAlbedo, 0)

    fun drawPart(
      mesh: Mesh,
      tx: Float, ty: Float, tz: Float,
      rx: Float = 0f, rz: Float = 0f,
      tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f,
      spec: Float = 0.25f, shin: Float = 26f,
    ) {
      System.arraycopy(modelMat, 0, partMat, 0, 16)
      Matrix.translateM(partMat, 0, tx, ty, tz)
      if (rx != 0f) Matrix.rotateM(partMat, 0, rx, 1f, 0f, 0f)
      if (rz != 0f) Matrix.rotateM(partMat, 0, rz, 0f, 0f, 1f)
      Matrix.multiplyMM(mvpMat, 0, vpMatrix, 0, partMat, 0)
      extractNormalMat(partMat, normMat)
      GLES30.glUniformMatrix4fv(uMVP, 1, false, mvpMat, 0)
      GLES30.glUniformMatrix4fv(uModel, 1, false, partMat, 0)
      GLES30.glUniformMatrix3fv(uNormalMat, 1, false, normMat, 0)
      GLES30.glUniform4f(uTint, tintR, tintG, tintB, 1f)
      GLES30.glUniform1f(uSpec, spec)
      GLES30.glUniform1f(uShin, shin)
      mesh.draw()
    }

    val (ar, ag, ab) = accentColor
    val (br, bg, bb) = bodyTint
    drawPart(torsoMesh, 0f, 0.78f, 0f, tintR = br, tintG = bg, tintB = bb)
    drawPart(headMesh, 0f, 1.38f, 0f, tintR = br * 0.45f + 0.55f, tintG = bg * 0.45f + 0.55f, tintB = bb * 0.45f + 0.55f)
    drawPart(visorMesh, 0f, 1.38f, 0f, tintR = ar, tintG = ag, tintB = ab, spec = 0.75f, shin = 64f)

    drawPart(legMesh, -0.13f, 0.76f, 0f, rx = lLegRx, rz = lLegRz, tintR = br, tintG = bg, tintB = bb)
    drawPart(legMesh, 0.13f, 0.76f, 0f, rx = rLegRx, rz = rLegRz, tintR = br, tintG = bg, tintB = bb)

    drawPart(armMesh, -0.31f, 1.24f, 0f, rx = lArmRx, rz = -8f, tintR = br, tintG = bg, tintB = bb)
    drawPart(armMesh, 0.31f, 1.24f, 0f, rx = rArmRx, rz = 8f, tintR = br, tintG = bg, tintB = bb)

    // Held optical pistol pointing forward (kicks upward slightly when firing)
    drawPart(pistolPropMesh, 0.25f, 1.15f + (if (isShooting) 0.05f else 0f), -0.34f, rx = shootKick * 0.7f, spec = 0.65f, shin = 52f)

    if (muzzleFlash) {
      GLES30.glUniform1f(uEmissive, 2.2f)
      drawPart(muzzleFlashMesh, 0.25f, 1.20f, -0.62f, tintR = 1f, tintG = 0.78f, tintB = 0.30f)
    }

    GLES30.glUniform1f(uEmissive, 0f)
  }

  private fun extractNormalMat(m: FloatArray, out: FloatArray) {
    out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
    out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
    out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
  }
}
