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
 * إعادة تفعيل جدولة النسخ الاحتياطي التلقائي اليومي بعد إعادة تشغيل الجهاز.
 */
class BootBackupReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val app = context.applicationContext as? ModawenApplication ?: return@launch
        val settings = app.settingsRepository.appSettings.first()
        val enabled = settings.isAutoLocalBackupEnabled || settings.isDriveSyncEnabled
        AutoBackupScheduler.scheduleOrCancel(
          context = context.applicationContext,
          enabled = enabled,
          timeString = settings.autoLocalBackupTime,
          driveSyncEnabled = settings.isDriveSyncEnabled,
        )
        if (enabled && DatabaseBackupManager.shouldRunDailyAutoBackup(settings)) {
          BackupExecutionCoordinator.executeScheduledBackup(context.applicationContext)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
