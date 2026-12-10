package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.ModawenApplication
import com.example.model.AppSettingsEntity
import com.example.model.SyncFrequency
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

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
  const val MYENCDB_HEADER = "MYENCDB"
  private const val MYENCDB_AES_V1_HEADER = "MYENCDB1"

  private const val BACKUPS_DIR = "backups"
  private const val RESTORE_POINTS_DIR = "restore_points"
  private const val DRIVE_SYNC_DIR = "drive_sync"
  private const val SQLITE_HEADER = "SQLite format 3\u0000"
  private const val MAX_RESTORE_POINTS = 15
  private const val MYENCDB_GCM_IV_BYTES = 12
  private const val MYENCDB_GCM_TAG_BITS = 128

  enum class BackupPayloadFormat {
    RAW_SQLITE,
    MYENCDB,
    GZIP,
    ZIP,
    EMBEDDED_SQLITE,
    BASE64,
    UNKNOWN,
  }

  fun hasDbExtension(fileName: String): Boolean {
    return fileName.trim().endsWith(BACKUP_EXTENSION, ignoreCase = true)
  }

  fun isRestorableBackupFileName(fileName: String): Boolean {
    val trimmed = fileName.trim().lowercase(Locale.US)
    return trimmed.endsWith(BACKUP_EXTENSION) ||
      trimmed.endsWith(".myencdb") ||
      trimmed.endsWith(".enc") ||
      trimmed.endsWith(".bak") ||
      trimmed.endsWith(".backup") ||
      trimmed.endsWith(".sqlite") ||
      trimmed.endsWith(".sqlite3")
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
    require(sourceFile.exists() && sourceFile.length() >= 16) {
      "ملف النسخة الاحتياطية غير صالح أو فارغ"
    }
    val detectedFormat = detectBackupFormat(sourceFile)
    require(detectedFormat != BackupPayloadFormat.UNKNOWN) {
      "الملف المحدد ليس نسخة احتياطية صالحة لتطبيق مدونة الكامل (.db أو MYENCDB)"
    }

    val extractedTempFiles = mutableListOf<File>()
    try {
      val resolvedSqliteFile = resolveRestorableSqliteFile(
        context = context,
        sourceFile = sourceFile,
        detectedFormat = detectedFormat,
        tempFilesToClean = extractedTempFiles,
      )

      if (createUndoSnapshot) {
        createRestorePoint(context, database, reason = "pre_restore")
      }

      val dbFile = context.getDatabasePath(ModawenDatabase.DATABASE_NAME)
      dbFile.parentFile?.mkdirs()

      ModawenDatabase.closeAndReset()

      File("${dbFile.absolutePath}-wal").delete()
      File("${dbFile.absolutePath}-shm").delete()
      resolvedSqliteFile.copyTo(dbFile, overwrite = true)

      (context.applicationContext as? ModawenApplication)?.reinitializeDatabase()
    } finally {
      extractedTempFiles.forEach { it.delete() }
    }
  }

  fun restoreFromContentUri(
    context: Context,
    database: ModawenDatabase,
    sourceUri: Uri,
  ) {
    val displayName = queryDisplayName(context, sourceUri).orEmpty()
    val lowerName = displayName.lowercase(Locale.US)
    val clearlyNonBackupExtensions = listOf(".jpg", ".jpeg", ".png", ".gif", ".webp", ".pdf", ".mp3", ".mp4", ".apk", ".txt", ".csv")
    if (clearlyNonBackupExtensions.any { lowerName.endsWith(it) }) {
      throw IllegalArgumentException(
        "الملف المحدد ($displayName) ليس ملف نسخة احتياطية. يرجى اختيار ملف قاعدة بيانات (.db) أو نسخة مشفرة (MYENCDB)."
      )
    }
    val safeExt = if (displayName.endsWith(".myencdb", ignoreCase = true)) ".myencdb" else BACKUP_EXTENSION
    val tempFile = File(context.cacheDir, "pending_restore_${System.currentTimeMillis()}$safeExt")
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

    if (NetworkConnectivityHelper.isInternetConnected(context) &&
      DriveAuthTokenManager.hasPersistentGrant(context)
    ) {
      val cachedFolderId = AutoBackupPreferences.getDriveAppFolderId(context)
      val (_, listOutcome) = GoogleDriveRestClient.executeWithAutoRefresh(
        context = context,
        accountEmail = accountEmail,
      ) { accessToken ->
        val folderRes = GoogleDriveRestClient.ensureAppFolderExists(
          accessToken = accessToken,
          folderName = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
          cachedFolderId = cachedFolderId,
        )
        val folderInfo = when (folderRes) {
          is DriveOperationResult.Success -> {
            AutoBackupPreferences.saveDriveAppFolder(
              context = context,
              folderId = folderRes.data.id,
              folderName = folderRes.data.name,
            )
            folderRes.data
          }
          is DriveOperationResult.Failure -> return@executeWithAutoRefresh folderRes
        }

        when (val listRes = GoogleDriveRestClient.listBackupsInFolder(accessToken, folderInfo.id)) {
          is DriveOperationResult.Success -> DriveOperationResult.Success(folderInfo.name to listRes.data)
          is DriveOperationResult.Failure -> listRes
        }
      }

      if (listOutcome is DriveOperationResult.Success) {
        val (resolvedFolderName, remoteFiles) = listOutcome.data
        for (remote in remoteFiles) {
          items += CloudBackupFileItem(
            name = remote.name,
            driveFileId = remote.id,
            sizeBytes = remote.sizeBytes,
            modifiedAt = remote.modifiedTimeMillis,
            sourceLabel = "سحابة Google Drive • مجلد $resolvedFolderName",
          )
          seenNames += remote.name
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
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val folderDocIdsToScan = mutableListOf<String>()

        // فحص المجلد الفرعي «Modawen Al-Kamel» أولاً ثم الجذر لضمان إظهار جميع النسخ المرتبطة
        val rootChildrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        context.contentResolver.query(
          rootChildrenUri,
          arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
          ),
          null,
          null,
          null,
        )?.use { cursor ->
          val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
          while (cursor.moveToNext()) {
            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
            val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR &&
              name.equals(GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME, ignoreCase = true) &&
              idIdx >= 0
            ) {
              folderDocIdsToScan += cursor.getString(idIdx)
            }
          }
        }
        folderDocIdsToScan += rootDocId

        for (scanDocId in folderDocIdsToScan.distinct()) {
          val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, scanDocId)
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
              if (!isRestorableBackupFileName(name) || name in seenNames) {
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
                sourceLabel = "مجلد المزامنة الدائم (SAF • ${GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME})",
              )
              seenNames += name
            }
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

  fun getSuggestedDriveSafInitialUri(): Uri? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      "content://com.android.externalstorage.documents/document/primary%3ADocuments".toUri()
    } else {
      null
    }
  }

  fun ensureSafAppSubfolder(
    context: Context,
    treeUri: Uri,
    folderName: String = GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
  ): Pair<Uri, String> {
    val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
    val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

    val rootDisplayName = runCatching {
      context.contentResolver.query(
        rootDocUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { cursor ->
        val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
      }
    }.getOrNull()
    if (rootDisplayName.equals(folderName, ignoreCase = true) ||
      rootDocId.trimEnd('/').endsWith("/$folderName", ignoreCase = true) ||
      rootDocId.trimEnd('/').endsWith(":$folderName", ignoreCase = true)
    ) {
      return rootDocUri to rootDocId
    }

    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
    val existingSubfolder = runCatching {
      context.contentResolver.query(
        childrenUri,
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        while (cursor.moveToNext()) {
          val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
          val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
          if (mime == DocumentsContract.Document.MIME_TYPE_DIR &&
            name.equals(folderName, ignoreCase = true) &&
            idIdx >= 0
          ) {
            val subDocId = cursor.getString(idIdx)
            return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, subDocId) to subDocId
          }
        }
        null
      }
    }.getOrNull()
    if (existingSubfolder != null) {
      return existingSubfolder
    }

    val createdSubfolderUri = runCatching {
      DocumentsContract.createDocument(
        context.contentResolver,
        rootDocUri,
        DocumentsContract.Document.MIME_TYPE_DIR,
        folderName,
      )
    }.getOrNull()
    if (createdSubfolderUri != null) {
      val createdDocId = runCatching {
        DocumentsContract.getDocumentId(createdSubfolderUri)
      }.getOrNull()
      if (!createdDocId.isNullOrBlank()) {
        return createdSubfolderUri to createdDocId
      }
    }
    return rootDocUri to rootDocId
  }

  fun mirrorBackupToSafTree(
    context: Context,
    sourceFile: File,
    treeUriString: String,
    appSubfolderName: String? = null,
  ): Boolean {
    if (!sourceFile.exists() || treeUriString.isBlank()) return false
    val targetFileName = ensureDbFileName(sourceFile.name)
    return runCatching {
      val treeUri = treeUriString.toUri()
      val (targetDirUri, targetDirDocId) = if (!appSubfolderName.isNullOrBlank()) {
        ensureSafAppSubfolder(context, treeUri, appSubfolderName)
      } else {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId) to rootDocId
      }
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDirDocId)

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

      val existingDoc = existingDocUri
      val writtenToExisting = if (existingDoc != null) {
        writeSourceFileToSafUri(context, sourceFile, existingDoc)
      } else {
        false
      }
      if (writtenToExisting) {
        return@runCatching true
      }

      // بعض مزودات SAF السحابية (مثل Google Drive) لا تسمح بالكتابة المباشرة بوضع wt على ملف قائم؛
      // نحذف النسخة القديمة بأمان ثم ننشئ ملف .db جديداً محدثاً بنفس الاسم داخل مجلد Modawen Al-Kamel.
      if (existingDoc != null) {
        runCatching {
          DocumentsContract.deleteDocument(context.contentResolver, existingDoc)
        }
      }

      val createdDocUri = createSafDbDocument(
        context = context,
        targetDirUri = targetDirUri,
        targetFileName = targetFileName,
      ) ?: return@runCatching false

      writeSourceFileToSafUri(context, sourceFile, createdDocUri)
    }.getOrDefault(false)
  }

  private fun createSafDbDocument(
    context: Context,
    targetDirUri: Uri,
    targetFileName: String,
  ): Uri? {
    val mimeCandidates = listOf(BACKUP_MIME_TYPE, "application/octet-stream")
    for (mime in mimeCandidates) {
      val created = runCatching {
        DocumentsContract.createDocument(
          context.contentResolver,
          targetDirUri,
          mime,
          targetFileName,
        )
      }.getOrNull()
      if (created != null) return created
    }
    return null
  }

  private fun writeSourceFileToSafUri(
    context: Context,
    sourceFile: File,
    targetDocUri: Uri,
  ): Boolean {
    val modes = listOf("wt", "w", "rwt")
    for (mode in modes) {
      val wrote = runCatching {
        context.contentResolver.openOutputStream(targetDocUri, mode)?.use { output ->
          sourceFile.inputStream().use { input ->
            input.copyTo(output)
          }
          output.flush()
          true
        } ?: false
      }.getOrDefault(false)
      if (wrote) return true
    }
    return false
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
    return isValidBackupFile(file)
  }

  fun isValidBackupFile(file: File): Boolean {
    if (!file.exists() || file.length() < 16) return false
    return detectBackupFormat(file) != BackupPayloadFormat.UNKNOWN
  }

  fun detectBackupFormat(file: File): BackupPayloadFormat {
    if (!file.exists() || file.length() < 16) return BackupPayloadFormat.UNKNOWN
    return runCatching {
      val sample = readSampleBytes(file, 16_384)
      detectBackupFormatFromBytes(sample)
    }.getOrDefault(BackupPayloadFormat.UNKNOWN)
  }

  internal fun detectBackupFormatFromBytes(sample: ByteArray): BackupPayloadFormat {
    if (sample.size < 16) return BackupPayloadFormat.UNKNOWN
    val sqliteMagic = SQLITE_HEADER.toByteArray(Charsets.US_ASCII)
    val myencMagic = MYENCDB_HEADER.toByteArray(Charsets.US_ASCII)

    if (startsWithBytes(sample, sqliteMagic)) return BackupPayloadFormat.RAW_SQLITE
    if (startsWithBytes(sample, myencMagic)) return BackupPayloadFormat.MYENCDB
    if (sample.size >= 4 &&
      sample[0] == 0x50.toByte() &&
      sample[1] == 0x4B.toByte() &&
      sample[2] == 0x03.toByte() &&
      sample[3] == 0x04.toByte()
    ) {
      return BackupPayloadFormat.ZIP
    }
    if (sample[0] == 0x1F.toByte() && sample[1] == 0x8B.toByte()) {
      return BackupPayloadFormat.GZIP
    }
    if (indexOfBytes(sample, sqliteMagic) >= 0) {
      return BackupPayloadFormat.EMBEDDED_SQLITE
    }
    val textSample = runCatching {
      String(sample, 0, minOf(sample.size, 512), Charsets.US_ASCII).trim()
    }.getOrDefault("")
    if (textSample.length >= 24 && textSample.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=' || it == '\n' || it == '\r' }) {
      val decodedPrefix = runCatching { Base64.decode(textSample, Base64.DEFAULT) }.getOrNull()
      if (decodedPrefix != null && decodedPrefix.size >= 7) {
        if (startsWithBytes(decodedPrefix, sqliteMagic) ||
          startsWithBytes(decodedPrefix, myencMagic) ||
          (decodedPrefix[0] == 0x1F.toByte() && decodedPrefix[1] == 0x8B.toByte()) ||
          (decodedPrefix.size >= 4 && decodedPrefix[0] == 0x50.toByte() && decodedPrefix[1] == 0x4B.toByte())
        ) {
          return BackupPayloadFormat.BASE64
        }
      }
    }
    return BackupPayloadFormat.UNKNOWN
  }

  internal fun encryptBytesWithMyEncDbEnvelope(plainSqliteBytes: ByteArray): ByteArray {
    val iv = ByteArray(MYENCDB_GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, deriveMyEncDbSecretKey(), GCMParameterSpec(MYENCDB_GCM_TAG_BITS, iv))
    val encrypted = cipher.doFinal(plainSqliteBytes)
    val prefix = MYENCDB_AES_V1_HEADER.toByteArray(Charsets.US_ASCII)
    return ByteArray(prefix.size + iv.size + encrypted.size).apply {
      System.arraycopy(prefix, 0, this, 0, prefix.size)
      System.arraycopy(iv, 0, this, prefix.size, iv.size)
      System.arraycopy(encrypted, 0, this, prefix.size + iv.size, encrypted.size)
    }
  }

  private fun resolveRestorableSqliteFile(
    context: Context,
    sourceFile: File,
    detectedFormat: BackupPayloadFormat,
    tempFilesToClean: MutableList<File>,
    depth: Int = 0,
  ): File {
    require(depth <= 3) { "تعذر فك تغليف ملف النسخة الاحتياطية" }
    val sqliteMagic = SQLITE_HEADER.toByteArray(Charsets.US_ASCII)

    return when (detectedFormat) {
      BackupPayloadFormat.RAW_SQLITE -> sourceFile

      BackupPayloadFormat.EMBEDDED_SQLITE -> {
        val allBytes = sourceFile.readBytes()
        val idx = indexOfBytes(allBytes, sqliteMagic)
        require(idx >= 0) { "تعذر تحديد بداية بيانات SQLite داخل الملف" }
        createTempExtractedFile(context, tempFilesToClean).apply {
          writeBytes(allBytes.copyOfRange(idx, allBytes.size))
        }
      }

      BackupPayloadFormat.GZIP -> {
        val outFile = createTempExtractedFile(context, tempFilesToClean)
        GZIPInputStream(sourceFile.inputStream().buffered()).use { gzip ->
          outFile.outputStream().buffered().use { out ->
            gzip.copyTo(out)
          }
        }
        val innerFmt = detectBackupFormat(outFile)
        require(innerFmt != BackupPayloadFormat.UNKNOWN) {
          "الملف المضغوط (GZIP) لا يحتوي على قاعدة بيانات صالحة"
        }
        resolveRestorableSqliteFile(context, outFile, innerFmt, tempFilesToClean, depth + 1)
      }

      BackupPayloadFormat.ZIP -> {
        var matchedFile: File? = null
        ZipInputStream(sourceFile.inputStream().buffered()).use { zip ->
          var entry = zip.nextEntry
          while (entry != null) {
            if (!entry.isDirectory) {
              val candidate = createTempExtractedFile(context, tempFilesToClean)
              candidate.outputStream().buffered().use { out ->
                zip.copyTo(out)
              }
              val fmt = detectBackupFormat(candidate)
              if (fmt != BackupPayloadFormat.UNKNOWN) {
                matchedFile = resolveRestorableSqliteFile(context, candidate, fmt, tempFilesToClean, depth + 1)
                break
              }
            }
            zip.closeEntry()
            entry = zip.nextEntry
          }
        }
        matchedFile ?: throw IllegalArgumentException(
          "الأرشيف المحدد (.zip) لا يحتوي على ملف قاعدة بيانات صالح"
        )
      }

      BackupPayloadFormat.BASE64 -> {
        val decoded = Base64.decode(sourceFile.readText(Charsets.US_ASCII).trim(), Base64.DEFAULT)
        val outFile = createTempExtractedFile(context, tempFilesToClean).apply { writeBytes(decoded) }
        val innerFmt = detectBackupFormat(outFile)
        require(innerFmt != BackupPayloadFormat.UNKNOWN) {
          "بيانات النسخة المرمزة غير صالحة للاسترجاع"
        }
        resolveRestorableSqliteFile(context, outFile, innerFmt, tempFilesToClean, depth + 1)
      }

      BackupPayloadFormat.MYENCDB -> {
        val allBytes = sourceFile.readBytes()
        val unwrapped = tryUnwrapMyEncDbBytes(allBytes)
        if (unwrapped != null) {
          val outFile = createTempExtractedFile(context, tempFilesToClean).apply { writeBytes(unwrapped) }
          val innerFmt = detectBackupFormat(outFile)
          if (innerFmt != BackupPayloadFormat.UNKNOWN && innerFmt != BackupPayloadFormat.MYENCDB) {
            return resolveRestorableSqliteFile(context, outFile, innerFmt, tempFilesToClean, depth + 1)
          }
        }
        throw IllegalArgumentException(
          "تم التعرف على صيغة النسخة المشفرة (MYENCDB)، لكن مفتاح التشفير الخاص بها لا يتطابق مع مفتاح التشفير المعتمد في هذا الإصدار. يرجى استخدام نسخة (.db) غير مشفرة أو نسخة مشفرة ومصدرة عبر مدير النسخ الاحتياطي للتطبيق."
        )
      }

      BackupPayloadFormat.UNKNOWN -> throw IllegalArgumentException(
        "الملف المحدد ليس نسخة احتياطية صالحة لتطبيق مدونة الكامل"
      )
    }
  }

  private fun tryUnwrapMyEncDbBytes(allBytes: ByteArray): ByteArray? {
    val sqliteMagic = SQLITE_HEADER.toByteArray(Charsets.US_ASCII)
    val v1Prefix = MYENCDB_AES_V1_HEADER.toByteArray(Charsets.US_ASCII)

    // 1. فك التشفير بصيغة التطبيق (MYENCDB1 + IV + AES-GCM)
    if (startsWithBytes(allBytes, v1Prefix) && allBytes.size > v1Prefix.size + MYENCDB_GCM_IV_BYTES + 16) {
      val ivStart = v1Prefix.size
      val cipherStart = ivStart + MYENCDB_GCM_IV_BYTES
      val iv = allBytes.copyOfRange(ivStart, cipherStart)
      val cipherText = allBytes.copyOfRange(cipherStart, allBytes.size)
      val decrypted = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveMyEncDbSecretKey(), GCMParameterSpec(MYENCDB_GCM_TAG_BITS, iv))
        cipher.doFinal(cipherText)
      }.getOrNull()
      if (decrypted != null && decrypted.size >= 16) {
        return decrypted
      }
    }

    // 2. البحث عن ترويسة SQLite مباشرة بعد ترويسة MYENCDB
    val embeddedIdx = indexOfBytes(allBytes, sqliteMagic, maxSearchBytes = 65_536)
    if (embeddedIdx >= 0) {
      return allBytes.copyOfRange(embeddedIdx, allBytes.size)
    }

    // 3. فحص وجود ضغط GZIP أو ZIP بعد ترويسة MYENCDB (عند إزاحة 7 إلى 128 بايت)
    val magicLen = MYENCDB_HEADER.length
    val maxOffset = minOf(allBytes.size - 16, 128)
    for (offset in magicLen..maxOffset) {
      if (allBytes[offset] == 0x1F.toByte() && allBytes[offset + 1] == 0x8B.toByte()) {
        val gunzipped = runCatching {
          GZIPInputStream(ByteArrayInputStream(allBytes, offset, allBytes.size - offset)).use { it.readBytes() }
        }.getOrNull()
        if (gunzipped != null && gunzipped.size >= 16) return gunzipped
      }
      if (allBytes[offset] == 0x50.toByte() &&
        allBytes[offset + 1] == 0x4B.toByte() &&
        allBytes[offset + 2] == 0x03.toByte() &&
        allBytes[offset + 3] == 0x04.toByte()
      ) {
        return allBytes.copyOfRange(offset, allBytes.size)
      }
    }

    // 4. فحص ترميز Base64 بعد ترويسة MYENCDB
    if (allBytes.size > magicLen + 20) {
      val tailText = runCatching {
        String(allBytes, magicLen, allBytes.size - magicLen, Charsets.US_ASCII).trim()
      }.getOrNull()
      if (!tailText.isNullOrBlank()) {
        val decoded = runCatching { Base64.decode(tailText, Base64.DEFAULT) }.getOrNull()
        if (decoded != null && decoded.size >= 16 &&
          detectBackupFormatFromBytes(decoded) != BackupPayloadFormat.UNKNOWN
        ) {
          return decoded
        }
      }
    }
    return null
  }

  private fun deriveMyEncDbSecretKey(): SecretKeySpec {
    val digest = MessageDigest.getInstance("SHA-256")
      .digest("ModawenAlKamel::MYENCDB::BackupKeyV1".toByteArray(Charsets.UTF_8))
    return SecretKeySpec(digest, "AES")
  }

  private fun createTempExtractedFile(
    context: Context,
    tracker: MutableList<File>,
  ): File {
    return File(
      context.cacheDir,
      "resolved_restore_${System.currentTimeMillis()}_${tracker.size}$BACKUP_EXTENSION",
    ).also { tracker += it }
  }

  private fun readSampleBytes(file: File, maxBytes: Int): ByteArray {
    val size = minOf(file.length(), maxBytes.toLong()).toInt()
    val buffer = ByteArray(size)
    file.inputStream().use { input ->
      var readTotal = 0
      while (readTotal < size) {
        val count = input.read(buffer, readTotal, size - readTotal)
        if (count <= 0) break
        readTotal += count
      }
      return if (readTotal == size) buffer else buffer.copyOf(readTotal)
    }
  }

  private fun startsWithBytes(data: ByteArray, prefix: ByteArray): Boolean {
    if (data.size < prefix.size) return false
    for (i in prefix.indices) {
      if (data[i] != prefix[i]) return false
    }
    return true
  }

  private fun indexOfBytes(
    data: ByteArray,
    needle: ByteArray,
    maxSearchBytes: Int = data.size,
  ): Int {
    val limit = minOf(data.size, maxSearchBytes) - needle.size
    if (limit < 0) return -1
    for (i in 0..limit) {
      var match = true
      for (j in needle.indices) {
        if (data[i + j] != needle[j]) {
          match = false
          break
        }
      }
      if (match) return i
    }
    return -1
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
