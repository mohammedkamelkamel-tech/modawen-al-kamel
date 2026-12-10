package com.example.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * عامل الخلفية اليومي باستخدام WorkManager لتنفيذ النسخ الاحتياطي التلقائي
 * والرفع المباشر إلى مجلد التطبيق على Google Drive، مع إعادة المحاولة فور عودة الإنترنت.
 */
class DailyDriveBackupWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val forceDriveSync = inputData.getBoolean(KEY_FORCE_DRIVE_SYNC, false)
    val isRetryUpload = inputData.getBoolean(KEY_IS_RETRY_UPLOAD, false)

    if (isRetryUpload && !NetworkConnectivityHelper.isInternetConnected(applicationContext)) {
      return Result.retry()
    }

    val outcome = runCatching {
      BackupExecutionCoordinator.executeScheduledBackupWithResult(
        context = applicationContext,
        forceDriveSync = forceDriveSync,
        isRetryUpload = isRetryUpload,
      )
    }.getOrElse { err ->
      val isTransient = GoogleDriveRestClient.isTransientNetworkOrServiceError(err)
      if (!isTransient) {
        BackupExecutionCoordinator.postDriveErrorNotification(
          context = applicationContext,
          title = "مدونة الكامل • تعذر النسخ الاحتياطي التلقائي",
          reason = "خطأ غير متوقع أثناء النسخ الاحتياطي التلقائي: ${err.localizedMessage ?: "خطأ"}",
        )
      }
      return if (isTransient) Result.retry() else Result.success()
    }

    return when {
      outcome.driveAuthMissing -> Result.success()
      outcome.driveOfflineFailed -> Result.retry()
      outcome.success || outcome.localSaved -> Result.success()
      else -> Result.success()
    }
  }

  companion object {
    const val KEY_FORCE_DRIVE_SYNC = "force_drive_sync"
    const val KEY_IS_RETRY_UPLOAD = "is_retry_upload"
  }
}
