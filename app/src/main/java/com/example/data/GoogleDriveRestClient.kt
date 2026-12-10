package com.example.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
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
  data class NeedsUserConsent(
    val pendingIntent: PendingIntent? = null,
    val fallbackSignInIntent: Intent? = null,
    val isFallbackRecoverableConsent: Boolean = false,
    val resolvedEmail: String? = null,
  ) : DriveAuthResult
  data class Failed(
    val reasonAr: String,
    val isRecoverableOffline: Boolean = false,
    val isOAuthConfigError: Boolean = false,
  ) : DriveAuthResult
}

sealed interface GoogleSignInTokenResult {
  data class Success(val accessToken: String, val email: String?) : GoogleSignInTokenResult
  data class RecoverableConsentNeeded(val intent: Intent, val email: String?) : GoogleSignInTokenResult
  data class Failure(
    val reasonAr: String,
    val isCancelled: Boolean = false,
    val isTransientNetworkError: Boolean = false,
    val isOAuthConfigError: Boolean = false,
  ) : GoogleSignInTokenResult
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
  private const val DRIVE_ABOUT_ENDPOINT = "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)"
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
    val scopes = listOf(Scope(DRIVE_FILE_SCOPE))
    val builder = AuthorizationRequest.builder()
      .setRequestedScopes(scopes)
    val cleanEmail = accountEmail?.trim().orEmpty()
    if (cleanEmail.isNotEmpty() && cleanEmail.contains("@")) {
      builder.setAccount(Account(cleanEmail, "com.google"))
    }
    return builder.build()
  }

  @Suppress("DEPRECATION")
  fun buildGoogleSignInOptions(accountEmail: String? = null): GoogleSignInOptions {
    val builder = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
      .requestEmail()
      .requestScopes(Scope(DRIVE_FILE_SCOPE))
    val cleanEmail = accountEmail?.trim().orEmpty()
    if (cleanEmail.isNotEmpty() && cleanEmail.contains("@")) {
      builder.setAccountName(cleanEmail)
    }
    return builder.build()
  }

  @Suppress("DEPRECATION")
  fun buildGoogleSignInIntent(context: Context, accountEmail: String? = null): Intent? {
    return runCatching {
      GoogleSignIn.getClient(context, buildGoogleSignInOptions(accountEmail)).signInIntent
    }.getOrNull()
  }

  suspend fun authorize(
    context: Context,
    accountEmail: String? = null,
    forceRefresh: Boolean = false,
  ): DriveAuthResult = withContext(Dispatchers.IO) {
    val effectiveEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() }
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)

    if (!forceRefresh) {
      val cachedToken = DriveAuthTokenManager.getValidCachedToken(
        context = context,
        expectedEmail = effectiveEmail,
      )
      if (!cachedToken.isNullOrBlank()) {
        AutoBackupPreferences.setDriveAuthorized(context, true)
        return@withContext DriveAuthResult.Authorized(cachedToken)
      }
    }

    var pendingIntent: PendingIntent? = null
    var authClientError: Exception? = null

    try {
      val client = Identity.getAuthorizationClient(context)
      val result = runCatching {
        Tasks.await(client.authorize(buildAuthorizationRequest(effectiveEmail)), 20, TimeUnit.SECONDS)
      }.getOrElse { firstErr ->
        if (isTransientNetworkOrServiceError(firstErr)) {
          throw firstErr
        }
        // في حال عدم تطابق الحساب المحدد مع حسابات الجهاز المسجلة، نحاول بدون تقييد الحساب
        if (!effectiveEmail.isNullOrBlank()) {
          Tasks.await(client.authorize(buildAuthorizationRequest(null)), 20, TimeUnit.SECONDS)
        } else {
          throw firstErr
        }
      }

      pendingIntent = result.pendingIntent
      val token = result.accessToken
      if (!result.hasResolution() && !token.isNullOrBlank()) {
        val resolvedEmail = effectiveEmail
          ?: resolveLastSignedInEmail(context)
          ?: fetchAuthorizedAccountEmail(token)
        DriveAuthTokenManager.saveToken(
          context = context,
          accessToken = token,
          accountEmail = resolvedEmail,
          grantMethod = "AUTHORIZATION_CLIENT",
        )
        return@withContext DriveAuthResult.Authorized(token)
      }
    } catch (err: Exception) {
      authClientError = err
      val apiEx = findApiException(err)
      if (apiEx != null && isTransientApiStatusCode(apiEx.statusCode)) {
        return@withContext mapAuthorizationApiException(apiEx, context)
      }
      if (isTransientNetworkOrServiceError(err)) {
        return@withContext DriveAuthResult.Failed(
          reasonAr = "تعذر تفويض Google Drive مؤقتاً لعدم توفر اتصال مستقر أو تأخر الاستجابة. ستُعاد المحاولة تلقائياً.",
          isRecoverableOffline = true,
        )
      }
    }

    // محاولة الاسترجاع أو التجديد الصامت عبر GoogleSignIn / GoogleAuthUtil للخلفية وإعادة التشغيل
    val silentOutcome = tryAcquireSilentTokenViaGoogleSignInOrAuthUtil(context, effectiveEmail)
    if (silentOutcome.accessToken != null) {
      val resolvedEmail = silentOutcome.resolvedEmail
        ?: effectiveEmail
        ?: fetchAuthorizedAccountEmail(silentOutcome.accessToken)
      DriveAuthTokenManager.saveToken(
        context = context,
        accessToken = silentOutcome.accessToken,
        accountEmail = resolvedEmail,
        grantMethod = silentOutcome.methodName,
      )
      return@withContext DriveAuthResult.Authorized(silentOutcome.accessToken)
    }

    if (silentOutcome.transientNetworkError) {
      return@withContext DriveAuthResult.Failed(
        reasonAr = silentOutcome.transientErrorReasonAr
          ?: "تعذر تجديد تفويض Google Drive مؤقتاً بسبب الشبكة. ستُعاد المحاولة تلقائياً دون فقدان التفويض.",
        isRecoverableOffline = true,
      )
    }

    val apiEx = authClientError?.let { findApiException(it) }
    if (apiEx != null && isOAuthConfigurationStatusCode(apiEx.statusCode)) {
      return@withContext mapAuthorizationApiException(apiEx, context)
    }

    if (pendingIntent != null || silentOutcome.recoverableIntent != null) {
      val hasRecoverable = silentOutcome.recoverableIntent != null
      return@withContext DriveAuthResult.NeedsUserConsent(
        pendingIntent = pendingIntent,
        fallbackSignInIntent = silentOutcome.recoverableIntent ?: buildGoogleSignInIntent(context, null),
        isFallbackRecoverableConsent = hasRecoverable,
        resolvedEmail = silentOutcome.resolvedEmail ?: effectiveEmail,
      )
    }

    if (apiEx != null) {
      if (apiEx.statusCode == CommonStatusCodes.SIGN_IN_REQUIRED ||
        apiEx.statusCode == CommonStatusCodes.RESOLUTION_REQUIRED
      ) {
        val signInIntent = buildGoogleSignInIntent(context, null)
        if (signInIntent != null) {
          return@withContext DriveAuthResult.NeedsUserConsent(
            pendingIntent = null,
            fallbackSignInIntent = signInIntent,
            isFallbackRecoverableConsent = false,
            resolvedEmail = effectiveEmail,
          )
        }
      }
      return@withContext mapAuthorizationApiException(apiEx, context)
    }

    val fallbackSignIn = buildGoogleSignInIntent(context, null)
    if (fallbackSignIn != null && authClientError == null) {
      return@withContext DriveAuthResult.NeedsUserConsent(
        pendingIntent = null,
        fallbackSignInIntent = fallbackSignIn,
        isFallbackRecoverableConsent = false,
        resolvedEmail = effectiveEmail,
      )
    }

    DriveAuthResult.Failed(
      reasonAr = authClientError?.localizedMessage?.let {
        "تعذر الحصول على صلاحية Google Drive: $it"
      } ?: "لم يرجع Google Drive رمز وصول صالح. يرجى إعادة ربط وتفويض الحساب.",
    )
  }

  suspend fun trySilentAuthorizationOnly(
    context: Context,
    accountEmail: String? = null,
  ): String? = withContext(Dispatchers.IO) {
    val effectiveEmail = accountEmail?.trim()?.takeIf { it.isNotBlank() }
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)
    val cached = DriveAuthTokenManager.getValidCachedToken(context, effectiveEmail)
    if (!cached.isNullOrBlank()) return@withContext cached

    val authClientToken = runCatching {
      val client = Identity.getAuthorizationClient(context)
      val firstRes = runCatching {
        Tasks.await(client.authorize(buildAuthorizationRequest(effectiveEmail)), 15, TimeUnit.SECONDS)
      }.getOrNull()
      val tokenFromFirst = if (firstRes != null && !firstRes.hasResolution()) firstRes.accessToken else null
      if (!tokenFromFirst.isNullOrBlank()) {
        tokenFromFirst
      } else if (!effectiveEmail.isNullOrBlank()) {
        val fallbackRes = Tasks.await(client.authorize(buildAuthorizationRequest(null)), 15, TimeUnit.SECONDS)
        if (!fallbackRes.hasResolution()) fallbackRes.accessToken else null
      } else {
        null
      }
    }.getOrNull()
    if (!authClientToken.isNullOrBlank()) {
      val resolvedEmail = effectiveEmail
        ?: resolveLastSignedInEmail(context)
        ?: fetchAuthorizedAccountEmail(authClientToken)
      DriveAuthTokenManager.saveToken(
        context = context,
        accessToken = authClientToken,
        accountEmail = resolvedEmail,
        grantMethod = "AUTHORIZATION_CLIENT",
      )
      return@withContext authClientToken
    }

    val silent = tryAcquireSilentTokenViaGoogleSignInOrAuthUtil(context, effectiveEmail)
    if (!silent.accessToken.isNullOrBlank()) {
      val resolvedEmail = silent.resolvedEmail
        ?: effectiveEmail
        ?: fetchAuthorizedAccountEmail(silent.accessToken)
      DriveAuthTokenManager.saveToken(
        context = context,
        accessToken = silent.accessToken,
        accountEmail = resolvedEmail,
        grantMethod = silent.methodName,
      )
      return@withContext silent.accessToken
    }
    null
  }

  @Suppress("DEPRECATION")
  suspend fun invalidateAccessToken(context: Context, staleToken: String?) = withContext(Dispatchers.IO) {
    DriveAuthTokenManager.invalidateAccessToken(context)
    if (!staleToken.isNullOrBlank()) {
      runCatching { GoogleAuthUtil.clearToken(context, staleToken) }
    }
  }

  suspend fun <T> executeWithAutoRefresh(
    context: Context,
    accountEmail: String? = null,
    block: suspend (accessToken: String) -> DriveOperationResult<T>,
  ): Pair<DriveAuthResult, DriveOperationResult<T>?> {
    val firstAuth = authorize(context, accountEmail, forceRefresh = false)
    if (firstAuth !is DriveAuthResult.Authorized) {
      return firstAuth to null
    }
    val firstOp = block(firstAuth.accessToken)
    if (firstOp is DriveOperationResult.Failure && firstOp.isAuthError) {
      invalidateAccessToken(context, firstAuth.accessToken)
      val refreshedAuth = authorize(context, accountEmail, forceRefresh = true)
      if (refreshedAuth !is DriveAuthResult.Authorized) {
        return refreshedAuth to firstOp
      }
      val retryOp = block(refreshedAuth.accessToken)
      return refreshedAuth to retryOp
    }
    return firstAuth to firstOp
  }

  fun extractAccessTokenFromIntent(
    context: Context,
    intent: Intent?,
    accountEmail: String? = null,
  ): Result<String> {
    if (intent == null) {
      return Result.failure(IllegalStateException("لم يتم استلام نتيجة التفويض من Google"))
    }
    return runCatching {
      val authResult = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)
      val token = authResult.accessToken
      if (token.isNullOrBlank()) {
        throw IllegalStateException("لم يتم منح رمز الوصول إلى Google Drive")
      }
      DriveAuthTokenManager.saveToken(
        context = context,
        accessToken = token,
        accountEmail = accountEmail,
        grantMethod = "AUTHORIZATION_CLIENT",
      )
      AutoBackupPreferences.clearDriveOfflineError(context)
      token
    }
  }

  fun extractFailureFromIntent(
    context: Context,
    intent: Intent?,
  ): DriveAuthResult.Failed? {
    if (intent == null) return null
    return try {
      Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)
      null
    } catch (apiEx: ApiException) {
      if (apiEx.statusCode == CommonStatusCodes.CANCELED || apiEx.statusCode == 12501) {
        null
      } else {
        mapAuthorizationApiException(apiEx, context)
      }
    } catch (_: Exception) {
      null
    }
  }

  @Suppress("DEPRECATION")
  suspend fun extractAccessTokenFromGoogleSignInResult(
    context: Context,
    intent: Intent?,
    fallbackEmail: String? = null,
  ): GoogleSignInTokenResult = withContext(Dispatchers.IO) {
    if (intent == null) {
      return@withContext GoogleSignInTokenResult.Failure(
        reasonAr = "لم يتم استلام نتيجة تسجيل الدخول من Google.",
        isCancelled = true,
      )
    }
    var resolvedEmail: String? = fallbackEmail?.trim()?.takeIf { it.isNotBlank() }
    try {
      val account = GoogleSignIn.getSignedInAccountFromIntent(intent).getResult(ApiException::class.java)
      val email = account.email?.trim()?.takeIf { it.isNotBlank() } ?: resolvedEmail
      resolvedEmail = email
      val androidAccount = account.account
        ?: email?.let { Account(it, "com.google") }
        ?: return@withContext GoogleSignInTokenResult.Failure(
          "تعذر تحديد حساب Google من نتيجة تسجيل الدخول."
        )
      val token = GoogleAuthUtil.getToken(context, androidAccount, "oauth2:$DRIVE_FILE_SCOPE")
      if (token.isBlank()) {
        return@withContext GoogleSignInTokenResult.Failure("لم يتم إصدار رمز وصول صالح من Google.")
      }
      val finalEmail = email ?: fetchAuthorizedAccountEmail(token)
      DriveAuthTokenManager.saveToken(
        context = context,
        accessToken = token,
        accountEmail = finalEmail,
        grantMethod = "GOOGLE_SIGN_IN",
      )
      AutoBackupPreferences.clearDriveOfflineError(context)
      GoogleSignInTokenResult.Success(accessToken = token, email = finalEmail)
    } catch (recoverable: UserRecoverableAuthException) {
      val recoverIntent = recoverable.intent
      if (recoverIntent != null) {
        GoogleSignInTokenResult.RecoverableConsentNeeded(recoverIntent, resolvedEmail)
      } else {
        GoogleSignInTokenResult.Failure("يتطلب الحساب منح صلاحية Google Drive يدوياً.")
      }
    } catch (apiEx: ApiException) {
      if (apiEx.statusCode == CommonStatusCodes.CANCELED || apiEx.statusCode == 12501) {
        GoogleSignInTokenResult.Failure(
          reasonAr = "تم إلغاء اختيار حساب Google أو منح صلاحية Google Drive.",
          isCancelled = true,
        )
      } else {
        val mapped = mapAuthorizationApiException(apiEx, context)
        GoogleSignInTokenResult.Failure(
          reasonAr = mapped.reasonAr,
          isCancelled = false,
          isTransientNetworkError = mapped.isRecoverableOffline,
          isOAuthConfigError = mapped.isOAuthConfigError,
        )
      }
    } catch (err: Exception) {
      val transient = isTransientNetworkOrServiceError(err)
      GoogleSignInTokenResult.Failure(
        reasonAr = if (transient) {
          "تعذر إتمام تفويض Google Drive مؤقتاً بسبب الاتصال بالإنترنت. يرجى المحاولة مجدداً."
        } else {
          "تعذر إتمام تفويض Google Drive: ${err.localizedMessage ?: "خطأ غير متوقع"}"
        },
        isCancelled = false,
        isTransientNetworkError = transient,
      )
    }
  }

  /**
   * إكمال استخراج وحفظ رمز الوصول بعد موافقة المستخدم داخل نافذة UserRecoverableAuthException
   * (نتيجة هذه النافذة ليست GoogleSignIn Intent وإنما تفويض مباشر للـ scope عبر GoogleAuthUtil).
   */
  @Suppress("DEPRECATION")
  suspend fun completeRecoverableConsentToken(
    context: Context,
    accountEmail: String? = null,
  ): GoogleSignInTokenResult = withContext(Dispatchers.IO) {
    val effectiveEmail = accountEmail?.trim()?.takeIf { it.contains("@") }
      ?: resolveLastSignedInEmail(context)
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)
    val scopeUri = "oauth2:$DRIVE_FILE_SCOPE"

    try {
      if (!effectiveEmail.isNullOrBlank()) {
        val token = GoogleAuthUtil.getToken(context, Account(effectiveEmail, "com.google"), scopeUri)
        if (token.isNotBlank()) {
          DriveAuthTokenManager.saveToken(
            context = context,
            accessToken = token,
            accountEmail = effectiveEmail,
            grantMethod = "GOOGLE_AUTH_UTIL",
          )
          AutoBackupPreferences.clearDriveOfflineError(context)
          return@withContext GoogleSignInTokenResult.Success(accessToken = token, email = effectiveEmail)
        }
      }

      val silentToken = trySilentAuthorizationOnly(context, effectiveEmail)
      if (!silentToken.isNullOrBlank()) {
        val finalEmail = effectiveEmail
          ?: resolveLastSignedInEmail(context)
          ?: fetchAuthorizedAccountEmail(silentToken)
        DriveAuthTokenManager.saveToken(
          context = context,
          accessToken = silentToken,
          accountEmail = finalEmail,
          grantMethod = "GOOGLE_AUTH_UTIL",
        )
        AutoBackupPreferences.clearDriveOfflineError(context)
        return@withContext GoogleSignInTokenResult.Success(accessToken = silentToken, email = finalEmail)
      }

      GoogleSignInTokenResult.Failure(
        reasonAr = "لم يتم استلام رمز الوصول بعد الموافقة على الصلاحية. يرجى إعادة المحاولة.",
      )
    } catch (recoverable: UserRecoverableAuthException) {
      val recoverIntent = recoverable.intent
      if (recoverIntent != null) {
        GoogleSignInTokenResult.RecoverableConsentNeeded(recoverIntent, effectiveEmail)
      } else {
        GoogleSignInTokenResult.Failure("لا يزال الحساب يتطلب منح صلاحية Google Drive.")
      }
    } catch (err: Exception) {
      val transient = isTransientNetworkOrServiceError(err)
      GoogleSignInTokenResult.Failure(
        reasonAr = if (transient) {
          "تعذر إكمال حفظ تفويض Google Drive مؤقتاً بسبب الشبكة. يرجى إعادة المحاولة."
        } else {
          "تعذر تثبيت تفويض Google Drive بعد الموافقة: ${err.localizedMessage ?: "خطأ غير متوقع"}"
        },
        isTransientNetworkError = transient,
      )
    }
  }

  /**
   * جلب البريد الإلكتروني المرتبط برمز الوصول الممنوح عبر نقطة about في Drive API v3
   * لضمان حفظ البريد الدائم للتجديد الصامت في الخلفية حتى عند منح الإذن عبر AuthorizationClient.
   */
  suspend fun fetchAuthorizedAccountEmail(accessToken: String): String? = withContext(Dispatchers.IO) {
    if (accessToken.isBlank()) return@withContext null
    runCatching {
      val req = Request.Builder()
        .url(DRIVE_ABOUT_ENDPOINT)
        .header("Authorization", "Bearer $accessToken")
        .get()
        .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val body = resp.body?.string().orEmpty()
        JSONObject(body)
          .optJSONObject("user")
          ?.optString("emailAddress")
          ?.trim()
          ?.takeIf { it.contains("@") }
      }
    }.getOrNull()
  }

  @Suppress("DEPRECATION")
  private fun resolveLastSignedInEmail(context: Context): String? {
    return runCatching {
      GoogleSignIn.getLastSignedInAccount(context)?.email?.trim()?.takeIf { it.contains("@") }
    }.getOrNull()
  }

  private data class SilentTokenAttempt(
    val accessToken: String? = null,
    val resolvedEmail: String? = null,
    val methodName: String = "GOOGLE_AUTH_UTIL",
    val recoverableIntent: Intent? = null,
    val transientNetworkError: Boolean = false,
    val transientErrorReasonAr: String? = null,
  )

  @Suppress("DEPRECATION")
  private fun tryAcquireSilentTokenViaGoogleSignInOrAuthUtil(
    context: Context,
    expectedEmail: String?,
  ): SilentTokenAttempt {
    var recoverableIntent: Intent? = null
    var recoverableEmail: String? = expectedEmail?.trim()?.takeIf { it.contains("@") }
    var sawTransientNetworkError = false
    val scopeUri = "oauth2:$DRIVE_FILE_SCOPE"
    val hasStoredGrant = DriveAuthTokenManager.hasPersistentGrant(context)

    // 1. الحساب المسجل مسبقاً في GoogleSignIn
    runCatching {
      val lastSignedIn = GoogleSignIn.getLastSignedInAccount(context)
      if (lastSignedIn != null) {
        val signedEmail = lastSignedIn.email?.trim()
        val emailMatches = expectedEmail.isNullOrBlank() ||
          signedEmail.isNullOrBlank() ||
          signedEmail.equals(expectedEmail, ignoreCase = true)
        val hasScope = GoogleSignIn.hasPermissions(lastSignedIn, Scope(DRIVE_FILE_SCOPE))
        if (emailMatches && (hasScope || hasStoredGrant)) {
          val acct = lastSignedIn.account ?: signedEmail?.let { Account(it, "com.google") }
          if (acct != null) {
            if (recoverableEmail == null && acct.name.contains("@")) {
              recoverableEmail = acct.name
            }
            val token = GoogleAuthUtil.getToken(context, acct, scopeUri)
            if (token.isNotBlank()) {
              return SilentTokenAttempt(
                accessToken = token,
                resolvedEmail = acct.name,
                methodName = "GOOGLE_SIGN_IN",
              )
            }
          }
        }
      }
    }.onFailure { err ->
      val recoverable = findRecoverableAuthException(err)
      if (recoverable != null && recoverableIntent == null) {
        recoverableIntent = recoverable.intent
      } else if (isTransientNetworkOrServiceError(err)) {
        sawTransientNetworkError = true
      }
    }

    // 2. تسجيل الدخول الصامت عبر GoogleSignInClient
    runCatching {
      val signInClient = GoogleSignIn.getClient(context, buildGoogleSignInOptions(expectedEmail))
      val silentAccount = Tasks.await(signInClient.silentSignIn(), 15, TimeUnit.SECONDS)
      val acct = silentAccount.account ?: silentAccount.email?.let { Account(it, "com.google") }
      if (acct != null) {
        if (recoverableEmail == null && acct.name.contains("@")) {
          recoverableEmail = acct.name
        }
        val token = GoogleAuthUtil.getToken(context, acct, scopeUri)
        if (token.isNotBlank()) {
          return SilentTokenAttempt(
            accessToken = token,
            resolvedEmail = acct.name,
            methodName = "GOOGLE_SIGN_IN",
          )
        }
      }
    }.onFailure { err ->
      val recoverable = findRecoverableAuthException(err)
      if (recoverable != null && recoverableIntent == null) {
        recoverableIntent = recoverable.intent
      } else if (isTransientNetworkOrServiceError(err)) {
        sawTransientNetworkError = true
      }
    }

    // 3. طلب التوكن مباشرة عبر GoogleAuthUtil باستخدام البريد المحفوظ إذا كان التفويض ممنوحاً على مستوى النظام
    val directEmail = expectedEmail?.trim()?.takeIf { it.contains("@") }
      ?: DriveAuthTokenManager.getAuthorizedEmail(context)
      ?: resolveLastSignedInEmail(context)
    if (!directEmail.isNullOrBlank() && directEmail.contains("@")) {
      runCatching {
        val token = GoogleAuthUtil.getToken(context, Account(directEmail, "com.google"), scopeUri)
        if (token.isNotBlank()) {
          return SilentTokenAttempt(
            accessToken = token,
            resolvedEmail = directEmail,
            methodName = "GOOGLE_AUTH_UTIL",
          )
        }
      }.onFailure { err ->
        val recoverable = findRecoverableAuthException(err)
        if (recoverable != null && recoverableIntent == null) {
          recoverableIntent = recoverable.intent
          recoverableEmail = directEmail
        } else if (isTransientNetworkOrServiceError(err)) {
          sawTransientNetworkError = true
        }
      }
    }

    return SilentTokenAttempt(
      resolvedEmail = recoverableEmail,
      recoverableIntent = recoverableIntent,
      transientNetworkError = sawTransientNetworkError && recoverableIntent == null,
      transientErrorReasonAr = if (sawTransientNetworkError) {
        "تعذر تجديد رمز الوصول إلى Google Drive مؤقتاً بسبب الشبكة أو تأخر الاستجابة. ستُعاد المحاولة تلقائياً."
      } else {
        null
      },
    )
  }

  private fun findRecoverableAuthException(throwable: Throwable): UserRecoverableAuthException? {
    var cur: Throwable? = throwable
    repeat(6) {
      if (cur is UserRecoverableAuthException) return cur
      cur = cur?.cause ?: return null
    }
    return null
  }

  private fun findApiException(throwable: Throwable): ApiException? {
    var cur: Throwable? = throwable
    repeat(6) {
      if (cur is ApiException) return cur
      cur = cur?.cause ?: return null
    }
    return null
  }

  internal fun isOAuthConfigurationStatusCode(statusCode: Int): Boolean {
    return statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
      statusCode == CommonStatusCodes.INTERNAL_ERROR ||
      statusCode == 12500
  }

  internal fun isTransientApiStatusCode(statusCode: Int): Boolean {
    return statusCode == CommonStatusCodes.NETWORK_ERROR ||
      statusCode == CommonStatusCodes.TIMEOUT ||
      statusCode == CommonStatusCodes.INTERRUPTED ||
      statusCode == CommonStatusCodes.RECONNECTION_TIMED_OUT ||
      statusCode == CommonStatusCodes.RECONNECTION_TIMED_OUT_DURING_UPDATE
  }

  internal fun isTransientNetworkOrServiceError(throwable: Throwable): Boolean {
    var cur: Throwable? = throwable
    repeat(6) {
      val current = cur ?: return false
      when (current) {
        is IOException,
        is TimeoutException,
        is InterruptedException -> return true
        is ApiException -> if (isTransientApiStatusCode(current.statusCode)) return true
        is ExecutionException -> { /* متابعة فحص السبب الداخلي */ }
      }
      cur = current.cause
    }
    return false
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
    val parsedError = runCatching {
      val errObj = JSONObject(bodyText).optJSONObject("error")
      val message = errObj?.optString("message").orEmpty()
      val reason = errObj?.optJSONArray("errors")
        ?.optJSONObject(0)
        ?.optString("reason")
        .orEmpty()
      message to reason
    }.getOrDefault("" to "")
    val apiMessage = parsedError.first
    val apiReason = parsedError.second
    val detailSuffix = if (apiMessage.isNotBlank()) " ($apiMessage)" else ""
    return when (code) {
      401 -> DriveOperationResult.Failure(
        reasonAr = "انتهت صلاحية تفويض Google Drive أو لم يتم المصادقة (HTTP 401)$detailSuffix. يرجى إعادة ربط وتفويض الحساب.",
        isAuthError = true,
      )
      403 -> {
        val transient403 = apiReason.equals("rateLimitExceeded", ignoreCase = true) ||
          apiReason.equals("userRateLimitExceeded", ignoreCase = true) ||
          apiReason.equals("sharingRateLimitExceeded", ignoreCase = true) ||
          apiReason.equals("backendError", ignoreCase = true) ||
          apiMessage.contains("rate limit", ignoreCase = true) ||
          apiMessage.contains("quota exceeded", ignoreCase = true) ||
          bodyText.contains("rateLimitExceeded", ignoreCase = true) ||
          bodyText.contains("userRateLimitExceeded", ignoreCase = true) ||
          bodyText.contains("sharingRateLimitExceeded", ignoreCase = true) ||
          bodyText.contains("backendError", ignoreCase = true)
        if (transient403) {
          DriveOperationResult.Failure(
            reasonAr = "تم تجاوز حد الطلبات المؤقت على Google Drive (HTTP 403)$detailSuffix. ستُعاد المحاولة تلقائياً.",
            isAuthError = false,
            isNetworkError = true,
          )
        } else {
          DriveOperationResult.Failure(
            reasonAr = "صلاحيات الوصول إلى Google Drive مرفوضة أو غير مكتملة (HTTP 403)$detailSuffix.",
            isAuthError = true,
          )
        }
      }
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

  fun getAppSigningSha1Fingerprint(context: Context): String? {
    return runCatching {
      val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.GET_SIGNING_CERTIFICATES,
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.GET_SIGNATURES,
        )
      }
      val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
      } else {
        @Suppress("DEPRECATION")
        packageInfo.signatures?.firstOrNull()?.toByteArray()
      } ?: return@runCatching null

      val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
      digest.joinToString(":") { byte -> "%02X".format(byte) }
    }.getOrNull()
  }

  internal fun mapAuthorizationApiException(
    apiEx: ApiException,
    context: Context? = null,
  ): DriveAuthResult.Failed {
    val pkgSuffix = context?.packageName?.let { "\n• معرف التطبيق: $it" }.orEmpty()
    val shaSuffix = context?.let { getAppSigningSha1Fingerprint(it) }
      ?.let { "\n• بصمة SHA-1: $it" }
      .orEmpty()
    val hasSafLink = context?.let { AutoBackupPreferences.hasLinkedFolderUri(it) } == true

    return when (apiEx.statusCode) {
      CommonStatusCodes.NETWORK_ERROR,
      CommonStatusCodes.TIMEOUT,
      CommonStatusCodes.INTERRUPTED,
      CommonStatusCodes.RECONNECTION_TIMED_OUT,
      CommonStatusCodes.RECONNECTION_TIMED_OUT_DURING_UPDATE -> DriveAuthResult.Failed(
        reasonAr = "تعذر الاتصال بخدمة Google Drive مؤقتاً بسبب الشبكة (رمز ${apiEx.statusCode}). ستُعاد المحاولة تلقائياً.",
        isRecoverableOffline = true,
      )
      CommonStatusCodes.SIGN_IN_REQUIRED -> DriveAuthResult.Failed(
        reasonAr = "يلزم تسجيل الدخول وتفويض صلاحيات Google Drive من شاشة مزامنة جوجل درايف.",
      )
      CommonStatusCodes.INTERNAL_ERROR,
      CommonStatusCodes.DEVELOPER_ERROR,
      12500 -> DriveAuthResult.Failed(
        reasonAr = if (hasSafLink) {
          "مجلد Google Drive الدائم (SAF) نشط بالفعل ويحفظ نسخ (.db) داخل «$APP_DRIVE_FOLDER_NAME» تلقائياً. تفويض OAuth اختياري ويتطلب تسجيل عميل Android في Google Cloud (رمز ${apiEx.statusCode})."
        } else {
          "تفويض Google OAuth يتطلب تسجيل عميل Android في Google Cloud (رمز ${apiEx.statusCode})$pkgSuffix$shaSuffix\nللمزامنة الفورية الدائمة بدون إعداد سحابي، اضغط «ربط مجلد Drive السحابي الدائم (SAF)» لحفظ نسخ (.db) داخل مجلد «$APP_DRIVE_FOLDER_NAME»."
        },
        isRecoverableOffline = false,
        isOAuthConfigError = true,
      )
      CommonStatusCodes.API_NOT_CONNECTED,
      CommonStatusCodes.SERVICE_VERSION_UPDATE_REQUIRED -> DriveAuthResult.Failed(
        reasonAr = "خدمات Google Play غير محدثة أو غير متصلة على هذا الجهاز (رمز ${apiEx.statusCode}). يمكنك استخدام «ربط مجلد Drive السحابي الدائم (SAF)» مباشرة.",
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
