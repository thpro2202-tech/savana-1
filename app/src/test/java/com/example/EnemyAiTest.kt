package com.example

import com.example.game.ai.EnemyAgent
import com.example.game.ai.NavEdge
import com.example.game.ai.NavMoveType
import com.example.game.ai.ParkourNavGraph
import com.example.game.model.EnemyDifficulty
import com.example.game.world.ParkourArenaMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.random.Random

class EnemyAiTest {

  private fun createRealMap(): ParkourArenaMap = ParkourArenaMap().apply { buildCollisionOnly() }

  @Test
  fun difficultyPresets_differAcrossAllAiParameters() {
    val e = EnemyDifficulty.EASY
    val n = EnemyDifficulty.NORMAL
    val h = EnemyDifficulty.HARD

    assertTrue(e.activeEnemies < n.activeEnemies && n.activeEnemies < h.activeEnemies)
    assertTrue(h.activeEnemies <= 4) // Android performance cap
    assertTrue(e.reactionTimeSec > n.reactionTimeSec && n.reactionTimeSec > h.reactionTimeSec)
    assertTrue(e.spreadDeg > n.spreadDeg && n.spreadDeg > h.spreadDeg)
    assertTrue(e.burstShots < n.burstShots && n.burstShots < h.burstShots)
    assertTrue(e.shotCooldownSec > n.shotCooldownSec && n.shotCooldownSec > h.shotCooldownSec)
    assertTrue(e.moveSpeed < n.moveSpeed && n.moveSpeed < h.moveSpeed)
    assertTrue(e.aggression < n.aggression && n.aggression < h.aggression)
    assertTrue(e.detectRange < n.detectRange && n.detectRange < h.detectRange)
  }

  @Test
  fun navGraph_allNodesConnectViaRealParkourMoves() {
    val graph = ParkourNavGraph()
    val path = ArrayList<NavEdge>()
    // Every node should be reachable from center south (0)
    for (node in graph.nodes) {
      if (node.id == 0) continue
      assertTrue("Node ${node.id} (${node.zone}) must be reachable", graph.findPath(0, node.id, path))
      assertTrue(path.isNotEmpty())
    }
    // Verify slide tunnels, jumps, ramps, and drops all exist in the graph
    val allMoves = graph.adjacency.flatMap { it }.map { it.move }.toSet()
    assertTrue(NavMoveType.RUN in allMoves)
    assertTrue(NavMoveType.JUMP in allMoves)
    assertTrue(NavMoveType.SLIDE in allMoves)
    assertTrue(NavMoveType.DROP in allMoves)
  }

  @Test
  fun allThreeDifficulties_showDistinctFireRateAndAccuracy() {
    val map = createRealMap()
    val graph = ParkourNavGraph()
    val playerX = 0f; val playerY = 0f; val playerZ = 16.5f // clear center lane view from tunnel #1 north (0, 0, 2.8)

    fun simulateCombat(diff: EnemyDifficulty): Pair<Int, Float> {
      val agent = EnemyAgent(0, graph, spawnNodeId = 4, Triple(1f, 0.5f, 0.1f), rng = Random(42))
      agent.resetAtSpawn(diff, 4)
      var shots = 0
      var totalAngleErrDeg = 0f
      // Pin agent in clear view so we isolate shooting behavior across difficulties
      repeat(500) { // 10 seconds at 50 Hz
        val ev = agent.update(0.02f, map, diff, combatEnabled = true, playerX, playerY, playerZ)
        if (ev != null) {
          shots++
          val dx = playerX - ev.originX
          val dz = playerZ - ev.originZ
          val idealYaw = atan2(-dx, -dz) * (180f / Math.PI.toFloat())
          val shotYaw = atan2(-ev.dirX, -ev.dirZ) * (180f / Math.PI.toFloat())
          var err = abs(idealYaw - shotYaw)
          if (err > 180f) err = 360f - err
          totalAngleErrDeg += err
        }
      }
      val avgErr = if (shots > 0) totalAngleErrDeg / shots else 999f
      return shots to avgErr
    }

    val (easyShots, easyErr) = simulateCombat(EnemyDifficulty.EASY)
    val (normShots, normErr) = simulateCombat(EnemyDifficulty.NORMAL)
    val (hardShots, hardErr) = simulateCombat(EnemyDifficulty.HARD)

    assertTrue("Expected EASY to fire at least once, got $easyShots", easyShots > 0)
    assertTrue("Expected HARD shots ($hardShots) > NORMAL ($normShots) > EASY ($easyShots)",
      hardShots > normShots && normShots > easyShots)
    assertTrue("Expected EASY error ($easyErr) > HARD error ($hardErr)",
      easyErr > hardErr)
  }

  @Test
  fun enemyStopsShootingImmediatelyWhenLosBlocked() {
    val map = createRealMap()
    val graph = ParkourNavGraph()
    val agent = EnemyAgent(0, graph, spawnNodeId = 16, Triple(1f, 0.5f, 0.1f), rng = Random(7))
    // Place enemy behind the solid central elevated platform wall (blocked from player at Z=21)
    agent.resetAtSpawn(EnemyDifficulty.HARD, 16)
    agent.x = 0f; agent.y = 0f; agent.z = -26.0f

    var shotsBehindWall = 0
    repeat(180) { // 3.6s completely occluded behind North rooftop solid block
      val ev = agent.update(0.02f, map, EnemyDifficulty.HARD, combatEnabled = true, 0f, 0f, 21f)
      if (ev != null) shotsBehindWall++
    }
    assertEquals(0, shotsBehindWall)
    assertFalse(agent.isTargetingPlayer)
  }

  @Test
  fun enemySlidesThroughRealLowClearanceTunnel() {
    val map = createRealMap()
    val graph = ParkourNavGraph()
    val tun1South = 3
    val tun1North = 4
    val agent = EnemyAgent(0, graph, tun1South, Triple(1f, 0.5f, 0.1f), rng = Random(11))
    agent.resetAtSpawn(EnemyDifficulty.NORMAL, tun1South)
    assertTrue(agent.forcePathTo(tun1North))

    var crossedTunnel = false
    repeat(240) { // up to 4.8s
      agent.update(0.02f, map, EnemyDifficulty.NORMAL, combatEnabled = false, 20f, 0f, 20f)
      if (agent.z <= 4.0f) {
        crossedTunnel = true
        return@repeat
      }
    }
    assertTrue("Enemy should slide cleanly through Slide Tunnel #1 (end z=${agent.z})", crossedTunnel)
    assertTrue("Enemy should have performed a SLIDE maneuver", agent.totalSlidesPerformed > 0)
  }

  @Test
  fun enemyJumpsWestRooftopGapAndDetectsLanding() {
    val map = createRealMap()
    val graph = ParkourNavGraph()
    val wRoof1N = 21 // (-20, 2.4, 4.2)
    val wRoof2S = 22 // (-20.2, 3.0, -1.2) — 3.8m jumping gap!
    val agent = EnemyAgent(0, graph, wRoof1N, Triple(0.3f, 0.8f, 1f), rng = Random(17))
    agent.resetAtSpawn(EnemyDifficulty.NORMAL, wRoof1N)
    assertTrue(agent.forcePathTo(wRoof2S))

    var landedOnW2 = false
    repeat(250) {
      agent.update(0.02f, map, EnemyDifficulty.NORMAL, combatEnabled = false, 20f, 0f, 20f)
      if (agent.isGrounded && agent.z < -0.2f && agent.y >= 2.8f) {
        landedOnW2 = true
        return@repeat
      }
    }
    assertTrue("Enemy should clear West Rooftop gap and land on W2 (pos=${agent.x},${agent.y},${agent.z})", landedOnW2)
    assertTrue(agent.totalJumpsPerformed > 0)
    assertTrue(agent.totalLandings > 0)
  }

  @Test
  fun enemyStuckRecovery_repositionsAndNeverFreezes() {
    val map = createRealMap()
    val graph = ParkourNavGraph()
    val agent = EnemyAgent(0, graph, 0, Triple(1f, 0.3f, 0.3f), rng = Random(23))
    agent.resetAtSpawn(EnemyDifficulty.HARD, 0)
    val startX = agent.x; val startZ = agent.z

    // Run 6 seconds of active parkour across the real map
    repeat(300) {
      agent.update(0.02f, map, EnemyDifficulty.HARD, combatEnabled = true, 0f, 0f, 21f)
    }
    val distMoved = sqrt((agent.x - startX) * (agent.x - startX) + (agent.z - startZ) * (agent.z - startZ))
    assertTrue("Enemy should actively traverse the parkour arena (moved=$distMoved)", distMoved > 3.0f)
  }

  @Test
  fun enemyOneShotEliminationAndRespawn_sameAcrossAllDifficulties() {
    val map = createRealMap()
    val graph = ParkourNavGraph()
    val easyAgent = EnemyAgent(0, graph, 16, Triple(1f, 0.5f, 0.1f))
    val normalAgent = EnemyAgent(1, graph, 17, Triple(0.2f, 0.8f, 1f))
    val hardAgent = EnemyAgent(2, graph, 18, Triple(1f, 0.3f, 0.3f))
    easyAgent.resetAtSpawn(EnemyDifficulty.EASY, 16)
    normalAgent.resetAtSpawn(EnemyDifficulty.NORMAL, 17)
    hardAgent.resetAtSpawn(EnemyDifficulty.HARD, 18)

    // One valid hit eliminates every enemy regardless of difficulty
    assertTrue(easyAgent.eliminate(EnemyDifficulty.EASY))
    assertTrue(normalAgent.eliminate(EnemyDifficulty.NORMAL))
    assertTrue(hardAgent.eliminate(EnemyDifficulty.HARD))
    assertFalse(easyAgent.alive)
    assertFalse(normalAgent.alive)
    assertFalse(hardAgent.alive)

    // Duplicate hit on an already eliminated enemy must not register again
    assertFalse(easyAgent.eliminate(EnemyDifficulty.EASY))
    assertFalse(hardAgent.eliminate(EnemyDifficulty.HARD))

    // Advance past EASY respawn delay (4.8s)
    repeat(260) {
      easyAgent.update(0.02f, map, EnemyDifficulty.EASY, combatEnabled = false, 0f, 0f, 21f)
    }
    assertTrue("Enemy should respawn after respawnDelaySec", easyAgent.alive)
  }
}
