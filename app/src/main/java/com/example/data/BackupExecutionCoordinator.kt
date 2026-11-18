package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.ModawenApplication
import com.example.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * منسق تنفيذ النسخ الاحتياطي التلقائي اليومي (محلي + جوجل درايف)
 * مشترك بين WorkManager و AlarmManager و الاستدعاء عند تشغيل التطبيق.
 */
object BackupExecutionCoordinator {

  private const val CHANNEL_ID_DRIVE_BACKUP = "modawen_drive_sync"
  private const val NOTIFICATION_ID_DRIVE_BACKUP = 7102
  private val backupMutex = Mutex()

  suspend fun executeScheduledBackup(
    context: Context,
    forceDriveSync: Boolean = false,
  ): Boolean {
    return backupMutex.withLock {
      val app = context.applicationContext as? ModawenApplication ?: return@withLock false
      val settings = app.settingsRepository.appSettings.first()
      val runLocal = settings.isAutoLocalBackupEnabled
      val runDrive = settings.isDriveSyncEnabled || forceDriveSync

      if (!runLocal && !runDrive) return@withLock true

      val now = System.currentTimeMillis()
      var updated = settings
      var driveMirroredToFolder = false
      var latestSnapshotName: String? = null

      if (runLocal) {
        DatabaseBackupManager.createLocalBackup(
          context = context,
          database = app.database,
          prefix = "auto_daily",
        )
        updated = updated.copy(lastAutoLocalBackupAt = now)
      }

      if (runDrive) {
        val snapshot = DatabaseBackupManager.createDriveSyncSnapshot(
          context = context,
          database = app.database,
          frequency = settings.driveSyncFrequency,
        )
        latestSnapshotName = snapshot.name
        val linkedFolderUri = AutoBackupPreferences.getLinkedFolderUri(context)
        if (!linkedFolderUri.isNullOrBlank()) {
          driveMirroredToFolder = DatabaseBackupManager.mirrorBackupToSafTree(
            context = context,
            sourceFile = snapshot.file,
            treeUriString = linkedFolderUri,
          )
        }
        updated = updated.copy(lastDriveSyncAt = now)
      }

      if (updated != settings) {
        app.settingsRepository.saveAppSettings(updated)
        AppSecurityManager.playNotificationSoundIfEnabled(context, settings.enableNotificationSound)
      }

      if (runDrive && settings.notifyOnDriveSync && latestSnapshotName != null) {
        postBackupNotification(
          context = context,
          snapshotName = latestSnapshotName,
          mirroredToCloudFolder = driveMirroredToFolder,
        )
      }
      true
    }
  }

  private fun postBackupNotification(
    context: Context,
    snapshotName: String,
    mirroredToCloudFolder: Boolean,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    ensureNotificationChannel(context)
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      NOTIFICATION_ID_DRIVE_BACKUP,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val contentText = if (mirroredToCloudFolder) {
      "تم حفظ ومزامنة النسخة التلقائية ($snapshotName) في المجلد المرتبط بنجاح"
    } else {
      "تم إنشاء النسخة اليومية التلقائية ($snapshotName) وحفظها بأمان"
    }

    val notification = NotificationCompat.Builder(context, CHANNEL_ID_DRIVE_BACKUP)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("مدونة الكامل • النسخ الاحتياطي التلقائي")
      .setContentText(contentText)
      .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setContentIntent(pendingIntent)
      .setAutoCancel(true)
      .build()

    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DRIVE_BACKUP, notification)
    }
  }

  private fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    if (manager.getNotificationChannel(CHANNEL_ID_DRIVE_BACKUP) != null) return
    val channel = NotificationChannel(
      CHANNEL_ID_DRIVE_BACKUP,
      "النسخ الاحتياطي التلقائي ومزامنة جوجل درايف",
      NotificationManager.IMPORTANCE_DEFAULT,
    ).apply {
      description = "إشعارات إتمام النسخ الاحتياطي اليومي لقاعدة بيانات مدونة الكامل"
    }
    manager.createNotificationChannel(channel)
  }
}
