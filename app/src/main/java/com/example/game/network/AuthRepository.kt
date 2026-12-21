package com.example.game.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed class AuthSessionState {
  data object LoggedOut : AuthSessionState()
  data class Authenticated(
    val user: AuthUserDto,
    val stats: PlayerStatsDto = PlayerStatsDto(),
    val verifiedOnline: Boolean = false,
  ) : AuthSessionState()
}

sealed class RepoResult<out T> {
  data class Success<T>(val data: T) : RepoResult<T>()
  data class Error(val message: String, val isNetworkError: Boolean = false) : RepoResult<Nothing>()
}

class AuthRepository(
  private val apiClient: ApiClient,
  private val tokenVault: TokenVault,
) {
  private val _session = MutableStateFlow<AuthSessionState>(loadInitialSession())
  val session: StateFlow<AuthSessionState> = _session.asStateFlow()

  private fun loadInitialSession(): AuthSessionState {
    val token = tokenVault.loadToken()
    val cached = tokenVault.loadUserSummary()
    return if (!token.isNullOrBlank() && cached != null) {
      AuthSessionState.Authenticated(user = cached, verifiedOnline = false)
    } else {
      AuthSessionState.LoggedOut
    }
  }

  fun currentToken(): String? = tokenVault.loadToken()

  fun currentUser(): AuthUserDto? = (_session.value as? AuthSessionState.Authenticated)?.user

  suspend fun restoreSession(): AuthSessionState = withContext(Dispatchers.IO) {
    val token = tokenVault.loadToken()
    val cached = tokenVault.loadUserSummary()
    if (token.isNullOrBlank() || cached == null) {
      tokenVault.clearSession()
      _session.value = AuthSessionState.LoggedOut
      return@withContext AuthSessionState.LoggedOut
    }

    if (!apiClient.isBackendConfigured()) {
      val offlineState = AuthSessionState.Authenticated(user = cached, verifiedOnline = false)
      _session.value = offlineState
      return@withContext offlineState
    }

    val result = runCatching { apiClient.authApi.me() }
    val response = result.getOrNull()
    when {
      response != null && response.isSuccessful -> {
        val body = response.body()
        if (body != null) {
          val dto = AuthUserDto(
            id = body.user.id,
            username = body.user.username,
            displayName = body.user.displayName,
            preferredLang = body.user.preferredLang,
            avatarAccent = body.user.avatarAccent,
            role = body.user.role,
            isOwner = body.user.isOwner,
          )
          tokenVault.saveUserSummary(dto)
          val authed = AuthSessionState.Authenticated(
            user = dto,
            stats = body.stats,
            verifiedOnline = true,
          )
          _session.value = authed
          authed
        } else {
          _session.value
        }
      }
      response != null && response.code() == 401 -> {
        tokenVault.clearSession()
        _session.value = AuthSessionState.LoggedOut
        AuthSessionState.LoggedOut
      }
      else -> {
        // Server unreachable: keep cached session so player can continue offline seamlessly
        val offlineState = AuthSessionState.Authenticated(user = cached, verifiedOnline = false)
        _session.value = offlineState
        offlineState
      }
    }
  }

  suspend fun register(
    username: String,
    password: String,
    displayName: String?,
    preferredLang: String,
  ): RepoResult<AuthUserDto> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL is not configured yet.", isNetworkError = true)
    }
    runCatching {
      val res = apiClient.authApi.register(
        RegisterRequest(
          username = username.trim(),
          password = password,
          displayName = displayName?.trim()?.takeIf { it.isNotEmpty() },
          preferredLang = preferredLang,
        )
      )
      if (res.isSuccessful) {
        val body = res.body()!!
        tokenVault.saveToken(body.token)
        tokenVault.saveUserSummary(body.user)
        _session.value = AuthSessionState.Authenticated(user = body.user, verifiedOnline = true)
        RepoResult.Success(body.user)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { err ->
      RepoResult.Error(err.message ?: "Network error", isNetworkError = true)
    }
  }

  suspend fun login(username: String, password: String): RepoResult<AuthUserDto> = withContext(Dispatchers.IO) {
    if (!apiClient.isBackendConfigured()) {
      return@withContext RepoResult.Error("Backend URL is not configured yet.", isNetworkError = true)
    }
    runCatching {
      val res = apiClient.authApi.login(LoginRequest(username = username.trim(), password = password))
      if (res.isSuccessful) {
        val body = res.body()!!
        tokenVault.saveToken(body.token)
        tokenVault.saveUserSummary(body.user)
        _session.value = AuthSessionState.Authenticated(user = body.user, verifiedOnline = true)
        RepoResult.Success(body.user)
      } else {
        RepoResult.Error(apiClient.parseErrorMessage(res))
      }
    }.getOrElse { err ->
      RepoResult.Error(err.message ?: "Network error", isNetworkError = true)
    }
  }

  suspend fun logout(): Unit = withContext(Dispatchers.IO) {
    val token = tokenVault.loadToken()
    if (!token.isNullOrBlank() && apiClient.isBackendConfigured()) {
      runCatching { apiClient.authApi.logout() }
    }
    tokenVault.clearSession()
    _session.value = AuthSessionState.LoggedOut
  }

  fun updateCachedUser(profile: ProfileDto, stats: PlayerStatsDto? = null) {
    val existing = (_session.value as? AuthSessionState.Authenticated)?.user
    val updated = AuthUserDto(
      id = profile.userId,
      username = profile.username,
      displayName = profile.displayName,
      preferredLang = profile.preferredLang,
      avatarAccent = profile.avatarAccent,
      role = existing?.role ?: "player",
      isOwner = existing?.isOwner ?: false,
    )
    tokenVault.saveUserSummary(updated)
    val currentStats = stats ?: (_session.value as? AuthSessionState.Authenticated)?.stats ?: PlayerStatsDto()
    _session.value = AuthSessionState.Authenticated(
      user = updated,
      stats = currentStats,
      verifiedOnline = true,
    )
  }
}
