package com.example.game.ai

import kotlin.math.abs
import kotlin.math.sqrt

enum class NavMoveType {
  RUN,
  JUMP,
  SLIDE,
  DROP,
}

data class NavNode(
  val id: Int,
  val x: Float,
  val y: Float,
  val z: Float,
  val zone: String,
  val elevated: Boolean = y > 0.8f,
)

data class NavEdge(
  val from: Int,
  val to: Int,
  val move: NavMoveType,
  val cost: Float,
  val jumpPeakExtraY: Float = 0f,
)

/**
 * Lightweight, allocation-free parkour navigation graph mapped precisely to
 * ParkourArenaMap's actual platforms, speed ramps, jump gaps, climb blocks,
 * and low-clearance slide tunnels (1.42m clearance).
 */
class ParkourNavGraph {
  var nodes: List<NavNode> = emptyList()
    private set
  var adjacency: Array<List<NavEdge>> = emptyArray()
    private set

  // Pre-allocated scratch buffers for zero-GC pathfinding on Android
  private var gScore = FloatArray(0)
  private var fScore = FloatArray(0)
  private var cameFrom = IntArray(0)
  private var cameEdge: Array<NavEdge?> = emptyArray()
  private var closed = BooleanArray(0)
  private var inOpen = BooleanArray(0)

  // Safe spawn anchors across elevated rooftops and flanks (away from player spawn Z=21)
  var enemySpawnNodes: IntArray = intArrayOf(0)
    private set

  init {
    buildDefaultGraph()
  }

  fun resetToDefault() {
    buildDefaultGraph()
  }

  fun replaceFromRemote(
    remote: com.example.game.content.RemoteNavGraphDto?,
    fallbackSpawn: com.example.game.engine.Vec3,
    halfW: Float,
    halfL: Float,
  ) {
    if (remote == null || remote.nodes.isEmpty()) {
      val list = ArrayList<NavNode>(5)
      val xOff = (halfW * 0.45f).coerceIn(4f, 14f)
      val zOff = (halfL * 0.45f).coerceIn(4f, 14f)
      val y = fallbackSpawn.y
      list.add(NavNode(0, (-xOff).coerceIn(-halfW + 2f, halfW - 2f), y, (-zOff).coerceIn(-halfL + 2f, halfL - 2f), "nw", false))
      list.add(NavNode(1, (xOff).coerceIn(-halfW + 2f, halfW - 2f), y, (-zOff).coerceIn(-halfL + 2f, halfL - 2f), "ne", false))
      list.add(NavNode(2, 0f, y, 0f, "mid", false))
      list.add(NavNode(3, (-xOff).coerceIn(-halfW + 2f, halfW - 2f), y, (zOff * 0.5f).coerceIn(-halfL + 2f, halfL - 2f), "sw", false))
      list.add(NavNode(4, (xOff).coerceIn(-halfW + 2f, halfW - 2f), y, (zOff * 0.5f).coerceIn(-halfL + 2f, halfL - 2f), "se", false))

      val adj = Array(list.size) { ArrayList<NavEdge>(4) }
      fun link(a: Int, b: Int) {
        val na = list[a]; val nb = list[b]
        val d = sqrt((na.x - nb.x) * (na.x - nb.x) + (na.y - nb.y) * (na.y - nb.y) + (na.z - nb.z) * (na.z - nb.z))
        adj[a].add(NavEdge(a, b, NavMoveType.RUN, d, 0f))
        adj[b].add(NavEdge(b, a, NavMoveType.RUN, d, 0f))
      }
      link(0, 1); link(0, 2); link(1, 2); link(2, 3); link(2, 4); link(3, 4)
      commitGraph(list, adj, intArrayOf(0, 1))
      return
    }

    val builtNodes = remote.nodes.mapIndexed { idx, rn ->
      NavNode(
        id = idx,
        x = rn.x.coerceIn(-halfW + 1f, halfW - 1f),
        y = rn.y,
        z = rn.z.coerceIn(-halfL + 1f, halfL - 1f),
        zone = rn.zone.ifBlank { "node_$idx" },
        elevated = rn.y > 0.8f,
      )
    }
    val adj = Array(builtNodes.size) { ArrayList<NavEdge>(4) }
    for (re in remote.edges) {
      if (re.from !in builtNodes.indices || re.to !in builtNodes.indices || re.from == re.to) continue
      val move = runCatching { NavMoveType.valueOf(re.move) }.getOrDefault(NavMoveType.RUN)
      val na = builtNodes[re.from]
      val nb = builtNodes[re.to]
      val d = sqrt((na.x - nb.x) * (na.x - nb.x) + (na.y - nb.y) * (na.y - nb.y) + (na.z - nb.z) * (na.z - nb.z))
      val cost = d * re.weightMult.coerceIn(0.4f, 4.0f)
      adj[re.from].add(NavEdge(re.from, re.to, move, cost, re.jumpPeakExtraY.coerceIn(0f, 3.5f)))
    }
    val validSpawns = remote.enemySpawnNodes.filter { it in builtNodes.indices }.distinct()
    val spawns = if (validSpawns.isNotEmpty()) {
      validSpawns.toIntArray()
    } else {
      val elev = builtNodes.filter { it.elevated }.map { it.id }
      if (elev.isNotEmpty()) elev.take(4).toIntArray() else intArrayOf(0)
    }
    commitGraph(builtNodes, adj, spawns)
  }

  private fun commitGraph(
    builtNodes: List<NavNode>,
    adj: Array<ArrayList<NavEdge>>,
    spawns: IntArray,
  ) {
    nodes = builtNodes
    enemySpawnNodes = if (spawns.isNotEmpty()) spawns else intArrayOf(0)
    adjacency = Array(builtNodes.size) { adj[it] }
    val count = builtNodes.size
    gScore = FloatArray(count)
    fScore = FloatArray(count)
    cameFrom = IntArray(count)
    cameEdge = arrayOfNulls(count)
    closed = BooleanArray(count)
    inOpen = BooleanArray(count)
  }

  private fun buildDefaultGraph() {
    val list = ArrayList<NavNode>(32)
    fun n(x: Float, y: Float, z: Float, zone: String): Int {
      val id = list.size
      list.add(NavNode(id, x, y, z, zone, elevated = y > 0.8f))
      return id
    }

    // ---- Center Slide Alley (Route B) ----
    val cSouthOpen = n(0.0f, 0.0f, 16.5f, "center_south")        // 0
    val cSouthPeekW = n(-6.8f, 0.0f, 13.8f, "center_south_w")    // 1
    val cSouthPeekE = n(6.8f, 0.0f, 13.8f, "center_south_e")     // 2
    val cTun1South = n(0.0f, 0.0f, 10.0f, "tunnel1_s")           // 3
    val cTun1North = n(0.0f, 0.0f, 2.8f, "tunnel1_n")            // 4
    val cMidW = n(-9.2f, 0.0f, 2.5f, "mid_west")                 // 5
    val cMidE = n(8.2f, 0.0f, 1.5f, "mid_east")                  // 6
    val cMidCenter = n(0.0f, 0.0f, -1.5f, "mid_center")          // 7
    val cMidJumpW = n(-5.5f, 0.0f, -5.6f, "mid_w_north")         // 8
    val cMidJumpE = n(5.5f, 0.0f, -5.6f, "mid_e_north")          // 9
    val cTun2South = n(0.0f, 0.0f, -6.6f, "tunnel2_s")           // 10
    val cTun2North = n(0.0f, 0.0f, -13.2f, "tunnel2_n")          // 11
    val cNorthWestFloor = n(-13.8f, 0.0f, -14.2f, "north_w_floor") // 12
    val cNorthEastFloor = n(13.8f, 0.0f, -14.2f, "north_e_floor")  // 13
    val cRampLBot = n(-16.2f, 0.0f, -19.5f, "ramp_l_bot")        // 14
    val cRampRBot = n(16.2f, 0.0f, -19.5f, "ramp_r_bot")         // 15
    val cRoofW = n(-6.2f, 4.2f, -20.0f, "center_roof_w")         // 16
    val cRoofE = n(6.2f, 4.2f, -20.0f, "center_roof_e")          // 17
    val cRoofMid = n(0.0f, 4.2f, -21.2f, "center_roof_mid")      // 18

    // ---- West Rooftops & Skybridge (Route A) ----
    val wRampBot = n(-20.0f, 0.0f, 20.6f, "west_ramp_bot")       // 19
    val wRoof1S = n(-20.0f, 2.4f, 10.6f, "west_roof1_s")         // 20
    val wRoof1N = n(-20.0f, 2.4f, 4.2f, "west_roof1_n")          // 21
    val wRoof2S = n(-20.2f, 3.0f, -1.2f, "west_roof2_s")         // 22
    val wRoof2N = n(-20.2f, 3.0f, -8.5f, "west_roof2_n")         // 23
    val wStepMid = n(-24.0f, 4.2f, -11.5f, "west_step_mid")      // 24
    val wRoof3 = n(-21.2f, 6.0f, -20.8f, "west_roof3")           // 25
    val wBridgeLow = n(-12.2f, 4.2f, -22.3f, "west_bridge_low")  // 26

    // ---- East Climb Tower & Gallery (Route C) ----
    val eTun3South = n(18.0f, 0.0f, 16.0f, "tunnel3_s")          // 27
    val eTun3North = n(18.0f, 0.0f, 9.0f, "tunnel3_n")           // 28
    val eBlock1 = n(17.0f, 1.35f, 6.2f, "east_block1")           // 29
    val eBlock2 = n(22.0f, 2.75f, 4.8f, "east_block2")           // 30
    val eGalleryS = n(20.8f, 4.0f, -2.0f, "east_gallery_s")      // 31
    val eGalleryN = n(20.8f, 4.0f, -11.0f, "east_gallery_n")     // 32
    val eNorthPlat = n(20.2f, 4.2f, -16.6f, "east_north_plat")   // 33
    val eFlankBlock = n(10.8f, 1.3f, 5.8f, "east_flank_block")   // 34

    // ---- Southwest stepping barrier ----
    val swStep = n(-10.8f, 1.4f, 10.3f, "sw_step")               // 35

    val adj = Array(list.size) { ArrayList<NavEdge>(6) }
    fun dist(a: Int, b: Int): Float {
      val na = list[a]; val nb = list[b]
      val dx = na.x - nb.x; val dy = na.y - nb.y; val dz = na.z - nb.z
      return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun addEdge(a: Int, b: Int, move: NavMoveType, weightMult: Float = 1f, jumpPeakExtraY: Float = 0f) {
      val d = dist(a, b) * weightMult
      adj[a].add(NavEdge(a, b, move, d, jumpPeakExtraY))
    }

    fun addBi(a: Int, b: Int, move: NavMoveType = NavMoveType.RUN, weightMult: Float = 1f, jumpPeakExtraY: Float = 0f) {
      addEdge(a, b, move, weightMult, jumpPeakExtraY)
      addEdge(b, a, move, weightMult, jumpPeakExtraY)
    }

    // Center Slide Alley
    addBi(cSouthOpen, cSouthPeekW)
    addBi(cSouthOpen, cSouthPeekE)
    addBi(cSouthOpen, cTun1South)
    addBi(cSouthPeekW, cTun1South)
    addBi(cSouthPeekE, cTun1South)
    addBi(cSouthPeekW, cMidW)
    addBi(cSouthPeekE, cMidE)
    addBi(cSouthPeekW, wRampBot)
    addBi(cSouthPeekE, eTun3South)

    // Slide Tunnel #1 (both ways — true sliding!)
    addBi(cTun1South, cTun1North, NavMoveType.SLIDE, 0.85f)
    addBi(cTun1South, swStep, NavMoveType.JUMP, 1.05f, 0.55f)
    addBi(swStep, cMidW, NavMoveType.DROP, 0.9f)
    addBi(cTun1South, cMidW, NavMoveType.RUN, 1.25f)

    // Mid courtyard + flanks + low barrier jump
    addBi(cTun1North, cMidCenter)
    addBi(cTun1North, cMidW)
    addBi(cTun1North, cMidE)
    addBi(cMidCenter, cMidJumpW)
    addBi(cMidCenter, cMidJumpE)
    // Vault straight over low center concrete block (-1.8..1.8, -4.6..-3.8, h=1.18)
    addBi(cMidCenter, cTun2South, NavMoveType.JUMP, 1.05f, 1.25f)
    addBi(cMidJumpW, cTun2South)
    addBi(cMidJumpE, cTun2South)
    addBi(cMidW, cMidJumpW)
    addBi(cMidE, cMidJumpE)
    addBi(cMidW, cNorthWestFloor)
    addBi(cMidE, cNorthEastFloor)

    // Slide Tunnel #2 (both ways — true sliding!)
    addBi(cTun2South, cTun2North, NavMoveType.SLIDE, 0.85f)
    addBi(cTun2North, cNorthWestFloor)
    addBi(cTun2North, cNorthEastFloor)
    addBi(cNorthWestFloor, cRampLBot)
    addBi(cNorthEastFloor, cRampRBot)

    // Central Elevated Platform dual speed ramps!
    addBi(cRampLBot, cRoofW, NavMoveType.RUN, 1.0f)
    addBi(cRampRBot, cRoofE, NavMoveType.RUN, 1.0f)
    addBi(cRoofW, cRoofMid)
    addBi(cRoofE, cRoofMid)
    // Drop off front of center rooftop for aggressive flanking
    addEdge(cRoofW, cTun2North, NavMoveType.DROP, 0.95f)
    addEdge(cRoofE, cTun2North, NavMoveType.DROP, 0.95f)
    addEdge(cRoofMid, cTun2North, NavMoveType.DROP, 1.05f)

    // West Rooftop Route A (ramp -> roof1 -> 3.8m jump gap -> roof2 -> climb -> roof3 -> skybridge!)
    addBi(wRampBot, wRoof1S, NavMoveType.RUN, 1.0f)
    addBi(wRoof1S, wRoof1N)
    addBi(wRoof1N, wRoof2S, NavMoveType.JUMP, 1.0f, 0.95f)
    addBi(wRoof2S, wRoof2N)
    addEdge(wRoof2N, wStepMid, NavMoveType.JUMP, 1.0f, 0.85f)
    addEdge(wStepMid, wRoof2N, NavMoveType.DROP, 0.9f)
    addEdge(wStepMid, wRoof3, NavMoveType.JUMP, 1.05f, 1.05f)
    addEdge(wRoof3, wStepMid, NavMoveType.DROP, 0.95f)
    addBi(wRoof3, wBridgeLow, NavMoveType.RUN, 0.95f)
    addBi(wBridgeLow, cRoofW, NavMoveType.JUMP, 0.95f, 0.55f)
    // Drops & flanking hops back into mid courtyard
    addEdge(wRoof1N, cMidW, NavMoveType.DROP, 1.05f)
    addEdge(wRoof2S, cMidW, NavMoveType.DROP, 1.05f)
    addEdge(wRoof2N, cNorthWestFloor, NavMoveType.DROP, 0.95f)
    addEdge(wRoof1S, swStep, NavMoveType.JUMP, 1.15f, 0.4f)

    // East Climb Tower & Gallery Route C (Slide #3 -> climb blocks -> jump gallery -> north plat!)
    addBi(eTun3South, eTun3North, NavMoveType.SLIDE, 0.85f)
    addBi(eTun3North, eBlock1, NavMoveType.JUMP, 1.0f, 0.7f)
    addEdge(eBlock1, eBlock2, NavMoveType.JUMP, 1.0f, 0.9f)
    addEdge(eBlock2, eBlock1, NavMoveType.DROP, 0.9f)
    addEdge(eBlock2, eGalleryS, NavMoveType.JUMP, 1.0f, 0.95f)
    addEdge(eGalleryS, eBlock2, NavMoveType.DROP, 0.9f)
    addBi(eGalleryS, eGalleryN)
    addBi(eGalleryN, eNorthPlat, NavMoveType.JUMP, 1.0f, 0.75f)
    addEdge(eNorthPlat, cRoofE, NavMoveType.JUMP, 1.1f, 0.8f)
    addEdge(eNorthPlat, cNorthEastFloor, NavMoveType.DROP, 0.9f)
    addEdge(eNorthPlat, cRampRBot, NavMoveType.DROP, 0.9f)
    addEdge(eGalleryS, cMidE, NavMoveType.DROP, 1.05f)
    addEdge(eGalleryN, cNorthEastFloor, NavMoveType.DROP, 1.0f)
    // East flank climb block
    addBi(cMidE, eFlankBlock, NavMoveType.JUMP, 1.0f, 0.7f)
    addBi(eFlankBlock, eBlock1, NavMoveType.JUMP, 1.05f, 0.5f)
    addBi(eFlankBlock, cTun1South, NavMoveType.RUN, 1.15f)
    addEdge(eFlankBlock, cMidJumpE, NavMoveType.DROP, 1.0f)

    commitGraph(
      list,
      adj,
      intArrayOf(cRoofE, cRoofW, eGalleryN, wRoof2N, wRoof3, eBlock2),
    )
  }

  /**
   * Finds the nearest graph node to (x, y, z), heavily preferring matching elevation
   * so elevated rooftop fighters don't mistakenly snap to ground nodes beneath them.
   */
  fun findNearestNode(x: Float, y: Float, z: Float): Int {
    var bestId = 0
    var bestScore = Float.MAX_VALUE
    for (node in nodes) {
      val dx = node.x - x
      val dz = node.z - z
      val dy = abs(node.y - y)
      val score = dx * dx + dz * dz + dy * dy * 7.5f
      if (score < bestScore) {
        bestScore = score
        bestId = node.id
      }
    }
    return bestId
  }

  /**
   * Lightweight A* shortest path returning the ordered sequence of NavEdges
   * from [startId] to [goalId] (empty if already there or unreachable).
   */
  fun findPath(startId: Int, goalId: Int, outEdges: MutableList<NavEdge>): Boolean {
    outEdges.clear()
    if (startId == goalId || startId !in nodes.indices || goalId !in nodes.indices) return false

    val n = nodes.size
    val goal = nodes[goalId]
    for (i in 0 until n) {
      gScore[i] = Float.POSITIVE_INFINITY
      fScore[i] = Float.POSITIVE_INFINITY
      cameFrom[i] = -1
      cameEdge[i] = null
      closed[i] = false
      inOpen[i] = false
    }

    gScore[startId] = 0f
    fScore[startId] = heuristic(nodes[startId], goal)
    inOpen[startId] = true

    while (true) {
      var current = -1
      var bestF = Float.POSITIVE_INFINITY
      for (i in 0 until n) {
        if (inOpen[i] && fScore[i] < bestF) {
          bestF = fScore[i]
          current = i
        }
      }
      if (current == -1) return false
      if (current == goalId) {
        var cur = goalId
        while (cur != startId) {
          val e = cameEdge[cur] ?: break
          outEdges.add(e)
          cur = cameFrom[cur]
        }
        outEdges.reverse()
        return outEdges.isNotEmpty()
      }

      inOpen[current] = false
      closed[current] = true

      val edges = adjacency[current]
      for (i in edges.indices) {
        val edge = edges[i]
        val next = edge.to
        if (closed[next]) continue
        val tentativeG = gScore[current] + edge.cost
        if (tentativeG < gScore[next]) {
          cameFrom[next] = current
          cameEdge[next] = edge
          gScore[next] = tentativeG
          fScore[next] = tentativeG + heuristic(nodes[next], goal)
          inOpen[next] = true
        }
      }
    }
  }

  private fun heuristic(a: NavNode, b: NavNode): Float {
    val dx = a.x - b.x; val dy = a.y - b.y; val dz = a.z - b.z
    return sqrt(dx * dx + dy * dy + dz * dz)
  }

  /**
   * Returns a reachable flanking/elevated node near the player or across the arena
   * so enemies actively change angles via parkour instead of standing in one spot.
   */
  fun pickFlankNode(
    currentNodeId: Int,
    playerX: Float, playerY: Float, playerZ: Float,
    aggression: Float,
    seed: Int,
    avoidNodes: IntArray? = null,
  ): Int {
    val playerNodeId = findNearestNode(playerX, playerY, playerZ)
    val n = nodes.size
    var bestNode = (currentNodeId + 3 + (seed % 7)) % n
    var bestScore = Float.NEGATIVE_INFINITY
    val idealDist = if (aggression > 0.75f) 9.5f else if (aggression > 0.45f) 14.0f else 18.5f

    for (i in 0 until n) {
      if (i == currentNodeId) continue
      val node = nodes[i]
      val dx = node.x - playerX
      val dz = node.z - playerZ
      val d = sqrt(dx * dx + dz * dz)
      if (d < 5.0f) continue
      val distScore = -abs(d - idealDist)
      val elevBonus = if (node.elevated) 3.4f else 0f
      val spreadHash = (((i * 37 + seed * 17) and 0x1F).toFloat() / 31f) * 6.5f
      val nearPlayerBonus = if (i == playerNodeId) -6f else 0f
      val repeatPenalty = if (avoidNodes != null && i in avoidNodes) -11.0f else 0f
      val score = distScore + elevBonus + spreadHash + nearPlayerBonus + repeatPenalty
      if (score > bestScore) {
        bestScore = score
        bestNode = i
      }
    }
    return bestNode
  }

  /** Picks a scenic parkour route node for patrolling (used when no player is detected / on menu). */
  fun pickPatrolNode(
    currentNodeId: Int,
    preferredElevated: Boolean,
    seed: Int,
    avoidNodes: IntArray? = null,
  ): Int {
    val n = nodes.size
    var best = (currentNodeId + 1) % n
    var bestScore = Float.NEGATIVE_INFINITY
    for (i in 0 until n) {
      if (i == currentNodeId) continue
      val node = nodes[i]
      val cur = nodes[currentNodeId]
      val dx = node.x - cur.x
      val dz = node.z - cur.z
      val d = sqrt(dx * dx + dz * dz)
      if (d < 7.0f) continue
      val elevBonus = if (preferredElevated && node.elevated) 4.0f else 0f
      val h = (((i * 53 + seed * 29) and 0x1F).toFloat() / 31f) * 7.5f
      val repeatPenalty = if (avoidNodes != null && i in avoidNodes) -11.0f else 0f
      val score = elevBonus + h - abs(d - 16f) * 0.2f + repeatPenalty
      if (score > bestScore) {
        bestScore = score
        best = i
      }
    }
    return best
  }
}
