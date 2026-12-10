package com.example.data.license

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/**
 * مخزن حالة الترخيص المحلي الآمن (يعمل بدون إنترنت بالكامل):
 * - لا يعتمد على قيمة Boolean عادية يمكن تعديلها، بل يحفظ كود الترخيص الموقّع بـ Ed25519
 *   ويعيد التحقق التشفيري الكامل منه مع معرّف الجهاز الثابت في كل تشغيل.
 * - يحفظ آخر وقت موثّق للجهاز بشكل تصاعدي لمنع تجاوز انتهاء الصلاحية بإرجاع الساعة.
 */
object OfflineLicenseStore {
  private const val PREFS_NAME = "modawen_offline_license_v1"
  private const val KEY_LICENSE_TOKEN = "signed_license_token"
  private const val KEY_ACTIVATED_AT = "license_activated_at"
  private const val KEY_LAST_CLOCK_MS = "last_verified_clock_ms"
  private const val KEY_BINDING_DIGEST = "license_binding_digest"
  private const val MAX_LICENSE_FILE_BYTES = 16 * 1024

  fun evaluateCurrentState(context: Context): LicenseUiState {
    val appContext = context.applicationContext
    val deviceId = DeviceIdentityManager.getOrCreateFixedDeviceId(appContext)
    val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val storedToken = prefs.getString(KEY_LICENSE_TOKEN, null)?.trim().orEmpty()
    val storedActivatedAt = prefs.getLong(KEY_ACTIVATED_AT, 0L)
    val lastClock = prefs.getLong(KEY_LAST_CLOCK_MS, 0L)
    val storedBinding = prefs.getString(KEY_BINDING_DIGEST, null)?.trim().orEmpty()
    val now = System.currentTimeMillis()

    if (now > lastClock) {
      prefs.edit().putLong(KEY_LAST_CLOCK_MS, now).apply()
    }

    if (storedToken.isEmpty()) {
      return LicenseUiState.Unlicensed(deviceId = deviceId)
    }

    val expectedBinding = computeBindingDigest(deviceId, storedToken)
    if (storedBinding.isNotEmpty() && !MessageDigest.isEqual(
        storedBinding.toByteArray(Charsets.UTF_8),
        expectedBinding.toByteArray(Charsets.UTF_8),
      )
    ) {
      return LicenseUiState.Unlicensed(
        deviceId = deviceId,
        statusMessageAr = "تم اكتشاف اختلاف في بيانات الترخيص المحفوظة؛ يرجى إعادة التفعيل.",
      )
    }

    return when (
      val result = OfflineLicenseVerifier.verifyLicense(
        rawTokenInput = storedToken,
        expectedDeviceId = deviceId,
        nowMillis = now,
        lastKnownClockMillis = lastClock,
      )
    ) {
      is LicenseVerificationResult.Valid -> {
        LicenseUiState.Active(
          deviceId = deviceId,
          payload = result.payload,
          activatedAtMillis = if (storedActivatedAt > 0L) storedActivatedAt else now,
        )
      }
      is LicenseVerificationResult.Expired -> {
        LicenseUiState.Unlicensed(
          deviceId = deviceId,
          expiredPayload = result.payload,
          statusMessageAr = result.reasonAr,
        )
      }
      is LicenseVerificationResult.Invalid -> {
        LicenseUiState.Unlicensed(
          deviceId = deviceId,
          statusMessageAr = result.reasonAr,
        )
      }
    }
  }

  fun activateLicense(context: Context, rawInput: String): LicenseVerificationResult {
    val appContext = context.applicationContext
    val deviceId = DeviceIdentityManager.getOrCreateFixedDeviceId(appContext)
    val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastClock = prefs.getLong(KEY_LAST_CLOCK_MS, 0L)
    val now = System.currentTimeMillis()

    val result = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = rawInput,
      expectedDeviceId = deviceId,
      nowMillis = now,
      lastKnownClockMillis = lastClock,
    )

    if (result is LicenseVerificationResult.Valid) {
      val bindingDigest = computeBindingDigest(deviceId, result.canonicalToken)
      prefs.edit()
        .putString(KEY_LICENSE_TOKEN, result.canonicalToken)
        .putLong(KEY_ACTIVATED_AT, now)
        .putLong(KEY_LAST_CLOCK_MS, maxOf(now, lastClock))
        .putString(KEY_BINDING_DIGEST, bindingDigest)
        .apply()
    }
    return result
  }

  fun readLicenseFileSafely(context: Context, uri: Uri): Result<String> = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
      val buffer = ByteArray(4096)
      val out = ByteArrayOutputStream()
      var total = 0
      while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        total += read
        if (total > MAX_LICENSE_FILE_BYTES) {
          error("حجم ملف الترخيص كبير جداً؛ يرجى اختيار ملف ترخيص صالح (.lic أو .txt).")
        }
        out.write(buffer, 0, read)
      }
      out.toByteArray().toString(Charsets.UTF_8).trim()
    } ?: error("تعذر قراءة ملف الترخيص المحدد.")
  }

  private fun computeBindingDigest(deviceId: String, canonicalToken: String): String {
    val raw = "${OfflineLicenseConfig.EXPECTED_APP_ID}|$deviceId|$canonicalToken"
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }
}
