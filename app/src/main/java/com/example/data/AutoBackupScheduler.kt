package com.example.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * منظم الجدولة اليومية والساعية للحفظ التلقائي لقاعدة البيانات ومزامنة Google Drive
 * باستخدام WorkManager (كل 24 ساعة يومياً + كل 1 ساعة للمزامنة السحابية + إعادة المحاولة عند عودة الإنترنت)
 * و AlarmManager للتوقيت اليومي الدقيق.
 */
object AutoBackupScheduler {

  private const val REQUEST_CODE_DAILY_BACKUP = 5023
  const val UNIQUE_DAILY_BACKUP_WORK = "modawen_daily_drive_backup"
  const val UNIQUE_HOURLY_SYNC_WORK = "modawen_hourly_drive_sync"
  const val UNIQUE_IMMEDIATE_BACKUP_WORK = "modawen_immediate_drive_backup"
  const val UNIQUE_DRIVE_RETRY_WORK = "modawen_drive_retry_when_connected"
  const val TAG_DRIVE_RETRY_WORK = "tag_drive_retry_when_connected"
  const val TAG_HOURLY_SYNC_WORK = "tag_hourly_drive_sync"

  fun scheduleOrCancel(
    context: Context,
    enabled: Boolean,
    timeString: String,
    driveSyncEnabled: Boolean = enabled,
    hourlySyncEnabled: Boolean = AutoBackupPreferences.isHourlySyncEnabled(context),
  ) {
    scheduleWorkManager(context = context, enabled = enabled, timeString = timeString)
    scheduleAlarmManager(context = context, enabled = enabled, timeString = timeString)
    scheduleHourlySync(
      context = context,
      enabled = driveSyncEnabled && hourlySyncEnabled,
    )
  }

  /**
   * جدولة المزامنة التلقائية مع Google Drive كل ساعة عبر WorkManager.
   */
  fun scheduleHourlySync(
    context: Context,
    enabled: Boolean,
  ) {
    runCatching {
      val workManager = WorkManager.getInstance(context.applicationContext)
      if (!enabled) {
        workManager.cancelUniqueWork(UNIQUE_HOURLY_SYNC_WORK)
        return
      }
      val hourlyRequest = buildHourlySyncWorkRequest()
      workManager.enqueueUniquePeriodicWork(
        UNIQUE_HOURLY_SYNC_WORK,
        ExistingPeriodicWorkPolicy.UPDATE,
        hourlyRequest,
      )
    }
  }

  fun buildHourlySyncWorkRequest(): PeriodicWorkRequest =
    PeriodicWorkRequestBuilder<HourlyDriveSyncWorker>(
      1,
      TimeUnit.HOURS,
    )
      .setConstraints(
        Constraints.Builder()
          .setRequiredNetworkType(NetworkType.CONNECTED)
          .build()
      )
      .setBackoffCriteria(
        BackoffPolicy.EXPONENTIAL,
        5,
        TimeUnit.MINUTES,
      )
      .addTag(TAG_HOURLY_SYNC_WORK)
      .build()

  /**
   * جدولة إعادة محاولة رفع نسخة جوجل درايف تلقائياً عبر WorkManager
   * بمجرد توفر اتصال الإنترنت (NetworkType.CONNECTED) مع سياسة تأخير تصاعدي.
   */
  fun enqueueDriveRetryWhenConnected(context: Context) {
    runCatching {
      val retryRequest = buildDriveRetryWorkRequest()
      WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        UNIQUE_DRIVE_RETRY_WORK,
        ExistingWorkPolicy.REPLACE,
        retryRequest,
      )
    }
  }

  fun cancelPendingDriveRetry(context: Context) {
    runCatching {
      WorkManager.getInstance(context.applicationContext)
        .cancelUniqueWork(UNIQUE_DRIVE_RETRY_WORK)
    }
  }

  fun triggerImmediateDriveBackupWork(context: Context) {
    runCatching {
      val request = OneTimeWorkRequestBuilder<DailyDriveBackupWorker>()
        .setInputData(workDataOf(DailyDriveBackupWorker.KEY_FORCE_DRIVE_SYNC to true))
        .build()
      WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
        UNIQUE_IMMEDIATE_BACKUP_WORK,
        ExistingWorkPolicy.REPLACE,
        request,
      )
    }
  }

  fun buildDriveRetryWorkRequest(): OneTimeWorkRequest =
    OneTimeWorkRequestBuilder<DailyDriveBackupWorker>()
      .setConstraints(
        Constraints.Builder()
          .setRequiredNetworkType(NetworkType.CONNECTED)
          .build()
      )
      .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
      .setInputData(
        workDataOf(
          DailyDriveBackupWorker.KEY_FORCE_DRIVE_SYNC to true,
          DailyDriveBackupWorker.KEY_IS_RETRY_UPLOAD to true,
        )
      )
      .addTag(TAG_DRIVE_RETRY_WORK)
      .build()

  private fun scheduleWorkManager(
    context: Context,
    enabled: Boolean,
    timeString: String,
  ) {
    runCatching {
      val workManager = WorkManager.getInstance(context.applicationContext)
      if (!enabled) {
        workManager.cancelUniqueWork(UNIQUE_DAILY_BACKUP_WORK)
        return
      }
      val initialDelayMillis = computeInitialDelayMillis(timeString)
      val periodicRequest = PeriodicWorkRequestBuilder<DailyDriveBackupWorker>(
        24,
        TimeUnit.HOURS,
      )
        .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
        .build()

      workManager.enqueueUniquePeriodicWork(
        UNIQUE_DAILY_BACKUP_WORK,
        ExistingPeriodicWorkPolicy.UPDATE,
        periodicRequest,
      )
    }
  }

  private fun scheduleAlarmManager(
    context: Context,
    enabled: Boolean,
    timeString: String,
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, AutoBackupReceiver::class.java)
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      REQUEST_CODE_DAILY_BACKUP,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    if (!enabled) {
      alarmManager.cancel(pendingIntent)
      return
    }

    val triggerAtMillis = computeNextTriggerMillis(timeString)
    alarmManager.setInexactRepeating(
      AlarmManager.RTC_WAKEUP,
      triggerAtMillis,
      AlarmManager.INTERVAL_DAY,
      pendingIntent,
    )
  }

  fun computeNextTriggerMillis(
    timeString: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): Long {
    val (hour, minute) = parseTime(timeString)
    val calendar = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      if (timeInMillis <= nowMillis) {
        add(Calendar.DAY_OF_YEAR, 1)
      }
    }
    return calendar.timeInMillis
  }

  fun computeInitialDelayMillis(
    timeString: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): Long {
    return (computeNextTriggerMillis(timeString, nowMillis) - nowMillis).coerceAtLeast(0L)
  }

  fun parseTime(timeString: String): Pair<Int, Int> {
    val parts = timeString.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 2
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 30
    return hour to minute
  }

  fun formatTime(hour: Int, minute: Int): String {
    return String.format(java.util.Locale.US, "%02d:%02d:00", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
  }
}
