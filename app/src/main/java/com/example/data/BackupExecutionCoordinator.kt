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

data class BackupExecutionResult(
  val success: Boolean,
  val localSaved: Boolean = false,
  val localMirroredToCustomFolder: Boolean = false,
  val driveUploaded: Boolean = false,
  val driveOfflineFailed: Boolean = false,
  val snapshotName: String? = null,
  val message: String = "",
)

/**
 * منسق تنفيذ النسخ الاحتياطي التلقائي اليومي (محلي + جوجل درايف):
 * - يحفظ النسخة المحلية أولاً (وفي المجلد المخصص على ذاكرة الهاتف إن تم تحديده)
 * - يتحقق من توفر الإنترنت قبل مزامنة جوجل درايف، وعند الانقطاع يُظهر إشعاراً واضحاً
 *   ويُجدول إعادة المحاولة التلقائية عبر WorkManager فور عودة الاتصال.
 */
object BackupExecutionCoordinator {

  private const val CHANNEL_ID_DRIVE_BACKUP = "modawen_drive_sync"
  private const val CHANNEL_ID_DRIVE_ERROR = "modawen_drive_sync_error"
  private const val NOTIFICATION_ID_DRIVE_BACKUP = 7102
  private const val NOTIFICATION_ID_DRIVE_ERROR = 7103
  private val backupMutex = Mutex()

  suspend fun executeScheduledBackup(
    context: Context,
    forceDriveSync: Boolean = false,
  ): Boolean {
    return executeScheduledBackupWithResult(
      context = context,
      forceDriveSync = forceDriveSync,
      isRetryUpload = false,
    ).success
  }

  suspend fun executeScheduledBackupWithResult(
    context: Context,
    forceDriveSync: Boolean = false,
    isRetryUpload: Boolean = false,
  ): BackupExecutionResult {
    return backupMutex.withLock {
      val app = context.applicationContext as? ModawenApplication
        ?: return@withLock BackupExecutionResult(success = false, message = "تعذر الوصول إلى التطبيق")
      val settings = app.settingsRepository.appSettings.first()
      val runLocal = settings.isAutoLocalBackupEnabled && !isRetryUpload
      val runDrive = settings.isDriveSyncEnabled || forceDriveSync

      if (!runLocal && !runDrive) {
        return@withLock BackupExecutionResult(success = true)
      }

      val now = System.currentTimeMillis()
      var updated = settings
      var localMirrored = false
      var driveMirroredToFolder = false
      var latestSnapshotName: String? = null

      if (runLocal) {
        val localEntry = DatabaseBackupManager.createLocalBackup(
          context = context,
          database = app.database,
          prefix = "auto_daily",
        )
        val customLocalUri = AutoBackupPreferences.getLocalBackupFolderUri(context)
        if (!customLocalUri.isNullOrBlank()) {
          localMirrored = DatabaseBackupManager.mirrorBackupToSafTree(
            context = context,
            sourceFile = localEntry.file,
            treeUriString = customLocalUri,
          )
        }
        updated = updated.copy(lastAutoLocalBackupAt = now)
      }

      if (runDrive) {
        val snapshot = DatabaseBackupManager.createDriveSyncSnapshot(
          context = context,
          database = app.database,
          frequency = settings.driveSyncFrequency,
        )
        latestSnapshotName = snapshot.name

        if (!NetworkConnectivityHelper.isInternetConnected(context)) {
          val errorMsg = AutoBackupPreferences.DEFAULT_OFFLINE_DRIVE_ERROR
          AutoBackupPreferences.markDriveOfflineRetryPending(
            context = context,
            errorMessage = errorMsg,
            timestamp = now,
          )
          AutoBackupScheduler.enqueueDriveRetryWhenConnected(context)
          if (updated != settings) {
            app.settingsRepository.saveAppSettings(updated)
          }
          postDriveOfflineErrorNotification(context = context, snapshotName = snapshot.name)
          return@withLock BackupExecutionResult(
            success = false,
            localSaved = runLocal,
            localMirroredToCustomFolder = localMirrored,
            driveUploaded = false,
            driveOfflineFailed = true,
            snapshotName = snapshot.name,
            message = errorMsg,
          )
        }

        val linkedFolderUri = AutoBackupPreferences.getLinkedFolderUri(context)
        if (!linkedFolderUri.isNullOrBlank()) {
          driveMirroredToFolder = DatabaseBackupManager.mirrorBackupToSafTree(
            context = context,
            sourceFile = snapshot.file,
            treeUriString = linkedFolderUri,
          )
          if (!driveMirroredToFolder) {
            val folderErr =
              "تعذر إكمال رفع النسخة إلى مجلد المزامنة السحابي. ستتم إعادة المحاولة تلقائياً عبر WorkManager."
            AutoBackupPreferences.markDriveOfflineRetryPending(
              context = context,
              errorMessage = folderErr,
              timestamp = now,
            )
            AutoBackupScheduler.enqueueDriveRetryWhenConnected(context)
            if (updated != settings) {
              app.settingsRepository.saveAppSettings(updated)
            }
            postDriveOfflineErrorNotification(context = context, snapshotName = snapshot.name)
            return@withLock BackupExecutionResult(
              success = false,
              localSaved = runLocal,
              localMirroredToCustomFolder = localMirrored,
              driveUploaded = false,
              driveOfflineFailed = true,
              snapshotName = snapshot.name,
              message = folderErr,
            )
          }
        }

        AutoBackupPreferences.clearDriveOfflineError(context)
        AutoBackupScheduler.cancelPendingDriveRetry(context)
        clearErrorNotification(context)
        updated = updated.copy(lastDriveSyncAt = now)
      }

      if (updated != settings) {
        app.settingsRepository.saveAppSettings(updated)
        AppSecurityManager.playNotificationSoundIfEnabled(context, settings.enableNotificationSound)
      }

      if (runDrive && latestSnapshotName != null && (settings.notifyOnDriveSync || isRetryUpload)) {
        postBackupSuccessNotification(
          context = context,
          snapshotName = latestSnapshotName,
          mirroredToCloudFolder = driveMirroredToFolder,
          isRetryCompletion = isRetryUpload,
        )
      }

      BackupExecutionResult(
        success = true,
        localSaved = runLocal,
        localMirroredToCustomFolder = localMirrored,
        driveUploaded = runDrive,
        driveOfflineFailed = false,
        snapshotName = latestSnapshotName,
        message = if (isRetryUpload) {
          "تم استئناف ورفع النسخة الاحتياطية إلى جوجل درايف بنجاح بعد عودة الإنترنت"
        } else {
          "تم تنفيذ النسخ الاحتياطي والمزامنة بنجاح"
        },
      )
    }
  }

  fun postDriveOfflineErrorNotification(
    context: Context,
    snapshotName: String,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureErrorNotificationChannel(context)
    val pendingIntent = createMainActivityPendingIntent(context, NOTIFICATION_ID_DRIVE_ERROR)
    val contentText =
      "فشل رفع النسخة ($snapshotName) إلى جوجل درايف لعدم توفر الإنترنت. سيتم إعادة المحاولة تلقائياً فور عودة الاتصال."

    val notification = NotificationCompat.Builder(context, CHANNEL_ID_DRIVE_ERROR)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("مدونة الكامل • تعذر الرفع لجوجل درايف")
      .setContentText(contentText)
      .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(pendingIntent)
      .setAutoCancel(true)
      .build()

    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DRIVE_ERROR, notification)
    }
  }

  private fun postBackupSuccessNotification(
    context: Context,
    snapshotName: String,
    mirroredToCloudFolder: Boolean,
    isRetryCompletion: Boolean,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureSuccessNotificationChannel(context)
    val pendingIntent = createMainActivityPendingIntent(context, NOTIFICATION_ID_DRIVE_BACKUP)

    val contentText = when {
      isRetryCompletion && mirroredToCloudFolder ->
        "تم استئناف الاتصال ورفع النسخة ($snapshotName) ومزامنتها في المجلد المرتبط بنجاح"
      isRetryCompletion ->
        "تمت إعادة المحاولة وتجهيز نسخة جوجل درايف ($snapshotName) بنجاح بعد عودة الإنترنت"
      mirroredToCloudFolder ->
        "تم حفظ ومزامنة النسخة التلقائية ($snapshotName) في المجلد المرتبط بنجاح"
      else ->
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

  private fun clearErrorNotification(context: Context) {
    runCatching {
      NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_DRIVE_ERROR)
    }
  }

  private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun createMainActivityPendingIntent(context: Context, requestCode: Int): PendingIntent {
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
      context,
      requestCode,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureSuccessNotificationChannel(context: Context) {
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

  private fun ensureErrorNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      ?: return
    if (manager.getNotificationChannel(CHANNEL_ID_DRIVE_ERROR) != null) return
    val channel = NotificationChannel(
      CHANNEL_ID_DRIVE_ERROR,
      "تنبيهات فشل المزامنة وانقطاع الإنترنت",
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = "تنبيهات فشل رفع النسخة الاحتياطية إلى جوجل درايف عند انقطاع الإنترنت"
    }
    manager.createNotificationChannel(channel)
  }
}
