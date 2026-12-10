package com.example

import com.example.data.AutoBackupPreferences
import com.example.data.GoogleDriveRestClient
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveAuthReliabilityTest {

  @Test
  fun mapHttpFailure_classifies401And403PermissionAsAuthErrors() {
    val unauth = GoogleDriveRestClient.mapHttpFailure(401, """{"error":{"message":"Invalid Credentials"}}""")
    assertTrue(unauth.isAuthError)
    assertFalse(unauth.isNetworkError)

    val forbidden = GoogleDriveRestClient.mapHttpFailure(
      403,
      """{"error":{"message":"Insufficient Permission","errors":[{"reason":"insufficientPermissions"}]}}""",
    )
    assertTrue(forbidden.isAuthError)
    assertFalse(forbidden.isNetworkError)
  }

  @Test
  fun mapHttpFailure_classifies403RateLimitAndServerErrorsAsTransientNetwork() {
    val rateLimit = GoogleDriveRestClient.mapHttpFailure(
      403,
      """{"error":{"message":"User rate limit exceeded","errors":[{"reason":"userRateLimitExceeded"}]}}""",
    )
    assertFalse(rateLimit.isAuthError)
    assertTrue(rateLimit.isNetworkError)

    val backend403 = GoogleDriveRestClient.mapHttpFailure(
      403,
      """{"error":{"errors":[{"reason":"backendError"}]}}""",
    )
    assertFalse(backend403.isAuthError)
    assertTrue(backend403.isNetworkError)

    val throttled = GoogleDriveRestClient.mapHttpFailure(429, "")
    assertFalse(throttled.isAuthError)
    assertTrue(throttled.isNetworkError)

    val unavailable = GoogleDriveRestClient.mapHttpFailure(503, "")
    assertFalse(unavailable.isAuthError)
    assertTrue(unavailable.isNetworkError)
  }

  @Test
  fun isTransientNetworkOrServiceError_distinguishesTransientFromOAuthConfigErrors() {
    assertTrue(GoogleDriveRestClient.isTransientNetworkOrServiceError(IOException("offline")))
    assertTrue(GoogleDriveRestClient.isTransientNetworkOrServiceError(TimeoutException("timed out")))
    assertTrue(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ExecutionException(IOException("wrapped network error"))
      )
    )
    assertTrue(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ExecutionException(ApiException(Status(CommonStatusCodes.NETWORK_ERROR)))
      )
    )
    assertTrue(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.TIMEOUT))
      )
    )

    // الرمزان 8 و 10 يدلان على إعداد عميل OAuth وليسا انقطاعاً مؤقتاً للإنترنت
    assertFalse(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.INTERNAL_ERROR))
      )
    )
    assertFalse(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR))
      )
    )
    assertFalse(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.SIGN_IN_REQUIRED))
      )
    )
  }

  @Test
  fun mapAuthorizationApiException_classifiesCode8AndCode10AsOAuthConfigErrorsNotOffline() {
    val netErr = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.NETWORK_ERROR))
    )
    assertTrue(netErr.isRecoverableOffline)
    assertFalse(netErr.isOAuthConfigError)

    val code8 = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.INTERNAL_ERROR))
    )
    assertFalse(code8.isRecoverableOffline)
    assertTrue(code8.isOAuthConfigError)

    val code10 = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR))
    )
    assertFalse(code10.isRecoverableOffline)
    assertTrue(code10.isOAuthConfigError)

    val signInReq = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.SIGN_IN_REQUIRED))
    )
    assertFalse(signInReq.isRecoverableOffline)
    assertFalse(signInReq.isOAuthConfigError)
  }

  @Test
  fun formatTreeFolderLabel_hidesEncodedGoogleDriveDocumentIds() {
    val rawEncoded = "acc=2;doc=encoded=xfHF8A5313DhGyed1VI1xACIJYLSxI9AdMIha_NCOm1sV-7EMZy1vBQGV6qN=zjNqnXU"
    assertTrue(AutoBackupPreferences.isRawEncodedDriveDocId(rawEncoded))
    assertEquals(
      "Google Drive • Modawen Al-Kamel",
      AutoBackupPreferences.formatTreeFolderLabel(rawEncoded),
    )
    assertFalse(AutoBackupPreferences.isRawEncodedDriveDocId("Google Drive / Modawen Al-Kamel"))
  }
}
