package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class DriveAuthTokenSnapshot(
  val hasValidCachedToken: Boolean,
  val hasPersistentGrant: Boolean,
  val authorizedEmail: String?,
  val grantMethod: String?,
  val issuedAtMillis: Long?,
  val expiresAtMillis: Long?,
)

/**
 * مدير حفظ وتشفير توكن تفويض Google Drive OAuth بشكل دائم في SharedPreferences
 * باستخدام تشفير AES-256-GCM عبر Android Keystore (مع بديل آمن لبيئات الاختبار والأجهزة القديمة)
 * حتى لا يفقد التطبيق حالة التفويض عند إعادة التشغيل أو أثناء المزامنة الخلفية في WorkManager.
 */
object DriveAuthTokenManager {

  private const val PREFS_NAME = "modawen_drive_auth_secure"
  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEYSTORE_ALIAS = "modawen_drive_oauth_token_key_v1"

  private const val PREFIX_KEYSTORE_GCM = "KSGCM1:"
  private const val PREFIX_APP_GCM = "APPGCM1:"

  private const val KEY_ENCRYPTED_TOKEN = "drive_encrypted_access_token"
  private const val KEY_AUTHORIZED_EMAIL = "drive_authorized_email"
  private const val KEY_ISSUED_AT = "drive_token_issued_at"
  private const val KEY_EXPIRES_AT = "drive_token_expires_at"
  private const val KEY_PERSISTENT_GRANT = "drive_persistent_grant"
  private const val KEY_GRANT_METHOD = "drive_grant_method"

  private const val GCM_IV_BYTES = 12
  private const val GCM_TAG_BITS = 128
  private const val DEFAULT_TOKEN_TTL_SECONDS = 3_300L // 55 دقيقة
  private const val SAFETY_REFRESH_WINDOW_MILLIS = 120_000L // دقيقتان قبل الانتهاء الفعلي

  @Synchronized
  fun saveToken(
    context: Context,
    accessToken: String,
    accountEmail: String? = null,
    grantMethod: String = "AUTHORIZATION_CLIENT",
    expiresInSeconds: Long = DEFAULT_TOKEN_TTL_SECONDS,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    val cleanToken = accessToken.trim()
    if (cleanToken.isEmpty()) return

    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existingEmail = prefs.getString(KEY_AUTHORIZED_EMAIL, null)?.trim()?.takeIf { it.isNotBlank() }
    val cleanEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() } ?: existingEmail
    val ttlMillis = expiresInSeconds.coerceAtLeast(300L) * 1_000L
    val expiresAt = nowMillis + ttlMillis
    val encryptedPayload = encryptToken(context, cleanToken)

    prefs.edit {
      putString(KEY_ENCRYPTED_TOKEN, encryptedPayload)
      if (!cleanEmail.isNullOrBlank()) {
        putString(KEY_AUTHORIZED_EMAIL, cleanEmail)
      }
      putLong(KEY_ISSUED_AT, nowMillis)
      putLong(KEY_EXPIRES_AT, expiresAt)
      putBoolean(KEY_PERSISTENT_GRANT, true)
      putString(KEY_GRANT_METHOD, grantMethod)
    }
    AutoBackupPreferences.setDriveAuthorized(context, true)
  }

  @Synchronized
  fun getValidCachedToken(
    context: Context,
    expectedEmail: String? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): String? {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val storedPayload = prefs.getString(KEY_ENCRYPTED_TOKEN, null)?.takeIf { it.isNotBlank() }
      ?: return null

    val storedEmail = prefs.getString(KEY_AUTHORIZED_EMAIL, null)?.trim()?.takeIf { it.isNotBlank() }
    val normalizedExpected = expectedEmail?.trim()?.takeIf { it.isNotBlank() }
    if (normalizedExpected != null && storedEmail != null &&
      !storedEmail.equals(normalizedExpected, ignoreCase = true)
    ) {
      return null
    }

    val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
    if (expiresAt <= 0L || nowMillis >= (expiresAt - SAFETY_REFRESH_WINDOW_MILLIS)) {
      return null
    }

    return decryptToken(context, storedPayload)?.takeIf { it.isNotBlank() }
  }

  @Synchronized
  fun getAuthorizedEmail(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_AUTHORIZED_EMAIL, null)
      ?.trim()
      ?.takeIf { it.isNotBlank() }
  }

  @Synchronized
  fun hasPersistentGrant(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_PERSISTENT_GRANT, false)
  }

  @Synchronized
  fun getSnapshot(
    context: Context,
    nowMillis: Long = System.currentTimeMillis(),
  ): DriveAuthTokenSnapshot {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val email = prefs.getString(KEY_AUTHORIZED_EMAIL, null)?.trim()?.takeIf { it.isNotBlank() }
    val method = prefs.getString(KEY_GRANT_METHOD, null)?.takeIf { it.isNotBlank() }
    val issuedAt = prefs.getLong(KEY_ISSUED_AT, 0L).takeIf { it > 0L }
    val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L).takeIf { it > 0L }
    val validToken = getValidCachedToken(context, expectedEmail = email, nowMillis = nowMillis)
    return DriveAuthTokenSnapshot(
      hasValidCachedToken = !validToken.isNullOrBlank(),
      hasPersistentGrant = prefs.getBoolean(KEY_PERSISTENT_GRANT, false),
      authorizedEmail = email,
      grantMethod = method,
      issuedAtMillis = issuedAt,
      expiresAtMillis = expiresAt,
    )
  }

  /**
   * إبطال التوكن المؤقت فقط (مثلاً عند استلام HTTP 401) مع الإبقاء على البريد وحالة التفويض
   * لإتاحة التجديد الصامت تلقائياً بدون إجبار المستخدم على إعادة الربط ما لم يُلغِ الإذن فعلياً.
   */
  @Synchronized
  fun invalidateAccessToken(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_ENCRYPTED_TOKEN)
      remove(KEY_ISSUED_AT)
      remove(KEY_EXPIRES_AT)
    }
  }

  @Synchronized
  fun clearAll(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      clear()
    }
    AutoBackupPreferences.setDriveAuthorized(context, false)
  }

  private fun encryptToken(context: Context, plainToken: String): String {
    val plainBytes = plainToken.toByteArray(Charsets.UTF_8)
    val keystoreWrapped = runCatching {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreSecretKey())
      val iv = cipher.iv
      val cipherBytes = cipher.doFinal(plainBytes)
      val combined = ByteArray(iv.size + cipherBytes.size).apply {
        System.arraycopy(iv, 0, this, 0, iv.size)
        System.arraycopy(cipherBytes, 0, this, iv.size, cipherBytes.size)
      }
      PREFIX_KEYSTORE_GCM + Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    if (keystoreWrapped != null) {
      return keystoreWrapped
    }

    val iv = ByteArray(GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, deriveAppBoundSecretKey(context), GCMParameterSpec(GCM_TAG_BITS, iv))
    val cipherBytes = cipher.doFinal(plainBytes)
    val combined = ByteArray(iv.size + cipherBytes.size).apply {
      System.arraycopy(iv, 0, this, 0, iv.size)
      System.arraycopy(cipherBytes, 0, this, iv.size, cipherBytes.size)
    }
    return PREFIX_APP_GCM + Base64.encodeToString(combined, Base64.NO_WRAP)
  }

  private fun decryptToken(context: Context, encodedPayload: String): String? {
    return when {
      encodedPayload.startsWith(PREFIX_KEYSTORE_GCM) -> runCatching {
        val raw = Base64.decode(encodedPayload.removePrefix(PREFIX_KEYSTORE_GCM), Base64.NO_WRAP)
        if (raw.size <= GCM_IV_BYTES) return null
        val iv = raw.copyOfRange(0, GCM_IV_BYTES)
        val cipherBytes = raw.copyOfRange(GCM_IV_BYTES, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
      }.getOrNull()

      encodedPayload.startsWith(PREFIX_APP_GCM) -> runCatching {
        val raw = Base64.decode(encodedPayload.removePrefix(PREFIX_APP_GCM), Base64.NO_WRAP)
        if (raw.size <= GCM_IV_BYTES) return null
        val iv = raw.copyOfRange(0, GCM_IV_BYTES)
        val cipherBytes = raw.copyOfRange(GCM_IV_BYTES, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveAppBoundSecretKey(context), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
      }.getOrNull()

      else -> null
    }
  }

  private fun getOrCreateKeystoreSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
    val spec = KeyGenParameterSpec.Builder(
      KEYSTORE_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun deriveAppBoundSecretKey(context: Context): SecretKeySpec {
    val seed = "${context.packageName}::ModawenAlKamel::DriveTokenKeyV1"
    val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
    return SecretKeySpec(digest, "AES")
  }
}
