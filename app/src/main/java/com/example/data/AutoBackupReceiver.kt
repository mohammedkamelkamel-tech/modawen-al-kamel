package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ModawenApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * مستقبل الجدولة اليومية لتنفيذ النسخ الاحتياطي المحلي ومزامنة جوجل درايف في الوقت المحدد.
 */
class AutoBackupReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val app = context.applicationContext as? ModawenApplication ?: return@launch
        val settings = app.settingsRepository.appSettings.first()
        val now = System.currentTimeMillis()
        var updated = settings

        if (settings.isAutoLocalBackupEnabled) {
          DatabaseBackupManager.createLocalBackup(
            context = context,
            database = app.database,
            prefix = "auto_daily",
          )
          updated = updated.copy(lastAutoLocalBackupAt = now)
        }

        if (settings.isDriveSyncEnabled) {
          DatabaseBackupManager.createDriveSyncSnapshot(
            context = context,
            database = app.database,
            frequency = settings.driveSyncFrequency,
          )
          updated = updated.copy(lastDriveSyncAt = now)
        }

        if (updated != settings) {
          app.settingsRepository.saveAppSettings(updated)
          AppSecurityManager.playNotificationSoundIfEnabled(context, settings.enableNotificationSound)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
