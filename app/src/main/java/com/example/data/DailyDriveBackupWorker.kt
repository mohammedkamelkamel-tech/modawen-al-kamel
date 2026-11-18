package com.example.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * عامل الخلفية اليومي باستخدام WorkManager لتنفيذ النسخ الاحتياطي التلقائي
 * ومزامنة قاعدة البيانات على جوجل درايف في الوقت المحدد يومياً حتى بعد إعادة تشغيل الهاتف.
 */
class DailyDriveBackupWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val forceDriveSync = inputData.getBoolean(KEY_FORCE_DRIVE_SYNC, false)
    val success = runCatching {
      BackupExecutionCoordinator.executeScheduledBackup(
        context = applicationContext,
        forceDriveSync = forceDriveSync,
      )
    }.getOrDefault(false)

    return if (success) Result.success() else Result.retry()
  }

  companion object {
    const val KEY_FORCE_DRIVE_SYNC = "force_drive_sync"
  }
}
