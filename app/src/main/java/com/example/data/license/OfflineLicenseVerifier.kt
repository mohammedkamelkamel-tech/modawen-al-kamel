package com.example.data.license

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * محرك التحقق المحلي غير المتصل بالإنترنت من تراخيص Ed25519 (RFC 8032):
 *
 * صيغة رمز الترخيص:
 *   MKLIC1.<base64url(payloadJsonUtf8)>.<base64url(ed25519Signature64Bytes)>
 *
 * يتم توقيع النص الدقيق: `"MKLIC1." + payloadB64Url` بترميز UTF-8
 * باستخدام المفتاح الخاص Ed25519 خارج التطبيق، والتحقق منه هنا بالمفتاح العام فقط.
 */
object OfflineLicenseVerifier {
  private val ED25519_SPKI_PREFIX = byteArrayOf(
    0x30, 0x2A, 0x30, 0x05, 0x06, 0x03, 0x2B, 0x65, 0x70, 0x03, 0x21, 0x00,
  )
  private const val CLOCK_ROLLBACK_TOLERANCE_MS = 24L * 60L * 60L * 1000L

  fun verifyLicense(
    rawTokenInput: String,
    expectedDeviceId: String,
    expectedAppId: String = OfflineLicenseConfig.EXPECTED_APP_ID,
    publicKeyBase64: String = OfflineLicenseConfig.resolvedPublicKeyBase64(),
    nowMillis: Long = System.currentTimeMillis(),
    lastKnownClockMillis: Long = 0L,
  ): LicenseVerificationResult {
    val cleanedToken = sanitizeToken(rawTokenInput)
    if (cleanedToken.isEmpty()) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "يرجى إدخال أو استيراد كود الترخيص أولاً.",
        code = LicenseErrorCode.EMPTY,
      )
    }

    val parts = cleanedToken.split('.')
    if (parts.size != 3 || parts[0] != OfflineLicenseConfig.LICENSE_TOKEN_PREFIX) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "صيغة كود الترخيص غير صالحة. يجب أن يبدأ بـ ${OfflineLicenseConfig.LICENSE_TOKEN_PREFIX}.",
        code = LicenseErrorCode.MALFORMED_FORMAT,
      )
    }

    val payloadB64 = parts[1]
    val signatureB64 = parts[2]
    if (payloadB64.isEmpty() || signatureB64.isEmpty()) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "كود الترخيص غير مكتمل.",
        code = LicenseErrorCode.MALFORMED_FORMAT,
      )
    }

    val publicKeyBytes = extractRawEd25519PublicKey(publicKeyBase64)
      ?: return LicenseVerificationResult.Invalid(
        reasonAr = "المفتاح العام للترخيص غير مهيأ بشكل صحيح داخل التطبيق.",
        code = LicenseErrorCode.INVALID_PUBLIC_KEY,
      )

    val signatureBytes = decodeBase64Flexible(signatureB64)
    if (signatureBytes == null || signatureBytes.size != 64) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "التوقيع الرقمي في كود الترخيص تالف أو غير مكتمل.",
        code = LicenseErrorCode.INVALID_SIGNATURE,
      )
    }

    val signedContent = "${OfflineLicenseConfig.LICENSE_TOKEN_PREFIX}.$payloadB64"
      .toByteArray(Charsets.UTF_8)

    val signatureValid = runCatching {
      val verifier = Ed25519Signer()
      verifier.init(false, Ed25519PublicKeyParameters(publicKeyBytes, 0))
      verifier.update(signedContent, 0, signedContent.size)
      verifier.verifySignature(signatureBytes)
    }.getOrDefault(false)

    if (!signatureValid) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "فشل التحقق من التوقيع الرقمي Ed25519؛ الكود غير صحيح أو تم التلاعب به.",
        code = LicenseErrorCode.INVALID_SIGNATURE,
      )
    }

    val payloadBytes = decodeBase64Flexible(payloadB64)
      ?: return LicenseVerificationResult.Invalid(
        reasonAr = "تعذر قراءة بيانات الترخيص المشفّرة.",
        code = LicenseErrorCode.INVALID_PAYLOAD,
      )

    val payloadJson = payloadBytes.toString(Charsets.UTF_8)
    val fields = parseFlatJsonObject(payloadJson)
      ?: return LicenseVerificationResult.Invalid(
        reasonAr = "بيانات الترخيص الداخلية غير صالحة.",
        code = LicenseErrorCode.INVALID_PAYLOAD,
      )

    val payloadAppId = fields["appId"]?.trim().orEmpty()
    val payloadDeviceId = fields["deviceId"]?.trim().orEmpty()
    val holder = fields["holder"]?.trim().orEmpty()
    val plan = fields["plan"]?.trim().orEmpty().ifEmpty { "نسخة كاملة" }
    val issuedAt = fields["issuedAt"]?.trim().orEmpty()
    val expiresAtRaw = fields["expiresAt"]?.trim()?.takeIf {
      it.isNotEmpty() && !it.equals("LIFETIME", ignoreCase = true) && !it.equals("PERMANENT", ignoreCase = true)
    }

    if (payloadAppId.isEmpty() || payloadDeviceId.isEmpty()) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "بيانات الترخيص تفتقد معرف التطبيق أو معرف الجهاز.",
        code = LicenseErrorCode.INVALID_PAYLOAD,
      )
    }

    if (!constantTimeEquals(payloadAppId, expectedAppId.trim())) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "هذا الترخيص مخصص لتطبيق آخر ولا يطابق معرف «مدونة الكامل».",
        code = LicenseErrorCode.APP_ID_MISMATCH,
      )
    }

    val normalizedPayloadDevice = DeviceIdentityManager.normalizeDeviceId(payloadDeviceId)
    val normalizedCurrentDevice = DeviceIdentityManager.normalizeDeviceId(expectedDeviceId)
    if (normalizedPayloadDevice.isEmpty() || !constantTimeEquals(normalizedPayloadDevice, normalizedCurrentDevice)) {
      return LicenseVerificationResult.Invalid(
        reasonAr = "هذا الترخيص مرتبط بجهاز آخر ولا يطابق معرّف هذا الجهاز.",
        code = LicenseErrorCode.DEVICE_ID_MISMATCH,
      )
    }

    val expiresAtMillis = if (expiresAtRaw != null) {
      parseExpiryMillis(expiresAtRaw) ?: return LicenseVerificationResult.Invalid(
        reasonAr = "صيغة تاريخ انتهاء الصلاحية في الترخيص غير صالحة.",
        code = LicenseErrorCode.INVALID_PAYLOAD,
      )
    } else {
      null
    }

    val payload = LicensePayload(
      appId = payloadAppId,
      deviceId = payloadDeviceId,
      holder = holder,
      plan = plan,
      issuedAt = issuedAt,
      expiresAt = expiresAtRaw,
      expiresAtMillis = expiresAtMillis,
    )

    if (expiresAtMillis != null) {
      if (lastKnownClockMillis > 0L && nowMillis + CLOCK_ROLLBACK_TOLERANCE_MS < lastKnownClockMillis) {
        return LicenseVerificationResult.Invalid(
          reasonAr = "تم اكتشاف إرجاع ساعة الجهاز للخلف؛ يرجى ضبط التاريخ والوقت الصحيحين لتفعيل الترخيص.",
          code = LicenseErrorCode.CLOCK_ROLLBACK,
        )
      }
      val effectiveNow = maxOf(nowMillis, lastKnownClockMillis)
      if (effectiveNow > expiresAtMillis) {
        return LicenseVerificationResult.Expired(
          payload = payload,
          reasonAr = "انتهت صلاحية هذا الترخيص بتاريخ $expiresAtRaw؛ يرجى تجديد كود الترخيص.",
        )
      }
    }

    return LicenseVerificationResult.Valid(
      payload = payload,
      canonicalToken = cleanedToken,
    )
  }

  /**
   * استخراج 32 بايت خام لمفتاح Ed25519 العام من Base64
   * (يدعم المفتاح الخام 32 بايت وكذلك صيغة X.509 SPKI DER بطول 44 بايت من OpenSSL).
   */
  internal fun extractRawEd25519PublicKey(publicKeyBase64: String): ByteArray? {
    val cleaned = sanitizePemOrBase64(publicKeyBase64)
    val bytes = decodeBase64Flexible(cleaned) ?: return null
    if (bytes.size == 32) return bytes
    if (bytes.size == 44 && bytes.copyOfRange(0, 12).contentEquals(ED25519_SPKI_PREFIX)) {
      return bytes.copyOfRange(12, 44)
    }
    return null
  }

  internal fun sanitizeToken(raw: String): String {
    val withoutArmor = raw.lineSequence()
      .filterNot { line ->
        val trimmed = line.trim()
        trimmed.startsWith("-----") && trimmed.endsWith("-----")
      }
      .joinToString("")
    val stripped = withoutArmor
      .replace(Regex("[\\s\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]+"), "")
      .trim('"', '\'')
    // في حال أرسل المستخدم رسالة تحتوي على نص عربي مع الرمز، استخرج رمز MKLIC1 تلقائياً
    val match = Regex("${OfflineLicenseConfig.LICENSE_TOKEN_PREFIX}\\.[A-Za-z0-9_\\-+/=]+\\.[A-Za-z0-9_\\-+/=]+")
      .find(stripped)
    return match?.value ?: stripped
  }

  private fun sanitizePemOrBase64(raw: String): String {
    return raw.lineSequence()
      .filterNot { line ->
        val trimmed = line.trim()
        trimmed.startsWith("-----") && trimmed.endsWith("-----")
      }
      .joinToString("")
      .replace(Regex("[\\s\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]+"), "")
      .trim('"', '\'')
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    return MessageDigest.isEqual(
      a.toByteArray(Charsets.UTF_8),
      b.toByteArray(Charsets.UTF_8),
    )
  }

  private fun parseExpiryMillis(raw: String): Long? {
    raw.toLongOrNull()?.let { numeric ->
      return if (numeric in 1_000_000_000L..9_999_999_999L) numeric * 1000L else numeric
    }
    val dateRegex = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
    if (dateRegex.matches(raw)) {
      val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
      }
      return runCatching { sdf.parse("$raw 23:59:59.999")?.time }.getOrNull()
    }
    return null
  }

  /**
   * فك ترميز Base64 / Base64Url متوافق مع API 24+ واختبارات JVM بدون اعتماد على android.util.Base64.
   */
  internal fun decodeBase64Flexible(input: String): ByteArray? {
    if (input.isEmpty()) return null
    val normalized = input.replace('-', '+').replace('_', '/')
    val padNeeded = (4 - (normalized.length % 4)) % 4
    val padded = normalized + "=".repeat(padNeeded)
    if (padded.length % 4 != 0) return null

    val out = ByteArray((padded.length / 4) * 3)
    var outIdx = 0
    var i = 0
    while (i < padded.length) {
      val c0 = base64CharValue(padded[i])
      val c1 = base64CharValue(padded[i + 1])
      val c2 = if (padded[i + 2] == '=') -2 else base64CharValue(padded[i + 2])
      val c3 = if (padded[i + 3] == '=') -2 else base64CharValue(padded[i + 3])
      if (c0 < 0 || c1 < 0 || c2 == -1 || c3 == -1) return null
      if (c2 == -2 && c3 != -2) return null

      val triple = (c0 shl 18) or (c1 shl 12) or
        ((if (c2 >= 0) c2 else 0) shl 6) or
        (if (c3 >= 0) c3 else 0)
      out[outIdx++] = ((triple shr 16) and 0xFF).toByte()
      if (c2 >= 0) {
        out[outIdx++] = ((triple shr 8) and 0xFF).toByte()
      }
      if (c3 >= 0) {
        out[outIdx++] = (triple and 0xFF).toByte()
      }
      i += 4
    }
    return out.copyOf(outIdx)
  }

  private fun base64CharValue(ch: Char): Int = when (ch) {
    in 'A'..'Z' -> ch.code - 'A'.code
    in 'a'..'z' -> ch.code - 'a'.code + 26
    in '0'..'9' -> ch.code - '0'.code + 52
    '+' -> 62
    '/' -> 63
    else -> -1
  }

  /**
   * محلل JSON مسطّح صارم لبيانات الترخيص (بدون انعكاس Reflection لثبات كامل بعد R8).
   */
  internal fun parseFlatJsonObject(json: String): Map<String, String?>? {
    val s = json.trim()
    if (s.length < 2 || s.first() != '{' || s.last() != '}') return null
    val result = LinkedHashMap<String, String?>()
    var i = 1
    val n = s.length - 1

    fun skipWs() {
      while (i < n && s[i].isWhitespace()) i++
    }

    fun readString(): String? {
      if (i >= n || s[i] != '"') return null
      i++
      val sb = StringBuilder()
      while (i < n) {
        val ch = s[i++]
        when (ch) {
          '"' -> return sb.toString()
          '\\' -> {
            if (i >= n) return null
            when (val esc = s[i++]) {
              '"', '\\', '/' -> sb.append(esc)
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'u' -> {
                if (i + 4 > n) return null
                val code = s.substring(i, i + 4).toIntOrNull(16) ?: return null
                sb.append(code.toChar())
                i += 4
              }
              else -> return null
            }
          }
          else -> sb.append(ch)
        }
      }
      return null
    }

    skipWs()
    if (i == n) return result

    while (i < n) {
      skipWs()
      val key = readString() ?: return null
      skipWs()
      if (i >= n || s[i] != ':') return null
      i++
      skipWs()
      if (i >= n) return null

      val value: String? = when (s[i]) {
        '"' -> readString() ?: return null
        else -> {
          val start = i
          while (i < n && s[i] != ',' && !s[i].isWhitespace()) i++
          val rawVal = s.substring(start, i)
          when {
            rawVal == "null" -> null
            rawVal == "true" || rawVal == "false" -> rawVal
            rawVal.matches(Regex("^-?\\d+(\\.\\d+)?$")) -> rawVal
            else -> return null
          }
        }
      }
      result[key] = value
      skipWs()
      if (i == n) break
      if (s[i] != ',') return null
      i++
    }
    return result
  }
}
