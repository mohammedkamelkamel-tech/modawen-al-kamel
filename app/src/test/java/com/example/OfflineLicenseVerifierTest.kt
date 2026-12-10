package com.example

import com.example.data.license.DeviceIdentityManager
import com.example.data.license.LicenseErrorCode
import com.example.data.license.LicenseVerificationResult
import com.example.data.license.OfflineLicenseConfig
import com.example.data.license.OfflineLicenseVerifier
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64

class OfflineLicenseVerifierTest {

  private fun generateTestKeyPair(): Pair<Ed25519PrivateKeyParameters, String> {
    val gen = Ed25519KeyPairGenerator()
    gen.init(Ed25519KeyGenerationParameters(SecureRandom()))
    val kp = gen.generateKeyPair()
    val priv = kp.private as Ed25519PrivateKeyParameters
    val pub = kp.public as Ed25519PublicKeyParameters
    val pubB64 = Base64.getEncoder().encodeToString(pub.encoded)
    return priv to pubB64
  }

  private fun signPayload(
    privateKey: Ed25519PrivateKeyParameters,
    payloadJson: String,
  ): String {
    val payloadB64Url = Base64.getUrlEncoder().withoutPadding()
      .encodeToString(payloadJson.toByteArray(Charsets.UTF_8))
    val signedInput = "${OfflineLicenseConfig.LICENSE_TOKEN_PREFIX}.$payloadB64Url"
      .toByteArray(Charsets.UTF_8)
    val signer = Ed25519Signer()
    signer.init(true, privateKey)
    signer.update(signedInput, 0, signedInput.size)
    val sig = signer.generateSignature()
    val sigB64Url = Base64.getUrlEncoder().withoutPadding().encodeToString(sig)
    return "${OfflineLicenseConfig.LICENSE_TOKEN_PREFIX}.$payloadB64Url.$sigB64Url"
  }

  @Test
  fun fixedDeviceId_isDeterministicAndNormalized() {
    val id1 = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("a1b2c3d4e5f60708")
    val id2 = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("A1B2C3D4E5F60708 ")
    val other = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("ffffffff00000001")

    assertEquals(id1, id2)
    assertNotEquals(id1, other)
    assertTrue(id1.startsWith("MK-"))
    val rawHex = DeviceIdentityManager.normalizeDeviceId(id1)
    assertEquals(32, rawHex.length)
    assertEquals(rawHex, DeviceIdentityManager.normalizeDeviceId(id1.lowercase()))
  }

  @Test
  fun validLifetimeLicense_succeedsWithArabicHolderAndMessagingWrapper() {
    val (priv, pubB64) = generateTestKeyPair()
    val deviceId = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("device-alpha-01")
    val payload = """{"appId":"com.aistudio.modawenalkamel.mk74pz","deviceId":"$deviceId","holder":"محمد ثابت","plan":"دائم","issuedAt":"2026-12-10","expiresAt":null}"""
    val token = signPayload(priv, payload)

    // محاكاة لصق رسالة واتساب تحتوي نصاً حول الكود مع فواصل أسطر
    val pastedWithWrapper = "تفضل كود التفعيل:\n  $token \nشكراً لك"
    val result = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = pastedWithWrapper,
      expectedDeviceId = deviceId,
      publicKeyBase64 = pubB64,
    )

    assertTrue(result is LicenseVerificationResult.Valid)
    val valid = result as LicenseVerificationResult.Valid
    assertEquals("محمد ثابت", valid.payload.holder)
    assertEquals("دائم", valid.payload.plan)
    assertTrue(valid.payload.isLifetime)
  }

  @Test
  fun spkiDerPublicKey_isAlsoAccepted() {
    val (priv, pubRawB64) = generateTestKeyPair()
    val raw32 = Base64.getDecoder().decode(pubRawB64)
    val spkiPrefix = byteArrayOf(0x30, 0x2A, 0x30, 0x05, 0x06, 0x03, 0x2B, 0x65, 0x70, 0x03, 0x21, 0x00)
    val spkiB64 = Base64.getEncoder().encodeToString(spkiPrefix + raw32)

    val deviceId = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("device-spki-02")
    val payload = """{"appId":"com.aistudio.modawenalkamel.mk74pz","deviceId":"$deviceId","holder":"عميل","plan":"PRO","issuedAt":"2026-12-10"}"""
    val token = signPayload(priv, payload)

    val result = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = token,
      expectedDeviceId = deviceId,
      publicKeyBase64 = spkiB64,
    )
    assertTrue(result is LicenseVerificationResult.Valid)
  }

  @Test
  fun tamperedPayload_isRejectedByEd25519Signature() {
    val (priv, pubB64) = generateTestKeyPair()
    val deviceId = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("device-tamper-03")
    val payload = """{"appId":"com.aistudio.modawenalkamel.mk74pz","deviceId":"$deviceId","plan":"سنوي","expiresAt":"2026-12-31"}"""
    val token = signPayload(priv, payload)
    val parts = token.split(".")
    val forgedPayload = Base64.getUrlEncoder().withoutPadding()
      .encodeToString("""{"appId":"com.aistudio.modawenalkamel.mk74pz","deviceId":"$deviceId","plan":"دائم","expiresAt":null}""".toByteArray())
    val forgedToken = "${parts[0]}.$forgedPayload.${parts[2]}"

    val result = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = forgedToken,
      expectedDeviceId = deviceId,
      publicKeyBase64 = pubB64,
    )
    assertTrue(result is LicenseVerificationResult.Invalid)
    assertEquals(LicenseErrorCode.INVALID_SIGNATURE, (result as LicenseVerificationResult.Invalid).code)
  }

  @Test
  fun wrongDeviceId_andWrongAppId_areRejected() {
    val (priv, pubB64) = generateTestKeyPair()
    val deviceA = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("device-A")
    val deviceB = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("device-B")

    val tokenForA = signPayload(
      priv,
      """{"appId":"com.aistudio.modawenalkamel.mk74pz","deviceId":"$deviceA"}""",
    )
    val wrongDevResult = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = tokenForA,
      expectedDeviceId = deviceB,
      publicKeyBase64 = pubB64,
    )
    assertTrue(wrongDevResult is LicenseVerificationResult.Invalid)
    assertEquals(LicenseErrorCode.DEVICE_ID_MISMATCH, (wrongDevResult as LicenseVerificationResult.Invalid).code)

    val tokenWrongApp = signPayload(
      priv,
      """{"appId":"com.other.app","deviceId":"$deviceA"}""",
    )
    val wrongAppResult = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = tokenWrongApp,
      expectedDeviceId = deviceA,
      publicKeyBase64 = pubB64,
    )
    assertTrue(wrongAppResult is LicenseVerificationResult.Invalid)
    assertEquals(LicenseErrorCode.APP_ID_MISMATCH, (wrongAppResult as LicenseVerificationResult.Invalid).code)
  }

  @Test
  fun expiryAndClockRollback_areEnforcedOffline() {
    val (priv, pubB64) = generateTestKeyPair()
    val deviceId = DeviceIdentityManager.deriveDeviceIdFromRawAndroidId("device-expiry-04")
    val token = signPayload(
      priv,
      """{"appId":"com.aistudio.modawenalkamel.mk74pz","deviceId":"$deviceId","expiresAt":"2026-12-31"}""",
    )

    // قبل الانتهاء: 2026-12-15
    val validRes = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = token,
      expectedDeviceId = deviceId,
      publicKeyBase64 = pubB64,
      nowMillis = 1797336000000L, // 2026-12-15T12:00:00Z
    )
    assertTrue(validRes is LicenseVerificationResult.Valid)

    // بعد الانتهاء: 2027-01-05
    val expiredRes = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = token,
      expectedDeviceId = deviceId,
      publicKeyBase64 = pubB64,
      nowMillis = 1799150400000L, // 2027-01-05T12:00:00Z
    )
    assertTrue(expiredRes is LicenseVerificationResult.Expired)

    // محاولة إرجاع ساعة الجهاز للخلف لتجاوز الانتهاء
    val rollbackRes = OfflineLicenseVerifier.verifyLicense(
      rawTokenInput = token,
      expectedDeviceId = deviceId,
      publicKeyBase64 = pubB64,
      nowMillis = 1797336000000L,
      lastKnownClockMillis = 1799150400000L,
    )
    assertTrue(rollbackRes is LicenseVerificationResult.Invalid)
    assertEquals(LicenseErrorCode.CLOCK_ROLLBACK, (rollbackRes as LicenseVerificationResult.Invalid).code)
  }
}
