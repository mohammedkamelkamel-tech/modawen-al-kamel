package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DriveErrorCategory {
  NONE,
  NETWORK_OFFLINE,
  AUTH_REQUIRED,
  OTHER,
}

data class BackupPreferencesState(
  val localFolderUri: String? = null,
  val localFolderLabel: String? = null,
  val driveFolderUri: String? = null,
  val driveFolderLabel: String? = null,
  val isDriveRetryPending: Boolean = false,
  val lastDriveErrorMessage: String? = null,
  val lastDriveErrorAt: Long? = null,
  val driveErrorCategory: DriveErrorCategory = DriveErrorCategory.NONE,
  val driveAppFolderId: String? = null,
  val driveAppFolderName: String = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
  val isDriveAuthorized: Boolean = false,
  val driveAuthorizedEmail: String? = null,
  val isHourlySyncEnabled: Boolean = true,
  val lastHourlySyncAt: Long? = null,
  val lastSyncStatusMessage: String? = null,
  val lastSyncIsSuccess: Boolean? = null,
  val lastSyncStatusAt: Long? = null,
)

/**
 * إدارة تفضيلات النسخ الاحتياطي خارج قاعدة البيانات:
 * - مسار المجلد المحلي المخصص على ذاكرة الهاتف (SAF DocumentTree)
 * - مسار مجلد المزامنة السحابية / جوجل درايف (SAF أو معرف مجلد Google Drive REST API)
 * - حالة تفويض Google Drive والمجلد الرئيسي للتطبيق «Modawen Al-Kamel»
 * - إعدادات المزامنة التلقائية كل ساعة وحالة آخر عملية مزامنة
 */
object AutoBackupPreferences {

  private const val PREFS_NAME = "modawen_backup_prefs"
  private const val KEY_DRIVE_TREE_URI = "drive_sync_tree_uri"
  private const val KEY_DRIVE_TREE_LABEL = "drive_sync_tree_label"
  private const val KEY_LOCAL_TREE_URI = "local_backup_tree_uri"
  private const val KEY_LOCAL_TREE_LABEL = "local_backup_tree_label"
  private const val KEY_DRIVE_RETRY_PENDING = "drive_retry_pending"
  private const val KEY_DRIVE_LAST_ERROR = "drive_last_error"
  private const val KEY_DRIVE_LAST_ERROR_AT = "drive_last_error_at"
  private const val KEY_DRIVE_ERROR_CATEGORY = "drive_error_category"
  private const val KEY_DRIVE_APP_FOLDER_ID = "drive_app_folder_id"
  private const val KEY_DRIVE_APP_FOLDER_NAME = "drive_app_folder_name"
  private const val KEY_DRIVE_AUTHORIZED = "drive_oauth_authorized"
  private const val KEY_DRIVE_AUTH_NOTIFIED = "drive_auth_notification_posted"
  private const val KEY_HOURLY_SYNC_ENABLED = "hourly_drive_sync_enabled"
  private const val KEY_LAST_HOURLY_SYNC_AT = "last_hourly_drive_sync_at"
  private const val KEY_LAST_SYNC_STATUS_MSG = "last_drive_sync_status_msg"
  private const val KEY_LAST_SYNC_STATUS_OK = "last_drive_sync_status_ok"
  private const val KEY_LAST_SYNC_STATUS_AT = "last_drive_sync_status_at"

  private val _stateFlow = MutableStateFlow(BackupPreferencesState())

  fun stateFlow(context: Context): StateFlow<BackupPreferencesState> {
    refreshState(context)
    return _stateFlow.asStateFlow()
  }

  fun getState(context: Context): BackupPreferencesState {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val localUri = prefs.getString(KEY_LOCAL_TREE_URI, null)?.takeIf { it.isNotBlank() }
    val driveUri = prefs.getString(KEY_DRIVE_TREE_URI, null)?.takeIf { it.isNotBlank() }
    val errorAt = prefs.getLong(KEY_DRIVE_LAST_ERROR_AT, 0L).takeIf { it > 0L }
    val hourlyAt = prefs.getLong(KEY_LAST_HOURLY_SYNC_AT, 0L).takeIf { it > 0L }
    val syncStatusAt = prefs.getLong(KEY_LAST_SYNC_STATUS_AT, 0L).takeIf { it > 0L }
    val hasSyncStatus = prefs.contains(KEY_LAST_SYNC_STATUS_OK)
    val rawErrMsg = prefs.getString(KEY_DRIVE_LAST_ERROR, null)?.takeIf { it.isNotBlank() }
    val retryPending = prefs.getBoolean(KEY_DRIVE_RETRY_PENDING, false)
    val savedCategory = prefs.getString(KEY_DRIVE_ERROR_CATEGORY, null)
      ?.let { raw -> runCatching { DriveErrorCategory.valueOf(raw) }.getOrNull() }
    val effectiveCategory = when {
      savedCategory != null && savedCategory != DriveErrorCategory.NONE -> savedCategory
      retryPending -> DriveErrorCategory.NETWORK_OFFLINE
      rawErrMsg != null -> DriveErrorCategory.OTHER
      else -> DriveErrorCategory.NONE
    }
    val authorizedFlag = prefs.getBoolean(KEY_DRIVE_AUTHORIZED, false) ||
      (DriveAuthTokenManager.hasPersistentGrant(context) && effectiveCategory != DriveErrorCategory.AUTH_REQUIRED)

    val localLabel = localUri?.let {
      prefs.getString(KEY_LOCAL_TREE_LABEL, null)?.takeIf { lbl -> lbl.isNotBlank() && !isRawEncodedDriveDocId(lbl) }
        ?: formatTreeFolderLabel(it)
    }
    val driveLabel = driveUri?.let {
      prefs.getString(KEY_DRIVE_TREE_LABEL, null)?.takeIf { lbl -> lbl.isNotBlank() && !isRawEncodedDriveDocId(lbl) }
        ?: formatTreeFolderLabel(it)
    }

    return BackupPreferencesState(
      localFolderUri = localUri,
      localFolderLabel = localLabel,
      driveFolderUri = driveUri,
      driveFolderLabel = driveLabel,
      isDriveRetryPending = retryPending,
      lastDriveErrorMessage = rawErrMsg,
      lastDriveErrorAt = errorAt,
      driveErrorCategory = effectiveCategory,
      driveAppFolderId = prefs.getString(KEY_DRIVE_APP_FOLDER_ID, null)?.takeIf { it.isNotBlank() },
      driveAppFolderName = prefs.getString(
        KEY_DRIVE_APP_FOLDER_NAME,
        GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
      )?.takeIf { it.isNotBlank() } ?: GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
      isDriveAuthorized = authorizedFlag,
      driveAuthorizedEmail = DriveAuthTokenManager.getAuthorizedEmail(context),
      isHourlySyncEnabled = prefs.getBoolean(KEY_HOURLY_SYNC_ENABLED, true),
      lastHourlySyncAt = hourlyAt,
      lastSyncStatusMessage = prefs.getString(KEY_LAST_SYNC_STATUS_MSG, null)?.takeIf { it.isNotBlank() },
      lastSyncIsSuccess = if (hasSyncStatus) prefs.getBoolean(KEY_LAST_SYNC_STATUS_OK, false) else null,
      lastSyncStatusAt = syncStatusAt,
    )
  }

  fun refreshState(context: Context) {
    _stateFlow.value = getState(context)
  }

  fun saveLocalBackupFolderUri(context: Context, uri: Uri) {
    takePersistableReadWritePermission(context, uri)
    val resolvedLabel = resolveReadableTreeLabel(context, uri)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_LOCAL_TREE_URI, uri.toString())
      putString(KEY_LOCAL_TREE_LABEL, resolvedLabel)
    }
    refreshState(context)
  }

  fun clearLocalBackupFolderUri(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_LOCAL_TREE_URI)
      remove(KEY_LOCAL_TREE_LABEL)
    }
    refreshState(context)
  }

  fun getLocalBackupFolderUri(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_LOCAL_TREE_URI, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun getLocalBackupFolderLabel(context: Context): String? {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val saved = prefs.getString(KEY_LOCAL_TREE_LABEL, null)?.takeIf { it.isNotBlank() && !isRawEncodedDriveDocId(it) }
    return saved ?: getLocalBackupFolderUri(context)?.let { formatTreeFolderLabel(it) }
  }

  fun saveLinkedFolderUri(context: Context, uri: Uri) {
    takePersistableReadWritePermission(context, uri)
    val resolvedLabel = resolveReadableTreeLabel(context, uri)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_DRIVE_TREE_URI, uri.toString())
      putString(KEY_DRIVE_TREE_LABEL, resolvedLabel)
    }
    refreshState(context)
  }

  fun clearLinkedFolderUri(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_DRIVE_TREE_URI)
      remove(KEY_DRIVE_TREE_LABEL)
    }
    refreshState(context)
  }

  fun getLinkedFolderUri(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_DRIVE_TREE_URI, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun getLinkedFolderLabel(context: Context): String? {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val saved = prefs.getString(KEY_DRIVE_TREE_LABEL, null)?.takeIf { it.isNotBlank() && !isRawEncodedDriveDocId(it) }
    return saved ?: getLinkedFolderUri(context)?.let { formatTreeFolderLabel(it) }
  }

  fun hasLinkedFolderUri(context: Context): Boolean {
    return !getLinkedFolderUri(context).isNullOrBlank()
  }

  fun setHourlySyncEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_HOURLY_SYNC_ENABLED, enabled)
    }
    refreshState(context)
  }

  fun isHourlySyncEnabled(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_HOURLY_SYNC_ENABLED, true)
  }

  fun isAuthNotificationPosted(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_DRIVE_AUTH_NOTIFIED, false)
  }

  fun setAuthNotificationPosted(context: Context, posted: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_AUTH_NOTIFIED, posted)
    }
  }

  fun setDriveAuthorized(context: Context, authorized: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_AUTHORIZED, authorized)
      if (authorized) {
        putBoolean(KEY_DRIVE_AUTH_NOTIFIED, false)
        val currentCategory = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
          .getString(KEY_DRIVE_ERROR_CATEGORY, null)
        if (currentCategory == DriveErrorCategory.AUTH_REQUIRED.name) {
          putString(KEY_DRIVE_ERROR_CATEGORY, DriveErrorCategory.NONE.name)
          remove(KEY_DRIVE_LAST_ERROR)
          remove(KEY_DRIVE_LAST_ERROR_AT)
        }
      }
    }
    refreshState(context)
  }

  fun saveDriveAppFolder(
    context: Context,
    folderId: String,
    folderName: String = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
  ) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_DRIVE_APP_FOLDER_ID, folderId)
      putString(KEY_DRIVE_APP_FOLDER_NAME, folderName)
      putBoolean(KEY_DRIVE_AUTHORIZED, true)
      putBoolean(KEY_DRIVE_AUTH_NOTIFIED, false)
    }
    refreshState(context)
  }

  fun clearDriveAppFolder(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_DRIVE_APP_FOLDER_ID)
      putBoolean(KEY_DRIVE_AUTHORIZED, false)
    }
    refreshState(context)
  }

  fun getDriveAppFolderId(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_DRIVE_APP_FOLDER_ID, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun recordSyncOutcome(
    context: Context,
    isSuccess: Boolean,
    message: String,
    isHourly: Boolean,
    timestamp: Long = System.currentTimeMillis(),
  ) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_LAST_SYNC_STATUS_MSG, message)
      putBoolean(KEY_LAST_SYNC_STATUS_OK, isSuccess)
      putLong(KEY_LAST_SYNC_STATUS_AT, timestamp)
      if (isSuccess && isHourly) {
        putLong(KEY_LAST_HOURLY_SYNC_AT, timestamp)
      }
    }
    refreshState(context)
  }

  fun markDriveOfflineRetryPending(
    context: Context,
    errorMessage: String = DEFAULT_OFFLINE_DRIVE_ERROR,
    timestamp: Long = System.currentTimeMillis(),
    retryWhenConnected: Boolean = true,
  ) {
    val category = if (retryWhenConnected) DriveErrorCategory.NETWORK_OFFLINE else DriveErrorCategory.OTHER
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_RETRY_PENDING, retryWhenConnected)
      putString(KEY_DRIVE_ERROR_CATEGORY, category.name)
      putString(KEY_DRIVE_LAST_ERROR, errorMessage)
      putLong(KEY_DRIVE_LAST_ERROR_AT, timestamp)
      putString(KEY_LAST_SYNC_STATUS_MSG, errorMessage)
      putBoolean(KEY_LAST_SYNC_STATUS_OK, false)
      putLong(KEY_LAST_SYNC_STATUS_AT, timestamp)
    }
    refreshState(context)
  }

  fun markDriveAuthRequired(
    context: Context,
    errorMessage: String = DEFAULT_AUTH_REQUIRED_DRIVE_ERROR,
    timestamp: Long = System.currentTimeMillis(),
  ) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_RETRY_PENDING, false)
      putBoolean(KEY_DRIVE_AUTHORIZED, false)
      putString(KEY_DRIVE_ERROR_CATEGORY, DriveErrorCategory.AUTH_REQUIRED.name)
      putString(KEY_DRIVE_LAST_ERROR, errorMessage)
      putLong(KEY_DRIVE_LAST_ERROR_AT, timestamp)
      putString(KEY_LAST_SYNC_STATUS_MSG, errorMessage)
      putBoolean(KEY_LAST_SYNC_STATUS_OK, false)
      putLong(KEY_LAST_SYNC_STATUS_AT, timestamp)
    }
    refreshState(context)
  }

  fun clearDriveOfflineError(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_RETRY_PENDING, false)
      putBoolean(KEY_DRIVE_AUTH_NOTIFIED, false)
      putString(KEY_DRIVE_ERROR_CATEGORY, DriveErrorCategory.NONE.name)
      remove(KEY_DRIVE_LAST_ERROR)
      remove(KEY_DRIVE_LAST_ERROR_AT)
    }
    refreshState(context)
  }

  fun formatTreeFolderLabel(rawUri: String): String {
    val uri = runCatching { rawUri.toUri() }.getOrNull()
    val authority = uri?.authority.orEmpty()
    val docId = if (uri != null) {
      runCatching {
        if (DocumentsContract.isTreeUri(uri)) {
          DocumentsContract.getTreeDocumentId(uri)
        } else {
          null
        }
      }.getOrNull() ?: uri.lastPathSegment.orEmpty()
    } else {
      rawUri
    }

    if (authority.contains("com.google.android.apps.docs", ignoreCase = true) ||
      isRawEncodedDriveDocId(docId) ||
      isRawEncodedDriveDocId(rawUri)
    ) {
      return "Google Drive • ${GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME}"
    }

    return when {
      docId.startsWith("primary:") -> {
        val sub = docId.removePrefix("primary:").trim('/')
        if (sub.isEmpty()) "ذاكرة الهاتف الداخلية" else "ذاكرة الهاتف / $sub"
      }
      docId.contains(':') -> {
        val sub = docId.substringAfter(':').trim('/')
        if (sub.isEmpty()) docId.substringBefore(':') else sub
      }
      docId.isNotBlank() -> docId
      else -> "مجلد المزامنة الدائم"
    }
  }

  internal fun isRawEncodedDriveDocId(value: String): Boolean {
    val trimmed = value.trim()
    return trimmed.contains("doc=encoded=", ignoreCase = true) ||
      trimmed.startsWith("acc=", ignoreCase = true) ||
      trimmed.contains("com.google.android.apps.docs.storage", ignoreCase = true)
  }

  private fun resolveReadableTreeLabel(context: Context, treeUri: Uri): String {
    val isGoogleDrive = treeUri.authority.orEmpty().contains("com.google.android.apps.docs", ignoreCase = true)
    val queriedName = runCatching {
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
      context.contentResolver.query(
        rootDocUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { cursor ->
        val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx)?.trim() else null
      }
    }.getOrNull()?.takeIf { it.isNotBlank() && !isRawEncodedDriveDocId(it) }

    return when {
      queriedName != null && isGoogleDrive -> "Google Drive / $queriedName"
      queriedName != null -> queriedName
      else -> formatTreeFolderLabel(treeUri.toString())
    }
  }

  private fun takePersistableReadWritePermission(context: Context, uri: Uri) {
    val combined = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      context.contentResolver.takePersistableUriPermission(uri, combined)
    }.onFailure {
      runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
      }
      runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    }
  }

  const val DEFAULT_OFFLINE_DRIVE_ERROR =
    "تعذر رفع النسخة إلى جوجل درايف لعدم توفر الإنترنت. تم حفظ النسخة محلياً وستُعاد المحاولة تلقائياً فور عودة الاتصال."

  const val DEFAULT_AUTH_REQUIRED_DRIVE_ERROR =
    "يتطلب الرفع المباشر إلى Google Drive منح صلاحية الوصول لحساب Google. اضغط «تفويض Google Drive الآن» لإعادة تفعيل الصلاحية بشكل دائم."
}
