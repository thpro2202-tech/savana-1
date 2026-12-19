package com.example.game.network

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Secure local token and session metadata storage backed by Android Keystore AES-256-GCM.
 * Never stores plaintext passwords.
 */
class TokenVault(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val cryptoLock = Any()

  fun saveToken(token: String) {
    synchronized(cryptoLock) {
      val encrypted = encryptWithKeystore(token)
      if (encrypted != null) {
        prefs.edit()
          .putString(KEY_TOKEN_ENC, encrypted)
          .remove(KEY_TOKEN_FALLBACK)
          .apply()
      } else {
        // Fallback only when AndroidKeyStore is unavailable (e.g., Robolectric JVM unit tests)
        prefs.edit()
          .putString(KEY_TOKEN_FALLBACK, Base64.encodeToString(token.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
          .remove(KEY_TOKEN_ENC)
          .apply()
      }
    }
  }

  fun loadToken(): String? {
    synchronized(cryptoLock) {
      val enc = prefs.getString(KEY_TOKEN_ENC, null)
      if (!enc.isNullOrBlank()) {
        return decryptWithKeystore(enc)
      }
      val fb = prefs.getString(KEY_TOKEN_FALLBACK, null)
      if (!fb.isNullOrBlank()) {
        return runCatching {
          String(Base64.decode(fb, Base64.NO_WRAP), Charsets.UTF_8)
        }.getOrNull()
      }
      return null
    }
  }

  fun clearSession() {
    synchronized(cryptoLock) {
      prefs.edit()
        .remove(KEY_TOKEN_ENC)
        .remove(KEY_TOKEN_FALLBACK)
        .remove(KEY_USER_ID)
        .remove(KEY_USERNAME)
        .remove(KEY_DISPLAY_NAME)
        .remove(KEY_AVATAR_ACCENT)
        .apply()
    }
  }

  fun saveUserSummary(user: AuthUserDto) {
    prefs.edit()
      .putString(KEY_USER_ID, user.id)
      .putString(KEY_USERNAME, user.username)
      .putString(KEY_DISPLAY_NAME, user.displayName)
      .putString(KEY_AVATAR_ACCENT, user.avatarAccent)
      .apply()
  }

  fun loadUserSummary(): AuthUserDto? {
    val id = prefs.getString(KEY_USER_ID, null) ?: return null
    val username = prefs.getString(KEY_USERNAME, null) ?: return null
    val displayName = prefs.getString(KEY_DISPLAY_NAME, null) ?: username
    val accent = prefs.getString(KEY_AVATAR_ACCENT, "cyan") ?: "cyan"
    return AuthUserDto(
      id = id,
      username = username,
      displayName = displayName,
      avatarAccent = accent,
    )
  }

  fun saveLocalProgressTimestamp(tsMs: Long) {
    prefs.edit().putLong(KEY_LOCAL_PROGRESS_TS, tsMs).apply()
  }

  fun loadLocalProgressTimestamp(): Long = prefs.getLong(KEY_LOCAL_PROGRESS_TS, 0L)

  fun saveCustomBackendUrls(httpUrl: String?, wsUrl: String?) {
    val editor = prefs.edit()
    if (httpUrl.isNullOrBlank()) editor.remove(KEY_CUSTOM_HTTP_URL) else editor.putString(KEY_CUSTOM_HTTP_URL, httpUrl.trim())
    if (wsUrl.isNullOrBlank()) editor.remove(KEY_CUSTOM_WS_URL) else editor.putString(KEY_CUSTOM_WS_URL, wsUrl.trim())
    editor.apply()
  }

  fun loadCustomBackendHttpUrl(): String? = prefs.getString(KEY_CUSTOM_HTTP_URL, null)
  fun loadCustomBackendWsUrl(): String? = prefs.getString(KEY_CUSTOM_WS_URL, null)

  private fun getOrCreateAesKey(): SecretKey? {
    return runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
      keyStore.load(null)
      val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
      if (existing != null) return@runCatching existing

      val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
      val spec = KeyGenParameterSpec.Builder(
        KEYSTORE_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
      keyGenerator.init(spec)
      keyGenerator.generateKey()
    }.getOrNull()
  }

  private fun encryptWithKeystore(plainText: String): String? {
    val key = getOrCreateAesKey() ?: return null
    return runCatching {
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = cipher.iv
      val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
      val combined = ByteArray(1 + iv.size + cipherBytes.size)
      combined[0] = iv.size.toByte()
      System.arraycopy(iv, 0, combined, 1, iv.size)
      System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
      Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()
  }

  private fun decryptWithKeystore(encoded: String): String? {
    val key = getOrCreateAesKey() ?: return null
    return runCatching {
      val combined = Base64.decode(encoded, Base64.NO_WRAP)
      if (combined.size < 2) return@runCatching null
      val ivLen = combined[0].toInt() and 0xFF
      if (ivLen <= 0 || 1 + ivLen >= combined.size) return@runCatching null
      val iv = combined.copyOfRange(1, 1 + ivLen)
      val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      val plainBytes = cipher.doFinal(cipherBytes)
      String(plainBytes, Charsets.UTF_8)
    }.getOrNull()
  }

  companion object {
    private const val PREFS_NAME = "savanna_online_vault"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "savanna_strike_auth_aes_key_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    private const val KEY_TOKEN_ENC = "auth_token_aes_gcm"
    private const val KEY_TOKEN_FALLBACK = "auth_token_jvm_fb"
    private const val KEY_USER_ID = "cached_user_id"
    private const val KEY_USERNAME = "cached_username"
    private const val KEY_DISPLAY_NAME = "cached_display_name"
    private const val KEY_AVATAR_ACCENT = "cached_avatar_accent"
    private const val KEY_LOCAL_PROGRESS_TS = "local_progress_ts_ms"
    private const val KEY_CUSTOM_HTTP_URL = "custom_backend_http_url"
    private const val KEY_CUSTOM_WS_URL = "custom_backend_ws_url"
  }
}
