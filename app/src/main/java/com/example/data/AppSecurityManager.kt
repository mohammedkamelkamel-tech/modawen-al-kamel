package com.example.data

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.security.MessageDigest

/**
 * مدير الأمان والتنبيهات الصوتية لتطبيق «مدونة الكامل»:
 * - تجزئة والتحقق من كلمة المرور عبر SHA-256
 * - التحقق بالبصمة عبر BiometricPrompt المدمج في النظام (API 28+)
 * - تشغيل التنبيه الصوتي عند تفعيل خيار الإشعارات الصوتية
 */
object AppSecurityManager {

  fun hashPassword(rawPassword: String): String {
    val clean = rawPassword.trim()
    if (clean.isEmpty()) return ""
    val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun verifyPassword(input: String, storedHash: String): Boolean {
    if (storedHash.isBlank()) return false
    return hashPassword(input) == storedHash
  }

  fun isBiometricAvailable(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val manager = context.getSystemService(BiometricManager::class.java) ?: return false
      @Suppress("DEPRECATION")
      return manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }
    return true
  }

  fun authenticateWithBiometric(
    context: Context,
    title: String = "التحقق بالبصمة",
    subtitle: String = "استخدم بصمة الإصبع لفتح مدونة الكامل",
    negativeButtonText: String = "استخدام كلمة المرور",
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      onError("البصمة غير مدعومة على هذا الإصدار من النظام")
      return
    }
    if (!isBiometricAvailable(context)) {
      onError("لم يتم إعداد البصمة على هذا الجهاز")
      return
    }
    runCatching {
      val cancellationSignal = CancellationSignal()
      @Suppress("DEPRECATION")
      val prompt = BiometricPrompt.Builder(context)
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButton(
          negativeButtonText,
          ContextCompat.getMainExecutor(context),
        ) { _, _ ->
          onError("تم إلغاء التحقق بالبصمة")
        }
        .build()

      prompt.authenticate(
        cancellationSignal,
        ContextCompat.getMainExecutor(context),
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
            onSuccess()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
            onError(errString?.toString() ?: "تعذر التحقق بالبصمة")
          }

          override fun onAuthenticationFailed() {
            onError("البصمة غير مطابقة، حاول مجدداً")
          }
        },
      )
    }.onFailure { err ->
      onError(err.localizedMessage ?: "تعذر تشغيل مستشعر البصمة")
    }
  }

  fun playNotificationSoundIfEnabled(context: Context, enabled: Boolean) {
    if (!enabled) return
    runCatching {
      val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
      val ringtone = if (uri != null) RingtoneManager.getRingtone(context, uri) else null
      if (ringtone != null) {
        ringtone.play()
      } else {
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
      }
    }
  }
}
