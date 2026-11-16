package com.example.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * منظم الجدولة اليومية للحفظ التلقائي لقاعدة البيانات ومزامنتها في الوقت المحدد (مثل 02:30:00).
 */
object AutoBackupScheduler {

  private const val REQUEST_CODE_DAILY_BACKUP = 5023

  fun scheduleOrCancel(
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

    val (hour, minute) = parseTime(timeString)
    val calendar = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      if (timeInMillis <= System.currentTimeMillis()) {
        add(Calendar.DAY_OF_YEAR, 1)
      }
    }

    alarmManager.setInexactRepeating(
      AlarmManager.RTC_WAKEUP,
      calendar.timeInMillis,
      AlarmManager.INTERVAL_DAY,
      pendingIntent,
    )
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
