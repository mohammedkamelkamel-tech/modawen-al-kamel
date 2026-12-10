package com.example.data.license

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/**
 * مدير معرف الجهاز الثابت (Fixed Device ID):
 * - يشتق المعرّف عبر SHA-256 لقيمة ANDROID_ID المرتبطة بتوقيع التطبيق.
 * - يحفظه محلياً في تفضيلات خاصة بالتطبيق لضمان ثباته عبر التحديثات المباشرة.
 * - يتحقق عند كل تشغيل من مطابقة ANDROID_ID لمنع نسخ ملف التفضيلات إلى جهاز آخر.
 */
object DeviceIdentityManager {
  private const val PREFS_NAME = "modawen_offline_license_v1"
  private const val KEY_FIXED_DEVICE_ID = "fixed_device_id"
  private const val KEY_DERIVED_FROM_ANDROID_ID = "derived_from_android_id"
  private const val LEGACY_EMULATOR_DUMMY_ANDROID_ID = "9774d56d682e549c"
  private const val HASH_DOMAIN = "modawen-alkamel-device-v1"

  @SuppressLint("HardwareIds")
  fun getOrCreateFixedDeviceId(context: Context): String {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val storedId = prefs.getString(KEY_FIXED_DEVICE_ID, null)?.trim().orEmpty()
    val storedFromAndroidId = prefs.getBoolean(KEY_DERIVED_FROM_ANDROID_ID, false)

    val rawAndroidId = runCatching {
      Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
    }.getOrNull()?.trim().orEmpty()

    val hasValidAndroidId = rawAndroidId.isNotEmpty() &&
      !rawAndroidId.equals(LEGACY_EMULATOR_DUMMY_ANDROID_ID, ignoreCase = true)

    if (hasValidAndroidId) {
      val derived = deriveDeviceIdFromRawAndroidId(rawAndroidId)
      if (storedId.isEmpty() || !storedFromAndroidId || storedId != derived) {
        prefs.edit()
          .putString(KEY_FIXED_DEVICE_ID, derived)
          .putBoolean(KEY_DERIVED_FROM_ANDROID_ID, true)
          .apply()
      }
      return derived
    }

    if (storedId.isNotEmpty()) {
      return storedId
    }

    val fallbackSeed = buildString {
      append(Build.BRAND).append('|')
      append(Build.MANUFACTURER).append('|')
      append(Build.MODEL).append('|')
      append(Build.BOARD).append('|')
      append(UUID.randomUUID().toString())
    }
    val fallbackId = deriveDeviceIdFromRawAndroidId("fallback:$fallbackSeed")
    prefs.edit()
      .putString(KEY_FIXED_DEVICE_ID, fallbackId)
      .putBoolean(KEY_DERIVED_FROM_ANDROID_ID, false)
      .apply()
    return fallbackId
  }

  /**
   * اشتقاق معرّف الجهاز بصيغة مقروءة وثابتة:
   * MK-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX-XXXX (128 بت من SHA-256)
   */
  fun deriveDeviceIdFromRawAndroidId(
    rawAndroidId: String,
    appId: String = OfflineLicenseConfig.EXPECTED_APP_ID,
  ): String {
    val canonicalInput = "$HASH_DOMAIN|${appId.trim().lowercase(Locale.ROOT)}|${rawAndroidId.trim().lowercase(Locale.ROOT)}"
    val digest = MessageDigest.getInstance("SHA-256")
      .digest(canonicalInput.toByteArray(Charsets.UTF_8))
    // أول 16 بايت (128 بت) كافية تماماً لتجنب التصادم مع عرض مريح للمستخدم
    val hex32 = buildString(32) {
      for (i in 0 until 16) {
        append("%02X".format(Locale.ROOT, digest[i]))
      }
    }
    val grouped = hex32.chunked(4).joinToString("-")
    return "${OfflineLicenseConfig.DEVICE_ID_PREFIX}-$grouped"
  }

  /**
   * توحيد صيغة معرّف الجهاز للمقارنة (يتجاهل الشرطات والمسافات وبادئة MK-).
   */
  fun normalizeDeviceId(raw: String): String {
    val cleaned = raw
      .trim()
      .uppercase(Locale.ROOT)
      .replace(Regex("[\\s\\-_\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]+"), "")
    return if (cleaned.startsWith(OfflineLicenseConfig.DEVICE_ID_PREFIX) && cleaned.length > 32) {
      cleaned.removePrefix(OfflineLicenseConfig.DEVICE_ID_PREFIX)
    } else {
      cleaned
    }
  }
}
