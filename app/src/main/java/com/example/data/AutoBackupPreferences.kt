package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri

/**
 * تخزين مسار مجلد المزامنة السحابي الدائم (SAF DocumentTree) في SharedPreferences
 * دون التأثير على بنية قاعدة بيانات Room.
 */
object AutoBackupPreferences {

  private const val PREFS_NAME = "modawen_backup_prefs"
  private const val KEY_DRIVE_TREE_URI = "drive_sync_tree_uri"

  fun saveLinkedFolderUri(context: Context, uri: Uri) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
      )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      putString(KEY_DRIVE_TREE_URI, uri.toString())
    }
  }

  fun clearLinkedFolderUri(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
      remove(KEY_DRIVE_TREE_URI)
    }
  }

  fun getLinkedFolderUri(context: Context): String? {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_DRIVE_TREE_URI, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun getLinkedFolderLabel(context: Context): String? {
    val raw = getLinkedFolderUri(context) ?: return null
    val uri = raw.toUri()
    return uri.lastPathSegment?.substringAfterLast(':')?.ifBlank { raw } ?: raw
  }
}
