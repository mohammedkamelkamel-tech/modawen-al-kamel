package com.example.data

import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * محول المبالغ الرقمية إلى كلمات عربية واضحة (التفقيط) لعرض المبلغ كتابةً عند الإدخال.
 */
object ArabicNumberToWords {

  private val ones = arrayOf(
    "", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة",
    "عشرة", "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر",
    "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر",
  )

  private val tens = arrayOf(
    "", "عشرة", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون",
  )

  private val hundreds = arrayOf(
    "", "مائة", "مائتان", "ثلاثمائة", "أربعمائة", "خمسمائة",
    "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة",
  )

  fun convert(amount: Double, currencyName: String = "ريال"): String {
    if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return ""
    val integerPart = floor(amount).toLong()
    val fractionalPart = ((amount - integerPart) * 100.0).roundToLong().toInt()

    val words = if (integerPart == 0L) "صفر" else convertLong(integerPart)
    return buildString {
      append(words)
      if (currencyName.isNotBlank()) {
        append(" ")
        append(currencyName.trim())
      }
      if (fractionalPart > 0) {
        append(" و")
        append(convertBelowThousand(fractionalPart))
        append(" هللة")
      }
      append(" فقط")
    }
  }

  private fun convertLong(n: Long): String {
    if (n == 0L) return ""
    if (n < 1000L) return convertBelowThousand(n.toInt())

    val billions = (n / 1_000_000_000L).toInt()
    val millions = ((n % 1_000_000_000L) / 1_000_000L).toInt()
    val thousands = ((n % 1_000_000L) / 1000L).toInt()
    val remainder = (n % 1000L).toInt()

    val parts = mutableListOf<String>()
    if (billions > 0) {
      parts += when (billions) {
        1 -> "مليار"
        2 -> "ملياران"
        in 3..10 -> "${convertBelowThousand(billions)} مليارات"
        else -> "${convertBelowThousand(billions)} مليار"
      }
    }
    if (millions > 0) {
      parts += when (millions) {
        1 -> "مليون"
        2 -> "مليونان"
        in 3..10 -> "${convertBelowThousand(millions)} ملايين"
        else -> "${convertBelowThousand(millions)} مليون"
      }
    }
    if (thousands > 0) {
      parts += when (thousands) {
        1 -> "ألف"
        2 -> "ألفان"
        in 3..10 -> "${convertBelowThousand(thousands)} آلاف"
        else -> "${convertBelowThousand(thousands)} ألف"
      }
    }
    if (remainder > 0) {
      parts += convertBelowThousand(remainder)
    }
    return parts.joinToString(" و")
  }

  private fun convertBelowThousand(n: Int): String {
    if (n == 0) return ""
    val h = n / 100
    val rem = n % 100
    val parts = mutableListOf<String>()
    if (h > 0) parts += hundreds[h]
    if (rem > 0) {
      if (rem < 20) {
        parts += ones[rem]
      } else {
        val u = rem % 10
        val t = rem / 10
        if (u > 0) {
          parts += "${ones[u]} و${tens[t]}"
        } else {
          parts += tens[t]
        }
      }
    }
    return parts.joinToString(" و")
  }
}
