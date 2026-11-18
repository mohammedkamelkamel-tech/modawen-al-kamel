package com.example.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

sealed interface DriveAuthResult {
  data class Authorized(val accessToken: String) : DriveAuthResult
  data class NeedsUserConsent(val pendingIntent: PendingIntent) : DriveAuthResult
  data class Failed(
    val reasonAr: String,
    val isRecoverableOffline: Boolean = false,
  ) : DriveAuthResult
}

data class DriveFolderInfo(
  val id: String,
  val name: String,
  val newlyCreated: Boolean,
)

data class DriveRemoteFile(
  val id: String,
  val name: String,
  val sizeBytes: Long,
  val modifiedTimeMillis: Long,
)

data class DriveUploadOutcome(
  val fileId: String,
  val fileName: String,
  val folderId: String,
  val folderName: String,
  val updatedExisting: Boolean,
)

sealed interface DriveOperationResult<out T> {
  data class Success<T>(val data: T) : DriveOperationResult<T>
  data class Failure(
    val reasonAr: String,
    val isAuthError: Boolean = false,
    val isNetworkError: Boolean = false,
  ) : DriveOperationResult<Nothing>
}

/**
 * عميل Google Drive REST API v3 المباشر لرفع النسخ الاحتياطية وإنشاء مجلد التطبيق تلقائياً:
 * - الحصول على Access Token عبر AuthorizationClient (Google Identity)
 * - التحقق التلقائي من وجود مجلد «Modawen Al-Kamel» في Google Drive أو إنشاؤه عند الربط/المزامنة
 * - رفع النسخ الاحتياطية اليومية والساعية مباشرة إلى المجلد السحابي مع استعراضها واستعادتها
 */
object GoogleDriveRestClient {

  const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
  const val APP_DRIVE_FOLDER_NAME = "Modawen Al-Kamel"
  const val APP_DRIVE_FOLDER_DISPLAY_AR = "Modawen Al-Kamel (مدونة الكامل)"

  private const val DRIVE_FILES_ENDPOINT = "https://www.googleapis.com/drive/v3/files"
  private const val DRIVE_UPLOAD_ENDPOINT = "https://www.googleapis.com/upload/drive/v3/files"
  private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
  private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  private val SQLITE_DB_MEDIA_TYPE = DatabaseBackupManager.BACKUP_MIME_TYPE.toMediaType()

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(90, TimeUnit.SECONDS)
      .build()
  }

  fun buildAuthorizationRequest(accountEmail: String? = null): AuthorizationRequest {
    val scopes = listOf(
      Scope(DRIVE_FILE_SCOPE),
      Scope("email"),
    )
    val builder = AuthorizationRequest.builder()
      .setRequestedScopes(scopes)
    val cleanEmail = accountEmail?.trim().orEmpty()
    if (cleanEmail.isNotEmpty() && cleanEmail.contains("@")) {
      builder.setAccount(Account(cleanEmail, "com.google"))
    }
    return builder.build()
  }

  suspend fun authorize(
    context: Context,
    accountEmail: String? = null,
  ): DriveAuthResult = withContext(Dispatchers.IO) {
    try {
      val client = Identity.getAuthorizationClient(context)
      val result = runCatching {
        Tasks.await(client.authorize(buildAuthorizationRequest(accountEmail)), 20, TimeUnit.SECONDS)
      }.getOrElse { firstErr ->
        // في حال عدم تطابق الحساب المحدد مع حسابات الجهاز المسجلة، نحاول بدون تقييد الحساب
        if (!accountEmail.isNullOrBlank()) {
          Tasks.await(client.authorize(buildAuthorizationRequest(null)), 20, TimeUnit.SECONDS)
        } else {
          throw firstErr
        }
      }

      val pendingIntent = result.pendingIntent
      val token = result.accessToken
      when {
        result.hasResolution() && pendingIntent != null -> {
          DriveAuthResult.NeedsUserConsent(pendingIntent)
        }
        !token.isNullOrBlank() -> {
          AutoBackupPreferences.setDriveAuthorized(context, true)
          DriveAuthResult.Authorized(token)
        }
        else -> {
          DriveAuthResult.Failed("لم يرجع Google Drive رمز وصول صالح. يرجى إعادة ربط وتفويض الحساب.")
        }
      }
    } catch (err: Exception) {
      val apiEx = (err as? ApiException) ?: (err.cause as? ApiException)
      if (apiEx != null) {
        mapAuthorizationApiException(apiEx)
      } else if (err is IOException || err.cause is IOException) {
        DriveAuthResult.Failed(
          reasonAr = "تعذر تفويض Google Drive لعدم توفر اتصال مستقر بالإنترنت.",
          isRecoverableOffline = true,
        )
      } else {
        DriveAuthResult.Failed(
          reasonAr = "تعذر الحصول على صلاحية Google Drive: ${err.localizedMessage ?: "خطأ غير متوقع"}",
        )
      }
    }
  }

  fun extractAccessTokenFromIntent(context: Context, intent: Intent?): Result<String> {
    if (intent == null) {
      return Result.failure(IllegalStateException("لم يتم استلام نتيجة التفويض من Google"))
    }
    return runCatching {
      val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)
      val token = authResult.accessToken
      if (token.isNullOrBlank()) {
        throw IllegalStateException("لم يتم منح رمز الوصول إلى Google Drive")
      }
      AutoBackupPreferences.setDriveAuthorized(context, true)
      token
    }
  }

  suspend fun ensureAppFolderExists(
    accessToken: String,
    folderName: String = APP_DRIVE_FOLDER_NAME,
    cachedFolderId: String? = null,
  ): DriveOperationResult<DriveFolderInfo> = withContext(Dispatchers.IO) {
    try {
      if (!cachedFolderId.isNullOrBlank()) {
        val verifyReq = Request.Builder()
          .url("$DRIVE_FILES_ENDPOINT/$cachedFolderId?fields=id,name,trashed")
          .header("Authorization", "Bearer $accessToken")
          .get()
          .build()
        httpClient.newCall(verifyReq).execute().use { response ->
          val bodyText = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            val obj = JSONObject(bodyText)
            if (!obj.optBoolean("trashed", false)) {
              val id = obj.optString("id")
              val name = obj.optString("name", folderName)
              if (id.isNotBlank()) {
                return@withContext DriveOperationResult.Success(
                  DriveFolderInfo(id = id, name = name, newlyCreated = false)
                )
              }
            }
          } else if (response.code == 401 || response.code == 403) {
            return@withContext mapHttpFailure(response.code, bodyText)
          }
        }
      }

      val escapedName = escapeDriveQueryValue(folderName)
      val query = "name = '$escapedName' and mimeType = '$FOLDER_MIME_TYPE' and trashed = false"
      val encodedQ = URLEncoder.encode(query, Charsets.UTF_8.name())
      val searchUrl = "$DRIVE_FILES_ENDPOINT?q=$encodedQ&spaces=drive&fields=files(id,name)&pageSize=5"

      val searchReq = Request.Builder()
        .url(searchUrl)
        .header("Authorization", "Bearer $accessToken")
        .get()
        .build()

      httpClient.newCall(searchReq).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext mapHttpFailure(response.code, bodyText)
        }
        val existingId = parseFolderIdFromSearchJson(bodyText)
        if (!existingId.isNullOrBlank()) {
          return@withContext DriveOperationResult.Success(
            DriveFolderInfo(id = existingId, name = folderName, newlyCreated = false)
          )
        }
      }

      val metadataJson = buildCreateFolderJson(folderName)
      val createReq = Request.Builder()
        .url("$DRIVE_FILES_ENDPOINT?fields=id,name")
        .header("Authorization", "Bearer $accessToken")
        .post(metadataJson.toRequestBody(JSON_MEDIA_TYPE))
        .build()

      httpClient.newCall(createReq).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext mapHttpFailure(response.code, bodyText)
        }
        val createdObj = JSONObject(bodyText)
        val createdId = createdObj.optString("id")
        if (createdId.isBlank()) {
          return@withContext DriveOperationResult.Failure(
            reasonAr = "أعاد Google Drive استجابة بدون معرف للمجلد الجديد «$folderName»."
          )
        }
        DriveOperationResult.Success(
          DriveFolderInfo(
            id = createdId,
            name = createdObj.optString("name", folderName),
            newlyCreated = true,
          )
        )
      }
    } catch (io: IOException) {
      DriveOperationResult.Failure(
        reasonAr = "فشل التحقق من مجلد «$folderName» في Google Drive بسبب انقطاع الإنترنت: ${io.localizedMessage ?: "خطأ شبكة"}",
        isNetworkError = true,
      )
    } catch (e: Exception) {
      DriveOperationResult.Failure(
        reasonAr = "خطأ أثناء إنشاء مجلد «$folderName» في Google Drive: ${e.localizedMessage ?: "خطأ غير متوقع"}",
      )
    }
  }

  suspend fun uploadBackupFile(
    accessToken: String,
    folderId: String,
    folderName: String = APP_DRIVE_FOLDER_NAME,
    sourceFile: File,
  ): DriveOperationResult<DriveUploadOutcome> = withContext(Dispatchers.IO) {
    if (!sourceFile.exists() || sourceFile.length() == 0L) {
      return@withContext DriveOperationResult.Failure("ملف النسخة الاحتياطية غير صالح أو غير موجود للرفع.")
    }

    val targetDbName = DatabaseBackupManager.ensureDbFileName(sourceFile.name)

    try {
      val existingFileId = findExistingFileInFolder(
        accessToken = accessToken,
        folderId = folderId,
        fileName = targetDbName,
      )

      val metadataJson = if (existingFileId != null) {
        JSONObject().apply {
          put("name", targetDbName)
          put("mimeType", DatabaseBackupManager.BACKUP_MIME_TYPE)
        }.toString()
      } else {
        buildUploadMetadataJson(fileName = targetDbName, parentFolderId = folderId)
      }

      val multipartBody = MultipartBody.Builder()
        .setType("multipart/related".toMediaType())
        .addPart(metadataJson.toRequestBody(JSON_MEDIA_TYPE))
        .addPart(sourceFile.asRequestBody(SQLITE_DB_MEDIA_TYPE))
        .build()

      val requestBuilder = Request.Builder()
        .header("Authorization", "Bearer $accessToken")

      val request = if (existingFileId != null) {
        requestBuilder
          .url("$DRIVE_UPLOAD_ENDPOINT/$existingFileId?uploadType=multipart&fields=id,name")
          .patch(multipartBody)
          .build()
      } else {
        requestBuilder
          .url("$DRIVE_UPLOAD_ENDPOINT?uploadType=multipart&fields=id,name")
          .post(multipartBody)
          .build()
      }

      httpClient.newCall(request).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext mapHttpFailure(response.code, bodyText)
        }
        val obj = JSONObject(bodyText)
        val fileId = obj.optString("id")
        if (fileId.isBlank()) {
          return@withContext DriveOperationResult.Failure("تم الرفع دون الحصول على معرف الملف من Google Drive.")
        }
        DriveOperationResult.Success(
          DriveUploadOutcome(
            fileId = fileId,
            fileName = DatabaseBackupManager.ensureDbFileName(obj.optString("name", targetDbName)),
            folderId = folderId,
            folderName = folderName,
            updatedExisting = existingFileId != null,
          )
        )
      }
    } catch (io: IOException) {
      DriveOperationResult.Failure(
        reasonAr = "فشل رفع النسخة «${sourceFile.name}» إلى Google Drive بسبب انقطاع الإنترنت: ${io.localizedMessage ?: "خطأ شبكة"}",
        isNetworkError = true,
      )
    } catch (e: Exception) {
      DriveOperationResult.Failure(
        reasonAr = "خطأ أثناء رفع النسخة إلى Google Drive: ${e.localizedMessage ?: "خطأ غير متوقع"}",
      )
    }
  }

  suspend fun listBackupsInFolder(
    accessToken: String,
    folderId: String,
  ): DriveOperationResult<List<DriveRemoteFile>> = withContext(Dispatchers.IO) {
    try {
      val query = "'$folderId' in parents and trashed = false"
      val encodedQ = URLEncoder.encode(query, Charsets.UTF_8.name())
      val url =
        "$DRIVE_FILES_ENDPOINT?q=$encodedQ&orderBy=modifiedTime desc&pageSize=30&fields=files(id,name,size,modifiedTime)"
      val request = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $accessToken")
        .get()
        .build()

      httpClient.newCall(request).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          return@withContext mapHttpFailure(response.code, bodyText)
        }
        DriveOperationResult.Success(parseRemoteFilesJson(bodyText))
      }
    } catch (io: IOException) {
      DriveOperationResult.Failure(
        reasonAr = "تعذر جلب قائمة النسخ من Google Drive لعدم توفر الإنترنت.",
        isNetworkError = true,
      )
    } catch (e: Exception) {
      DriveOperationResult.Failure(
        reasonAr = "تعذر قراءة ملفات مجلد Google Drive: ${e.localizedMessage ?: "خطأ"}",
      )
    }
  }

  suspend fun downloadFile(
    accessToken: String,
    fileId: String,
    destinationFile: File,
  ): DriveOperationResult<File> = withContext(Dispatchers.IO) {
    try {
      val request = Request.Builder()
        .url("$DRIVE_FILES_ENDPOINT/$fileId?alt=media")
        .header("Authorization", "Bearer $accessToken")
        .get()
        .build()

      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val bodyText = response.body?.string().orEmpty()
          return@withContext mapHttpFailure(response.code, bodyText)
        }
        val body = response.body ?: return@withContext DriveOperationResult.Failure(
          "الملف المحدد على Google Drive فارغ."
        )
        destinationFile.parentFile?.mkdirs()
        body.byteStream().use { input ->
          destinationFile.outputStream().use { output ->
            input.copyTo(output)
          }
        }
        DriveOperationResult.Success(destinationFile)
      }
    } catch (io: IOException) {
      DriveOperationResult.Failure(
        reasonAr = "فشل تنزيل النسخة من Google Drive بسبب انقطاع الإنترنت.",
        isNetworkError = true,
      )
    } catch (e: Exception) {
      DriveOperationResult.Failure(
        reasonAr = "تعذر تنزيل ملف النسخة الاحتياطية: ${e.localizedMessage ?: "خطأ"}",
      )
    }
  }

  private fun findExistingFileInFolder(
    accessToken: String,
    folderId: String,
    fileName: String,
  ): String? {
    val escaped = escapeDriveQueryValue(fileName)
    val query = "'$folderId' in parents and name = '$escaped' and trashed = false"
    val encodedQ = URLEncoder.encode(query, Charsets.UTF_8.name())
    val req = Request.Builder()
      .url("$DRIVE_FILES_ENDPOINT?q=$encodedQ&fields=files(id,name)&pageSize=1")
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    return runCatching {
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        parseFolderIdFromSearchJson(resp.body?.string().orEmpty())
      }
    }.getOrNull()
  }

  internal fun buildCreateFolderJson(folderName: String): String {
    return JSONObject().apply {
      put("name", folderName)
      put("mimeType", FOLDER_MIME_TYPE)
    }.toString()
  }

  internal fun buildUploadMetadataJson(fileName: String, parentFolderId: String): String {
    return JSONObject().apply {
      put("name", DatabaseBackupManager.ensureDbFileName(fileName))
      put("mimeType", DatabaseBackupManager.BACKUP_MIME_TYPE)
      put("parents", JSONArray().apply { put(parentFolderId) })
    }.toString()
  }

  internal fun parseFolderIdFromSearchJson(jsonText: String): String? {
    if (jsonText.isBlank()) return null
    return runCatching {
      val files = JSONObject(jsonText).optJSONArray("files") ?: return null
      if (files.length() == 0) return null
      files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
    }.getOrNull()
  }

  internal fun parseRemoteFilesJson(jsonText: String): List<DriveRemoteFile> {
    if (jsonText.isBlank()) return emptyList()
    return runCatching {
      val files = JSONObject(jsonText).optJSONArray("files") ?: return emptyList()
      val list = mutableListOf<DriveRemoteFile>()
      for (i in 0 until files.length()) {
        val obj = files.getJSONObject(i)
        val id = obj.optString("id")
        val name = obj.optString("name")
        if (id.isBlank() || name.isBlank()) continue
        if (!DatabaseBackupManager.isRestorableBackupFileName(name)) {
          continue
        }
        val size = obj.optString("size", "0").toLongOrNull() ?: obj.optLong("size", 0L)
        val modified = parseRfc3339Millis(obj.optString("modifiedTime"))
        list += DriveRemoteFile(
          id = id,
          name = name,
          sizeBytes = size,
          modifiedTimeMillis = modified,
        )
      }
      list
    }.getOrDefault(emptyList())
  }

  internal fun parseRfc3339Millis(raw: String): Long {
    if (raw.isBlank()) return 0L
    val patterns = listOf(
      "yyyy-MM-dd'T'HH:mm:ss.SSSX",
      "yyyy-MM-dd'T'HH:mm:ssX",
      "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
      "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )
    for (pattern in patterns) {
      val parsed = runCatching {
        SimpleDateFormat(pattern, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }.parse(raw)?.time
      }.getOrNull()
      if (parsed != null) return parsed
    }
    return 0L
  }

  internal fun mapHttpFailure(code: Int, bodyText: String): DriveOperationResult.Failure {
    val apiMessage = runCatching {
      JSONObject(bodyText).optJSONObject("error")?.optString("message").orEmpty()
    }.getOrDefault("")
    val detailSuffix = if (apiMessage.isNotBlank()) " ($apiMessage)" else ""
    return when (code) {
      401 -> DriveOperationResult.Failure(
        reasonAr = "انتهت صلاحية تفويض Google Drive أو لم يتم المصادقة (HTTP 401)$detailSuffix. يرجى إعادة ربط وتفويض الحساب.",
        isAuthError = true,
      )
      403 -> DriveOperationResult.Failure(
        reasonAr = "صلاحيات الوصول إلى Google Drive مرفوضة أو غير مكتملة (HTTP 403)$detailSuffix.",
        isAuthError = true,
      )
      404 -> DriveOperationResult.Failure(
        reasonAr = "المجلد أو الملف المطلوب غير موجود على Google Drive (HTTP 404)$detailSuffix.",
      )
      429, in 500..599 -> DriveOperationResult.Failure(
        reasonAr = "خادم Google Drive غير متاح مؤقتاً (HTTP $code)$detailSuffix. ستُعاد المحاولة تلقائياً.",
        isNetworkError = true,
      )
      else -> DriveOperationResult.Failure(
        reasonAr = "فشل الاتصال بـ Google Drive (رمز HTTP $code)$detailSuffix.",
      )
    }
  }

  private fun mapAuthorizationApiException(apiEx: ApiException): DriveAuthResult.Failed {
    return when (apiEx.statusCode) {
      CommonStatusCodes.NETWORK_ERROR,
      CommonStatusCodes.TIMEOUT -> DriveAuthResult.Failed(
        reasonAr = "تعذر تفويض حساب Google Drive لعدم توفر اتصال بالإنترنت (رمز ${apiEx.statusCode}).",
        isRecoverableOffline = true,
      )
      CommonStatusCodes.SIGN_IN_REQUIRED -> DriveAuthResult.Failed(
        reasonAr = "يلزم تسجيل الدخول وتفويض صلاحيات Google Drive من شاشة مزامنة جوجل درايف.",
      )
      CommonStatusCodes.DEVELOPER_ERROR -> DriveAuthResult.Failed(
        reasonAr = "تعذر إتمام تفويض Google OAuth: يرجى التأكد من تفعيل Drive API وتسجيل بصمة SHA-1 في مشروع Google Cloud أو ربط مجلد Drive السحابي الدائم (SAF).",
      )
      CommonStatusCodes.API_NOT_CONNECTED,
      CommonStatusCodes.SERVICE_VERSION_UPDATE_REQUIRED -> DriveAuthResult.Failed(
        reasonAr = "خدمات Google Play غير محدثة أو غير متصلة على هذا الجهاز (رمز ${apiEx.statusCode}).",
      )
      else -> DriveAuthResult.Failed(
        reasonAr = "فشل تفويض Google Drive (رمز ${apiEx.statusCode}): ${apiEx.localizedMessage ?: "خطأ"}",
      )
    }
  }

  private fun escapeDriveQueryValue(value: String): String {
    return value.replace("\\", "\\\\").replace("'", "\\'")
  }
}
