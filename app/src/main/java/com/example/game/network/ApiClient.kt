package com.example.game.network

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkConfig {
  private const val PLACEHOLDER_HOST = "YOUR_WORKER_SUBDOMAIN.workers.dev"

  fun isPlaceholderUrl(url: String): Boolean {
    return url.isBlank() || url.contains(PLACEHOLDER_HOST, ignoreCase = true)
  }

  fun normalizeHttpUrl(raw: String?): String {
    val candidate = raw?.trim().orEmpty()
    if (candidate.isEmpty()) return "https://$PLACEHOLDER_HOST/"
    val withScheme = if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
      candidate
    } else {
      "https://$candidate"
    }
    return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
  }

  fun deriveWsUrl(httpUrl: String): String {
    val trimmed = httpUrl.trim().trimEnd('/')
    return when {
      trimmed.startsWith("https://") -> "wss://${trimmed.removePrefix("https://")}"
      trimmed.startsWith("http://") -> "ws://${trimmed.removePrefix("http://")}"
      trimmed.startsWith("wss://") || trimmed.startsWith("ws://") -> trimmed
      else -> "wss://$trimmed"
    }
  }
}

class ApiClient(private val tokenVault: TokenVault) {
  val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val errorAdapter = moshi.adapter(ApiErrorResponse::class.java)

  private val authInterceptor = Interceptor { chain ->
    val original = chain.request()
    val builder = original.newBuilder()
    val token = tokenVault.loadToken()
    if (!token.isNullOrBlank() && original.header("Authorization") == null) {
      builder.header("Authorization", "Bearer $token")
    }
    chain.proceed(builder.build())
  }

  /**
   * Rewrites request host/scheme dynamically whenever the user configures a custom backend URL
   * in Network Diagnostics without needing to rebuild Retrofit proxies.
   */
  private val dynamicBaseUrlInterceptor = Interceptor { chain ->
    val original = chain.request()
    val targetBase = currentHttpBaseUrl().toHttpUrlOrNull()
    if (targetBase == null) {
      return@Interceptor chain.proceed(original)
    }
    val newUrl = original.url.newBuilder()
      .scheme(targetBase.scheme)
      .host(targetBase.host)
      .port(targetBase.port)
      .build()
    chain.proceed(original.newBuilder().url(newUrl).build())
  }

  val httpClient: OkHttpClient = OkHttpClient.Builder()
    .addInterceptor(dynamicBaseUrlInterceptor)
    .addInterceptor(authInterceptor)
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

  val wsClient: OkHttpClient = OkHttpClient.Builder()
    .addInterceptor(authInterceptor)
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(0, TimeUnit.MILLISECONDS)
    .pingInterval(20, TimeUnit.SECONDS)
    .build()

  private val retrofit: Retrofit = Retrofit.Builder()
    .baseUrl("https://placeholder.local/")
    .client(httpClient)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()

  val authApi: AuthApi = retrofit.create(AuthApi::class.java)
  val profileApi: ProfileApi = retrofit.create(ProfileApi::class.java)
  val leaderboardApi: LeaderboardApi = retrofit.create(LeaderboardApi::class.java)
  val roomApi: RoomApi = retrofit.create(RoomApi::class.java)
  val cloudSaveApi: CloudSaveApi = retrofit.create(CloudSaveApi::class.java)
  val contentApi: ContentApi = retrofit.create(ContentApi::class.java)

  fun currentHttpBaseUrl(): String {
    val override = tokenVault.loadCustomBackendHttpUrl()
    val raw = if (!override.isNullOrBlank()) override else BuildConfig.BACKEND_BASE_URL
    return NetworkConfig.normalizeHttpUrl(raw)
  }

  fun currentWsBaseUrl(): String {
    val customWs = tokenVault.loadCustomBackendWsUrl()
    if (!customWs.isNullOrBlank()) {
      return customWs.trim().trimEnd('/')
    }
    val customHttp = tokenVault.loadCustomBackendHttpUrl()
    if (!customHttp.isNullOrBlank()) {
      return NetworkConfig.deriveWsUrl(customHttp)
    }
    val buildWs = BuildConfig.WS_BASE_URL.trim().trimEnd('/')
    return if (buildWs.isNotBlank()) buildWs else NetworkConfig.deriveWsUrl(BuildConfig.BACKEND_BASE_URL)
  }

  fun isBackendConfigured(): Boolean {
    return !NetworkConfig.isPlaceholderUrl(currentHttpBaseUrl())
  }

  fun setCustomServerUrl(rawHttpUrl: String?) {
    if (rawHttpUrl.isNullOrBlank()) {
      tokenVault.saveCustomBackendUrls(null, null)
    } else {
      val norm = NetworkConfig.normalizeHttpUrl(rawHttpUrl)
      tokenVault.saveCustomBackendUrls(norm, NetworkConfig.deriveWsUrl(norm))
    }
  }

  fun parseErrorMessage(response: Response<*>): String {
    val raw = runCatching { response.errorBody()?.string() }.getOrNull()
    if (!raw.isNullOrBlank()) {
      val parsed = runCatching { errorAdapter.fromJson(raw) }.getOrNull()
      if (parsed != null && parsed.error.isNotBlank()) {
        return parsed.error
      }
    }
    return "HTTP ${response.code()}"
  }
}
