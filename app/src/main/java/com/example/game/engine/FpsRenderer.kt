package com.example.game.engine

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.entities.CharacterRenderer
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.QualityLevel
import com.example.game.model.TimeOfDayPreset
import com.example.game.model.WeatherType
import com.example.game.modes.ExtremeGameMode
import com.example.game.weapons.WeaponViewModelRenderer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import java.util.concurrent.Future
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Lightweight, high-FPS OpenGL ES 3.0 renderer for the compact Pistol Parkour Arena:
 * - Adjustable PCF directional sun shadows
 * - Crisp modern rooftop sky dome
 * - Batched textured parkour arena geometry (~7 draw calls!)
 * - Reactive steel bullseye targets, ammo pads & animated Roblox-inspired characters
 * - Tracers, ricochet sparks & persistent bullet impact marks
 * - Depth-cleared modern 3D Pistol + Optical Reflex Sight viewmodel pass
 */
class FpsRenderer(
  private val sim: GameSimulation,
  private val assets: AssetManager,
  private val onReadyChanged: (Boolean) -> Unit = {},
  private val onError: (String?) -> Unit = {},
) : GLSurfaceView.Renderer {
  private val atlas = TextureAtlas()
  private val characterRenderer = CharacterRenderer()
  private val pistolRenderer = WeaponViewModelRenderer()

  private var worldProg = 0
  private var shadowProg = 0
  private var skyProg = 0
  private var fxProg = 0
  private var vmProg = 0

  private var uW_MVP = 0; private var uW_Model = 0; private var uW_LightVP = 0; private var uW_NormalMat = 0
  private var uW_Albedo = 0; private var uW_ShadowMap = 0
  private var uW_SunDir = 0; private var uW_SunColor = 0; private var uW_SkyColor = 0; private var uW_GroundColor = 0
  private var uW_FogColor = 0; private var uW_FogDensity = 0; private var uW_UseFog = 0; private var uW_UseShadows = 0
  private var uW_CamPos = 0; private var uW_Tint = 0; private var uW_Spec = 0; private var uW_Shin = 0; private var uW_Emissive = 0
  private var uW_ShadowSamples = 0; private var uW_AmbientMult = 0; private var uW_Wetness = 0
  private var uW_PointPos = 0; private var uW_PointColor = 0; private var uW_PointInt = 0

  private var uS_LightMVP = 0
  private var uSky_VP = 0; private var uSky_SunDir = 0; private var uSky_Time = 0
  private var uSky_SunColor = 0; private var uSky_Zenith = 0; private var uSky_Mid = 0
  private var uSky_Horizon = 0; private var uSky_Ground = 0; private var uSky_CloudDensity = 0; private var uSky_StarIntensity = 0
  private var uFx_VP = 0
  private var uVM_MVP = 0; private var uVM_Model = 0; private var uVM_NormalMat = 0
  private var uVM_Albedo = 0; private var uVM_Tint = 0; private var uVM_Spec = 0; private var uVM_Shin = 0; private var uVM_Emissive = 0; private var uVM_MuzzleGlow = 0

  private lateinit var skyMesh: Mesh
  private lateinit var targetMesh: Mesh
  private lateinit var ammoPadMesh: Mesh
  private lateinit var impactMesh: Mesh
  private lateinit var bulletMesh: Mesh

  private var shadowFbo = 0
  private var shadowTex = 0
  private var activeShadowSize = 0

  private var fxVao = 0
  private var fxVbo = 0
  private val maxFxVerts = 2600
  private val fxData = FloatArray(maxFxVerts * 7)
  private lateinit var fxBuf: FloatBuffer

  private val projMat = FloatArray(16)
  private val viewMat = FloatArray(16)
  private val vpMat = FloatArray(16)
  private val skyViewMat = FloatArray(16)
  private val skyVPMat = FloatArray(16)
  private val lightViewMat = FloatArray(16)
  private val lightProjMat = FloatArray(16)
  private val lightVPMat = FloatArray(16)
  private val modelMat = FloatArray(16)
  private val viewTmpMat = FloatArray(16)
  private val mvpMat = FloatArray(16)
  private val normMat = FloatArray(9)
  private val eye = Vec3()
  private val center = Vec3()

  // Crisp angled late-afternoon sun highlighting rooftops, slide tunnels & orange ledges
  private val sunDir = floatArrayOf(0.52f, 0.56f, -0.64f)

  private var width = 1280
  private var height = 720
  private var lastFrameNs = System.nanoTime()
  private var fpsAccumTime = 0f
  private var fpsFrames = 0
  private var currentFps = 60
  private var totalTime = 0f

  // Staged initialization ensures Frame 0 swaps in <10ms so SurfaceSyncGroup never times out
  private var initStage = 0
  private var shadowFboSupported = true
  private val prepExecutor = Executors.newSingleThreadExecutor { r ->
    Thread(r, "fps-asset-prep").apply { isDaemon = true }
  }
  private var preparedBitmapsFuture: Future<Array<Bitmap>>? = null
  private var preparedWeaponFuture: Future<WeaponViewModelRenderer.PreparedWeaponData>? = null
  private var cachedPreparedWeapon: WeaponViewModelRenderer.PreparedWeaponData? = null

  init {
    val sl = kotlin.math.sqrt(sunDir[0] * sunDir[0] + sunDir[1] * sunDir[1] + sunDir[2] * sunDir[2])
    sunDir[0] /= sl; sunDir[1] /= sl; sunDir[2] /= sl
  }

  @Volatile private var glFailed = false

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)
    GLES30.glClearColor(0.22f, 0.34f, 0.48f, 1f)

    // Reset staged GL initialization cleanly (also safe across EGL context loss)
    initStage = 0
    glFailed = false
    onReadyChanged(false)
    onError(null)
    activeShadowSize = 0
    shadowFbo = 0
    shadowTex = 0
    shadowFboSupported = true
    lastFrameNs = System.nanoTime()

    // Start CPU-only bitmap synthesis & GLB parsing off the GL thread immediately
    if (preparedBitmapsFuture == null) {
      preparedBitmapsFuture = prepExecutor.submit<Array<Bitmap>> { atlas.prepareBitmaps() }
    }
    if (cachedPreparedWeapon == null && preparedWeaponFuture == null) {
      preparedWeaponFuture = prepExecutor.submit<WeaponViewModelRenderer.PreparedWeaponData> {
        pistolRenderer.prepareModels(assets)
      }
    }
  }

  private fun advanceInitStage(): Boolean {
    return when (initStage) {
      0 -> {
        // Frame 0: commit an instant clear frame so SurfaceView & SurfaceSyncGroup finish immediately
        initStage = 1
        false
      }
      1 -> {
        // Frame 1: compile GLSL ES 3.00 programs off the initial sync transaction
        compileAllShaders()
        initFxBuffer()
        initStage = 2
        false
      }
      2 -> {
        // Frame 2: wait for background CPU prep (usually already finished) and upload buffers
        val bitmaps = preparedBitmapsFuture?.get()
        preparedBitmapsFuture = null
        if (bitmaps != null) {
          atlas.uploadBitmaps(bitmaps)
        } else {
          atlas.init()
        }

        val weaponData = cachedPreparedWeapon ?: preparedWeaponFuture?.get()?.also {
          cachedPreparedWeapon = it
        }
        preparedWeaponFuture = null
        if (weaponData != null) {
          pistolRenderer.initWithPrepared(weaponData)
        } else {
          pistolRenderer.init(assets)
        }

        sim.map.buildGeometry()
        sim.parkourMap.buildGeometry()
        characterRenderer.init()

        skyMesh = PrimitiveMeshes.createSkySphere()
        targetMesh = MeshBuilder().apply {
          addCenteredBox(0f, 0.25f, 0f, 0.14f, 0.50f, 0.08f, 0.22f, 0.26f, 0.30f)
          addCenteredBox(0f, 1.08f, 0f, 1.02f, 1.18f, 0.07f, 1f, 1f, 1f, uvExact = true)
        }.build()
        ammoPadMesh = MeshBuilder().apply {
          addCenteredBox(0f, 0.06f, 0f, 1.4f, 0.12f, 1.4f, 1f, 1f, 1f, uvExact = true)
        }.build()
        impactMesh = MeshBuilder().apply {
          addSphere(0f, 0f, 0f, 0.065f, 0.065f, 0.065f, 4, 6, 0.12f, 0.12f, 0.13f)
        }.build()
        bulletMesh = PrimitiveMeshes.createBulletMesh()

        ensureShadowMap(sim.settings.graphicsPreset.shadowMapSize)
        lastFrameNs = System.nanoTime()
        initStage = 3
        onReadyChanged(true)
        true
      }
      else -> true
    }
  }

  private fun compileAllShaders() {
    worldProg = Shaders.compileProgram(Shaders.WORLD_VERT, Shaders.WORLD_FRAG, "World")
    shadowProg = Shaders.compileProgram(Shaders.SHADOW_VERT, Shaders.SHADOW_FRAG, "Shadow")
    skyProg = Shaders.compileProgram(Shaders.SKY_VERT, Shaders.SKY_FRAG, "Sky")
    fxProg = Shaders.compileProgram(Shaders.FX_VERT, Shaders.FX_FRAG, "FX")
    vmProg = Shaders.compileProgram(Shaders.VIEWMODEL_VERT, Shaders.VIEWMODEL_FRAG, "VM")

    uW_MVP = GLES30.glGetUniformLocation(worldProg, "uMVP")
    uW_Model = GLES30.glGetUniformLocation(worldProg, "uModel")
    uW_LightVP = GLES30.glGetUniformLocation(worldProg, "uLightVP")
    uW_NormalMat = GLES30.glGetUniformLocation(worldProg, "uNormalMat")
    uW_Albedo = GLES30.glGetUniformLocation(worldProg, "uAlbedo")
    uW_ShadowMap = GLES30.glGetUniformLocation(worldProg, "uShadowMap")
    uW_SunDir = GLES30.glGetUniformLocation(worldProg, "uSunDir")
    uW_SunColor = GLES30.glGetUniformLocation(worldProg, "uSunColor")
    uW_SkyColor = GLES30.glGetUniformLocation(worldProg, "uSkyColor")
    uW_GroundColor = GLES30.glGetUniformLocation(worldProg, "uGroundColor")
    uW_FogColor = GLES30.glGetUniformLocation(worldProg, "uFogColor")
    uW_FogDensity = GLES30.glGetUniformLocation(worldProg, "uFogDensity")
    uW_UseFog = GLES30.glGetUniformLocation(worldProg, "uUseFog")
    uW_UseShadows = GLES30.glGetUniformLocation(worldProg, "uUseShadows")
    uW_CamPos = GLES30.glGetUniformLocation(worldProg, "uCameraPos")
    uW_Tint = GLES30.glGetUniformLocation(worldProg, "uTint")
    uW_Spec = GLES30.glGetUniformLocation(worldProg, "uSpecStrength")
    uW_Shin = GLES30.glGetUniformLocation(worldProg, "uShininess")
    uW_Emissive = GLES30.glGetUniformLocation(worldProg, "uEmissive")
    uW_ShadowSamples = GLES30.glGetUniformLocation(worldProg, "uShadowSamples")
    uW_AmbientMult = GLES30.glGetUniformLocation(worldProg, "uAmbientMult")
    uW_Wetness = GLES30.glGetUniformLocation(worldProg, "uWetness")
    uW_PointPos = GLES30.glGetUniformLocation(worldProg, "uPointPos")
    uW_PointColor = GLES30.glGetUniformLocation(worldProg, "uPointColor")
    uW_PointInt = GLES30.glGetUniformLocation(worldProg, "uPointIntensity")

    uS_LightMVP = GLES30.glGetUniformLocation(shadowProg, "uLightMVP")
    uSky_VP = GLES30.glGetUniformLocation(skyProg, "uViewProj")
    uSky_SunDir = GLES30.glGetUniformLocation(skyProg, "uSunDir")
    uSky_Time = GLES30.glGetUniformLocation(skyProg, "uTime")
    uSky_SunColor = GLES30.glGetUniformLocation(skyProg, "uSunColor")
    uSky_Zenith = GLES30.glGetUniformLocation(skyProg, "uZenithColor")
    uSky_Mid = GLES30.glGetUniformLocation(skyProg, "uMidSkyColor")
    uSky_Horizon = GLES30.glGetUniformLocation(skyProg, "uHorizonColor")
    uSky_Ground = GLES30.glGetUniformLocation(skyProg, "uGroundColor")
    uSky_CloudDensity = GLES30.glGetUniformLocation(skyProg, "uCloudDensity")
    uSky_StarIntensity = GLES30.glGetUniformLocation(skyProg, "uStarIntensity")
    uFx_VP = GLES30.glGetUniformLocation(fxProg, "uViewProj")

    uVM_MVP = GLES30.glGetUniformLocation(vmProg, "uMVP")
    uVM_Model = GLES30.glGetUniformLocation(vmProg, "uModel")
    uVM_NormalMat = GLES30.glGetUniformLocation(vmProg, "uNormalMat")
    uVM_Albedo = GLES30.glGetUniformLocation(vmProg, "uAlbedo")
    uVM_Tint = GLES30.glGetUniformLocation(vmProg, "uTint")
    uVM_Spec = GLES30.glGetUniformLocation(vmProg, "uSpecStrength")
    uVM_Shin = GLES30.glGetUniformLocation(vmProg, "uShininess")
    uVM_Emissive = GLES30.glGetUniformLocation(vmProg, "uEmissive")
    uVM_MuzzleGlow = GLES30.glGetUniformLocation(vmProg, "uMuzzleGlow")
  }

  private fun initFxBuffer() {
    fxBuf = ByteBuffer.allocateDirect(fxData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    val vaos = IntArray(1); val vbos = IntArray(1)
    GLES30.glGenVertexArrays(1, vaos, 0)
    GLES30.glGenBuffers(1, vbos, 0)
    fxVao = vaos[0]; fxVbo = vbos[0]
    GLES30.glBindVertexArray(fxVao)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo)
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, fxData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
    val stride = 7 * 4
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
    GLES30.glEnableVertexAttribArray(1)
    GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 3 * 4)
    GLES30.glBindVertexArray(0)
  }

  private fun ensureShadowMap(size: Int) {
    if (size == activeShadowSize && shadowFbo != 0) return
    if (shadowFbo != 0) {
      GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
      GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0)
    }
    activeShadowSize = size
    val texs = IntArray(1); val fbos = IntArray(1)
    GLES30.glGenTextures(1, texs, 0)
    shadowTex = texs[0]
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
    GLES30.glTexImage2D(
      GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
      size, size, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null,
    )
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    GLES30.glGenFramebuffers(1, fbos, 0)
    shadowFbo = fbos[0]
    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
    GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
    GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
    GLES30.glReadBuffer(GLES30.GL_NONE)
    val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
    if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
      shadowFboSupported = false
      GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
      GLES30.glDeleteTextures(1, intArrayOf(shadowTex), 0)
      shadowFbo = 0
      shadowTex = 0
    }
    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
  }

  override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
    width = w.coerceAtLeast(1)
    height = h.coerceAtLeast(1)
    GLES30.glViewport(0, 0, width, height)
  }

  override fun onDrawFrame(gl: GL10?) {
    if (glFailed) return
    if (initStage < 3) {
      GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
      GLES30.glViewport(0, 0, width, height)
      GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
      try {
        advanceInitStage()
      } catch (t: Throwable) {
        glFailed = true
        onReadyChanged(false)
        onError(t.message ?: t.javaClass.simpleName)
      }
      return
    }

    val now = System.nanoTime()
    val dt = ((now - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
    lastFrameNs = now
    totalTime += dt

    fpsAccumTime += dt
    fpsFrames++
    if (fpsAccumTime >= 0.45f) {
      currentFps = (fpsFrames / fpsAccumTime).toInt().coerceIn(1, 240)
      fpsAccumTime = 0f
      fpsFrames = 0
    }

    sim.consumePendingRemoteMaps(rebuildGlMeshes = true)
    if (sim.worldGeometryDirty) {
      sim.worldGeometryDirty = false
      sim.map.buildGeometry()
      sim.parkourMap.buildGeometry()
    }

    sim.update(dt, currentFps)

    val settings = sim.settings
    val mapDef = sim.map.activeArenaMapId
    val activeTod = if (settings.timeOfDay == TimeOfDayPreset.AUTO) mapDef.defaultTimeOfDay else settings.timeOfDay
    val activeWeather = if (settings.weather == WeatherType.AUTO) mapDef.defaultWeather else settings.weather
    val sd = activeTod.sunDir
    val sLen = kotlin.math.sqrt(sd.first * sd.first + sd.second * sd.second + sd.third * sd.third).coerceAtLeast(0.01f)
    sunDir[0] = sd.first / sLen
    sunDir[1] = sd.second / sLen
    sunDir[2] = sd.third / sLen

    val shadowMapRes = when (settings.shadowQuality) {
      QualityLevel.LOW -> 512
      QualityLevel.MEDIUM -> 1024
      QualityLevel.HIGH -> 2048
    }
    val shadowSamples = when (settings.shadowQuality) {
      QualityLevel.LOW -> 0
      QualityLevel.MEDIUM -> 1
      QualityLevel.HIGH -> 2
    }
    val useShadows = settings.shadowQuality != QualityLevel.LOW && shadowFboSupported
    if (useShadows) {
      ensureShadowMap(shadowMapRes)
      if (shadowFboSupported) renderShadowPass()
    }

    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    GLES30.glViewport(0, 0, width, height)
    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

    val aspect = width.toFloat() / height.toFloat()
    sim.getCameraPositionAndTarget(eye, center)

    Matrix.perspectiveM(projMat, 0, sim.currentFov, aspect, 0.10f, settings.viewDistance.farClip)
    Matrix.setLookAtM(viewMat, 0, eye.x, eye.y, eye.z, center.x, center.y, center.z, 0f, 1f, 0f)
    if (kotlin.math.abs(sim.cameraRollDeg) > 0.05f) {
      Matrix.setIdentityM(modelMat, 0)
      Matrix.rotateM(modelMat, 0, sim.cameraRollDeg, 0f, 0f, 1f)
      Matrix.multiplyMM(viewTmpMat, 0, modelMat, 0, viewMat, 0)
      System.arraycopy(viewTmpMat, 0, viewMat, 0, 16)
    }
    Matrix.multiplyMM(vpMat, 0, projMat, 0, viewMat, 0)

    // 1. Next-Gen dynamic lit world pass (ACES filmic + PCF shadows + micro-detail + rain wetness)
    val baseFogDensity = if (mapDef.isIndoor) 0.015f else 0.0086f
    val fogColor = if (activeWeather == WeatherType.SANDSTORM) {
      Triple(0.84f, 0.62f, 0.36f)
    } else if (activeWeather == WeatherType.FOG) {
      Triple(
        activeTod.fogColor.first * 0.85f + 0.15f,
        activeTod.fogColor.second * 0.85f + 0.15f,
        activeTod.fogColor.third * 0.85f + 0.15f,
      )
    } else {
      activeTod.fogColor
    }

    GLES30.glUseProgram(worldProg)
    GLES30.glUniform3f(uW_SunDir, sunDir[0], sunDir[1], sunDir[2])
    GLES30.glUniform3f(uW_SunColor, activeTod.sunColor.first, activeTod.sunColor.second, activeTod.sunColor.third)
    GLES30.glUniform3f(uW_SkyColor, activeTod.skyColor.first, activeTod.skyColor.second, activeTod.skyColor.third)
    GLES30.glUniform3f(uW_GroundColor, activeTod.groundColor.first, activeTod.groundColor.second, activeTod.groundColor.third)
    GLES30.glUniform3f(uW_FogColor, fogColor.first, fogColor.second, fogColor.third)
    GLES30.glUniform1f(uW_FogDensity, baseFogDensity * activeWeather.fogDensityMult)
    GLES30.glUniform1i(uW_UseFog, 1)
    GLES30.glUniform1i(uW_UseShadows, if (useShadows && shadowFboSupported) 1 else 0)
    GLES30.glUniform1i(uW_ShadowSamples, shadowSamples)
    GLES30.glUniform1f(uW_AmbientMult, if (mapDef.isIndoor) activeTod.ambientMult * 0.82f else activeTod.ambientMult)
    GLES30.glUniform1f(uW_Wetness, if (mapDef.isIndoor) 0.18f else activeWeather.wetness)
    GLES30.glUniform3f(uW_CamPos, eye.x, eye.y, eye.z)
    GLES30.glUniformMatrix4fv(uW_LightVP, 1, false, lightVPMat, 0)
    GLES30.glUniform3f(uW_PointPos, sim.dynamicLightPos.x, sim.dynamicLightPos.y, sim.dynamicLightPos.z)
    GLES30.glUniform3f(uW_PointColor, 1f, 0.76f, 0.34f)
    GLES30.glUniform1f(uW_PointInt, sim.dynamicLightIntensity)
    GLES30.glUniform1f(uW_Emissive, 0f)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
    GLES30.glUniform1i(uW_ShadowMap, 1)

    Matrix.setIdentityM(modelMat, 0)
    extractNorm(modelMat, normMat)
    GLES30.glUniformMatrix4fv(uW_MVP, 1, false, vpMat, 0)
    GLES30.glUniformMatrix4fv(uW_Model, 1, false, modelMat, 0)
    GLES30.glUniformMatrix3fv(uW_NormalMat, 1, false, normMat, 0)
    GLES30.glUniform4f(uW_Tint, 1f, 1f, 1f, 1f)
    for (batch in sim.activeMap.batches) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(batch.texId))
      GLES30.glUniform1i(uW_Albedo, 0)
      GLES30.glUniform1f(uW_Spec, batch.specStrength)
      GLES30.glUniform1f(uW_Shin, batch.shininess)
      batch.mesh.draw()
    }

    if (sim.mode == GameMode.SHOOTER || sim.mode == GameMode.MULTIPLAYER) {
      // Reactive precision shooting targets
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.TARGET_BULLSEYE))
      GLES30.glUniform1i(uW_Albedo, 0)
      GLES30.glUniform1f(uW_Spec, 0.16f)
      GLES30.glUniform1f(uW_Shin, 20f)
      for (rt in sim.map.targets) {
        drawMeshAt(targetMesh, rt.x, rt.y, rt.z, -rt.tiltAngle, rt.facingYawDeg, 1f, 1f, 1f)
      }

      // Ammo resupply pads
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.AMMO_PAD))
      GLES30.glUniform1i(uW_Albedo, 0)
      GLES30.glUniform1f(uW_Emissive, 0.25f)
      for (pad in sim.map.ammoPads) {
        if (!pad.active) continue
        drawMeshAt(ammoPadMesh, pad.x, pad.y, pad.z, 0f, 0f, 1f, 1f, 1f)
      }
      GLES30.glUniform1f(uW_Emissive, 0f)

      // Bullet impact marks left on walls/barriers
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.WHITE))
      GLES30.glUniform1i(uW_Albedo, 0)
      for (im in sim.impacts) {
        drawMeshAt(impactMesh, im.x, im.y, im.z, 0f, 0f, 0.14f, 0.14f, 0.16f)
      }

      if (sim.mode == GameMode.SHOOTER) {
        // Parkour AI enemies (Roblox-inspired proportions, full run/jump/land/slide/shoot animations)
        for (e in sim.enemies) {
          characterRenderer.drawEnemy(
            e, vpMat, atlas,
            uW_MVP, uW_Model, uW_NormalMat, uW_Tint, uW_Albedo, uW_Spec, uW_Shin, uW_Emissive,
          )
        }
      } else {
        // Real-time remote human players in multiplayer room
        for (rp in sim.remotePlayers) {
          characterRenderer.drawRemotePlayer(
            rp, vpMat, atlas,
            uW_MVP, uW_Model, uW_NormalMat, uW_Tint, uW_Albedo, uW_Spec, uW_Shin, uW_Emissive,
          )
        }
      }

      // Sleek metallic 3D enemy bullets oriented strictly along their travel vector
      if (sim.enemyProjectiles.isNotEmpty()) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.WHITE))
        GLES30.glUniform1i(uW_Albedo, 0)
        GLES30.glUniform1f(uW_Spec, 0.88f)
        GLES30.glUniform1f(uW_Shin, 72f)
        GLES30.glUniform1f(uW_Emissive, 0.16f)
        GLES30.glUniform4f(uW_Tint, 1f, 1f, 1f, 1f)
        for (proj in sim.enemyProjectiles) {
          Math3D.buildAlignedTransform(proj.x, proj.y, proj.z, proj.dirX, proj.dirY, proj.dirZ, modelMat)
          Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
          extractNorm(modelMat, normMat)
          GLES30.glUniformMatrix4fv(uW_MVP, 1, false, mvpMat, 0)
          GLES30.glUniformMatrix4fv(uW_Model, 1, false, modelMat, 0)
          GLES30.glUniformMatrix3fv(uW_NormalMat, 1, false, normMat, 0)
          bulletMesh.draw()
        }
        GLES30.glUniform1f(uW_Emissive, 0f)
      }
    } else {
      // PARKOUR MODE ONLY: Glowing checkpoint, moving platforms & finish beacon pads
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas.get(TexId.WHITE))
      GLES30.glUniform1i(uW_Albedo, 0)
      GLES30.glUniform1f(uW_Spec, 0.35f)
      GLES30.glUniform1f(uW_Shin, 36f)
      for (mp in sim.parkourMap.movingPlatforms) {
        GLES30.glUniform1f(uW_Emissive, 0.22f)
        drawScaledBoxAt(ammoPadMesh, mp.x, mp.y - mp.halfH, mp.z, mp.halfW * 1.42f, mp.halfH * 8.0f, mp.halfL * 1.42f, 0.22f, 0.86f, 0.78f)
      }
      for (cp in sim.parkourMap.checkpoints) {
        val pulse = 0.30f + 0.15f * kotlin.math.sin(totalTime * 4.5f + cp.index)
        GLES30.glUniform1f(uW_Emissive, if (cp.reached) 0.35f else pulse)
        val (r, g, b) = when {
          cp.isFinish -> Triple(0.24f, 0.96f, 0.62f)
          cp.reached -> Triple(0.32f, 0.86f, 0.56f)
          else -> Triple(1.0f, 0.64f, 0.18f)
        }
        drawMeshAt(ammoPadMesh, cp.x, cp.y + 0.02f, cp.z, 0f, 0f, r, g, b)
      }
      GLES30.glUniform1f(uW_Emissive, 0f)
    }

    // 2. Dynamic sky dome (time of day, clouds, stars)
    renderSkyPass(activeTod, activeWeather)

    // 3. Tracers, domination beacons, weather streaks, dust motes & sparks
    renderFxPass(activeWeather, activeTod)

    // 4. First-person weapon viewmodel — tinted by active weapon archetype + cosmetics
    if ((sim.mode == GameMode.SHOOTER || sim.mode == GameMode.MULTIPLAYER) &&
      (sim.phase == GamePhase.PLAYING || sim.phase == GamePhase.PAUSED)
    ) {
      val cos = sim.activeCosmetics
      val wt = sim.activeWeapon.tracerRgb
      val wb = sim.activeWeapon.tintRgb
      val blendedTint = Triple(
        cos.weaponTint.first * wb.first,
        cos.weaponTint.second * wb.second,
        cos.weaponTint.third * wb.third,
      )
      val blendedMuzzle = Triple(
        (cos.vfxColor.first + wt.first) * 0.5f,
        (cos.vfxColor.second + wt.second) * 0.5f,
        (cos.vfxColor.third + wt.third) * 0.5f,
      )
      pistolRenderer.draw(
        aspect = aspect,
        adsBlend = sim.adsBlend,
        recoilKick = sim.recoilKick,
        bobTime = sim.bobTime,
        bobAmount = sim.bobAmount,
        reloadProgress = sim.getReloadProgress(),
        sprintBlend = sim.sprintBlend,
        slideBlend = sim.slideBlend,
        muzzleFlashTimer = sim.muzzleFlashTimer,
        program = vmProg,
        atlas = atlas,
        uMVP = uVM_MVP, uModel = uVM_Model, uNormalMat = uVM_NormalMat,
        uAlbedo = uVM_Albedo, uTint = uVM_Tint, uSpec = uVM_Spec, uShin = uVM_Shin,
        uEmissive = uVM_Emissive, uMuzzleGlow = uVM_MuzzleGlow,
        weaponTint = blendedTint,
        weaponSpecBoost = cos.weaponSpecBoost,
        muzzleTint = blendedMuzzle,
      )
    }
  }

  private fun renderShadowPass() {
    val size = activeShadowSize
    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
    GLES30.glViewport(0, 0, size, size)
    GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUseProgram(shadowProg)

    Matrix.setLookAtM(
      lightViewMat, 0,
      sunDir[0] * 48f, sunDir[1] * 48f, sunDir[2] * 48f,
      0f, 0f, 0f,
      0f, 1f, 0f,
    )
    val ortho = 34f
    Matrix.orthoM(lightProjMat, 0, -ortho, ortho, -ortho, ortho, 6f, 110f)
    Matrix.multiplyMM(lightVPMat, 0, lightProjMat, 0, lightViewMat, 0)

    GLES30.glUniformMatrix4fv(uS_LightMVP, 1, false, lightVPMat, 0)
    GLES30.glCullFace(GLES30.GL_FRONT)
    for (batch in sim.activeMap.batches) {
      batch.mesh.draw()
    }
    GLES30.glCullFace(GLES30.GL_BACK)
  }

  private fun renderSkyPass(tod: TimeOfDayPreset, weather: WeatherType) {
    GLES30.glDepthFunc(GLES30.GL_LEQUAL)
    GLES30.glCullFace(GLES30.GL_FRONT)
    GLES30.glUseProgram(skyProg)
    System.arraycopy(viewMat, 0, skyViewMat, 0, 16)
    skyViewMat[12] = 0f; skyViewMat[13] = 0f; skyViewMat[14] = 0f
    Matrix.multiplyMM(skyVPMat, 0, projMat, 0, skyViewMat, 0)
    GLES30.glUniformMatrix4fv(uSky_VP, 1, false, skyVPMat, 0)
    GLES30.glUniform3f(uSky_SunDir, sunDir[0], sunDir[1], sunDir[2])
    GLES30.glUniform1f(uSky_Time, totalTime)
    GLES30.glUniform3f(uSky_SunColor, tod.sunColor.first, tod.sunColor.second, tod.sunColor.third)
    GLES30.glUniform3f(uSky_Zenith, tod.zenithColor.first, tod.zenithColor.second, tod.zenithColor.third)
    GLES30.glUniform3f(uSky_Mid, tod.midSkyColor.first, tod.midSkyColor.second, tod.midSkyColor.third)
    GLES30.glUniform3f(uSky_Horizon, tod.horizonColor.first, tod.horizonColor.second, tod.horizonColor.third)
    GLES30.glUniform3f(uSky_Ground, tod.groundColor.first, tod.groundColor.second, tod.groundColor.third)
    GLES30.glUniform1f(uSky_CloudDensity, weather.cloudDensity)
    GLES30.glUniform1f(uSky_StarIntensity, tod.starIntensity)
    skyMesh.draw()
    GLES30.glCullFace(GLES30.GL_BACK)
    GLES30.glDepthFunc(GLES30.GL_LESS)
  }

  private fun renderFxPass(weather: WeatherType, tod: TimeOfDayPreset) {
    var cursor = 0
    fun pushVert(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float) {
      if (cursor + 7 > fxData.size) return
      fxData[cursor++] = x; fxData[cursor++] = y; fxData[cursor++] = z
      fxData[cursor++] = r; fxData[cursor++] = g; fxData[cursor++] = b; fxData[cursor++] = a
    }

    var tracerVerts = 0
    if (sim.mode == GameMode.SHOOTER || sim.mode == GameMode.MULTIPLAYER) {
      val vc = sim.activeWeapon.tracerRgb
      for (tr in sim.tracers) {
        val a = (tr.life / tr.maxLife).coerceIn(0f, 1f)
        pushVert(tr.x0, tr.y0, tr.z0, vc.first, vc.second, vc.third, a * 0.90f)
        pushVert(tr.x1, tr.y1, tr.z1, (vc.first * 0.5f + 0.5f), (vc.second * 0.5f + 0.5f), (vc.third * 0.5f + 0.5f), a)
        tracerVerts += 2
      }
      // Clean tapered projectile trail emerging directly behind the 3D bullet base
      for (proj in sim.enemyProjectiles) {
        val tailStart = 0.145f
        val tailEnd = 0.72f
        pushVert(
          proj.x - proj.dirX * tailEnd,
          proj.y - proj.dirY * tailEnd,
          proj.z - proj.dirZ * tailEnd,
          0.95f, 0.62f, 0.34f, 0.06f,
        )
        pushVert(
          proj.x - proj.dirX * tailStart,
          proj.y - proj.dirY * tailStart,
          proj.z - proj.dirZ * tailStart,
          1.0f, 0.84f, 0.52f, 0.76f,
        )
        tracerVerts += 2
      }
      // Domination zone vertical beacons (Blue / Red / Amber)
      if (sim.activeExtremeMode == ExtremeGameMode.DOMINATION) {
        for (z in sim.map.captureZones) {
          val (cr, cg, cb) = when (z.ownerTeam) {
            0 -> Triple(0.22f, 0.74f, 0.98f)
            1 -> Triple(0.96f, 0.30f, 0.28f)
            else -> Triple(1.0f, 0.76f, 0.24f)
          }
          pushVert(z.x, z.y + 0.1f, z.z, cr, cg, cb, 0.92f)
          pushVert(z.x, z.y + 9.5f, z.z, cr, cg, cb, 0.08f)
          tracerVerts += 2
        }
      }
    } else {
      // PARKOUR MODE: crisp vertical light beams rising from unreached checkpoints & Finish arch
      for (cp in sim.parkourMap.checkpoints) {
        if (cp.reached && !cp.isFinish) continue
        val h = if (cp.isFinish) 7.5f else 4.2f
        val cr = if (cp.isFinish) 0.24f else 1.0f
        val cg = if (cp.isFinish) 0.96f else 0.64f
        val cb = if (cp.isFinish) 0.62f else 0.18f
        pushVert(cp.x, cp.y + 0.1f, cp.z, cr, cg, cb, 0.92f)
        pushVert(cp.x, cp.y + h, cp.z, cr, cg, cb, 0.06f)
        tracerVerts += 2
      }
    }

    // Dynamic 3D weather streaks (Rain / Sandstorm) around the camera
    val fxMult = when (sim.settings.effectsQuality) {
      QualityLevel.LOW -> 0.4f
      QualityLevel.MEDIUM -> 0.75f
      QualityLevel.HIGH -> 1.0f
    }
    if (!sim.map.activeArenaMapId.isIndoor) {
      when (weather) {
        WeatherType.RAIN -> {
          val drops = (90 * fxMult).toInt()
          for (i in 0 until drops) {
            val seed = i * 1.713f
            val wx = eye.x + ((kotlin.math.sin(seed * 12.3f) * 14f))
            val wz = eye.z + ((kotlin.math.cos(seed * 9.7f) * 14f))
            val wy = 14f - ((totalTime * 16f + seed * 3.1f) % 15f)
            pushVert(wx, wy, wz, 0.74f, 0.86f, 1.0f, 0.42f)
            pushVert(wx + 0.08f, wy - 0.95f, wz + 0.04f, 0.62f, 0.78f, 0.96f, 0.14f)
            tracerVerts += 2
          }
        }
        WeatherType.SANDSTORM -> {
          val gusts = (75 * fxMult).toInt()
          for (i in 0 until gusts) {
            val seed = i * 2.137f
            val wx = eye.x + ((((totalTime * 12f + seed * 7f) % 28f) - 14f))
            val wz = eye.z + (kotlin.math.sin(seed * 5.9f) * 15f)
            val wy = 0.6f + kotlin.math.abs(kotlin.math.cos(seed * 4.3f)) * 5.5f
            pushVert(wx, wy, wz, 0.92f, 0.70f, 0.42f, 0.34f)
            pushVert(wx - 2.4f, wy - 0.18f, wz, 0.88f, 0.64f, 0.36f, 0.05f)
            tracerVerts += 2
          }
        }
        else -> {}
      }
    }

    val startP = cursor / 7
    val maxMotes = (sim.settings.graphicsPreset.dustMotes * fxMult).toInt()
    val moteBright = if (tod == TimeOfDayPreset.NIGHT) 0.55f else 1.0f
    for (i in 0 until minOf(maxMotes, sim.dustMotes.size)) {
      val m = sim.dustMotes[i]
      val s = 0.045f
      pushVert(m.x - s, m.y - s, m.z, moteBright, 0.94f * moteBright, 0.82f * moteBright, 0.28f)
      pushVert(m.x + s, m.y - s, m.z, moteBright, 0.94f * moteBright, 0.82f * moteBright, 0.28f)
      pushVert(m.x, m.y + s, m.z, moteBright, 0.94f * moteBright, 0.82f * moteBright, 0.28f)
    }
    for (p in sim.particles) {
      val s = p.size
      pushVert(p.x - s, p.y - s, p.z, p.r, p.g, p.b, p.a)
      pushVert(p.x + s, p.y - s, p.z, p.r, p.g, p.b, p.a)
      pushVert(p.x, p.y + s * 1.3f, p.z, p.r, p.g, p.b, p.a)
    }
    val totalVerts = cursor / 7
    val triVerts = totalVerts - startP
    if (totalVerts == 0) return

    fxBuf.clear()
    fxBuf.put(fxData, 0, cursor)
    fxBuf.position(0)

    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    GLES30.glDepthMask(false)
    GLES30.glDisable(GLES30.GL_CULL_FACE)
    GLES30.glUseProgram(fxProg)
    GLES30.glUniformMatrix4fv(uFx_VP, 1, false, vpMat, 0)
    GLES30.glBindVertexArray(fxVao)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fxVbo)
    GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, cursor * 4, fxBuf)

    if (tracerVerts > 0) {
      GLES30.glLineWidth(2.6f)
      GLES30.glDrawArrays(GLES30.GL_LINES, 0, tracerVerts)
    }
    if (triVerts > 0) {
      GLES30.glDrawArrays(GLES30.GL_TRIANGLES, startP, triVerts)
    }
    GLES30.glBindVertexArray(0)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glDepthMask(true)
    GLES30.glDisable(GLES30.GL_BLEND)
  }

  private fun drawMeshAt(
    mesh: Mesh,
    x: Float, y: Float, z: Float,
    rx: Float, ry: Float,
    r: Float, g: Float, b: Float,
  ) {
    Matrix.setIdentityM(modelMat, 0)
    Matrix.translateM(modelMat, 0, x, y, z)
    if (ry != 0f) Matrix.rotateM(modelMat, 0, ry, 0f, 1f, 0f)
    if (rx != 0f) Matrix.rotateM(modelMat, 0, rx, 1f, 0f, 0f)
    Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
    extractNorm(modelMat, normMat)
    GLES30.glUniformMatrix4fv(uW_MVP, 1, false, mvpMat, 0)
    GLES30.glUniformMatrix4fv(uW_Model, 1, false, modelMat, 0)
    GLES30.glUniformMatrix3fv(uW_NormalMat, 1, false, normMat, 0)
    GLES30.glUniform4f(uW_Tint, r, g, b, 1f)
    mesh.draw()
  }

  private fun drawScaledBoxAt(
    mesh: Mesh,
    x: Float, y: Float, z: Float,
    sx: Float, sy: Float, sz: Float,
    r: Float, g: Float, b: Float,
  ) {
    Matrix.setIdentityM(modelMat, 0)
    Matrix.translateM(modelMat, 0, x, y, z)
    Matrix.scaleM(modelMat, 0, sx, sy, sz)
    Matrix.multiplyMM(mvpMat, 0, vpMat, 0, modelMat, 0)
    extractNorm(modelMat, normMat)
    GLES30.glUniformMatrix4fv(uW_MVP, 1, false, mvpMat, 0)
    GLES30.glUniformMatrix4fv(uW_Model, 1, false, modelMat, 0)
    GLES30.glUniformMatrix3fv(uW_NormalMat, 1, false, normMat, 0)
    GLES30.glUniform4f(uW_Tint, r, g, b, 1f)
    mesh.draw()
  }

  private fun extractNorm(m: FloatArray, out: FloatArray) {
    out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
    out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
    out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
  }
}
