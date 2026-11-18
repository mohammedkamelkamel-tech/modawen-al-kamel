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

data class BackupPreferencesState(
  val localFolderUri: String? = null,
  val localFolderLabel: String? = null,
  val driveFolderUri: String? = null,
  val driveFolderLabel: String? = null,
  val isDriveRetryPending: Boolean = false,
  val lastDriveErrorMessage: String? = null,
  val lastDriveErrorAt: Long? = null,
)

/**
 * إدارة تفضيلات النسخ الاحتياطي خارج قاعدة البيانات:
 * - مسار المجلد المحلي المخصص على ذاكرة الهاتف (SAF DocumentTree)
 * - مسار مجلد المزامنة السحابية / جوجل درايف (SAF DocumentTree)
 * - حالة انتظار إعادة المحاولة عند انقطاع الإنترنت وآخر رسالة خطأ للمزامنة
 */
object AutoBackupPreferences {

  private const val PREFS_NAME = "modawen_backup_prefs"
  private const val KEY_DRIVE_TREE_URI = "drive_sync_tree_uri"
  private const val KEY_LOCAL_TREE_URI = "local_backup_tree_uri"
  private const val KEY_DRIVE_RETRY_PENDING = "drive_retry_pending"
  private const val KEY_DRIVE_LAST_ERROR = "drive_last_error"
  private const val KEY_DRIVE_LAST_ERROR_AT = "drive_last_error_at"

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
    return BackupPreferencesState(
      localFolderUri = localUri,
      localFolderLabel = localUri?.let { formatTreeFolderLabel(it) },
      driveFolderUri = driveUri,
      driveFolderLabel = driveUri?.let { formatTreeFolderLabel(it) },
      isDriveRetryPending = prefs.getBoolean(KEY_DRIVE_RETRY_PENDING, false),
      lastDriveErrorMessage = prefs.getString(KEY_DRIVE_LAST_ERROR, null)?.takeIf { it.isNotBlank() },
      lastDriveErrorAt = errorAt,
    )
  }

  fun refreshState(context: Context) {
    _stateFlow.value = getState(context)
  }

  fun saveLocalBackupFolderUri(context: Context, uri: Uri) {
    takePersistableReadWritePermission(context, uri)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_LOCAL_TREE_URI, uri.toString())
    }
    refreshState(context)
  }

  fun clearLocalBackupFolderUri(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_LOCAL_TREE_URI)
    }
    refreshState(context)
  }

  fun getLocalBackupFolderUri(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_LOCAL_TREE_URI, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun getLocalBackupFolderLabel(context: Context): String? {
    return getLocalBackupFolderUri(context)?.let { formatTreeFolderLabel(it) }
  }

  fun saveLinkedFolderUri(context: Context, uri: Uri) {
    takePersistableReadWritePermission(context, uri)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_DRIVE_TREE_URI, uri.toString())
    }
    refreshState(context)
  }

  fun clearLinkedFolderUri(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_DRIVE_TREE_URI)
    }
    refreshState(context)
  }

  fun getLinkedFolderUri(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_DRIVE_TREE_URI, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun getLinkedFolderLabel(context: Context): String? {
    return getLinkedFolderUri(context)?.let { formatTreeFolderLabel(it) }
  }

  fun markDriveOfflineRetryPending(
    context: Context,
    errorMessage: String = DEFAULT_OFFLINE_DRIVE_ERROR,
    timestamp: Long = System.currentTimeMillis(),
  ) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_RETRY_PENDING, true)
      putString(KEY_DRIVE_LAST_ERROR, errorMessage)
      putLong(KEY_DRIVE_LAST_ERROR_AT, timestamp)
    }
    refreshState(context)
  }

  fun clearDriveOfflineError(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putBoolean(KEY_DRIVE_RETRY_PENDING, false)
      remove(KEY_DRIVE_LAST_ERROR)
      remove(KEY_DRIVE_LAST_ERROR_AT)
    }
    refreshState(context)
  }

  fun formatTreeFolderLabel(rawUri: String): String {
    val uri = rawUri.toUri()
    val docId = runCatching {
      if (DocumentsContract.isTreeUri(uri)) {
        DocumentsContract.getTreeDocumentId(uri)
      } else {
        null
      }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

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
      else -> rawUri
    }
  }

  private fun takePersistableReadWritePermission(context: Context, uri: Uri) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
      )
    }
  }

  const val DEFAULT_OFFLINE_DRIVE_ERROR =
    "تعذر رفع النسخة إلى جوجل درايف لعدم توفر الإنترنت. تم حفظ النسخة محلياً وستُعاد المحاولة تلقائياً فور عودة الاتصال."
}
