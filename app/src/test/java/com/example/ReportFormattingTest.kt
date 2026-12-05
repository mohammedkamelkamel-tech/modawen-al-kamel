package com.example

import com.example.data.ReportExporter
import com.example.data.ReportType
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReportFormattingTest {

  @Test
  fun dashboardReportTitleMatchesCategoryFormat() {
    val withCategory = ReportExporter.buildDashboardReportTitle(
      reportType = ReportType.TOTAL_AMOUNTS,
      categoryName = "نقاط البيع",
      currencyName = "ريال",
    )
    assertEquals("إجمالي المبالغ - نقاط البيع", withCategory)

    val withoutCategory = ReportExporter.buildDashboardReportTitle(
      reportType = ReportType.TOTAL_AMOUNTS,
      categoryName = null,
      currencyName = "ريال",
    )
    assertEquals("إجمالي المبالغ - ريال", withoutCategory)
  }

  @Test
  fun totalAmountsRowsMatchOriginalColumnsAndSignLabels() {
    val cal1 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 4, 12, 0, 0) }.timeInMillis
    val cal2 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 5, 12, 0, 0) }.timeInMillis

    val accounts = listOf(
      AccountSummary(
        id = 1L,
        name = "بقالة المشهد",
        categoryId = 5L,
        categoryName = "نقاط البيع",
        currencyId = 1L,
        currencyName = "ريال",
        phoneNumber = "770000001",
        creditCeiling = 0.0,
        isCreditCeilingEnabled = false,
        debitCeiling = 0.0,
        isDebitCeilingEnabled = false,
        openingBalance = 0.0,
        openingBalanceType = TransactionType.DEBIT,
        totalCredit = 12_000.0,
        totalDebit = 16_745.0,
        netBalance = -4_745.0,
        transactionCount = 2,
      ),
      AccountSummary(
        id = 2L,
        name = "بقالة محمد وصابي",
        categoryId = 5L,
        categoryName = "نقاط البيع",
        currencyId = 1L,
        currencyName = "ريال",
        phoneNumber = "770000002",
        creditCeiling = 0.0,
        isCreditCeilingEnabled = false,
        debitCeiling = 0.0,
        isDebitCeilingEnabled = false,
        openingBalance = 0.0,
        openingBalanceType = TransactionType.CREDIT,
        totalCredit = 2_370.0,
        totalDebit = 0.0,
        netBalance = 2_370.0,
        transactionCount = 1,
      ),
    )

    val txs = listOf(
      TransactionEntity(id = 1L, accountId = 1L, currencyId = 1L, amount = 4_745.0, type = TransactionType.DEBIT, timestamp = cal1),
      TransactionEntity(id = 2L, accountId = 2L, currencyId = 1L, amount = 2_370.0, type = TransactionType.CREDIT, timestamp = cal2),
    )

    val settings = AppSettingsEntity(
      businessNameAr = "شبكة الكامل نت",
      businessNameEn = "Al-Kamel_Net",
      businessAddressAr = "سوق فروة",
      businessPhone = "772072056",
      businessEmail = "mohammedkamel.kamel@gmail.com",
      signatureEnabled = true,
      stampEnabled = true,
    )

    val rows = ReportExporter.buildTotalAmountsRows(accounts, txs, settings)
    assertEquals(2, rows.size)

    assertEquals("بقالة المشهد", rows[0].col1)
    assertEquals("4,745", rows[0].col2)
    assertEquals("عليه", rows[0].col3)
    assertEquals("2026-12-04", rows[0].col4)

    assertEquals("بقالة محمد وصابي", rows[1].col1)
    assertEquals("2,370", rows[1].col2)
    assertEquals("له", rows[1].col3)
    assertEquals("2026-12-05", rows[1].col4)

    assertTrue(settings.signatureEnabled && settings.stampEnabled)
    assertEquals("سوق فروة", settings.businessAddressAr)
    assertEquals("mohammedkamel.kamel@gmail.com", settings.businessEmail)
  }
}
