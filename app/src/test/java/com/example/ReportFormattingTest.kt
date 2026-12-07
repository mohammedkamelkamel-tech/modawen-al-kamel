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

  @Test
  fun accountStatementDateRangeFiltersTransactionsAndComputesPeriodTotals() {
    val dec01 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1, 10, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val dec05 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 5, 14, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val dec10 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 10, 18, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    val rangeStart = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 4, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val rangeEnd = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 10, 23, 59, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis

    val summary = AccountSummary(
      id = 7L,
      name = "بقالة الحبيشي",
      categoryId = 1L,
      categoryName = "نقاط البيع",
      currencyId = 1L,
      currencyName = "ريال",
      phoneNumber = "780870286",
      creditCeiling = 0.0,
      isCreditCeilingEnabled = false,
      debitCeiling = 0.0,
      isDebitCeilingEnabled = false,
      openingBalance = 0.0,
      openingBalanceType = TransactionType.DEBIT,
      totalCredit = 12_000.0,
      totalDebit = 15_000.0,
      netBalance = -3_000.0,
      transactionCount = 3,
    )

    val allRows = listOf(
      com.example.model.TransactionWithBalance(
        transaction = TransactionEntity(id = 1L, accountId = 7L, currencyId = 1L, amount = 10_000.0, type = TransactionType.CREDIT, timestamp = dec01, details = "تحصيل قديم"),
        runningBalance = 10_000.0,
      ),
      com.example.model.TransactionWithBalance(
        transaction = TransactionEntity(id = 2L, accountId = 7L, currencyId = 1L, amount = 15_000.0, type = TransactionType.DEBIT, timestamp = dec05, details = "توزيع الفترة"),
        runningBalance = -5_000.0,
      ),
      com.example.model.TransactionWithBalance(
        transaction = TransactionEntity(id = 3L, accountId = 7L, currencyId = 1L, amount = 2_000.0, type = TransactionType.CREDIT, timestamp = dec10, details = "سداد الفترة"),
        runningBalance = -3_000.0,
      ),
    )

    // 1. جميع الفترات
    val allReq = com.example.data.ReportRequest(reportType = ReportType.ACCOUNT_STATEMENT)
    val allFiltered = ReportExporter.filterAccountTransactions(allRows, allReq)
    assertEquals(3, allFiltered.size)
    val allTotals = ReportExporter.resolveAccountStatementTotals(summary, allFiltered, allReq)
    assertEquals(12_000.0, allTotals.totalCredit, 0.001)
    assertEquals(15_000.0, allTotals.totalDebit, 0.001)
    assertEquals(-3_000.0, allTotals.netBalance, 0.001)

    // 2. فترة محددة (من 4 إلى 10 ديسمبر) -> عمليتان فقط وإجمالي الفترة الدقيق
    val rangeReq = com.example.data.ReportRequest(
      reportType = ReportType.ACCOUNT_STATEMENT,
      startTimestamp = rangeStart,
      endTimestamp = rangeEnd,
    )
    val rangeFiltered = ReportExporter.filterAccountTransactions(allRows, rangeReq)
    assertEquals(2, rangeFiltered.size)
    assertTrue(rangeFiltered.none { it.transaction.id == 1L })

    val rangeTotals = ReportExporter.resolveAccountStatementTotals(summary, rangeFiltered, rangeReq)
    assertEquals(2_000.0, rangeTotals.totalCredit, 0.001)
    assertEquals(15_000.0, rangeTotals.totalDebit, 0.001)
    assertEquals(-13_000.0, rangeTotals.netBalance, 0.001)
  }
}
