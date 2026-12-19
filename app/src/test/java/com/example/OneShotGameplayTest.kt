package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.engine.EnemyProjectile
import com.example.game.engine.GameSimulation
import com.example.game.model.EnemyDifficulty
import com.example.game.model.GameMode
import com.example.game.model.GamePhase
import com.example.game.model.SettingsStore
import com.example.game.world.ParkourArenaMap
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OneShotGameplayTest {

  private fun createSim(difficulty: EnemyDifficulty = EnemyDifficulty.NORMAL): GameSimulation {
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

  private fun aimDir(ox: Float, oy: Float, oz: Float, tx: Float, ty: Float, tz: Float): Triple<Float, Float, Float> {
    val dx = tx - ox
    val dy = ty - oy
    val dz = tz - oz
    val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
    return Triple(dx / len, dy / len, dz / len)
  }

  @Test
  fun enemyBulletHit_eliminatesPlayerInOneShotAcrossAllDifficulties() {
    for (difficulty in EnemyDifficulty.entries) {
      val sim = createSim(difficulty)
      sim.playerX = 0f; sim.playerY = 0f; sim.playerZ = 21f
      val targetY = sim.playerY + sim.eyeHeight * 0.68f

      sim.enemyProjectiles.add(
        EnemyProjectile(
          x = 0f, y = targetY, z = 19.8f,
          dirX = 0f, dirY = 0f, dirZ = 1f,
          speed = difficulty.projectileSpeed,
          life = 2.0f,
        )
      )

      sim.updateEnemyProjectiles(0.05f)

      assertEquals(
        "Player must be eliminated by a single bullet on $difficulty",
        GamePhase.DEFEATED,
        sim.phase,
      )
      assertTrue(
        "Projectiles must be cleared after player elimination on $difficulty",
        sim.enemyProjectiles.isEmpty(),
      )
    }
  }

  @Test
  fun fastEnemyBullet_sweptCollisionPreventsTunneling() {
    val sim = createSim(EnemyDifficulty.HARD)
    sim.playerX = 0f; sim.playerY = 0f; sim.playerZ = 21f
    val targetY = sim.playerY + sim.eyeHeight * 0.68f

    // Place bullet well in front of player; in one step (36 * 0.1 = 3.6m) it crosses completely through Z=21
    sim.enemyProjectiles.add(
      EnemyProjectile(
        x = 0f, y = targetY, z = 19.0f,
        dirX = 0f, dirY = 0f, dirZ = 1f,
        speed = 36f,
        life = 2.0f,
      )
    )

    sim.updateEnemyProjectiles(0.1f)
    assertEquals(GamePhase.DEFEATED, sim.phase)
  }

  @Test
  fun missedAndWallBlockedEnemyBullets_doNotEliminatePlayer() {
    val sim = createSim(EnemyDifficulty.HARD)
    sim.playerX = 0f; sim.playerY = 0f; sim.playerZ = 21f
    val targetY = sim.playerY + sim.eyeHeight * 0.68f

    // Missed bullet flying far to the side of the player
    sim.enemyProjectiles.add(
      EnemyProjectile(
        x = 3.5f, y = targetY, z = 19.5f,
        dirX = 0f, dirY = 0f, dirZ = 1f,
        speed = 36f,
        life = 2.0f,
      )
    )
    // Already-consumed bullet aimed directly at the player must never register a hit
    sim.enemyProjectiles.add(
      EnemyProjectile(
        x = 0f, y = targetY, z = 20.6f,
        dirX = 0f, dirY = 0f, dirZ = 1f,
        speed = 36f,
        life = 2.0f,
        consumed = true,
      )
    )

    sim.updateEnemyProjectiles(0.08f)
    assertEquals(GamePhase.PLAYING, sim.phase)

    // Wall-blocked bullet: central elevated platform solid block sits at Z around -14..-24
    sim.playerX = 0f; sim.playerY = 0f; sim.playerZ = -26.0f
    val blockedY = sim.playerY + sim.eyeHeight * 0.68f
    // Cast a shot from the other side of the solid wall toward the player
    sim.enemyProjectiles.add(
      EnemyProjectile(
        x = 0f, y = blockedY, z = -10.0f,
        dirX = 0f, dirY = 0f, dirZ = -1f,
        speed = 30f,
        life = 2.0f,
      )
    )
    repeat(40) { sim.updateEnemyProjectiles(0.02f) }
    assertEquals("Wall-blocked bullet must not eliminate player", GamePhase.PLAYING, sim.phase)
  }

  @Test
  fun playerBodyShotAndHeadshot_eliminateInOneShotAcrossAllDifficulties() {
    for (difficulty in EnemyDifficulty.entries) {
      val sim = createSim(difficulty)
      assertTrue(sim.enemies.size >= 2)

      // Clear unobstructed open lane at South spawn
      val enemyBody = sim.enemies[0]
      enemyBody.x = 0f; enemyBody.y = 0f; enemyBody.z = 16.0f
      val (bdx, bdy, bdz) = aimDir(0f, 1.4f, 21f, enemyBody.x, enemyBody.bodyCenterY, enemyBody.z)
      sim.castShot(0f, 1.4f, 21f, bdx, bdy, bdz)

      assertFalse("Body shot must eliminate enemy in 1 shot on $difficulty", enemyBody.alive)
      assertEquals(1, sim.enemiesDefeated)
      assertEquals("ELIMINATED", sim.statusHint)

      // Firing again at the same spot must NOT register a second elimination
      sim.castShot(0f, 1.4f, 21f, bdx, bdy, bdz)
      assertEquals(1, sim.enemiesDefeated)

      // Headshot on second enemy
      val enemyHead = sim.enemies[1]
      enemyHead.x = 2.2f; enemyHead.y = 0f; enemyHead.z = 16.0f
      val (hdx, hdy, hdz) = aimDir(0f, 1.4f, 21f, enemyHead.x, enemyHead.headCenterY, enemyHead.z)
      sim.castShot(0f, 1.4f, 21f, hdx, hdy, hdz)

      assertFalse("Headshot must eliminate enemy in 1 shot on $difficulty", enemyHead.alive)
      assertEquals(2, sim.enemiesDefeated)
      assertEquals("HEADSHOT KO", sim.statusHint)
    }
  }

  @Test
  fun playerMissedShot_eliminatesNoEnemy() {
    val sim = createSim(EnemyDifficulty.NORMAL)
    val enemy = sim.enemies[0]
    enemy.x = 0f; enemy.y = 0f; enemy.z = 16.0f

    // Fire well to the left of the enemy
    val (dx, dy, dz) = aimDir(0f, 1.4f, 21f, -5.0f, 1.4f, 16.0f)
    sim.castShot(0f, 1.4f, 21f, dx, dy, dz)

    assertTrue("Missed shot must leave enemy alive", enemy.alive)
    assertEquals(0, sim.enemiesDefeated)
  }

  @Test
  fun parkourMode_remainsCompletelyUnaffected() {
    val sim = createSim(EnemyDifficulty.HARD)
    sim.startParkourMode()
    assertEquals(GameMode.PARKOUR, sim.mode)
    assertEquals(GamePhase.PLAYING, sim.phase)

    // Advance several ticks in parkour mode — zero enemy projectiles spawn, player stays playing
    repeat(30) { sim.update(0.02f, 60) }
    assertEquals(GamePhase.PLAYING, sim.phase)
    assertTrue(sim.enemyProjectiles.isEmpty())
    assertEquals(0, sim.enemiesDefeated)
  }
}
