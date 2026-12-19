package com.example.game.network

import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentLinkedQueue

enum class SocketConnectionState {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  RECONNECTING,
  FAILED,
}

sealed class IncomingRoomEvent {
  data class MatchStarted(val players: List<WsPlayerDto>, val room: WsRoomMetaDto) : IncomingRoomEvent()
  data class PlayerMoved(val userId: String, val move: WsMovePayload) : IncomingRoomEvent()
  data class PlayerShot(val userId: String, val origin: WsVec3?, val dir: WsVec3?) : IncomingRoomEvent()
  data class PlayerEliminated(
    val killerUserId: String,
    val targetUserId: String,
    val headshot: Boolean,
    val respawnAt: Long,
  ) : IncomingRoomEvent()
  data class PlayerRespawned(
    val userId: String,
    val move: WsMovePayload,
    val spawnProtectedUntil: Long,
  ) : IncomingRoomEvent()
  data class PlayerJoined(val player: WsPlayerDto) : IncomingRoomEvent()
  data class PlayerLeft(val userId: String) : IncomingRoomEvent()
  data class MatchEnded(val report: WsMatchReportDto) : IncomingRoomEvent()
}

data class RoomUiSnapshot(
  val room: WsRoomMetaDto? = null,
  val players: List<WsPlayerDto> = emptyList(),
  val localUserId: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class OutMoveMsg(
  val type: String = "move",
  val x: Float,
  val y: Float,
  val z: Float,
  val vx: Float,
  val vy: Float,
  val vz: Float,
  val yawDeg: Float,
  val pitchDeg: Float,
  val animState: String,
  val isSliding: Boolean,
  val isAds: Boolean,
  val isGrounded: Boolean,
  val seq: Int,
  val clientTs: Long,
)

@JsonClass(generateAdapter = true)
internal data class OutShootMsg(
  val type: String = "shoot",
  val origin: WsVec3,
  val dir: WsVec3,
  val shotId: String,
)

@JsonClass(generateAdapter = true)
internal data class OutHitClaimMsg(
  val type: String = "hit_claim",
  val targetUserId: String,
  val headshot: Boolean,
)

@JsonClass(generateAdapter = true)
internal data class OutReadyMsg(
  val type: String = "ready",
  val ready: Boolean,
)

@JsonClass(generateAdapter = true)
internal data class OutTypeMsg(
  val type: String,
)

@JsonClass(generateAdapter = true)
internal data class OutPingMsg(
  val type: String = "ping",
  val clientTs: Long,
)

class MultiplayerSocketClient(
  private val apiClient: ApiClient,
  private val authRepository: AuthRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val envelopeAdapter = apiClient.moshi.adapter(WsIncomingEnvelope::class.java)
  private val moveAdapter = apiClient.moshi.adapter(OutMoveMsg::class.java)
  private val shootAdapter = apiClient.moshi.adapter(OutShootMsg::class.java)
  private val hitAdapter = apiClient.moshi.adapter(OutHitClaimMsg::class.java)
  private val readyAdapter = apiClient.moshi.adapter(OutReadyMsg::class.java)
  private val typeAdapter = apiClient.moshi.adapter(OutTypeMsg::class.java)
  private val pingAdapter = apiClient.moshi.adapter(OutPingMsg::class.java)

  private val _connectionState = MutableStateFlow(SocketConnectionState.DISCONNECTED)
  val connectionState: StateFlow<SocketConnectionState> = _connectionState.asStateFlow()

  private val _pingMs = MutableStateFlow<Int?>(null)
  val pingMs: StateFlow<Int?> = _pingMs.asStateFlow()

  private val _roomState = MutableStateFlow(RoomUiSnapshot())
  val roomState: StateFlow<RoomUiSnapshot> = _roomState.asStateFlow()

  private val _matchReport = MutableStateFlow<WsMatchReportDto?>(null)
  val matchReport: StateFlow<WsMatchReportDto?> = _matchReport.asStateFlow()

  private val _errorBanner = MutableStateFlow<String?>(null)
  val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

  /** Thread-safe queue drained by GameSimulation on the GL render thread without locking or allocations. */
  val incomingEvents = ConcurrentLinkedQueue<IncomingRoomEvent>()

  @Volatile private var activeSocket: WebSocket? = null
  @Volatile private var activeRoomCode: String? = null
  @Volatile private var userInitiatedDisconnect = false
  @Volatile private var reconnectAttempt = 0
  private var reconnectJob: Job? = null
  private var pingJob: Job? = null

  private var moveSeq = 0
  private var lastMoveSentAtMs = 0L
  private var lastSentAnimState = ""
  private var lastSentAds = false
  private var lastSentSliding = false

  fun connect(roomCode: String) {
    val cleanCode = roomCode.trim().uppercase()
    val token = authRepository.currentToken()
    if (token.isNullOrBlank()) {
      _errorBanner.value = "Authentication required."
      _connectionState.value = SocketConnectionState.FAILED
      return
    }
    reconnectJob?.cancel()
    userInitiatedDisconnect = false
    reconnectAttempt = 0
    activeRoomCode = cleanCode
    _matchReport.value = null
    _errorBanner.value = null
    openSocket(cleanCode, token, isReconnect = false)
  }

  private fun openSocket(roomCode: String, token: String, isReconnect: Boolean) {
    activeSocket?.cancel()
    _connectionState.value = if (isReconnect) SocketConnectionState.RECONNECTING else SocketConnectionState.CONNECTING

    val wsUrl = "${apiClient.currentWsBaseUrl()}/rooms/$roomCode/ws"
    val req = Request.Builder()
      .url(wsUrl)
      .header("Authorization", "Bearer $token")
      .build()

    activeSocket = apiClient.wsClient.newWebSocket(
      req,
      object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
          if (webSocket !== activeSocket) return
          reconnectAttempt = 0
          _connectionState.value = SocketConnectionState.CONNECTED
          _errorBanner.value = null
          startPingLoop()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
          if (webSocket !== activeSocket) return
          handleRawMessage(text)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
          webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
          if (webSocket !== activeSocket) return
          pingJob?.cancel()
          handleDisconnect(code, reason)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
          if (webSocket !== activeSocket) return
          pingJob?.cancel()
          handleDisconnect(response?.code ?: 1006, t.message ?: "Connection lost")
        }
      },
    )
  }

  private fun handleDisconnect(code: Int, reason: String) {
    activeSocket = null
    val roomCode = activeRoomCode
    if (userInitiatedDisconnect || roomCode == null || code == 1000 || code == 4001 || code == 4002 || code == 4003) {
      _connectionState.value = SocketConnectionState.DISCONNECTED
      return
    }
    if (reconnectAttempt >= 4) {
      _errorBanner.value = reason.ifBlank { "Disconnected from server" }
      _connectionState.value = SocketConnectionState.FAILED
      return
    }

    reconnectAttempt++
    val backoffMs = (1000L shl (reconnectAttempt - 1)).coerceAtMost(6000L)
    _connectionState.value = SocketConnectionState.RECONNECTING
    reconnectJob?.cancel()
    reconnectJob = scope.launch {
      delay(backoffMs)
      val token = authRepository.currentToken()
      if (!userInitiatedDisconnect && activeRoomCode == roomCode && !token.isNullOrBlank()) {
        openSocket(roomCode, token, isReconnect = true)
      } else {
        _connectionState.value = SocketConnectionState.FAILED
      }
    }
  }

  private fun startPingLoop() {
    pingJob?.cancel()
    pingJob = scope.launch {
      while (isActive && _connectionState.value == SocketConnectionState.CONNECTED) {
        sendRaw(pingAdapter.toJson(OutPingMsg(clientTs = System.currentTimeMillis())))
        delay(4000L)
      }
    }
  }

  private fun handleRawMessage(raw: String) {
    val msg = runCatching { envelopeAdapter.fromJson(raw) }.getOrNull() ?: return
    when (msg.type) {
      "welcome" -> {
        val currentPlayers = msg.players ?: emptyList()
        _roomState.value = RoomUiSnapshot(
          room = msg.room,
          players = currentPlayers,
          localUserId = msg.you?.userId,
        )
        if (msg.room?.status == "in_progress") {
          incomingEvents.add(IncomingRoomEvent.MatchStarted(currentPlayers, msg.room))
        }
      }
      "player_joined", "player_reconnected" -> {
        val joined = msg.player ?: return
        val prev = _roomState.value
        val updatedList = prev.players.filterNot { it.userId == joined.userId } + joined
        _roomState.value = prev.copy(players = updatedList.sortedBy { it.slotIndex })
        incomingEvents.add(IncomingRoomEvent.PlayerJoined(joined))
      }
      "player_disconnected" -> {
        val uid = msg.userId ?: return
        val prev = _roomState.value
        _roomState.value = prev.copy(
          players = prev.players.map { if (it.userId == uid) it.copy(connected = false) else it }
        )
      }
      "player_left" -> {
        val uid = msg.userId ?: return
        val prev = _roomState.value
        val nextRoom = if (msg.newHostUserId != null && prev.room != null) {
          prev.room.copy(hostUserId = msg.newHostUserId)
        } else {
          prev.room
        }
        _roomState.value = prev.copy(
          room = nextRoom,
          players = msg.players ?: prev.players.filterNot { it.userId == uid },
        )
        incomingEvents.add(IncomingRoomEvent.PlayerLeft(uid))
      }
      "player_ready" -> {
        val uid = msg.userId ?: return
        val ready = msg.ready ?: false
        val prev = _roomState.value
        _roomState.value = prev.copy(
          players = prev.players.map { if (it.userId == uid) it.copy(ready = ready) else it }
        )
      }
      "match_started" -> {
        val room = msg.room ?: _roomState.value.room
        val players = msg.players ?: _roomState.value.players
        _matchReport.value = null
        _roomState.value = _roomState.value.copy(room = room, players = players)
        if (room != null) {
          incomingEvents.add(IncomingRoomEvent.MatchStarted(players, room))
        }
      }
      "player_moved" -> {
        val uid = msg.userId ?: return
        val move = msg.move ?: return
        incomingEvents.add(IncomingRoomEvent.PlayerMoved(uid, move))
      }
      "player_shot" -> {
        val uid = msg.userId ?: return
        incomingEvents.add(IncomingRoomEvent.PlayerShot(uid, msg.origin, msg.dir))
      }
      "player_eliminated" -> {
        val killer = msg.killerUserId ?: return
        val target = msg.targetUserId ?: return
        val prev = _roomState.value
        if (msg.players != null) {
          _roomState.value = prev.copy(players = msg.players)
        }
        incomingEvents.add(
          IncomingRoomEvent.PlayerEliminated(
            killerUserId = killer,
            targetUserId = target,
            headshot = msg.headshot ?: false,
            respawnAt = msg.respawnAt ?: (System.currentTimeMillis() + 2000L),
          )
        )
      }
      "player_respawned" -> {
        val uid = msg.userId ?: return
        val move = msg.move ?: return
        incomingEvents.add(
          IncomingRoomEvent.PlayerRespawned(
            userId = uid,
            move = move,
            spawnProtectedUntil = msg.spawnProtectedUntil ?: (System.currentTimeMillis() + 1000L),
          )
        )
      }
      "match_ended" -> {
        val report = msg.report
        if (report != null) {
          _matchReport.value = report
          val prev = _roomState.value
          _roomState.value = prev.copy(room = prev.room?.copy(status = "finished"))
          incomingEvents.add(IncomingRoomEvent.MatchEnded(report))
        }
      }
      "pong" -> {
        val clientTs = msg.clientTs ?: return
        val rtt = (System.currentTimeMillis() - clientTs).toInt().coerceIn(0, 9999)
        _pingMs.value = rtt
      }
      "error" -> {
        if (!msg.error.isNullOrBlank()) {
          _errorBanner.value = msg.error
        }
      }
    }
  }

  fun sendReady(ready: Boolean) {
    sendRaw(readyAdapter.toJson(OutReadyMsg(ready = ready)))
  }

  fun sendStartMatch() {
    sendRaw(typeAdapter.toJson(OutTypeMsg(type = "start_match")))
  }

  fun sendEndMatch() {
    sendRaw(typeAdapter.toJson(OutTypeMsg(type = "end_match")))
  }

  /**
   * Sends local player transform & animation state throttled at <= 20 Hz (50ms)
   * or immediately on state transitions (slide/ADS/anim change) to stay lightweight on free tier.
   */
  fun sendMoveIfDue(
    x: Float, y: Float, z: Float,
    vx: Float, vy: Float, vz: Float,
    yawDeg: Float, pitchDeg: Float,
    animState: String,
    isSliding: Boolean,
    isAds: Boolean,
    isGrounded: Boolean,
  ) {
    if (_connectionState.value != SocketConnectionState.CONNECTED) return
    val now = System.currentTimeMillis()
    val stateChanged = animState != lastSentAnimState || isSliding != lastSentSliding || isAds != lastSentAds
    if (!stateChanged && now - lastMoveSentAtMs < 50L) return

    lastMoveSentAtMs = now
    lastSentAnimState = animState
    lastSentSliding = isSliding
    lastSentAds = isAds
    moveSeq++

    val payload = OutMoveMsg(
      x = x, y = y, z = z,
      vx = vx, vy = vy, vz = vz,
      yawDeg = yawDeg, pitchDeg = pitchDeg,
      animState = animState,
      isSliding = isSliding,
      isAds = isAds,
      isGrounded = isGrounded,
      seq = moveSeq,
      clientTs = now,
    )
    sendRaw(moveAdapter.toJson(payload))
  }

  fun sendShoot(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float) {
    if (_connectionState.value != SocketConnectionState.CONNECTED) return
    val msg = OutShootMsg(
      origin = WsVec3(ox, oy, oz),
      dir = WsVec3(dx, dy, dz),
      shotId = "${System.currentTimeMillis()}-${moveSeq}",
    )
    sendRaw(shootAdapter.toJson(msg))
  }

  fun sendHitClaim(targetUserId: String, headshot: Boolean) {
    if (_connectionState.value != SocketConnectionState.CONNECTED) return
    sendRaw(hitAdapter.toJson(OutHitClaimMsg(targetUserId = targetUserId, headshot = headshot)))
  }

  fun leaveRoom() {
    userInitiatedDisconnect = true
    reconnectJob?.cancel()
    pingJob?.cancel()
    if (_connectionState.value == SocketConnectionState.CONNECTED) {
      sendRaw(typeAdapter.toJson(OutTypeMsg(type = "leave")))
    }
    activeSocket?.close(1000, "Left room")
    activeSocket = null
    activeRoomCode = null
    incomingEvents.clear()
    _roomState.value = RoomUiSnapshot()
    _matchReport.value = null
    _pingMs.value = null
    _connectionState.value = SocketConnectionState.DISCONNECTED
  }

  fun clearError() {
    _errorBanner.value = null
  }

  private fun sendRaw(json: String) {
    scope.launch {
      activeSocket?.send(json)
    }
  }
}
