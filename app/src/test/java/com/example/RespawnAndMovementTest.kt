package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.ai.EnemyAgent
import com.example.game.ai.EnemyMovementStyle
import com.example.game.ai.ParkourNavGraph
import com.example.game.audio.SoundEngine
import com.example.game.engine.EnemyProjectile
import com.example.game.engine.GameSimulation
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GamePhase
import com.example.game.model.PistolSpec
import com.example.game.model.SettingsStore
import com.example.game.world.ParkourArenaMap
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RespawnAndMovementTest {

  private fun createSim(difficulty: EnemyDifficulty = EnemyDifficulty.HARD): GameSimulation {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val map = ParkourArenaMap().apply { buildCollisionOnly() }
    val sound = SoundEngine(context)
    val store = SettingsStore(context)
    val sim = GameSimulation(map, sound, store)
    sim.settings = sim.settings.copy(
      difficulty = difficulty,
      muted = true,
      hapticsEnabled = false,
    )
    sim.startShooterMode()
    return sim
  }

  private fun hitPlayerWithSingleBullet(sim: GameSimulation) {
    val targetY = sim.playerY + sim.eyeHeight * 0.68f
    sim.enemyProjectiles.add(
      EnemyProjectile(
        x = sim.playerX,
        y = targetY,
        z = sim.playerZ - 1.0f,
        dirX = 0f,
        dirY = 0f,
        dirZ = 1f,
        speed = 36f,
        life = 2.0f,
      )
    )
    sim.updateEnemyProjectiles(0.05f)
  }

  @Test
  fun enemyMovement_assignsDistinctStylesAndSmoothTurningWithoutSnapping() {
    val map = ParkourArenaMap().apply { buildCollisionOnly() }
    val graph = ParkourNavGraph()
    val agents = (0..3).map { id ->
      EnemyAgent(id, graph, spawnNodeId = 4, Triple(1f, 0.5f, 0.1f), rng = Random(100 + id))
    }

    assertEquals(
      setOf(
        EnemyMovementStyle.FLANKER,
        EnemyMovementStyle.RUSHER,
        EnemyMovementStyle.OVERWATCH,
        EnemyMovementStyle.ACROBAT,
      ),
      agents.map { it.movementStyle }.toSet(),
    )

    val a = agents[0]
    a.resetAtSpawn(EnemyDifficulty.NORMAL, 4)
    a.yawDeg = 0f // Facing -Z; player placed directly behind at +Z so desired yaw ~ 180 deg
    val beforeYaw = a.yawDeg
    a.update(0.02f, map, EnemyDifficulty.NORMAL, combatEnabled = true, playerX = 0f, playerY = 0f, playerZ = 20f)
    val firstStepDelta = abs(a.yawDeg - beforeYaw)
    assertTrue("Enemy must turn smoothly instead of snapping instantly (delta=$firstStepDelta)", firstStepDelta < 25f)

    // Smooth acceleration: speed ramps up smoothly rather than jumping straight to full moveSpeed
    val firstSpd = sqrt(a.velX * a.velX + a.velZ * a.velZ)
    assertTrue("Enemy velocity should accelerate smoothly (firstSpd=$firstSpd)", firstSpd < EnemyDifficulty.NORMAL.moveSpeed * 0.65f)
  }

  @Test
  fun enemyMovement_strafesLeansAndFlipsDirectionWhileEngaging() {
    val map = ParkourArenaMap().apply { buildCollisionOnly() }
    val graph = ParkourNavGraph()
    val agent = EnemyAgent(0, graph, spawnNodeId = 4, Triple(1f, 0.5f, 0.1f), rng = Random(42))
    agent.resetAtSpawn(EnemyDifficulty.HARD, 4)

    var maxLean = 0f
    var maxRunBlend = 0f
    var maxStrafeMag = 0f
    repeat(200) { // 4 seconds in clear LOS
      agent.update(0.02f, map, EnemyDifficulty.HARD, combatEnabled = true, playerX = 0f, playerY = 0f, playerZ = 16.5f)
      maxLean = maxOf(maxLean, abs(agent.leanRollDeg))
      maxRunBlend = maxOf(maxRunBlend, agent.runBlend)
      maxStrafeMag = maxOf(maxStrafeMag, abs(agent.strafeFactor))
    }

    assertTrue("Enemy should flip strafe direction naturally (${agent.totalStrafeFlips})", agent.totalStrafeFlips > 0)
    assertTrue("Enemy should lean when turning/strafing (maxLean=$maxLean)", maxLean > 1.0f)
    assertTrue("Enemy should blend into smooth run pose (maxRunBlend=$maxRunBlend)", maxRunBlend > 0.3f)
    assertTrue("Enemy should strafe laterally (maxStrafeMag=$maxStrafeMag)", maxStrafeMag > 0.05f)
  }

  @Test
  fun navGraph_penalizesRecentNodesToAvoidRepeatingPaths() {
    val graph = ParkourNavGraph()
    val first = graph.pickFlankNode(0, 0f, 0f, 21f, 0.85f, seed = 5)
    val avoid = intArrayOf(first)
    val next = graph.pickFlankNode(0, 0f, 0f, 21f, 0.85f, seed = 5, avoidNodes = avoid)
    assertNotEquals("Recent node should be penalized to diversify routes", first, next)
  }

  @Test
  fun playerRespawn_executesFull2sSequenceAndRestoresEverythingWithoutResettingGame() {
    val sim = createSim(EnemyDifficulty.HARD)
    val spawn = sim.activeMap.playerSpawn

    // Move away, drain ammo, enter ADS, tilt look, defeat 1 enemy
    sim.playerX = 6.5f
    sim.playerY = 0f
    sim.playerZ = 11.2f
    sim.yawDeg = 42f
    sim.pitchDeg = 18f
    sim.magAmmo = 3
    sim.reserveAmmo = 12
    sim.adsActive = true
    sim.adsBlend = 0.9f
    sim.enemiesDefeated = 4
    val enemyStartX = sim.enemies[0].x
    val enemyStartZ = sim.enemies[0].z

    // 1. Single valid enemy projectile eliminates player
    hitPlayerWithSingleBullet(sim)
    assertEquals(GamePhase.DEFEATED, sim.phase)
    assertEquals(GameSimulation.PLAYER_RESPAWN_DELAY_SEC, sim.playerRespawnTimer, 0.01f)
    assertFalse(sim.adsActive)

    // 2. Halfway through the 2-second elimination screen: death camera collapsed, enemies keep moving, no respawn yet
    repeat(25) { sim.update(0.04f, 60) } // 1.0s elapsed
    assertEquals(GamePhase.DEFEATED, sim.phase)
    assertTrue("Camera should roll during death animation (roll=${sim.cameraRollDeg})", sim.cameraRollDeg > 10f)
    assertTrue("Camera should drop during death animation (eyeH=${sim.eyeHeight})", sim.eyeHeight < 1.1f)
    val enemyMoved = sqrt(
      (sim.enemies[0].x - enemyStartX) * (sim.enemies[0].x - enemyStartX) +
        (sim.enemies[0].z - enemyStartZ) * (sim.enemies[0].z - enemyStartZ)
    )
    assertTrue("Enemies must keep moving during death screen (moved=$enemyMoved)", enemyMoved > 0.3f)

    // 3. Finish remaining ~1.0s -> automatic respawn at original spawn point!
    repeat(28) { sim.update(0.04f, 60) } // 2.12s total elapsed
    assertEquals(GamePhase.PLAYING, sim.phase)
    assertEquals(spawn.x, sim.playerX, 0.02f)
    assertEquals(spawn.z, sim.playerZ, 0.02f)
    assertEquals(0f, sim.yawDeg, 0.02f)
    assertEquals(0f, sim.pitchDeg, 0.02f)
    assertEquals(0f, sim.cameraRollDeg, 0.02f)
    assertEquals(1.66f, sim.eyeHeight, 0.02f)
    assertEquals(PistolSpec.MAG_SIZE, sim.magAmmo)
    assertEquals(PistolSpec.MAX_RESERVE, sim.reserveAmmo)
    assertFalse(sim.adsActive)
    assertEquals(0f, sim.adsBlend, 0.02f)
    assertEquals("Selected difficulty must persist across respawn", EnemyDifficulty.HARD, sim.settings.difficulty)
    assertEquals("Score/KO count must persist across respawn", 4, sim.enemiesDefeated)
    assertTrue("Brief spawn protection must be active immediately after respawn", sim.isSpawnProtected)

    // 4. Spawn protection prevents immediate repeated elimination
    hitPlayerWithSingleBullet(sim)
    assertEquals("Spawn protection must block re-elimination right after respawn", GamePhase.PLAYING, sim.phase)

    // 5. After spawn protection expires (1.0s), one-shot elimination works normally again
    repeat(30) { sim.update(0.04f, 60) } // 1.2s elapsed
    assertFalse("Spawn protection must expire", sim.isSpawnProtected)
    hitPlayerWithSingleBullet(sim)
    assertEquals("One-shot elimination must resume after spawn protection expires", GamePhase.DEFEATED, sim.phase)
  }
}
