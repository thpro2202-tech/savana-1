package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Lightweight procedural PCM audio synthesizer tailored solely for the Pistol Parkour Shooter:
 * crisp pistol bark + slide blowback snap, reload mag/slide cycle, dry fire, footsteps,
 * gravel slide, jump/vault whoosh, landing thud, concrete bullet impact, and steel target ping.
 */
class SoundEngine(context: Context) {
  private val sampleRate = 22050
  private val executor = Executors.newFixedThreadPool(4)
  private val vibrator: Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
      mgr?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

  @Volatile var masterVolume: Float = 0.85f
  @Volatile var musicVolume: Float = 0.35f
  @Volatile var muted: Boolean = false
  @Volatile var musicMuted: Boolean = false
  @Volatile var hapticsEnabled: Boolean = true
  @Volatile private var ambientRunning = false
  private var ambientThread: Thread? = null

  private val pistolShot: ShortArray by lazy { synthPistol() }
  private val reloadMag: ShortArray by lazy { synthReload() }
  private val dryFire: ShortArray by lazy { synthDryFire() }
  private val targetHit: ShortArray by lazy { synthTargetDing(false) }
  private val targetBullseye: ShortArray by lazy { synthTargetDing(true) }
  private val wallImpact: ShortArray by lazy { synthImpact() }
  private val footstepSound: ShortArray by lazy { synthFootstep() }
  private val slideSound: ShortArray by lazy { synthSlide() }
  private val jumpSound: ShortArray by lazy { synthJump() }
  private val landSound: ShortArray by lazy { synthLand() }
  private val ammoPickup: ShortArray by lazy { synthPickup() }
  private val enemyShot: ShortArray by lazy { synthEnemyShot() }
  private val playerHit: ShortArray by lazy { synthPlayerHit() }
  private val enemyDown: ShortArray by lazy { synthEnemyDown() }
  private val uiClick: ShortArray by lazy { synthUiClick() }
  private val purchaseChime: ShortArray by lazy { synthPurchaseChime() }
  private val victoryFanfare: ShortArray by lazy { synthVictoryFanfare() }
  private val desertAmbientLoop: ShortArray by lazy { synthDesertAmbient() }

  fun warmup() {
    executor.execute {
      pistolShot; reloadMag; targetHit; targetBullseye; slideSound; jumpSound; enemyShot; playerHit; uiClick
    }
  }

  fun playUiClick() {
    play(uiClick, gain = 0.35f)
    pulse(12L, 45)
  }

  fun playPurchase() {
    play(purchaseChime, gain = 0.65f)
    pulse(28L, 110)
  }

  fun playVictory() {
    play(victoryFanfare, gain = 0.72f)
    pulse(45L, 150)
  }

  @Synchronized
  fun setAmbientEnabled(enabled: Boolean) {
    if (enabled && !ambientRunning) {
      ambientRunning = true
      val t = Thread({
        var track: AudioTrack? = null
        try {
          val pcm = desertAmbientLoop
          track = AudioTrack.Builder()
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
            )
            .setAudioFormat(
              AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
          track.write(pcm, 0, pcm.size)
          track.setLoopPoints(0, pcm.size, -1)
          track.setVolume(if (muted || musicMuted) 0f else (musicVolume * 0.32f).coerceIn(0f, 0.5f))
          track.play()
          while (ambientRunning) {
            val targetVol = if (muted || musicMuted) 0f else (musicVolume * 0.32f).coerceIn(0f, 0.5f)
            track.setVolume(targetVol)
            Thread.sleep(260L)
          }
        } catch (_: Throwable) {
        } finally {
          runCatching { track?.stop() }
          runCatching { track?.release() }
        }
      }, "SavannaAmbientAudio")
      t.isDaemon = true
      ambientThread = t
      t.start()
    } else if (!enabled && ambientRunning) {
      ambientRunning = false
      ambientThread?.interrupt()
      ambientThread = null
    }
  }

  private fun play(pcm: ShortArray, gain: Float = 1f, pitchJitter: Float = 0f) {
    if (muted || masterVolume <= 0.01f) return
    val vol = (masterVolume * gain).coerceIn(0f, 1f)
    executor.execute {
      try {
        val sr =
          if (pitchJitter > 0f) {
            (sampleRate * (1f + (Random.nextFloat() * 2f - 1f) * pitchJitter)).toInt()
          } else sampleRate
        val byteLen = pcm.size * 2
        val track =
          AudioTrack.Builder()
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            )
            .setAudioFormat(
              AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sr)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(byteLen)
            .build()
        track.write(pcm, 0, pcm.size)
        track.setVolume(vol)
        track.play()
        val ms = (pcm.size * 1000L / sr) + 50L
        Thread.sleep(ms)
        track.stop()
        track.release()
      } catch (_: Throwable) {}
    }
  }

  private fun pulse(ms: Long, amp: Int) {
    if (!hapticsEnabled) return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator?.vibrate(VibrationEffect.createOneShot(ms, amp.coerceIn(1, 255)))
      } else {
        @Suppress("DEPRECATION")
        vibrator?.vibrate(ms)
      }
    } catch (_: Throwable) {}
  }

  fun playPistol() {
    play(pistolShot, 0.88f, 0.045f)
    pulse(16, 110)
  }

  fun playReload() = play(reloadMag, 0.70f, 0.02f)

  fun playDryFire() = play(dryFire, 0.55f, 0.03f)

  fun playTargetHit(bullseye: Boolean) {
    if (bullseye) {
      play(targetBullseye, 0.90f, 0.02f)
      pulse(20, 145)
    } else {
      play(targetHit, 0.78f, 0.04f)
      pulse(10, 70)
    }
  }

  fun playImpact() = play(wallImpact, 0.36f, 0.10f)

  fun playFootstep(sprinting: Boolean) = play(footstepSound, if (sprinting) 0.28f else 0.16f, 0.12f)

  fun playSlide() = play(slideSound, 0.48f, 0.05f)

  fun playJump(isVault: Boolean) = play(jumpSound, if (isVault) 0.42f else 0.30f, 0.06f)

  fun playLand() = play(landSound, 0.36f, 0.07f)

  fun playAmmoPickup() = play(ammoPickup, 0.62f, 0f)

  fun playEnemyShot() = play(enemyShot, 0.44f, 0.08f)

  fun playPlayerHit() {
    play(playerHit, 0.58f, 0.06f)
    pulse(18, 95)
  }

  fun playEnemyDown() {
    play(enemyDown, 0.72f, 0.02f)
    pulse(22, 130)
  }

  fun release() {
    executor.shutdownNow()
  }

  // ---- Crisp DSP synthesis ----

  private fun synthPistol(): ShortArray {
    val len = (sampleRate * 0.24f).toInt()
    val out = ShortArray(len)
    var lp = 0f
    val rng = Random(13)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val noise = rng.nextFloat() * 2f - 1f
      lp = lp * 0.52f + noise * 0.48f
      // Crisp supersonic crack + punchy low-mid chamber thump + metal slide snap
      val crack = noise * exp(-t * 54f) * 1.1f
      val body = sin(2.0 * PI * (210.0 * exp(-t * 22.0) + 58.0) * t).toFloat() * exp(-t * 26f) * 0.92f
      val tail = lp * exp(-t * 11.5f) * 0.40f
      val slide =
        if (t > 0.058f && t < 0.098f) {
          (noise * 0.42f + sin(2.0 * PI * 1920.0 * t).toFloat() * 0.24f) * exp(-(t - 0.058f) * 82f)
        } else 0f
      val s = tanh((crack + body + tail + slide).toDouble() * 1.55).toFloat()
      out[i] = (s * 30500f).toInt().coerceIn(-32767, 32767).toShort()
    }
    return out
  }

  private fun synthReload(): ShortArray {
    val len = (sampleRate * 1.55f).toInt()
    val out = ShortArray(len)
    val rng = Random(29)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val n = rng.nextFloat() * 2f - 1f
      // 1. Mag release click + hollow drop scrape (~0.24s)
      val c1 = if (t in 0.22f..0.34f) {
        val dt = t - 0.22f
        (n * 0.42f + sin(2.0 * PI * (920.0 - dt * 1800.0) * t).toFloat() * 0.34f) * exp(-dt * 42f)
      } else 0f
      // Subtle mag pouch rustle (~0.56s)
      val rustle = if (t in 0.54f..0.68f) {
        val dt = t - 0.54f
        n * 0.14f * sin((dt / 0.14f * PI).toDouble()).toFloat()
      } else 0f
      // 2. Fresh magazine seat thud & latch snap (~1.10s)
      val c2 = if (t in 1.09f..1.20f) {
        val dt = t - 1.09f
        (n * 0.46f + sin(2.0 * PI * 1380.0 * t).toFloat() * 0.38f +
          sin(2.0 * PI * 220.0 * t).toFloat() * 0.30f) * exp(-dt * 52f)
      } else 0f
      // 3. Crisp metallic slide rack zip (~1.25s)
      val c3 = if (t in 1.24f..1.38f) {
        val dt = t - 1.24f
        (n * 0.52f + sin(2.0 * PI * (1950.0 + dt * 2400.0) * t).toFloat() * 0.30f) * exp(-dt * 44f)
      } else 0f
      out[i] = ((c1 + rustle + c2 + c3).coerceIn(-1f, 1f) * 26500f).toInt().toShort()
    }
    return out
  }

  private fun synthDryFire(): ShortArray {
    val len = (sampleRate * 0.06f).toInt()
    val out = ShortArray(len)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val s = sin(2.0 * PI * 2350.0 * t).toFloat() * exp(-t * 110f) * 0.58f
      out[i] = (s * 22000f).toInt().toShort()
    }
    return out
  }

  private fun synthTargetDing(bullseye: Boolean): ShortArray {
    val len = (sampleRate * (if (bullseye) 0.34f else 0.18f)).toInt()
    val out = ShortArray(len)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val s =
        if (bullseye) {
          sin(2.0 * PI * 1680.0 * t).toFloat() * exp(-t * 11f) * 0.48f +
            sin(2.0 * PI * 2520.0 * t).toFloat() * exp(-t * 15f) * 0.36f
        } else {
          sin(2.0 * PI * 1120.0 * t).toFloat() * exp(-t * 22f) * 0.52f +
            sin(2.0 * PI * 1680.0 * t).toFloat() * exp(-t * 30f) * 0.24f
        }
      out[i] = (s.coerceIn(-1f, 1f) * 26000f).toInt().toShort()
    }
    return out
  }

  private fun synthImpact(): ShortArray {
    val len = (sampleRate * 0.07f).toInt()
    val out = ShortArray(len)
    val rng = Random(43)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val n = rng.nextFloat() * 2f - 1f
      val s = n * exp(-t * 68f) * 0.65f + sin(2.0 * PI * 320.0 * t).toFloat() * exp(-t * 50f) * 0.3f
      out[i] = (s.coerceIn(-1f, 1f) * 19000f).toInt().toShort()
    }
    return out
  }

  private fun synthFootstep(): ShortArray {
    val len = (sampleRate * 0.08f).toInt()
    val out = ShortArray(len)
    var lp = 0f
    val rng = Random(61)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val n = rng.nextFloat() * 2f - 1f
      lp = lp * 0.68f + n * 0.32f
      val s = lp * exp(-t * 38f) * 0.85f + sin(2.0 * PI * 92.0 * t).toFloat() * exp(-t * 48f) * 0.45f
      out[i] = (s.coerceIn(-1f, 1f) * 18000f).toInt().toShort()
    }
    return out
  }

  private fun synthSlide(): ShortArray {
    val len = (sampleRate * 0.45f).toInt()
    val out = ShortArray(len)
    var lp = 0f
    val rng = Random(71)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val n = rng.nextFloat() * 2f - 1f
      lp = lp * 0.48f + n * 0.52f
      val env = (t / 0.05f).coerceAtMost(1f) * exp(-(t - 0.05f).coerceAtLeast(0f) * 4.8f)
      out[i] = ((lp * env).coerceIn(-1f, 1f) * 20000f).toInt().toShort()
    }
    return out
  }

  private fun synthJump(): ShortArray {
    val len = (sampleRate * 0.14f).toInt()
    val out = ShortArray(len)
    val rng = Random(79)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val env = sin((t / 0.14f * PI).toDouble()).toFloat()
      val s = (rng.nextFloat() * 2f - 1f) * env * 0.32f + sin(2.0 * PI * (180.0 + t * 900.0) * t).toFloat() * env * 0.25f
      out[i] = (s.coerceIn(-1f, 1f) * 17000f).toInt().toShort()
    }
    return out
  }

  private fun synthLand(): ShortArray {
    val len = (sampleRate * 0.13f).toInt()
    val out = ShortArray(len)
    val rng = Random(83)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val s = sin(2.0 * PI * (110.0 * exp(-t * 22.0) + 40.0) * t).toFloat() * exp(-t * 26f) * 0.78f +
        (rng.nextFloat() * 2f - 1f) * exp(-t * 32f) * 0.24f
      out[i] = (s.coerceIn(-1f, 1f) * 21000f).toInt().toShort()
    }
    return out
  }

  private fun synthPickup(): ShortArray {
    val len = (sampleRate * 0.18f).toInt()
    val out = ShortArray(len)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val f = if (t < 0.08f) 620.0 else 930.0
      val env = exp(-((if (t < 0.08f) t else t - 0.08f) * 26f))
      out[i] = (sin(2.0 * PI * f * t).toFloat() * env * 0.45f * 23000f).toInt().toShort()
    }
    return out
  }

  private fun synthEnemyShot(): ShortArray {
    val len = (sampleRate * 0.14f).toInt()
    val out = ShortArray(len)
    val rng = Random(107)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      // Stylized sci-fi plasma/paintball pop, clearly distinct from player pistol
      val chirp = sin(2.0 * PI * (620.0 * exp(-t * 16.0) + 190.0) * t).toFloat() * exp(-t * 28f) * 0.65f
      val snap = (rng.nextFloat() * 2f - 1f) * exp(-t * 62f) * 0.32f
      out[i] = ((chirp + snap).coerceIn(-1f, 1f) * 23500f).toInt().toShort()
    }
    return out
  }

  private fun synthPlayerHit(): ShortArray {
    val len = (sampleRate * 0.11f).toInt()
    val out = ShortArray(len)
    val rng = Random(113)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val thud = sin(2.0 * PI * (165.0 * exp(-t * 20.0) + 52.0) * t).toFloat() * exp(-t * 24f) * 0.80f
      val grit = (rng.nextFloat() * 2f - 1f) * exp(-t * 48f) * 0.25f
      out[i] = ((thud + grit).coerceIn(-1f, 1f) * 24500f).toInt().toShort()
    }
    return out
  }

  private fun synthEnemyDown(): ShortArray {
    val len = (sampleRate * 0.26f).toInt()
    val out = ShortArray(len)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val f = if (t < 0.08f) 880.0 else 1320.0
      val env = exp(-((if (t < 0.08f) t else t - 0.08f) * 18f))
      out[i] = (sin(2.0 * PI * f * t).toFloat() * env * 0.50f * 25000f).toInt().toShort()
    }
    return out
  }

  private fun synthUiClick(): ShortArray {
    val len = (sampleRate * 0.045f).toInt()
    val out = ShortArray(len)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val env = exp(-t * 95f)
      val s = sin(2.0 * PI * (1120.0 - t * 6500.0) * t).toFloat() * env * 0.55f
      out[i] = (s.coerceIn(-1f, 1f) * 18000f).toInt().toShort()
    }
    return out
  }

  private fun synthPurchaseChime(): ShortArray {
    val len = (sampleRate * 0.34f).toInt()
    val out = ShortArray(len)
    val notes = doubleArrayOf(587.33, 880.0, 1174.66)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val idx = (t / 0.09f).toInt().coerceIn(0, notes.lastIndex)
      val local = t - idx * 0.09f
      val env = exp(-local * 14f)
      val s = sin(2.0 * PI * notes[idx] * t).toFloat() * env * 0.45f
      out[i] = (s.coerceIn(-1f, 1f) * 22000f).toInt().toShort()
    }
    return out
  }

  private fun synthVictoryFanfare(): ShortArray {
    val len = (sampleRate * 0.62f).toInt()
    val out = ShortArray(len)
    val notes = doubleArrayOf(440.0, 554.37, 659.25, 880.0)
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val idx = (t / 0.12f).toInt().coerceIn(0, notes.lastIndex)
      val local = t - idx * 0.12f
      val env = exp(-local * 9.5f)
      val s = (sin(2.0 * PI * notes[idx] * t) * 0.36 + sin(2.0 * PI * notes[idx] * 0.5 * t) * 0.18).toFloat() * env
      out[i] = (s.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
    }
    return out
  }

  /** Soft procedural savanna desert wind & warm low-drone ambiance (seamless 2.4s loop) */
  private fun synthDesertAmbient(): ShortArray {
    val len = (sampleRate * 2.4f).toInt()
    val out = ShortArray(len)
    val rng = Random(404)
    var lp1 = 0f
    var lp2 = 0f
    for (i in 0 until len) {
      val t = i.toFloat() / sampleRate
      val phase = (i.toFloat() / len) * (2.0 * PI)
      val swell = (0.55 + 0.45 * sin(phase)).toFloat()
      val n = rng.nextFloat() * 2f - 1f
      lp1 = lp1 * 0.96f + n * 0.04f
      lp2 = lp2 * 0.92f + lp1 * 0.08f
      val wind = lp2 * swell * 2.4f
      val drone = (sin(2.0 * PI * 73.42 * t) * 0.04 + sin(2.0 * PI * 110.0 * t) * 0.025).toFloat() * swell
      val s = (wind + drone).coerceIn(-0.85f, 0.85f)
      out[i] = (s * 16000f).toInt().toShort()
    }
    return out
  }
}
