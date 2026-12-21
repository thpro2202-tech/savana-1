package com.example.game.network

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.game.content.ActiveLiveContent
import com.example.game.content.ContentSyncState
import com.example.game.content.OwnerPreviewReport
import com.example.game.content.RemoteContentManager
import com.example.game.engine.GameSimulation
import com.example.game.model.GameMode
import com.example.game.model.GameSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class OnlineViewModel(application: Application) : AndroidViewModel(application) {
  val tokenVault = TokenVault(application)
  val apiClient = ApiClient(tokenVault)
  val connectivityChecker = ConnectivityChecker(application, apiClient)
  val authRepository = AuthRepository(apiClient, tokenVault)
  val onlineRepository = OnlineRepository(apiClient, tokenVault, authRepository)
  val socketClient = MultiplayerSocketClient(apiClient, authRepository)
  val contentManager = RemoteContentManager(
    contentApi = apiClient.contentApi,
    moshi = apiClient.moshi,
    cacheRootDir = application.filesDir,
    isBackendConfigured = { apiClient.isBackendConfigured() },
  )

  val connectivityStatus: StateFlow<ConnectivityStatus> = connectivityChecker.status
  val authSession: StateFlow<AuthSessionState> = authRepository.session
  val socketState: StateFlow<SocketConnectionState> = socketClient.connectionState
  val pingMs: StateFlow<Int?> = socketClient.pingMs
  val roomState: StateFlow<RoomUiSnapshot> = socketClient.roomState
  val matchReport: StateFlow<WsMatchReportDto?> = socketClient.matchReport
  val socketError: StateFlow<String?> = socketClient.errorBanner
  val liveContent: StateFlow<ActiveLiveContent> = contentManager.liveContent
  val contentSyncState: StateFlow<ContentSyncState> = contentManager.syncState

  private val _ownerPreviewReport = MutableStateFlow<OwnerPreviewReport?>(null)
  val ownerPreviewReport: StateFlow<OwnerPreviewReport?> = _ownerPreviewReport.asStateFlow()

  private val _leaderboard = MutableStateFlow<LeaderboardResponse?>(null)
  val leaderboard: StateFlow<LeaderboardResponse?> = _leaderboard.asStateFlow()

  private val _matchHistory = MutableStateFlow<List<MatchHistoryItemDto>>(emptyList())
  val matchHistory: StateFlow<List<MatchHistoryItemDto>> = _matchHistory.asStateFlow()

  private val _usageSnapshot = MutableStateFlow<UsageSnapshotResponse?>(null)
  val usageSnapshot: StateFlow<UsageSnapshotResponse?> = _usageSnapshot.asStateFlow()

  private val _rooms = MutableStateFlow<List<RoomSummaryDto>>(emptyList())
  val rooms: StateFlow<List<RoomSummaryDto>> = _rooms.asStateFlow()

  private val _isLoading = MutableStateFlow(false)
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _uiMessage = MutableStateFlow<String?>(null)
  val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

  private val _customServerUrl = MutableStateFlow(tokenVault.loadCustomBackendHttpUrl().orEmpty())
  val customServerUrl: StateFlow<String> = _customServerUrl.asStateFlow()

  private var boundSimulation: GameSimulation? = null
  private var lastLaunchedMatchKey: String? = null

  init {
    contentManager.loadCachedSync(BuildConfig.VERSION_CODE)

    viewModelScope.launch {
      liveContent.collect { content ->
        boundSimulation?.queueRemoteContent(
          config = content.config,
          parkourBundle = content.activeParkourBundle,
          shooterBundle = content.activeShooterBundle,
        )
      }
    }

    viewModelScope.launch {
      roomState.collect { snap ->
        val room = snap.room ?: return@collect
        val sim = boundSimulation ?: return@collect
        if (room.status == "in_progress") {
          val matchKey = "${room.roomCode}:${room.matchId ?: "live"}"
          if (sim.mode != GameMode.MULTIPLAYER || lastLaunchedMatchKey != matchKey) {
            lastLaunchedMatchKey = matchKey
            sim.startMultiplayerMode(
              localUserId = snap.localUserId ?: authRepository.currentUser()?.id,
              initialPlayers = snap.players,
              eventsQueue = socketClient.incomingEvents,
            )
          }
        }
      }
    }
  }

  fun bindSimulation(sim: GameSimulation) {
    boundSimulation = sim
    val currentLive = liveContent.value
    sim.queueRemoteContent(
      config = currentLive.config,
      parkourBundle = currentLive.activeParkourBundle,
      shooterBundle = currentLive.activeShooterBundle,
    )
    sim.onLocalMoveBroadcast = { x, y, z, vx, vy, vz, yaw, pitch, anim, sliding, ads, grounded ->
      socketClient.sendMoveIfDue(x, y, z, vx, vy, vz, yaw, pitch, anim, sliding, ads, grounded)
    }
    sim.onLocalShootBroadcast = { ox, oy, oz, dx, dy, dz ->
      socketClient.sendShoot(ox, oy, oz, dx, dy, dz)
    }
    sim.onLocalHitClaim = { targetUserId, headshot ->
      socketClient.sendHitClaim(targetUserId, headshot)
    }
  }

  fun clearMessage() {
    _uiMessage.value = null
    socketClient.clearError()
  }

  fun refreshConnectivity() {
    viewModelScope.launch {
      connectivityChecker.checkBackendHealth()
    }
  }

  fun refreshLiveContent() {
    contentManager.startSync(viewModelScope, BuildConfig.VERSION_CODE)
  }

  fun cancelContentSync() {
    contentManager.cancelSync()
  }

  fun isAuthenticatedOwner(): Boolean {
    val session = authSession.value as? AuthSessionState.Authenticated ?: return false
    return session.verifiedOnline && session.user.isOwner && session.user.role == "admin"
  }

  fun loadOwnerPreview(focusType: String? = null, focusId: String? = null) {
    if (!isAuthenticatedOwner()) return
    viewModelScope.launch {
      val (_, report) = contentManager.syncOwnerPreviewBlocking(
        clientVersionCode = BuildConfig.VERSION_CODE,
        focusType = focusType,
        focusId = focusId,
      )
      _ownerPreviewReport.value = report
    }
  }

  fun exitOwnerPreview() {
    contentManager.exitOwnerPreview(BuildConfig.VERSION_CODE)
    _ownerPreviewReport.value = null
  }

  fun restoreAndSync(
    localSettings: GameSettings,
    onSettingsMerged: (GameSettings) -> Unit,
  ) {
    refreshLiveContent()
    viewModelScope.launch {
      connectivityChecker.checkBackendHealth()
      val session = authRepository.restoreSession()
      if (session is AuthSessionState.Authenticated && session.verifiedOnline) {
        when (val synced = onlineRepository.syncCloudSave(localSettings)) {
          is RepoResult.Success -> {
            if (synced.data != localSettings) {
              onSettingsMerged(synced.data)
            }
          }
          is RepoResult.Error -> Unit
        }
      }
    }
  }

  fun register(
    username: String,
    password: String,
    displayName: String?,
    localSettings: GameSettings,
    onSettingsMerged: (GameSettings) -> Unit,
    onSuccess: () -> Unit = {},
  ) {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (
        val res = authRepository.register(
          username = username,
          password = password,
          displayName = displayName,
          preferredLang = localSettings.language.code,
        )
      ) {
        is RepoResult.Success -> {
          onlineRepository.uploadCloudSave(localSettings)
          when (val synced = onlineRepository.syncCloudSave(localSettings)) {
            is RepoResult.Success -> if (synced.data != localSettings) onSettingsMerged(synced.data)
            is RepoResult.Error -> Unit
          }
          onSuccess()
        }
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun login(
    username: String,
    password: String,
    localSettings: GameSettings,
    onSettingsMerged: (GameSettings) -> Unit,
    onSuccess: () -> Unit = {},
  ) {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = authRepository.login(username = username, password = password)) {
        is RepoResult.Success -> {
          authRepository.restoreSession()
          when (val synced = onlineRepository.syncCloudSave(localSettings)) {
            is RepoResult.Success -> if (synced.data != localSettings) onSettingsMerged(synced.data)
            is RepoResult.Error -> Unit
          }
          onSuccess()
        }
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun logout() {
    viewModelScope.launch {
      _isLoading.value = true
      socketClient.leaveRoom()
      lastLaunchedMatchKey = null
      exitOwnerPreview()
      authRepository.logout()
      _matchHistory.value = emptyList()
      _isLoading.value = false
    }
  }

  fun updateProfile(
    displayName: String,
    avatarAccent: String,
    bio: String,
    preferredLang: String,
    successMessage: String,
  ) {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.updateProfile(displayName, avatarAccent, bio, preferredLang)) {
        is RepoResult.Success -> _uiMessage.value = successMessage
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun syncCloud(
    localSettings: GameSettings,
    onSettingsMerged: (GameSettings) -> Unit,
    syncedMessage: String,
  ) {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.syncCloudSave(localSettings)) {
        is RepoResult.Success -> {
          if (res.data != localSettings) {
            onSettingsMerged(res.data)
          }
          _uiMessage.value = syncedMessage
        }
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun onLocalProgressChanged(localSettings: GameSettings) {
    tokenVault.saveLocalProgressTimestamp(System.currentTimeMillis())
    if (authRepository.currentToken() != null) {
      viewModelScope.launch {
        onlineRepository.uploadCloudSave(localSettings)
      }
    }
  }

  fun onParkourCourseCompleted(
    timeSec: Float,
    checkpointsCleared: Int,
    localSettings: GameSettings,
    courseId: String = "default",
  ) {
    tokenVault.saveLocalProgressTimestamp(System.currentTimeMillis())
    if (authRepository.currentToken() != null && apiClient.isBackendConfigured()) {
      viewModelScope.launch {
        onlineRepository.submitParkourRecord(timeSec, checkpointsCleared, courseId)
        onlineRepository.uploadCloudSave(localSettings)
      }
    }
  }

  fun loadLeaderboard(metric: String, courseId: String = boundSimulation?.parkourMap?.courseId ?: "default") {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.fetchLeaderboard(metric, courseId)) {
        is RepoResult.Success -> _leaderboard.value = res.data
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun loadMatchHistory() {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.fetchMatchHistory()) {
        is RepoResult.Success -> _matchHistory.value = res.data
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun loadUsageSnapshot() {
    viewModelScope.launch {
      when (val res = onlineRepository.fetchUsageSnapshot()) {
        is RepoResult.Success -> _usageSnapshot.value = res.data
        is RepoResult.Error -> Unit
      }
    }
  }

  fun refreshRooms() {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.listRooms()) {
        is RepoResult.Success -> _rooms.value = res.data
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun createRoom(
    title: String,
    maxPlayers: Int,
    isPublic: Boolean,
    targetKills: Int,
  ) {
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.createRoom(title, maxPlayers, isPublic, targetKills)) {
        is RepoResult.Success -> {
          lastLaunchedMatchKey = null
          socketClient.connect(res.data.roomCode)
        }
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun joinRoom(roomCode: String) {
    val trimmed = roomCode.trim().uppercase()
    if (trimmed.length < 4) return
    viewModelScope.launch {
      _isLoading.value = true
      _uiMessage.value = null
      when (val res = onlineRepository.joinRoom(trimmed)) {
        is RepoResult.Success -> {
          lastLaunchedMatchKey = null
          socketClient.connect(res.data.roomCode)
        }
        is RepoResult.Error -> _uiMessage.value = res.message
      }
      _isLoading.value = false
    }
  }

  fun toggleReady() {
    val snap = roomState.value
    val localId = snap.localUserId ?: authRepository.currentUser()?.id ?: return
    val me = snap.players.firstOrNull { it.userId == localId } ?: return
    socketClient.sendReady(!me.ready)
  }

  fun startMatch() {
    socketClient.sendStartMatch()
  }

  fun leaveRoom() {
    lastLaunchedMatchKey = null
    socketClient.leaveRoom()
  }

  fun returnFromMatchToLobby() {
    boundSimulation?.returnToMenu()
    lastLaunchedMatchKey = null
    val code = roomState.value.room?.roomCode
    if (!code.isNullOrBlank()) {
      socketClient.connect(code)
    }
  }

  fun exitMatchToMenu() {
    boundSimulation?.returnToMenu()
    leaveRoom()
  }

  fun applyCustomServerUrl(url: String) {
    val cleaned = url.trim().trimEnd('/')
    apiClient.setCustomServerUrl(cleaned.ifBlank { null })
    _customServerUrl.value = cleaned
    refreshLiveContent()
    viewModelScope.launch {
      connectivityChecker.checkBackendHealth()
      loadUsageSnapshot()
    }
  }

  fun resetServerUrl() {
    apiClient.setCustomServerUrl(null)
    _customServerUrl.value = ""
    refreshLiveContent()
    viewModelScope.launch {
      connectivityChecker.checkBackendHealth()
    }
  }

  override fun onCleared() {
    contentManager.cancelSync()
    socketClient.leaveRoom()
    super.onCleared()
  }
}
