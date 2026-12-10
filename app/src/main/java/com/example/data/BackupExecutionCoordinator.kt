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
import com.example.model.AppSettingsEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class BackupExecutionResult(
  val success: Boolean,
  val localSaved: Boolean = false,
  val localMirroredToCustomFolder: Boolean = false,
  val driveUploaded: Boolean = false,
  val driveOfflineFailed: Boolean = false,
  val driveAuthMissing: Boolean = false,
  val snapshotName: String? = null,
  val folderId: String? = null,
  val folderName: String? = null,
  val message: String = "",
)

/**
 * منسق تنفيذ النسخ الاحتياطي التلقائي اليومي والمزامنة الساعية (محلي + Google Drive مباشر):
 * - يضمن وجود مجلد التطبيق «Modawen Al-Kamel» في Google Drive ويرفع النسخ داخله مباشرة عبر REST API
 * - عند انقطاع الإنترنت أو غياب التفويض، يسجل سبب الخطأ بالتفصيل ويُظهر إشعاراً واضحاً للمستخدم
 * - يجدول إعادة المحاولة التلقائية عبر WorkManager فور عودة الاتصال بالإنترنت
 */
object BackupExecutionCoordinator {

  const val EXTRA_OPEN_DRIVE_SYNC = "extra_open_drive_sync"
  const val EXTRA_TRIGGER_DRIVE_AUTH = "extra_trigger_drive_auth"

  private const val CHANNEL_ID_DRIVE_BACKUP = "modawen_drive_sync"
  private const val CHANNEL_ID_DRIVE_ERROR = "modawen_drive_sync_error"
  private const val NOTIFICATION_ID_DRIVE_BACKUP = 7102
  private const val NOTIFICATION_ID_HOURLY_SYNC = 7104
  private const val NOTIFICATION_ID_DRIVE_ERROR = 7103
  private const val REQUEST_CODE_DRIVE_AUTH_ACTION = 7199
  private val backupMutex = Mutex()

  suspend fun executeScheduledBackup(
    context: Context,
    forceDriveSync: Boolean = false,
  ): Boolean {
    return executeScheduledBackupWithResult(
      context = context,
      forceDriveSync = forceDriveSync,
      isRetryUpload = false,
      isHourlySync = false,
    ).success
  }

  suspend fun executeHourlySyncWithResult(context: Context): BackupExecutionResult {
    return executeScheduledBackupWithResult(
      context = context,
      forceDriveSync = false,
      isRetryUpload = false,
      isHourlySync = true,
    )
  }

  suspend fun executeScheduledBackupWithResult(
    context: Context,
    forceDriveSync: Boolean = false,
    isRetryUpload: Boolean = false,
    isHourlySync: Boolean = false,
  ): BackupExecutionResult {
    return backupMutex.withLock {
      val app = context.applicationContext as? ModawenApplication
        ?: return@withLock BackupExecutionResult(success = false, message = "تعذر الوصول إلى التطبيق")
      val settings = app.settingsRepository.appSettings.first()
      val prefsState = AutoBackupPreferences.getState(context)

      val hasDriveConfig = settings.isDriveSyncEnabled ||
        settings.driveAccountEmail.isNotBlank() ||
        prefsState.isDriveAuthorized ||
        !prefsState.driveFolderUri.isNullOrBlank()

      val runLocal = settings.isAutoLocalBackupEnabled && !isRetryUpload && !isHourlySync
      val runDrive = when {
        isHourlySync -> settings.isDriveSyncEnabled && prefsState.isHourlySyncEnabled
        forceDriveSync || isRetryUpload -> true
        settings.isDriveSyncEnabled -> true
        runLocal && hasDriveConfig -> true
        else -> false
      }

      if (!runLocal && !runDrive) {
        return@withLock BackupExecutionResult(success = true)
      }

      val now = System.currentTimeMillis()
      var updated = settings
      var localMirrored = false
      var driveMirroredToSafFolder = false
      var uploadedFolderId: String? = prefsState.driveAppFolderId
      var uploadedFolderName: String = prefsState.driveAppFolderName
      var latestSnapshotName: String? = null

      if (runLocal) {
        val localEntry = DatabaseBackupManager.createLocalBackup(
          context = context,
          database = app.database,
          prefix = "${DatabaseBackupManager.APP_FILE_PREFIX}_AutoDaily",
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

        val linkedFolderUri = AutoBackupPreferences.getLinkedFolderUri(context)
        val cachedValidToken = DriveAuthTokenManager.getValidCachedToken(
          context = context,
          expectedEmail = settings.driveAccountEmail.takeIf { it.isNotBlank() },
        )
        val hasActiveOAuth = DriveAuthTokenManager.hasPersistentGrant(context) ||
          (prefsState.isDriveAuthorized && !cachedValidToken.isNullOrBlank())

        // في حال ربط مجلد Drive السحابي الدائم (SAF) بدون تفويض OAuth: نحفظ النسخة (.db) مباشرة في المجلد بسلاسة
        if (!hasActiveOAuth && !linkedFolderUri.isNullOrBlank()) {
          driveMirroredToSafFolder = DatabaseBackupManager.mirrorBackupToSafTree(
            context = context,
            sourceFile = snapshot.file,
            treeUriString = linkedFolderUri,
            appSubfolderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
          )
          if (!driveMirroredToSafFolder) {
            val safErrMsg =
              "تعذر حفظ نسخة (.db) داخل مجلد المزامنة المرتبط (SAF). يرجى إعادة ربط المجلد الدائم أو تفويض Google Drive."
            AutoBackupPreferences.markDriveOfflineRetryPending(
              context = context,
              errorMessage = safErrMsg,
              timestamp = now,
              retryWhenConnected = false,
            )
            if (updated != settings) {
              app.settingsRepository.saveAppSettings(updated)
            }
            postDriveErrorNotification(
              context = context,
              title = "مدونة الكامل • تعذر الوصول لمجلد المزامنة (SAF)",
              reason = safErrMsg,
            )
            return@withLock BackupExecutionResult(
              success = false,
              localSaved = runLocal,
              localMirroredToCustomFolder = localMirrored,
              driveUploaded = false,
              snapshotName = snapshot.name,
              message = safErrMsg,
            )
          }
          uploadedFolderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME
        } else {
          if (!NetworkConnectivityHelper.isInternetConnected(context)) {
            if (!linkedFolderUri.isNullOrBlank()) {
              driveMirroredToSafFolder = DatabaseBackupManager.mirrorBackupToSafTree(
                context = context,
                sourceFile = snapshot.file,
                treeUriString = linkedFolderUri,
                appSubfolderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
              )
            }
            val errorMsg = if (isHourlySync) {
              "فشلت المزامنة الساعية لنسخة (${snapshot.name}): لا يوجد اتصال بالإنترنت حالياً. ستُعاد المحاولة تلقائياً فور عودة الاتصال."
            } else {
              AutoBackupPreferences.DEFAULT_OFFLINE_DRIVE_ERROR
            }
            AutoBackupPreferences.markDriveOfflineRetryPending(
              context = context,
              errorMessage = errorMsg,
              timestamp = now,
              retryWhenConnected = true,
            )
            AutoBackupScheduler.enqueueDriveRetryWhenConnected(context)
            if (updated != settings) {
              app.settingsRepository.saveAppSettings(updated)
            }
            postDriveErrorNotification(
              context = context,
              title = if (isHourlySync) {
                "مدونة الكامل • فشلت المزامنة الساعية (لا يوجد إنترنت)"
              } else {
                "مدونة الكامل • تعذر الرفع لجوجل درايف"
              },
              reason = errorMsg,
            )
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

          val uploadOutcome = performDirectDriveUpload(
            context = context,
            settings = settings,
            snapshot = snapshot,
          )

          if (uploadOutcome is DirectUploadOutcome.Failure) {
            // محاولة الحفظ عبر مجلد Drive السحابي الدائم (SAF) كبديل سلس عند تعذر OAuth
            if (!linkedFolderUri.isNullOrBlank()) {
              driveMirroredToSafFolder = DatabaseBackupManager.mirrorBackupToSafTree(
                context = context,
                sourceFile = snapshot.file,
                treeUriString = linkedFolderUri,
                appSubfolderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
              )
            }

            if (!driveMirroredToSafFolder) {
              if (uploadOutcome.isAuthError) {
                AutoBackupPreferences.markDriveAuthRequired(
                  context = context,
                  errorMessage = uploadOutcome.reasonAr,
                  timestamp = now,
                )
                AutoBackupScheduler.cancelPendingDriveRetry(context)
              } else {
                AutoBackupPreferences.markDriveOfflineRetryPending(
                  context = context,
                  errorMessage = uploadOutcome.reasonAr,
                  timestamp = now,
                  retryWhenConnected = uploadOutcome.isNetworkError,
                )
                if (uploadOutcome.isNetworkError) {
                  AutoBackupScheduler.enqueueDriveRetryWhenConnected(context)
                }
              }
              if (updated != settings) {
                app.settingsRepository.saveAppSettings(updated)
              }
              val shouldNotifyBackgroundAuth = !uploadOutcome.isAuthError ||
                (!AutoBackupPreferences.hasLinkedFolderUri(context) &&
                  !AutoBackupPreferences.isAuthNotificationPosted(context))
              if (shouldNotifyBackgroundAuth) {
                postDriveErrorNotification(
                  context = context,
                  title = when {
                    uploadOutcome.isOAuthConfigError -> "مدونة الكامل • اربط مجلد Drive الدائم (SAF)"
                    uploadOutcome.isAuthError -> "مدونة الكامل • يتطلب تفويض Google Drive"
                    isHourlySync -> "مدونة الكامل • فشلت المزامنة الساعية مع Google Drive"
                    else -> "مدونة الكامل • فشل رفع النسخة إلى Google Drive"
                  },
                  reason = uploadOutcome.reasonAr,
                  isAuthRequired = uploadOutcome.isAuthError,
                  openDriveOnly = uploadOutcome.isOAuthConfigError,
                )
              }
              return@withLock BackupExecutionResult(
                success = false,
                localSaved = runLocal,
                localMirroredToCustomFolder = localMirrored,
                driveUploaded = false,
                driveOfflineFailed = uploadOutcome.isNetworkError,
                driveAuthMissing = uploadOutcome.isAuthError,
                snapshotName = snapshot.name,
                message = uploadOutcome.reasonAr,
              )
            } else {
              uploadedFolderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME
            }
          } else if (uploadOutcome is DirectUploadOutcome.Success) {
            uploadedFolderId = uploadOutcome.folderId
            uploadedFolderName = uploadOutcome.folderName

            if (!linkedFolderUri.isNullOrBlank()) {
              driveMirroredToSafFolder = DatabaseBackupManager.mirrorBackupToSafTree(
                context = context,
                sourceFile = snapshot.file,
                treeUriString = linkedFolderUri,
                appSubfolderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
              )
            }
          }
        }

        AutoBackupPreferences.clearDriveOfflineError(context)
        AutoBackupScheduler.cancelPendingDriveRetry(context)
        clearErrorNotification(context)
        updated = updated.copy(lastDriveSyncAt = now)

        val successDetails = when {
          isHourlySync && uploadedFolderId != null ->
            "نجحت المزامنة الساعية: تم رفع وتحديث (${snapshot.name}) داخل مجلد «$uploadedFolderName» على Google Drive."
          isHourlySync ->
            "نجحت المزامنة الساعية وتم حفظ (${snapshot.name}) داخل مجلد «$uploadedFolderName» المرتبط (SAF)."
          isRetryUpload && uploadedFolderId != null ->
            "تم استئناف الاتصال ورفع (${snapshot.name}) مباشرة إلى مجلد «$uploadedFolderName» على Google Drive."
          uploadedFolderId != null ->
            "تم رفع النسخة (${snapshot.name}) مباشرة إلى Google Drive داخل مجلد «$uploadedFolderName» بنجاح."
          else ->
            "تم حفظ ومزامنة (${snapshot.name}) بصيغة (.db) داخل مجلد «$uploadedFolderName» الدائم (SAF) بنجاح."
        }
        AutoBackupPreferences.recordSyncOutcome(
          context = context,
          isSuccess = true,
          message = successDetails,
          isHourly = isHourlySync,
          timestamp = now,
        )
      }

      if (updated != settings) {
        app.settingsRepository.saveAppSettings(updated)
        AppSecurityManager.playNotificationSoundIfEnabled(context, settings.enableNotificationSound)
      }

      if (runDrive && latestSnapshotName != null && (settings.notifyOnDriveSync || isRetryUpload || isHourlySync)) {
        postBackupSuccessNotification(
          context = context,
          snapshotName = latestSnapshotName,
          folderName = uploadedFolderName,
          uploadedToDriveCloud = uploadedFolderId != null,
          mirroredToCloudFolder = driveMirroredToSafFolder,
          isRetryCompletion = isRetryUpload,
          isHourlySync = isHourlySync,
        )
      }

      val finalMessage = when {
        isHourlySync && uploadedFolderId != null ->
          "نجحت المزامنة الساعية مع Google Drive داخل مجلد «$uploadedFolderName» (${latestSnapshotName ?: ""})"
        isHourlySync ->
          "نجحت المزامنة الساعية وحُفظت (${latestSnapshotName ?: ""}) في مجلد «$uploadedFolderName» المرتبط (SAF)"
        isRetryUpload -> "تم استئناف الاتصال ورفع النسخة إلى Google Drive بنجاح"
        runDrive && uploadedFolderId != null ->
          "تم حفظ ورفع النسخة الاحتياطية مباشرة إلى Google Drive داخل مجلد «$uploadedFolderName» (${latestSnapshotName ?: ""})"
        runDrive -> "تم حفظ ومزامنة النسخة (.db) في مجلد «$uploadedFolderName» الدائم (SAF) (${latestSnapshotName ?: ""})"
        else -> "تم تنفيذ النسخ الاحتياطي اليومي المحلي بنجاح"
      }

      BackupExecutionResult(
        success = true,
        localSaved = runLocal,
        localMirroredToCustomFolder = localMirrored,
        driveUploaded = runDrive,
        driveOfflineFailed = false,
        snapshotName = latestSnapshotName,
        folderId = uploadedFolderId,
        folderName = uploadedFolderName,
        message = finalMessage,
      )
    }
  }

  private sealed interface DirectUploadOutcome {
    data class Success(val folderId: String, val folderName: String) : DirectUploadOutcome
    data class Failure(
      val reasonAr: String,
      val isAuthError: Boolean = false,
      val isNetworkError: Boolean = false,
      val isOAuthConfigError: Boolean = false,
    ) : DirectUploadOutcome
  }

  private suspend fun performDirectDriveUpload(
    context: Context,
    settings: AppSettingsEntity,
    snapshot: BackupFileEntry,
  ): DirectUploadOutcome {
    val accountEmail = settings.driveAccountEmail.takeIf { it.isNotBlank() }
    val cachedFolderId = AutoBackupPreferences.getDriveAppFolderId(context)

    val (authOutcome, opOutcome) = GoogleDriveRestClient.executeWithAutoRefresh(
      context = context,
      accountEmail = accountEmail,
    ) { accessToken ->
      val folderResult = GoogleDriveRestClient.ensureAppFolderExists(
        accessToken = accessToken,
        folderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
        cachedFolderId = cachedFolderId,
      )
      val folderInfo = when (folderResult) {
        is DriveOperationResult.Success -> {
          AutoBackupPreferences.saveDriveAppFolder(
            context = context,
            folderId = folderResult.data.id,
            folderName = folderResult.data.name,
          )
          folderResult.data
        }
        is DriveOperationResult.Failure -> return@executeWithAutoRefresh folderResult
      }

      GoogleDriveRestClient.uploadBackupFile(
        accessToken = accessToken,
        folderId = folderInfo.id,
        folderName = folderInfo.name,
        sourceFile = snapshot.file,
      )
    }

    if (authOutcome !is DriveAuthResult.Authorized) {
      return when (authOutcome) {
        is DriveAuthResult.NeedsUserConsent -> {
          AutoBackupPreferences.setDriveAuthorized(context, false)
          DirectUploadOutcome.Failure(
            reasonAr = AutoBackupPreferences.DEFAULT_AUTH_REQUIRED_DRIVE_ERROR,
            isAuthError = true,
          )
        }
        is DriveAuthResult.Failed -> {
          if (!authOutcome.isRecoverableOffline) {
            AutoBackupPreferences.setDriveAuthorized(context, false)
          }
          DirectUploadOutcome.Failure(
            reasonAr = authOutcome.reasonAr,
            isAuthError = !authOutcome.isRecoverableOffline,
            isNetworkError = authOutcome.isRecoverableOffline,
            isOAuthConfigError = authOutcome.isOAuthConfigError,
          )
        }
        is DriveAuthResult.Authorized -> DirectUploadOutcome.Failure("خطأ غير متوقع في التفويض")
      }
    }

    return when (opOutcome) {
      is DriveOperationResult.Success -> DirectUploadOutcome.Success(
        folderId = opOutcome.data.folderId,
        folderName = opOutcome.data.folderName,
      )
      is DriveOperationResult.Failure -> {
        if (opOutcome.isAuthError) {
          AutoBackupPreferences.setDriveAuthorized(context, false)
        }
        DirectUploadOutcome.Failure(
          reasonAr = opOutcome.reasonAr,
          isAuthError = opOutcome.isAuthError,
          isNetworkError = opOutcome.isNetworkError,
        )
      }
      null -> DirectUploadOutcome.Failure("تعذر تنفيذ الرفع إلى Google Drive")
    }
  }

  fun postDriveOfflineErrorNotification(
    context: Context,
    snapshotName: String,
  ) {
    val contentText =
      "فشل رفع النسخة ($snapshotName) إلى جوجل درايف لعدم توفر الإنترنت. سيتم إعادة المحاولة تلقائياً فور عودة الاتصال."
    postDriveErrorNotification(
      context = context,
      title = "مدونة الكامل • تعذر الرفع لجوجل درايف",
      reason = contentText,
    )
  }

  fun postDriveErrorNotification(
    context: Context,
    title: String,
    reason: String,
    isAuthRequired: Boolean = false,
    openDriveOnly: Boolean = false,
  ) {
    if (!hasNotificationPermission(context)) return
    if (isAuthRequired && AutoBackupPreferences.isAuthNotificationPosted(context)) {
      return
    }
    ensureErrorNotificationChannel(context)
    val shouldTriggerAuthOnTap = isAuthRequired && !openDriveOnly
    val pendingIntent = createMainActivityPendingIntent(
      context = context,
      requestCode = if (shouldTriggerAuthOnTap) REQUEST_CODE_DRIVE_AUTH_ACTION else NOTIFICATION_ID_DRIVE_ERROR,
      openDriveSync = true,
      triggerDriveAuth = shouldTriggerAuthOnTap,
    )

    val builder = NotificationCompat.Builder(context, CHANNEL_ID_DRIVE_ERROR)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(reason)
      .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(pendingIntent)
      .setAutoCancel(true)

    if (isAuthRequired) {
      builder.addAction(
        0,
        if (openDriveOnly) "فتح إعدادات جوجل درايف" else "تفويض Google Drive الآن",
        pendingIntent,
      )
    }

    runCatching {
      NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_DRIVE_ERROR, builder.build())
      if (isAuthRequired) {
        AutoBackupPreferences.setAuthNotificationPosted(context, true)
      }
    }
  }

  fun postDriveSuccessNotification(
    context: Context,
    title: String,
    message: String,
    isHourlySync: Boolean = false,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureSuccessNotificationChannel(context)
    val notifId = if (isHourlySync) NOTIFICATION_ID_HOURLY_SYNC else NOTIFICATION_ID_DRIVE_BACKUP
    val pendingIntent = createMainActivityPendingIntent(context, notifId)

    val notification = NotificationCompat.Builder(context, CHANNEL_ID_DRIVE_BACKUP)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(message)
      .setStyle(NotificationCompat.BigTextStyle().bigText(message))
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setContentIntent(pendingIntent)
      .setAutoCancel(true)
      .build()

    runCatching {
      NotificationManagerCompat.from(context).notify(notifId, notification)
    }
  }

  private fun postBackupSuccessNotification(
    context: Context,
    snapshotName: String,
    folderName: String,
    uploadedToDriveCloud: Boolean,
    mirroredToCloudFolder: Boolean,
    isRetryCompletion: Boolean,
    isHourlySync: Boolean,
  ) {
    val title = when {
      isHourlySync -> "مدونة الكامل • نجحت المزامنة الساعية"
      isRetryCompletion -> "مدونة الكامل • اكتمل الرفع لجوجل درايف"
      else -> "مدونة الكامل • تم الرفع إلى Google Drive"
    }

    val contentText = when {
      isHourlySync && uploadedToDriveCloud ->
        "تمت المزامنة الساعية ورفع النسخة ($snapshotName) بنجاح إلى Google Drive داخل مجلد «$folderName»."
      isHourlySync ->
        "تمت المزامنة الساعية وحفظ النسخة ($snapshotName) في مجلد المزامنة بنجاح."
      isRetryCompletion && uploadedToDriveCloud ->
        "عاد الإنترنت وتم رفع النسخة ($snapshotName) بنجاح إلى Google Drive داخل مجلد «$folderName»."
      uploadedToDriveCloud ->
        "تم رفع النسخة الاحتياطية اليومية ($snapshotName) مباشرة إلى Google Drive داخل مجلد «$folderName» بنجاح."
      mirroredToCloudFolder ->
        "تم حفظ ومزامنة النسخة التلقائية ($snapshotName) في المجلد المرتبط بنجاح."
      else ->
        "تم إنشاء النسخة اليومية التلقائية ($snapshotName) وحفظها بأمان."
    }

    postDriveSuccessNotification(
      context = context,
      title = title,
      message = contentText,
      isHourlySync = isHourlySync,
    )
  }

  fun clearErrorNotification(context: Context) {
    AutoBackupPreferences.setAuthNotificationPosted(context, false)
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

  private fun createMainActivityPendingIntent(
    context: Context,
    requestCode: Int,
    openDriveSync: Boolean = false,
    triggerDriveAuth: Boolean = false,
  ): PendingIntent {
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or
        Intent.FLAG_ACTIVITY_CLEAR_TOP or
        Intent.FLAG_ACTIVITY_SINGLE_TOP
      if (openDriveSync) {
        putExtra(EXTRA_OPEN_DRIVE_SYNC, true)
      }
      if (triggerDriveAuth) {
        putExtra(EXTRA_TRIGGER_DRIVE_AUTH, true)
      }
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
      description = "إشعارات تأكيد رفع النسخ اليومية والمزامنة الساعية إلى Google Drive"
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
      "تنبيهات فشل المزامنة والأخطاء السحابية",
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = "تنبيهات سبب فشل مزامنة Google Drive (انقطاع الإنترنت أو الصلاحيات)"
    }
    manager.createNotificationChannel(channel)
  }
}
