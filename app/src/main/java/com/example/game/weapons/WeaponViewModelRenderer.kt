package com.example.game.weapons

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.Matrix
import com.example.game.engine.GlbMeshLoader
import com.example.game.engine.LoadedGlbModel
import com.example.game.engine.Mesh
import com.example.game.engine.MeshBuilder
import com.example.game.engine.RawGlbModel
import com.example.game.engine.TexId
import com.example.game.engine.TextureAtlas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * First-person weapon renderer integrating the verified CC0-1.0 Quaternius 3D game props:
 *  - models/pistol_2.glb (1,689 tris, stylized fictional sci-fi tactical pistol)
 *  - models/sight_3.glb  (216 tris, separate top-mounted open reflex optical sight with glass lens)
 *
 * Includes a full multi-stage 3D reload sequence with independent animated parts:
 *  1. Pistol smoothly raises upward and cants slightly out of screen center (optic stays mounted).
 *  2. Left support hand drops down; separate empty 3D magazine detaches and tumbles downward out of view.
 *  3. Fresh 3D magazine (with visible brass top cartridge) appears in the left hand and rises to the magwell.
 *  4. Left hand visibly inserts the fresh magazine straight into the pistol grip with a crisp seat bump.
 *  5. Left hand taps/racks the rear top edge and returns to its normal support grip.
 *  6. Pistol smoothly returns to its original first-person position.
 */
class WeaponViewModelRenderer {
  private lateinit var pistolModel: LoadedGlbModel
  private lateinit var opticModel: LoadedGlbModel
  private lateinit var emptyMagazineMesh: Mesh
  private lateinit var fullMagazineMesh: Mesh
  private lateinit var rightHandMesh: Mesh
  private lateinit var leftHandMesh: Mesh
  private lateinit var opticDotMesh: Mesh
  private lateinit var muzzleFlashMesh: Mesh

  private var opticCenterX = 0f
  private var opticCenterY = 0.102f
  private var opticCenterZ = -0.073f
  private var muzzleY = 0.056f
  private var muzzleZ = -0.292f

  // Magwell anchor matching scaled pistol_2.glb grip bottom (X=0, Y=-0.060..0, Z=+0.014)
  private val magAnchorX = 0f
  private val magAnchorY = -0.032f
  private val magAnchorZ = 0.014f

  private val projMat = FloatArray(16)
  private val modelMat = FloatArray(16)
  private val partMat = FloatArray(16)
  private val handMat = FloatArray(16)
  private val mvpMat = FloatArray(16)
  private val normMat = FloatArray(9)

  data class PreparedWeaponData(
    val pistol: RawGlbModel,
    val optic: RawGlbModel,
    val scale: Float,
  )

  fun prepareModels(assets: AssetManager): PreparedWeaponData {
    val scale = 0.34f
    val pistol = GlbMeshLoader.parseFromAssets(
      assets = assets,
      assetPath = "models/pistol_2.glb",
      rotateYPlus90 = true,
      scaleMultiplier = scale,
    )
    val mountY = 0.230f * scale
    val mountZ = -0.180f * scale
    val optic = GlbMeshLoader.parseFromAssets(
      assets = assets,
      assetPath = "models/sight_3.glb",
      rotateYPlus90 = true,
      scaleMultiplier = scale,
      offsetX = 0f,
      offsetY = mountY,
      offsetZ = mountZ,
      glassAlpha = 0.24f,
    )
    return PreparedWeaponData(pistol, optic, scale)
  }

  fun init(assets: AssetManager) {
    initWithPrepared(prepareModels(assets))
  }

  fun initWithPrepared(prepared: PreparedWeaponData) {
    val scale = prepared.scale
    pistolModel = prepared.pistol.uploadToGl()
    opticModel = prepared.optic.uploadToGl()

    opticCenterX = opticModel.glassCenterX
    opticCenterY = opticModel.glassCenterY
    opticCenterZ = opticModel.glassCenterZ
    muzzleY = 0.166f * scale
    muzzleZ = pistolModel.minZ - 0.015f

    // Separate 3D EMPTY magazine (dark hollow top follower, orange baseplate)
    emptyMagazineMesh = MeshBuilder().apply {
      addCenteredBox(0f, 0f, 0f, 0.021f, 0.078f, 0.030f, 0.22f, 0.25f, 0.29f)
      // Side witness strip
      addCenteredBox(0f, 0.008f, 0.0155f, 0.007f, 0.044f, 0.002f, 0.10f, 0.12f, 0.14f)
      // Dark empty top mouth
      addCenteredBox(0f, 0.040f, 0f, 0.016f, 0.006f, 0.024f, 0.08f, 0.09f, 0.11f)
      // Parkour-orange baseplate for unmistakable falling silhouette
      addCenteredBox(0f, -0.042f, 0.002f, 0.028f, 0.012f, 0.040f, 1.0f, 0.54f, 0.16f)
    }.build()

    // Separate 3D FULL magazine (same chassis + gleaming brass top round!)
    fullMagazineMesh = MeshBuilder().apply {
      addCenteredBox(0f, 0f, 0f, 0.021f, 0.078f, 0.030f, 0.24f, 0.27f, 0.32f)
      addCenteredBox(0f, 0.008f, 0.0155f, 0.007f, 0.044f, 0.002f, 0.85f, 0.68f, 0.24f)
      // Shiny brass top cartridge visible as new mag enters the weapon
      addCylinderZ(0f, 0.043f, -0.013f, 0.011f, 0.0055f, 0.0055f, 8, 0.94f, 0.74f, 0.28f)
      addCenteredBox(0f, -0.042f, 0.002f, 0.028f, 0.012f, 0.040f, 1.0f, 0.54f, 0.16f)
    }.build()

    // Stylized Roblox-inspired right grip hand & tactical sleeve (holds pistol frame)
    rightHandMesh = MeshBuilder().apply {
      addCenteredBox(0.014f, -0.022f, 0.012f, 0.068f, 0.078f, 0.086f, 0.22f, 0.25f, 0.29f)
      addCenteredBox(0.014f, 0.010f, 0.012f, 0.070f, 0.014f, 0.088f, 1.0f, 0.54f, 0.16f)
      addCenteredBox(0.036f, -0.074f, 0.145f, 0.082f, 0.084f, 0.205f, 0.20f, 0.24f, 0.30f)
    }.build()

    // Stylized Roblox-inspired left support hand & forearm (independently animated during reload)
    leftHandMesh = MeshBuilder().apply {
      addCenteredBox(-0.026f, -0.038f, -0.018f, 0.066f, 0.068f, 0.088f, 0.20f, 0.23f, 0.27f)
      addCenteredBox(-0.026f, -0.012f, -0.012f, 0.068f, 0.013f, 0.082f, 1.0f, 0.54f, 0.16f)
      addCenteredBox(-0.072f, -0.082f, 0.118f, 0.078f, 0.078f, 0.215f, 0.20f, 0.24f, 0.30f)
    }.build()

    // Crisp glowing red-orange reflex aiming dot centered inside Sight_3 optical glass window
    opticDotMesh = MeshBuilder().apply {
      addSphere(0f, 0f, 0f, 0.0020f, 0.0020f, 0.0020f, 4, 6, 1.0f, 0.28f, 0.10f)
      addCenteredBox(-0.0068f, 0f, 0f, 0.0040f, 0.0011f, 0.001f, 1.0f, 0.50f, 0.15f)
      addCenteredBox(0.0068f, 0f, 0f, 0.0040f, 0.0011f, 0.001f, 1.0f, 0.50f, 0.15f)
      addCenteredBox(0f, 0.0068f, 0f, 0.0011f, 0.0040f, 0.001f, 1.0f, 0.50f, 0.15f)
      addCenteredBox(0f, -0.0068f, 0f, 0.0011f, 0.0040f, 0.001f, 1.0f, 0.50f, 0.15f)
    }.build()

    // Spiky 3D muzzle flash star burst
    muzzleFlashMesh = MeshBuilder().apply {
      addCenteredBox(0f, 0f, 0f, 0.19f, 0.026f, 0.026f, 1f, 0.82f, 0.30f)
      addCenteredBox(0f, 0f, 0f, 0.026f, 0.19f, 0.026f, 1f, 0.88f, 0.40f)
      addCenteredBox(0f, 0f, -0.042f, 0.042f, 0.042f, 0.18f, 1f, 0.96f, 0.68f)
    }.build()
  }

  fun release() {
    pistolModel.release()
    opticModel.release()
    listOf(
      emptyMagazineMesh, fullMagazineMesh,
      rightHandMesh, leftHandMesh, opticDotMesh, muzzleFlashMesh,
    ).forEach { it.release() }
  }

  fun draw(
    aspect: Float,
    adsBlend: Float,
    recoilKick: Float,
    bobTime: Float,
    bobAmount: Float,
    reloadProgress: Float,
    sprintBlend: Float,
    slideBlend: Float,
    muzzleFlashTimer: Float,
    program: Int,
    atlas: TextureAtlas,
    uMVP: Int, uModel: Int, uNormalMat: Int,
    uAlbedo: Int, uTint: Int, uSpec: Int, uShin: Int, uEmissive: Int, uMuzzleGlow: Int,
    weaponTint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
    weaponSpecBoost: Float = 0f,
    muzzleTint: Triple<Float, Float, Float> = Triple(1f, 0.85f, 0.40f),
  ) {
    GLES30.glUseProgram(program)
    // Clear depth buffer so pistol never clips into parkour arena walls
    GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)

    val vmFov = 58f - adsBlend * 14f
    Matrix.perspectiveM(projMat, 0, vmFov, aspect, 0.04f, 8f)

    // Hip carry position vs exact ADS optical window alignment (lens center -> camera (0, 0))
    val hx = 0.165f;         val hy = -0.172f;       val hz = -0.295f
    val ax = -opticCenterX;  val ay = -opticCenterY; val az = -0.135f

    val isReloading = reloadProgress > 0f && reloadProgress < 1f
    val rp = reloadProgress.coerceIn(0f, 1f)

    // ---- 1. Pistol Reload Pose (raises upward & slightly out of center, tilts magwell toward viewer) ----
    val raiseEnv = if (isReloading) {
      val up = smoothStep(0.00f, 0.18f, rp)
      val down = 1f - smoothStep(0.82f, 1.00f, rp)
      up * down
    } else 0f

    // Crisp tactile upward seat bump when fresh magazine clicks home (~0.72)
    val seatBump = if (isReloading && rp in 0.69f..0.80f) {
      sin(((rp - 0.69f) / 0.11f) * PI.toFloat())
    } else 0f
    // Slight slide release dip/rack kick (~0.80..0.90)
    val rackKick = if (isReloading && rp in 0.78f..0.90f) {
      sin(((rp - 0.78f) / 0.12f) * PI.toFloat())
    } else 0f
    // Tiny pop as empty mag releases (~0.16..0.24)
    val ejectPop = if (isReloading && rp in 0.16f..0.25f) {
      sin(((rp - 0.16f) / 0.09f) * PI.toFloat())
    } else 0f

    // Fully lock sway, bob, and slide roll to zero at ADS=1 so the optical sight stays dead-center
    val adsLock = (1f - adsBlend).coerceIn(0f, 1f)
    val bobDamp = adsLock * (1f - raiseEnv * 0.65f)
    val bobX = cos(bobTime) * 0.013f * bobAmount * bobDamp
    val bobY = abs(sin(bobTime)) * -0.015f * bobAmount * bobDamp
    val bobRoll = sin(bobTime) * 1.4f * bobAmount * bobDamp

    val tx = hx + (ax - hx) * adsBlend + bobX - sprintBlend * 0.012f * adsLock - raiseEnv * 0.048f
    val ty = hy + (ay - hy) * adsBlend + bobY - sprintBlend * 0.008f * adsLock + raiseEnv * 0.064f + seatBump * 0.016f - ejectPop * 0.006f
    val tz = hz + (az - hz) * adsBlend + recoilKick * 0.050f + raiseEnv * 0.036f + rackKick * 0.016f

    Matrix.setIdentityM(modelMat, 0)
    Matrix.translateM(modelMat, 0, tx, ty, tz)

    // Pivot rotations around the optical sight center during ADS so recoil/cant never drift the reticle off center
    val px = opticCenterX * adsBlend
    val py = opticCenterY * adsBlend
    val pz = opticCenterZ * adsBlend
    if (px != 0f || py != 0f || pz != 0f) {
      Matrix.translateM(modelMat, 0, px, py, pz)
    }

    // Ready-run weapon sway & parkour slide cant (completely damped in ADS so sight remains aligned)
    Matrix.rotateM(modelMat, 0, -sprintBlend * 7f * adsLock, 0f, 1f, 0f)
    Matrix.rotateM(modelMat, 0, sprintBlend * 3f * adsLock, 1f, 0f, 0f)
    Matrix.rotateM(modelMat, 0, bobRoll + slideBlend * 20f * adsLock, 0f, 0f, 1f)

    // Pistol reload tilt: pitch upward + yaw slightly + roll inward so magwell faces the player clearly
    if (raiseEnv > 0.001f) {
      Matrix.rotateM(modelMat, 0, 26f * raiseEnv + seatBump * 5.5f + rackKick * 3.5f, 1f, 0f, 0f)
      Matrix.rotateM(modelMat, 0, -14f * raiseEnv, 0f, 1f, 0f)
      Matrix.rotateM(modelMat, 0, -28f * raiseEnv, 0f, 0f, 1f)
    }

    // Crisp upward muzzle kick on fire (never canceled by ADS transition!)
    Matrix.rotateM(modelMat, 0, recoilKick * (if (adsBlend > 0.5f) 5.8f else 9.0f), 1f, 0f, 0f)

    if (px != 0f || py != 0f || pz != 0f) {
      Matrix.translateM(modelMat, 0, -px, -py, -pz)
    }

    val flashGlow = if (muzzleFlashTimer > 0f) (muzzleFlashTimer / 0.055f).coerceIn(0f, 1f) else 0f
    GLES30.glUniform1f(uMuzzleGlow, flashGlow)
    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.WHITE))
    GLES30.glUniform1i(uAlbedo, 0)

    fun drawMatrix(
      mesh: Mesh,
      mat: FloatArray,
      spec: Float = 0.55f, shin: Float = 48f, emissive: Float = 0f,
      tint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
    ) {
      Matrix.multiplyMM(mvpMat, 0, projMat, 0, mat, 0)
      extractNorm(mat, normMat)
      GLES30.glUniformMatrix4fv(uMVP, 1, false, mvpMat, 0)
      GLES30.glUniformMatrix4fv(uModel, 1, false, mat, 0)
      GLES30.glUniformMatrix3fv(uNormalMat, 1, false, normMat, 0)
      GLES30.glUniform4f(uTint, tint.first, tint.second, tint.third, 1f)
      GLES30.glUniform1f(uSpec, spec)
      GLES30.glUniform1f(uShin, shin)
      GLES30.glUniform1f(uEmissive, emissive)
      mesh.draw()
    }

    fun drawPart(
      mesh: Mesh,
      ox: Float = 0f, oy: Float = 0f, oz: Float = 0f,
      rx: Float = 0f, rz: Float = 0f,
      spec: Float = 0.55f, shin: Float = 48f, emissive: Float = 0f,
      tint: Triple<Float, Float, Float> = Triple(1f, 1f, 1f),
    ) {
      System.arraycopy(modelMat, 0, partMat, 0, 16)
      if (ox != 0f || oy != 0f || oz != 0f) Matrix.translateM(partMat, 0, ox, oy, oz)
      if (rx != 0f) Matrix.rotateM(partMat, 0, rx, 1f, 0f, 0f)
      if (rz != 0f) Matrix.rotateM(partMat, 0, rz, 0f, 0f, 1f)
      drawMatrix(mesh, partMat, spec, shin, emissive, tint)
    }

    // ---- 2. Draw Pistol Body + Mounted Optical Sight (with equipped weapon finish!) ----
    val kickBack = recoilKick * 0.012f + rackKick * 0.010f
    drawPart(
      pistolModel.opaque,
      oz = kickBack,
      spec = (0.62f + weaponSpecBoost).coerceAtMost(1.0f),
      shin = 56f + weaponSpecBoost * 40f,
      tint = weaponTint,
    )
    drawPart(opticModel.opaque, oz = kickBack, spec = 0.72f, shin = 64f, tint = weaponTint)

    // Right hand stays locked around the pistol grip
    drawPart(rightHandMesh, spec = 0.16f, shin = 14f)

    // ---- 3. Independent Left Hand Reload Choreography ----
    var lhX = 0f; var lhY = 0f; var lhZ = 0f
    var lhRx = 0f; var lhRz = 0f
    if (isReloading) {
      when {
        // Drop down away from gun to let empty mag drop & reach pouch
        rp < 0.36f -> {
          val t = smoothStep(0.04f, 0.28f, rp)
          lhX = -0.028f * t
          lhY = -0.220f * t
          lhZ = 0.055f * t
          lhRx = -24f * t
          lhRz = 18f * t
        }
        // Bring fresh magazine UP directly beneath tilted magwell
        rp < 0.56f -> {
          val t = smoothStep(0.36f, 0.56f, rp)
          lhX = lerp(-0.028f, 0.022f, t)
          lhY = lerp(-0.220f, -0.118f, t)
          lhZ = lerp(0.055f, 0.032f, t)
          lhRx = lerp(-24f, 12f, t)
          lhRz = lerp(18f, 8f, t)
        }
        // Drive fresh magazine firmly UP straight into magwell
        rp < 0.74f -> {
          val t = smoothStep(0.56f, 0.72f, rp)
          lhX = lerp(0.022f, 0.026f, t)
          lhY = lerp(-0.118f, -0.036f, t)
          lhZ = lerp(0.032f, 0.028f, t)
          lhRx = lerp(12f, 16f, t)
          lhRz = lerp(8f, 4f, t)
        }
        // Sweep up to tap/rack top rear slide, then return to normal grip
        rp < 0.86f -> {
          val t = smoothStep(0.74f, 0.82f, rp)
          val tap = sin(smoothStep(0.78f, 0.86f, rp) * PI.toFloat())
          lhX = lerp(0.026f, 0.008f, t)
          lhY = lerp(-0.036f, 0.088f, t) - tap * 0.012f
          lhZ = lerp(0.028f, -0.008f, t) + tap * 0.024f
          lhRx = lerp(16f, -10f, t)
          lhRz = lerp(4f, -10f, t)
        }
        else -> {
          val t = smoothStep(0.86f, 1.00f, rp)
          lhX = lerp(0.008f, 0f, t)
          lhY = lerp(0.088f, 0f, t)
          lhZ = lerp(-0.008f, 0f, t)
          lhRx = lerp(-10f, 0f, t)
          lhRz = lerp(-10f, 0f, t)
        }
      }
    }
    System.arraycopy(modelMat, 0, handMat, 0, 16)
    Matrix.translateM(handMat, 0, lhX, lhY, lhZ)
    if (lhRx != 0f) Matrix.rotateM(handMat, 0, lhRx, 1f, 0f, 0f)
    if (lhRz != 0f) Matrix.rotateM(handMat, 0, lhRz, 0f, 0f, 1f)
    drawMatrix(leftHandMesh, handMat, spec = 0.16f, shin = 14f)

    // ---- 4. Separate 3D Magazines (Empty drops out -> Fresh enters via left hand -> Seated!) ----
    if (!isReloading) {
      // Normal seated magazine inside pistol grip
      drawPart(fullMagazineMesh, ox = magAnchorX, oy = magAnchorY, oz = magAnchorZ, rx = -8f, spec = 0.48f, shin = 42f)
    } else {
      // A) Empty magazine detaches at 0.16 and falls/tumbles completely out of view by 0.50
      if (rp < 0.50f) {
        val dropT = if (rp <= 0.16f) 0f else ((rp - 0.16f) / 0.34f).coerceIn(0f, 1f)
        val fallY = -(dropT * 0.12f + dropT * dropT * 0.52f)
        val driftX = -dropT * 0.085f
        val driftZ = dropT * 0.045f
        val tumbleX = -8f + dropT * 105f
        val tumbleZ = dropT * 48f
        drawPart(
          emptyMagazineMesh,
          ox = magAnchorX + driftX,
          oy = magAnchorY + fallY,
          oz = magAnchorZ + driftZ,
          rx = tumbleX,
          rz = tumbleZ,
          spec = 0.46f,
          shin = 38f,
        )
      }

      // B) Fresh magazine appears in left hand at 0.36, rises beneath magwell, inserts straight into grip at 0.72!
      if (rp >= 0.36f && rp < 0.73f) {
        val insertT = smoothStep(0.56f, 0.73f, rp)
        val riseT = smoothStep(0.36f, 0.56f, rp)
        // Starts low off-screen (-0.28f), aligns straight beneath magwell (-0.115f), slides home (0f)
        val magY = if (rp < 0.56f) lerp(-0.290f, -0.118f, riseT) else lerp(-0.118f, 0f, insertT)
        val magX = if (rp < 0.56f) lerp(-0.042f, 0f, riseT) else 0f
        val magZ = if (rp < 0.56f) lerp(0.036f, 0.008f, riseT) else lerp(0.008f, 0f, insertT)
        val magRx = if (rp < 0.56f) lerp(-26f, -8f, riseT) else -8f
        drawPart(
          fullMagazineMesh,
          ox = magAnchorX + magX,
          oy = magAnchorY + magY,
          oz = magAnchorZ + magZ,
          rx = magRx,
          spec = 0.52f,
          shin = 48f,
        )
      } else if (rp >= 0.73f) {
        // Fresh magazine is locked inside the pistol for the remainder of the reload
        drawPart(fullMagazineMesh, ox = magAnchorX, oy = magAnchorY, oz = magAnchorZ, rx = -8f, spec = 0.48f, shin = 42f)
      }
    }

    // ---- 5. Translucent Sight_3 Optical Lens Glass + Glowing Reticle Dot ----
    opticModel.glass?.let { glassMesh ->
      GLES30.glEnable(GLES30.GL_BLEND)
      GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
      GLES30.glDepthMask(false)
      drawPart(glassMesh, oz = kickBack, spec = 0.9f, shin = 90f, emissive = 0.22f)
      GLES30.glDepthMask(true)
      GLES30.glDisable(GLES30.GL_BLEND)
    }
    drawPart(
      opticDotMesh,
      ox = opticCenterX,
      oy = opticCenterY,
      oz = opticCenterZ + 0.002f + kickBack,
      emissive = 2.0f,
    )

    // ---- 6. Muzzle Flash Burst (tinted by equipped VFX cosmetic!) ----
    if (muzzleFlashTimer > 0f && !isReloading) {
      drawPart(muzzleFlashMesh, ox = 0f, oy = muzzleY, oz = muzzleZ, emissive = 2.4f, tint = muzzleTint)
    }
    GLES30.glUniform1f(uMuzzleGlow, 0f)
  }

  private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
  }

  private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

  private fun extractNorm(m: FloatArray, out: FloatArray) {
    out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
    out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
    out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
  }
}
