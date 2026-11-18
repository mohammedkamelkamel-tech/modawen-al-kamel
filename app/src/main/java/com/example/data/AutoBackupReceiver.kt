package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * مستقبل الجدولة اليومية لتنفيذ النسخ الاحتياطي المحلي ومزامنة جوجل درايف في الوقت المحدد.
 */
class AutoBackupReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        BackupExecutionCoordinator.executeScheduledBackup(context.applicationContext)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
