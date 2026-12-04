package com.example

import com.example.data.MessageDispatcher
import com.example.data.repository.TransactionRepository
import com.example.model.AccountEntity
import com.example.model.AccountSummary
import com.example.model.AppSettingsEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * اختبارات وحدة للتحقق من احتساب الرصيد التراكمي اللحظي لكل عملية على حدة
 * داخل رسائل إشعارات الواتساب التلقائية عند تقييد أكثر من عملية لنفس العميل.
 */
class RunningBalanceNotificationTest {

  private fun sampleSummary(
    id: Long = 10L,
    name: String = "بقالة الأمل",
    finalNetBalance: Double,
  ): AccountSummary {
    return AccountSummary(
      id = id,
      name = name,
      categoryId = 1L,
      categoryName = "عملاء",
      currencyId = 1L,
      currencyName = "ريال",
      phoneNumber = "776050808",
      creditCeiling = 0.0,
      isCreditCeilingEnabled = false,
      debitCeiling = 0.0,
      isDebitCeilingEnabled = false,
      openingBalance = 0.0,
      openingBalanceType = TransactionType.CREDIT,
      totalCredit = 0.0,
      totalDebit = 0.0,
      netBalance = finalNetBalance,
      transactionCount = 0,
    )
  }

  @Test
  fun consecutiveCollectionThenDistributionUsesInstantaneousRunningBalanceForEachMessage() {
    val account = AccountEntity(
      id = 10L,
      name = "بقالة الأمل",
      categoryId = 1L,
      currencyId = 1L,
      openingBalance = 4_645.0,
      openingBalanceType = TransactionType.DEBIT, // رصيد سابق عليه 4,645 ريال
    )

    val collectionTx = TransactionEntity(
      id = 101L,
      accountId = 10L,
      currencyId = 1L,
      amount = 12_000.0,
      type = TransactionType.CREDIT, // تحصيل -> له
      timestamp = 1_764_849_600_000L,
      details = "بيد محمد ثابت",
    )
    val distributionTx = TransactionEntity(
      id = 102L,
      accountId = 10L,
      currencyId = 1L,
      amount = 12_100.0,
      type = TransactionType.DEBIT, // توزيع -> عليه
      timestamp = 1_764_849_600_001L,
      details = "10 - 20 - 5 - 0 بيد محمد ثابت",
    )

    val runningMap = TransactionRepository.computeRunningBalances(
      account = account,
      currencyId = 1L,
      chronological = listOf(collectionTx, distributionTx),
    ).associate { it.transaction.id to it.runningBalance }

    // الرصيد اللحظي بعد التحصيل: -4,645 + 12,000 = +7,355 (لك)
    assertEquals(7_355.0, runningMap.getValue(101L), 0.001)
    // الرصيد اللحظي بعد التوزيع: +7,355 - 12,100 = -4,745 (عليك)
    assertEquals(-4_745.0, runningMap.getValue(102L), 0.001)

    // حتى لو كان ملخص الحساب يحمل الرصيد النهائي الأخير (-4,745)، يجب أن تعكس كل رسالة رصيدها اللحظي
    val finalSummaryAfterBatch = sampleSummary(finalNetBalance = -4_745.0)
    val settings = AppSettingsEntity()

    val firstMessage = MessageDispatcher.formatBalanceNotification(
      account = finalSummaryAfterBatch,
      settings = settings,
      latestTransaction = collectionTx,
      includeDetails = true,
      runningBalanceOverride = runningMap.getValue(101L),
    )
    val secondMessage = MessageDispatcher.formatBalanceNotification(
      account = finalSummaryAfterBatch,
      settings = settings,
      latestTransaction = distributionTx,
      includeDetails = true,
      runningBalanceOverride = runningMap.getValue(102L),
    )

    // الرسالة الأولى (التحصيل): الإجمالي لك: 7,355 ريال
    assertTrue("الرسالة الأولى يجب أن تحتوي على مبلغ التحصيل", firstMessage.contains("لك مبلغ وقدره: 12,000 ريال"))
    assertTrue("الرسالة الأولى يجب أن تعرض الرصيد اللحظي لك: 7,355", firstMessage.contains("الإجمالي لك: 7,355 ريال"))
    assertFalse("الرسالة الأولى يجب ألا تعرض الرصيد النهائي اللاحق 4,745", firstMessage.contains("4,745"))

    // الرسالة الثانية (التوزيع): الإجمالي عليك: 4,745 ريال
    assertTrue("الرسالة الثانية يجب أن تحتوي على مبلغ التوزيع", secondMessage.contains("عليك مبلغ وقدره: 12,100 ريال"))
    assertTrue("الرسالة الثانية يجب أن تعرض الرصيد اللحظي عليك: 4,745", secondMessage.contains("الإجمالي عليك: 4,745 ريال"))
    assertFalse("الرسالة الثانية يجب ألا تعرض الرصيد السابق 7,355", secondMessage.contains("7,355"))
  }

  @Test
  fun balancedRunningTotalDisplaysZeroBalancedPhrase() {
    val account = AccountEntity(
      id = 20L,
      name = "محل النور",
      categoryId = 1L,
      currencyId = 1L,
      openingBalance = 5_000.0,
      openingBalanceType = TransactionType.DEBIT,
    )
    val settlementTx = TransactionEntity(
      id = 201L,
      accountId = 20L,
      currencyId = 1L,
      amount = 5_000.0,
      type = TransactionType.CREDIT,
      timestamp = 1_764_849_600_000L,
      details = "سداد كامل",
    )
    val newDebitTx = TransactionEntity(
      id = 202L,
      accountId = 20L,
      currencyId = 1L,
      amount = 3_200.0,
      type = TransactionType.DEBIT,
      timestamp = 1_764_849_600_001L,
      details = "توزيع جديد",
    )

    val runningMap = TransactionRepository.computeRunningBalances(
      account = account,
      currencyId = 1L,
      chronological = listOf(settlementTx, newDebitTx),
    ).associate { it.transaction.id to it.runningBalance }

    assertEquals(0.0, runningMap.getValue(201L), 0.0001)
    assertEquals(-3_200.0, runningMap.getValue(202L), 0.0001)

    val summary = sampleSummary(id = 20L, name = "محل النور", finalNetBalance = -3_200.0)
    val msg1 = MessageDispatcher.formatBalanceNotification(
      account = summary,
      settings = AppSettingsEntity(),
      latestTransaction = settlementTx,
      includeDetails = true,
      runningBalanceOverride = runningMap.getValue(201L),
    )
    val msg2 = MessageDispatcher.formatBalanceNotification(
      account = summary,
      settings = AppSettingsEntity(),
      latestTransaction = newDebitTx,
      includeDetails = false,
      runningBalanceOverride = runningMap.getValue(202L),
    )

    assertTrue(msg1.contains("الرصيد متزن: 0 ريال"))
    assertTrue(msg2.contains("الإجمالي عليك: 3,200 ريال"))
    assertFalse(msg2.contains("التفاصيل:"))
  }
}
