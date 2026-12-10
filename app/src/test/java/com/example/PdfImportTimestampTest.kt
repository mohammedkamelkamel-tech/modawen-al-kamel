package com.example

import com.example.data.PdfReportSection
import com.example.data.SmartPdfReportParser
import com.example.model.TransactionType
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfImportTimestampTest {

  private fun buildMillis(
    year: Int,
    monthZeroBased: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int,
    millis: Int = 0,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long = Calendar.getInstance(timeZone).apply {
    clear()
    set(Calendar.YEAR, year)
    set(Calendar.MONTH, monthZeroBased)
    set(Calendar.DAY_OF_MONTH, day)
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, minute)
    set(Calendar.SECOND, second)
    set(Calendar.MILLISECOND, millis)
  }.timeInMillis

  @Test
  fun combineReportDateWithTime_preservesReportDateAndUsesActualPostingClockTime() {
    val tz = TimeZone.getTimeZone("Asia/Aden")
    val reportDate = buildMillis(2026, Calendar.DECEMBER, 5, 0, 0, 0, 0, tz)
    val postingNow = buildMillis(2026, Calendar.DECEMBER, 10, 16, 42, 37, 250, tz)

    val combined = SmartPdfReportParser.combineReportDateWithTime(
      reportDateMillis = reportDate,
      referenceTimeMillis = postingNow,
      timeZone = tz,
    )

    val cal = Calendar.getInstance(tz).apply { timeInMillis = combined }
    assertEquals(2026, cal.get(Calendar.YEAR))
    assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
    assertEquals(5, cal.get(Calendar.DAY_OF_MONTH))
    assertEquals(16, cal.get(Calendar.HOUR_OF_DAY))
    assertEquals(42, cal.get(Calendar.MINUTE))
    assertEquals(37, cal.get(Calendar.SECOND))
    assertEquals(250, cal.get(Calendar.MILLISECOND))
  }

  @Test
  fun parseExtractedPages_usesReferenceTimeInsteadOfHardcodedNoonAndPreservesDirections() {
    val tz = TimeZone.getDefault()
    val referenceTime = buildMillis(2026, Calendar.DECEMBER, 10, 21, 18, 49, 120, tz)

    val collectionPage = """
      تقرير التحصيل
      التاريخ: 2026-11-17
      ابراهيم حبيشي
      1,750 ريال
      إجمالي التحصيل: 1,750 ريال
    """.trimIndent()

    val distributionPage = """
      قيمة التوزيع لكل محل
      التاريخ: 2026-11-17
      الريمي
      5,850 ريال
      0 - 0 - 0 - 13
      إجمالي قيمة التوزيع لجميع المحلات: 5,850 ريال
    """.trimIndent()

    val parsed = SmartPdfReportParser.parseExtractedPages(
      pagesText = listOf(collectionPage, distributionPage),
      collectorPhrase = SmartPdfReportParser.DEFAULT_COLLECTOR_PHRASE,
      referenceTimeMillis = referenceTime,
    )

    assertEquals("2026-11-17", parsed.reportDateString)
    val cal = Calendar.getInstance(tz).apply { timeInMillis = parsed.reportDateMillis }
    assertEquals(2026, cal.get(Calendar.YEAR))
    assertEquals(Calendar.NOVEMBER, cal.get(Calendar.MONTH))
    assertEquals(17, cal.get(Calendar.DAY_OF_MONTH))
    assertEquals(21, cal.get(Calendar.HOUR_OF_DAY))
    assertEquals(18, cal.get(Calendar.MINUTE))
    assertEquals(49, cal.get(Calendar.SECOND))
    assertNotEquals(12, cal.get(Calendar.HOUR_OF_DAY))

    val collection = parsed.entries.first { it.section == PdfReportSection.COLLECTION }
    assertEquals(TransactionType.CREDIT, collection.transactionType)
    assertEquals("بيد محمد ثابت", collection.formattedDetails)

    val dist = parsed.entries.first { it.section == PdfReportSection.DISTRIBUTION }
    assertEquals(TransactionType.DEBIT, dist.transactionType)
    assertEquals("0 - 0 - 0 - 13 بيد محمد ثابت", dist.formattedDetails)
  }

  @Test
  fun buildBatchPostingTimestamps_staysStrictlyOrderedAndNeverRollsOverMidnight() {
    val tz = TimeZone.getTimeZone("Asia/Aden")
    val reportDate = buildMillis(2026, Calendar.DECEMBER, 8, 9, 0, 0, 0, tz)
    val lateNightPosting = buildMillis(2026, Calendar.DECEMBER, 10, 23, 59, 59, 995, tz)

    val timestamps = SmartPdfReportParser.buildBatchPostingTimestamps(
      reportDateMillis = reportDate,
      itemCount = 20,
      postingTimeMillis = lateNightPosting,
      timeZone = tz,
    )

    assertEquals(20, timestamps.size)
    for (i in 1 until timestamps.size) {
      assertTrue("Timestamps must stay strictly increasing", timestamps[i] > timestamps[i - 1])
    }
    timestamps.forEach { ts ->
      val cal = Calendar.getInstance(tz).apply { timeInMillis = ts }
      assertEquals(2026, cal.get(Calendar.YEAR))
      assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
      assertEquals(8, cal.get(Calendar.DAY_OF_MONTH))
      assertEquals(23, cal.get(Calendar.HOUR_OF_DAY))
      assertEquals(59, cal.get(Calendar.MINUTE))
      assertEquals(59, cal.get(Calendar.SECOND))
    }
  }
}
