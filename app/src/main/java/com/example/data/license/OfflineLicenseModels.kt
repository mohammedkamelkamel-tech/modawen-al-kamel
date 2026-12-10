package com.example.data.license

import com.example.BuildConfig

/**
 * إعدادات ونماذج نظام الترخيص المحلي غير المتصل بالإنترنت لتطبيق «مدونة الكامل».
 *
 * ملاحظة أمنية:
 * يُضمَّن داخل التطبيق المفتاح العام فقط (Ed25519 Public Key — 32 بايت)،
 * بينما يبقى المفتاح الخاص خارج التطبيق بالكامل لدى المطور لتوليد التراخيص.
 */
object OfflineLicenseConfig {
  const val EXPECTED_APP_ID = "com.aistudio.modawenalkamel.mk74pz"
  const val LICENSE_TOKEN_PREFIX = "MKLIC1"
  const val DEVICE_ID_PREFIX = "MK"

  /**
   * المفتاح العام الافتراضي (Ed25519 Public Key بترميز Base64، بطول 32 بايت خام).
   * يمكن استبداله تلقائياً وقت البناء عبر متغير البيئة / سر GitHub:
   * `LICENSE_PUBLIC_KEY_B64` (أو عبر استبدال هذه القيمة بمفتاحك العام من أداة license_generator.py).
   */
  const val DEFAULT_PUBLIC_KEY_B64 = "zrBUozuizTJr59uMUNO76jM0/9DgE+1+Q8Af+ePcuHQ="

  fun resolvedPublicKeyBase64(): String {
    val fromBuildConfig = runCatching { BuildConfig.LICENSE_PUBLIC_KEY_B64.trim() }.getOrDefault("")
    return if (fromBuildConfig.isNotEmpty()) fromBuildConfig else DEFAULT_PUBLIC_KEY_B64
  }
}

data class LicensePayload(
  val appId: String,
  val deviceId: String,
  val holder: String,
  val plan: String,
  val issuedAt: String,
  val expiresAt: String?,
  val expiresAtMillis: Long?,
) {
  val isLifetime: Boolean
    get() = expiresAtMillis == null
}

enum class LicenseErrorCode {
  EMPTY,
  MALFORMED_FORMAT,
  INVALID_PUBLIC_KEY,
  INVALID_SIGNATURE,
  APP_ID_MISMATCH,
  DEVICE_ID_MISMATCH,
  EXPIRED,
  CLOCK_ROLLBACK,
  INVALID_PAYLOAD,
}

sealed class LicenseVerificationResult {
  data class Valid(
    val payload: LicensePayload,
    val canonicalToken: String,
  ) : LicenseVerificationResult()

  data class Expired(
    val payload: LicensePayload,
    val reasonAr: String,
  ) : LicenseVerificationResult()

  data class Invalid(
    val reasonAr: String,
    val code: LicenseErrorCode,
  ) : LicenseVerificationResult()
}

sealed class LicenseUiState {
  data class Active(
    val deviceId: String,
    val payload: LicensePayload,
    val activatedAtMillis: Long,
  ) : LicenseUiState()

  data class Unlicensed(
    val deviceId: String,
    val expiredPayload: LicensePayload? = null,
    val statusMessageAr: String? = null,
  ) : LicenseUiState()
}
