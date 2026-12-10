package com.example

import com.example.data.GoogleDriveRestClient
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException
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
  fun isTransientNetworkOrServiceError_distinguishesTransientFromAuthRevocation() {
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
    assertTrue(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.INTERNAL_ERROR))
      )
    )

    assertFalse(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.SIGN_IN_REQUIRED))
      )
    )
    assertFalse(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR))
      )
    )
    assertFalse(
      GoogleDriveRestClient.isTransientNetworkOrServiceError(
        IllegalStateException("permanent error")
      )
    )
  }

  @Test
  fun mapAuthorizationApiException_marksTransientCodesAsRecoverableOffline() {
    val netErr = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.NETWORK_ERROR))
    )
    assertTrue(netErr.isRecoverableOffline)

    val internalErr = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.INTERNAL_ERROR))
    )
    assertTrue(internalErr.isRecoverableOffline)

    val signInReq = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.SIGN_IN_REQUIRED))
    )
    assertFalse(signInReq.isRecoverableOffline)

    val devErr = GoogleDriveRestClient.mapAuthorizationApiException(
      ApiException(Status(CommonStatusCodes.DEVELOPER_ERROR))
    )
    assertFalse(devErr.isRecoverableOffline)
  }
}
