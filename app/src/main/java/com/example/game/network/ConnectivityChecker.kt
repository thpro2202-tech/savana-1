package com.example.game.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class BackendReachability {
  UNKNOWN,
  UNCONFIGURED,
  NO_NETWORK,
  UNREACHABLE,
  REACHABLE,
}

data class ConnectivityStatus(
  val reachability: BackendReachability = BackendReachability.UNKNOWN,
  val hasDeviceNetwork: Boolean = false,
  val databaseConnected: Boolean = false,
  val latencyMs: Long? = null,
  val apiVersion: String? = null,
  val serverUrl: String = "",
  val checkedAtMs: Long = 0L,
  val detailError: String? = null,
)

class ConnectivityChecker(
  context: Context,
  private val apiClient: ApiClient,
) {
  private val appContext = context.applicationContext
  private val _status = MutableStateFlow(
    ConnectivityStatus(
      reachability = if (apiClient.isBackendConfigured()) BackendReachability.UNKNOWN else BackendReachability.UNCONFIGURED,
      serverUrl = apiClient.currentHttpBaseUrl(),
    )
  )
  val status: StateFlow<ConnectivityStatus> = _status.asStateFlow()

  fun isDeviceNetworkAvailable(): Boolean {
    val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
  }

  /**
   * Executes a real HTTP GET /health probe against the configured Cloudflare Worker.
   * Never reports REACHABLE unless /health responds with database.connected == true.
   */
  suspend fun checkBackendHealth(): ConnectivityStatus = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val url = apiClient.currentHttpBaseUrl()

    if (!apiClient.isBackendConfigured()) {
      val s = ConnectivityStatus(
        reachability = BackendReachability.UNCONFIGURED,
        hasDeviceNetwork = isDeviceNetworkAvailable(),
        serverUrl = url,
        checkedAtMs = now,
      )
      _status.value = s
      return@withContext s
    }

    val started = System.nanoTime()
    val result = runCatching {
      val res = apiClient.authApi.health()
      val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
      if (res.isSuccessful) {
        val body = res.body()
        if (body != null && body.status == "ok" && body.database.connected) {
          ConnectivityStatus(
            reachability = BackendReachability.REACHABLE,
            hasDeviceNetwork = true,
            databaseConnected = true,
            latencyMs = elapsedMs,
            apiVersion = body.apiVersion,
            serverUrl = url,
            checkedAtMs = now,
          )
        } else {
          ConnectivityStatus(
            reachability = BackendReachability.UNREACHABLE,
            hasDeviceNetwork = isDeviceNetworkAvailable(),
            databaseConnected = body?.database?.connected ?: false,
            latencyMs = elapsedMs,
            apiVersion = body?.apiVersion,
            serverUrl = url,
            checkedAtMs = now,
            detailError = "Server health degraded (${res.code()})",
          )
        }
      } else {
        ConnectivityStatus(
          reachability = BackendReachability.UNREACHABLE,
          hasDeviceNetwork = isDeviceNetworkAvailable(),
          serverUrl = url,
          checkedAtMs = now,
          detailError = "HTTP ${res.code()}",
        )
      }
    }.getOrElse { err ->
      val hasNet = isDeviceNetworkAvailable()
      ConnectivityStatus(
        reachability = if (hasNet) BackendReachability.UNREACHABLE else BackendReachability.NO_NETWORK,
        hasDeviceNetwork = hasNet,
        serverUrl = url,
        checkedAtMs = now,
        detailError = err.message ?: err.javaClass.simpleName,
      )
    }

    _status.value = result
    result
  }
}
