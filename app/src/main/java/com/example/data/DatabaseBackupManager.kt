package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.ModawenApplication
import com.example.model.AppSettingsEntity
import com.example.model.SyncFrequency
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupFileEntry(
  val file: File,
  val name: String,
  val sizeBytes: Long,
  val modifiedAt: Long,
  val isRestorePoint: Boolean = false,
)

data class CloudBackupFileItem(
  val name: String,
  val uri: Uri? = null,
  val file: File? = null,
  val driveFileId: String? = null,
  val sizeBytes: Long = 0L,
  val modifiedAt: Long = 0L,
  val sourceLabel: String = "",
)

/**
 * مدير النسخ الاحتياطي والاسترجاع المحلي ومزامنة Google Drive لقاعدة بيانات Room:
 * - تفريغ سجل WAL قبل النسخ لضمان سلامة قاعدة البيانات
 * - إنشاء نقاط استرجاع تلقائية قبل أي عملية استرجاع أو إغلاق سنوي
 * - التصدير والاستيراد عبر Storage Access Framework بدون أذونات تخزين عريضة
 * - مشاركة النسخة الاحتياطية مع Google Drive وإدارة جدول المزامنة اليومي/الشهري
 */
object DatabaseBackupManager {

  const val BACKUP_EXTENSION = ".db"
  const val BACKUP_MIME_TYPE = "application/x-sqlite3"
  const val APP_FILE_PREFIX = "Modawen_AlKamel"

  private const val BACKUPS_DIR = "backups"
  private const val RESTORE_POINTS_DIR = "restore_points"
  private const val DRIVE_SYNC_DIR = "drive_sync"
  private const val SQLITE_HEADER = "SQLite format 3\u0000"
  private const val MAX_RESTORE_POINTS = 15

  fun hasDbExtension(fileName: String): Boolean {
    return fileName.trim().endsWith(BACKUP_EXTENSION, ignoreCase = true)
  }

  fun ensureDbFileName(rawName: String): String {
    var clean = rawName.trim().ifBlank { "${APP_FILE_PREFIX}_Backup" }
    while (clean.endsWith(".bin", ignoreCase = true)) {
      clean = clean.dropLast(4)
    }
    if (hasDbExtension(clean)) {
      return clean.dropLast(BACKUP_EXTENSION.length) + BACKUP_EXTENSION
    }
    val nonDbSuffixes = listOf(".json", ".zip", ".bak", ".backup", ".txt", ".sqlite3", ".sqlite", ".tmp")
    val matchedSuffix = nonDbSuffixes.firstOrNull { clean.endsWith(it, ignoreCase = true) }
    val stem = if (matchedSuffix != null) clean.dropLast(matchedSuffix.length) else clean
    return "$stem$BACKUP_EXTENSION"
  }

  fun buildLocalBackupFileName(
    prefix: String = "${APP_FILE_PREFIX}_Local",
    timestampMillis: Long = System.currentTimeMillis(),
  ): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date(timestampMillis))
    return "${prefix}_$stamp$BACKUP_EXTENSION"
  }

  fun buildSafExportFileName(timestampMillis: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date(timestampMillis))
    return "${APP_FILE_PREFIX}_Backup_$stamp$BACKUP_EXTENSION"
  }

  fun buildRestorePointFileName(
    reason: String = "auto",
    timestampMillis: Long = System.currentTimeMillis(),
  ): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.US).format(Date(timestampMillis))
    return "${APP_FILE_PREFIX}_Restore_${reason}_$stamp$BACKUP_EXTENSION"
  }

  fun buildDriveBackupFileName(
    frequency: SyncFrequency,
    timestampMillis: Long = System.currentTimeMillis(),
  ): String {
    val pattern = if (frequency == SyncFrequency.MONTHLY) "yyyy-MM" else "yyyy-MM-dd"
    val stamp = SimpleDateFormat(pattern, Locale.US).format(Date(timestampMillis))
    return "${APP_FILE_PREFIX}_Drive_$stamp$BACKUP_EXTENSION"
  }

  fun checkpointDatabase(database: ModawenDatabase) {
    runCatching {
      database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
        cursor.moveToFirst()
      }
    }
  }

  fun createLocalBackup(
    context: Context,
    database: ModawenDatabase,
    prefix: String = "${APP_FILE_PREFIX}_Local",
  ): BackupFileEntry {
    checkpointDatabase(database)
    val dbFile = context.getDatabasePath(ModawenDatabase.DATABASE_NAME)
    val backupsDir = File(context.filesDir, BACKUPS_DIR).apply { mkdirs() }
    val targetFile = File(backupsDir, buildLocalBackupFileName(prefix = prefix))
    if (dbFile.exists()) {
      dbFile.copyTo(targetFile, overwrite = true)
    } else {
      targetFile.createNewFile()
    }
    return BackupFileEntry(
      file = targetFile,
      name = targetFile.name,
      sizeBytes = targetFile.length(),
      modifiedAt = targetFile.lastModified(),
      isRestorePoint = false,
    )
  }

  fun createRestorePoint(
    context: Context,
    database: ModawenDatabase,
    reason: String = "auto",
  ): BackupFileEntry {
    checkpointDatabase(database)
    val dbFile = context.getDatabasePath(ModawenDatabase.DATABASE_NAME)
    val restoreDir = File(context.filesDir, RESTORE_POINTS_DIR).apply { mkdirs() }
    val targetFile = File(restoreDir, buildRestorePointFileName(reason = reason))
    if (dbFile.exists()) {
      dbFile.copyTo(targetFile, overwrite = true)
    } else {
      targetFile.createNewFile()
    }
    pruneOldFiles(restoreDir, MAX_RESTORE_POINTS)
    return BackupFileEntry(
      file = targetFile,
      name = targetFile.name,
      sizeBytes = targetFile.length(),
      modifiedAt = targetFile.lastModified(),
      isRestorePoint = true,
    )
  }

  fun listLocalBackups(context: Context): List<BackupFileEntry> {
    val dir = File(context.filesDir, BACKUPS_DIR)
    return dir.listFiles()
      ?.filter { it.isFile && hasDbExtension(it.name) }
      ?.sortedByDescending { it.lastModified() }
      ?.map {
        BackupFileEntry(
          file = it,
          name = it.name,
          sizeBytes = it.length(),
          modifiedAt = it.lastModified(),
          isRestorePoint = false,
        )
      }.orEmpty()
  }

  fun listRestorePoints(context: Context): List<BackupFileEntry> {
    val dir = File(context.filesDir, RESTORE_POINTS_DIR)
    return dir.listFiles()
      ?.filter { it.isFile && hasDbExtension(it.name) }
      ?.sortedByDescending { it.lastModified() }
      ?.map {
        BackupFileEntry(
          file = it,
          name = it.name,
          sizeBytes = it.length(),
          modifiedAt = it.lastModified(),
          isRestorePoint = true,
        )
      }.orEmpty()
  }

  fun deleteBackupFile(file: File): Boolean {
    return file.exists() && file.delete()
  }

  fun exportBackupToUri(
    context: Context,
    database: ModawenDatabase,
    targetUri: Uri,
  ) {
    checkpointDatabase(database)
    val dbFile = context.getDatabasePath(ModawenDatabase.DATABASE_NAME)
    if (!dbFile.exists()) {
      throw IllegalStateException("ملف قاعدة البيانات غير موجود حالياً")
    }
    context.contentResolver.openOutputStream(targetUri)?.use { output ->
      dbFile.inputStream().use { input ->
        input.copyTo(output)
      }
    } ?: throw IllegalStateException("تعذر فتح مسار الحفظ المحدد")
  }

  fun restoreFromFile(
    context: Context,
    database: ModawenDatabase,
    sourceFile: File,
    createUndoSnapshot: Boolean = true,
  ) {
    require(hasDbExtension(sourceFile.name)) {
      "صيغة الملف غير مدعومة: يجب أن يكون ملف النسخة الاحتياطية بصيغة (.db) حصراً"
    }
    require(sourceFile.exists() && sourceFile.length() >= 16) {
      "ملف النسخة الاحتياطية غير صالح أو فارغ"
    }
    require(isValidSqliteFile(sourceFile)) {
      "الملف المحدد ليس قاعدة بيانات صالحة بصيغة SQLite (.db) لتطبيق مدونة الكامل"
    }

    if (createUndoSnapshot) {
      createRestorePoint(context, database, reason = "pre_restore")
    }

    val dbFile = context.getDatabasePath(ModawenDatabase.DATABASE_NAME)
    dbFile.parentFile?.mkdirs()

    ModawenDatabase.closeAndReset()

    File("${dbFile.absolutePath}-wal").delete()
    File("${dbFile.absolutePath}-shm").delete()
    sourceFile.copyTo(dbFile, overwrite = true)

    (context.applicationContext as? ModawenApplication)?.reinitializeDatabase()
  }

  fun restoreFromContentUri(
    context: Context,
    database: ModawenDatabase,
    sourceUri: Uri,
  ) {
    val displayName = queryDisplayName(context, sourceUri)
    if (!displayName.isNullOrBlank() && displayName.contains('.') && !hasDbExtension(displayName)) {
      throw IllegalArgumentException(
        "صيغة الملف ($displayName) غير مدعومة. يجب اختيار ملف نسخة احتياطية بصيغة (.db) حصراً."
      )
    }
    val tempFile = File(context.cacheDir, "pending_restore_${System.currentTimeMillis()}$BACKUP_EXTENSION")
    try {
      context.contentResolver.openInputStream(sourceUri)?.use { input ->
        tempFile.outputStream().use { output ->
          input.copyTo(output)
        }
      } ?: throw IllegalStateException("تعذر قراءة الملف المحدد")

      restoreFromFile(context, database, tempFile, createUndoSnapshot = true)
    } finally {
      tempFile.delete()
    }
  }

  fun createDriveSyncSnapshot(
    context: Context,
    database: ModawenDatabase,
    frequency: SyncFrequency,
  ): BackupFileEntry {
    checkpointDatabase(database)
    val dbFile = context.getDatabasePath(ModawenDatabase.DATABASE_NAME)
    val syncDir = File(context.filesDir, DRIVE_SYNC_DIR).apply { mkdirs() }
    val fileName = buildDriveBackupFileName(frequency)
    val targetFile = File(syncDir, fileName)
    if (dbFile.exists()) {
      dbFile.copyTo(targetFile, overwrite = true)
    } else {
      targetFile.createNewFile()
    }
    return BackupFileEntry(
      file = targetFile,
      name = targetFile.name,
      sizeBytes = targetFile.length(),
      modifiedAt = targetFile.lastModified(),
      isRestorePoint = false,
    )
  }

  fun listDriveSyncSnapshots(context: Context): List<BackupFileEntry> {
    val dir = File(context.filesDir, DRIVE_SYNC_DIR)
    return dir.listFiles()
      ?.filter { it.isFile && hasDbExtension(it.name) }
      ?.sortedByDescending { it.lastModified() }
      ?.map {
        BackupFileEntry(
          file = it,
          name = it.name,
          sizeBytes = it.length(),
          modifiedAt = it.lastModified(),
          isRestorePoint = false,
        )
      }.orEmpty()
  }

  suspend fun fetchGoogleDriveRestoreCandidates(
    context: Context,
    accountEmail: String? = null,
  ): List<CloudBackupFileItem> {
    val items = mutableListOf<CloudBackupFileItem>()
    val seenNames = mutableSetOf<String>()

    if (NetworkConnectivityHelper.isInternetConnected(context)) {
      val auth = GoogleDriveRestClient.authorize(context, accountEmail)
      if (auth is DriveAuthResult.Authorized) {
        val cachedFolderId = AutoBackupPreferences.getDriveAppFolderId(context)
        val folderRes = GoogleDriveRestClient.ensureAppFolderExists(
          accessToken = auth.accessToken,
          folderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
          cachedFolderId = cachedFolderId,
        )
        if (folderRes is DriveOperationResult.Success) {
          AutoBackupPreferences.saveDriveAppFolder(
            context = context,
            folderId = folderRes.data.id,
            folderName = folderRes.data.name,
          )
          val listRes = GoogleDriveRestClient.listBackupsInFolder(
            accessToken = auth.accessToken,
            folderId = folderRes.data.id,
          )
          if (listRes is DriveOperationResult.Success) {
            for (remote in listRes.data) {
              items += CloudBackupFileItem(
                name = remote.name,
                driveFileId = remote.id,
                sizeBytes = remote.sizeBytes,
                modifiedAt = remote.modifiedTimeMillis,
                sourceLabel = "سحابة Google Drive • مجلد ${folderRes.data.name}",
              )
              seenNames += remote.name
            }
          }
        }
      }
    }

    for (localOrSaf in listGoogleDriveRestoreCandidates(context)) {
      if (localOrSaf.name !in seenNames) {
        items += localOrSaf
        seenNames += localOrSaf.name
      }
    }
    return items.sortedByDescending { it.modifiedAt }
  }

  fun listGoogleDriveRestoreCandidates(context: Context): List<CloudBackupFileItem> {
    val items = mutableListOf<CloudBackupFileItem>()
    val seenNames = mutableSetOf<String>()

    val linkedUriString = AutoBackupPreferences.getLinkedFolderUri(context)
    if (!linkedUriString.isNullOrBlank()) {
      runCatching {
        val treeUri = linkedUriString.toUri()
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        context.contentResolver.query(
          childrenUri,
          arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
          ),
          null,
          null,
          null,
        )?.use { cursor ->
          val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
          val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
          val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

          while (cursor.moveToNext()) {
            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
            val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
            if (!hasDbExtension(name)) {
              continue
            }
            val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
            val mod = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
            items += CloudBackupFileItem(
              name = name,
              uri = docUri,
              sizeBytes = size,
              modifiedAt = mod,
              sourceLabel = "سحابة جوجل درايف المرتبطة",
            )
            seenNames += name
          }
        }
      }
    }

    for (snap in listDriveSyncSnapshots(context)) {
      if (snap.name !in seenNames) {
        items += CloudBackupFileItem(
          name = snap.name,
          file = snap.file,
          sizeBytes = snap.sizeBytes,
          modifiedAt = snap.modifiedAt,
          sourceLabel = "لقطة مزامنة محلية (غير مرفوعة أو محفوظة مؤقتاً)",
        )
      }
    }

    return items.sortedByDescending { it.modifiedAt }
  }

  fun createGoogleDrivePickerIntent(): Intent {
    return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        putExtra(
          DocumentsContract.EXTRA_INITIAL_URI,
          "content://com.google.android.apps.docs.storage/root".toUri(),
        )
      }
    }
  }

  fun createGoogleDriveAppGetContentIntent(context: Context): Intent? {
    if (!isPackageInstalled(context, "com.google.android.apps.docs")) return null
    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
      setPackage("com.google.android.apps.docs")
    }
    return if (intent.resolveActivity(context.packageManager) != null) intent else null
  }

  fun isGoogleDriveInstalled(context: Context): Boolean {
    return isPackageInstalled(context, "com.google.android.apps.docs")
  }

  fun mirrorBackupToSafTree(
    context: Context,
    sourceFile: File,
    treeUriString: String,
  ): Boolean {
    if (!sourceFile.exists() || treeUriString.isBlank()) return false
    val targetFileName = ensureDbFileName(sourceFile.name)
    return runCatching {
      val treeUri = treeUriString.toUri()
      val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

      var existingDocUri: Uri? = null
      context.contentResolver.query(
        childrenUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        while (cursor.moveToNext()) {
          if (nameIdx >= 0 && idIdx >= 0 && cursor.getString(nameIdx) == targetFileName) {
            val docId = cursor.getString(idIdx)
            existingDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            break
          }
        }
      }

      val targetDocUri = existingDocUri ?: DocumentsContract.createDocument(
        context.contentResolver,
        parentDocUri,
        BACKUP_MIME_TYPE,
        targetFileName,
      ) ?: return@runCatching false

      context.contentResolver.openOutputStream(targetDocUri, "wt")?.use { output ->
        sourceFile.inputStream().use { input ->
          input.copyTo(output)
        }
      } ?: return@runCatching false
      true
    }.getOrDefault(false)
  }

  fun shareBackupFile(
    context: Context,
    file: File,
    preferGoogleDrive: Boolean = false,
  ) {
    require(hasDbExtension(file.name)) {
      "يمكن مشاركة ملفات النسخ الاحتياطي بصيغة (.db) فقط"
    }
    val authority = "${context.packageName}.fileprovider"
    val uri = FileProvider.getUriForFile(context, authority, file)
    val baseIntent = Intent(Intent.ACTION_SEND).apply {
      type = "*/*"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, file.name)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    if (preferGoogleDrive && isPackageInstalled(context, "com.google.android.apps.docs")) {
      val driveIntent = Intent(baseIntent).apply {
        setPackage("com.google.android.apps.docs")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      runCatching {
        context.startActivity(driveIntent)
        return
      }
    }

    val chooser = Intent.createChooser(
      baseIntent,
      if (preferGoogleDrive) "حفظ النسخة الاحتياطية على جوجل درايف" else "مشاركة النسخة الاحتياطية",
    ).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
  }

  fun shouldRunDailyAutoBackup(settings: AppSettingsEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (!settings.isAutoLocalBackupEnabled && !settings.isDriveSyncEnabled) return false
    val lastRun = settings.lastAutoLocalBackupAt ?: settings.lastDriveSyncAt ?: return true
    val todayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    val lastDay = todayFmt.format(Date(lastRun))
    val currentDay = todayFmt.format(Date(nowMillis))
    return lastDay != currentDay
  }

  fun restartAppAfterRestore(context: Context) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
    if (launchIntent != null) {
      context.startActivity(launchIntent)
    }
  }

  fun isValidSqliteFile(file: File): Boolean {
    if (!file.exists() || file.length() < 16) return false
    return runCatching {
      file.inputStream().use { input ->
        val header = ByteArray(16)
        val read = input.read(header)
        read == 16 && String(header, Charsets.US_ASCII) == SQLITE_HEADER
      }
    }.getOrDefault(false)
  }

  private fun pruneOldFiles(dir: File, keepCount: Int) {
    val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
    if (files.size > keepCount) {
      files.drop(keepCount).forEach { it.delete() }
    }
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
      }
    }.getOrNull() ?: uri.lastPathSegment
  }

  private fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(packageName, 0)
      }
      true
    }.getOrDefault(false)
  }
}
