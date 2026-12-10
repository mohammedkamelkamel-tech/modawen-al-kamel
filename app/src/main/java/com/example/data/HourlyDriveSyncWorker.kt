package com.example.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * عامل الخلفية الساعي (كل ساعة) باستخدام WorkManager لتنفيذ مزامنة البيانات
 * مباشرة مع مجلد «Modawen Al-Kamel» في Google Drive وإصدار إشعار بالنجاح أو بسبب الفشل التفصيلي.
 */
class HourlyDriveSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val outcome = runCatching {
      BackupExecutionCoordinator.executeHourlySyncWithResult(applicationContext)
    }.getOrElse { err ->
      val isTransient = GoogleDriveRestClient.isTransientNetworkOrServiceError(err)
      if (!isTransient) {
        BackupExecutionCoordinator.postDriveErrorNotification(
          context = applicationContext,
          title = "مدونة الكامل • فشلت المزامنة الساعية",
          reason = "حدث خطأ غير متوقع أثناء المزامنة الساعية مع Google Drive: ${err.localizedMessage ?: "خطأ غير معروف"}",
        )
      }
      return if (isTransient) Result.retry() else Result.success()
    }

    return when {
      outcome.success -> Result.success()
      outcome.driveAuthMissing -> Result.success()
      outcome.driveOfflineFailed -> Result.retry()
      else -> Result.success()
    }
  }
}
