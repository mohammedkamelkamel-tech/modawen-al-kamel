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
 * اختبارات وحدة لنافذة «حدد نوع الإشعار» وبناء ودمج إشعارات الحساب المتعددة
 * بما يضمن إمكانية اختيار أي عملية سابقة (مثل العمليات المقيدة بدون إنترنت) برصيدها اللحظي الدقيق.
 */
class NotificationSelectionTest {

  private fun sampleSummary(
    id: Long = 50L,
    name: String = "بقاله الحبيشي",
    netBalance: Double,
    txCount: Int,
  ): AccountSummary {
    return AccountSummary(
      id = id,
      name = name,
      categoryId = 1L,
      categoryName = "عملاء",
      currencyId = 1L,
      currencyName = "ريال",
      phoneNumber = "780870286",
      creditCeiling = 0.0,
      isCreditCeilingEnabled = false,
      debitCeiling = 0.0,
      isDebitCeilingEnabled = false,
      openingBalance = 0.0,
      openingBalanceType = TransactionType.DEBIT,
      totalCredit = 0.0,
      totalDebit = 0.0,
      netBalance = netBalance,
      transactionCount = txCount,
    )
  }

  @Test
  fun buildAccountNotificationOptionsListsBalanceOnlyAndAllTransactionsNewestFirst() {
    val account = AccountEntity(
      id = 50L,
      name = "بقاله الحبيشي",
      categoryId = 1L,
      currencyId = 1L,
      openingBalance = 35_155.0,
      openingBalanceType = TransactionType.DEBIT,
    )
    val tx1 = TransactionEntity(
      id = 1L,
      accountId = 50L,
      currencyId = 1L,
      amount = 8_500.0,
      type = TransactionType.CREDIT, // -35,155 + 8,500 = -26,655
      timestamp = 1_795_990_000_000L,
      details = "بيد محمد ثابت",
    )
    val tx2 = TransactionEntity(
      id = 2L,
      accountId = 50L,
      currencyId = 1L,
      amount = 5_500.0,
      type = TransactionType.DEBIT, // -26,655 - 5,500 = -32,155
      timestamp = 1_796_200_000_000L,
      details = "توزيع كروت بدون نت",
    )
    val tx3 = TransactionEntity(
      id = 3L,
      accountId = 50L,
      currencyId = 1L,
      amount = 2_000.0,
      type = TransactionType.CREDIT, // -32,155 + 2,000 = -30,155
      timestamp = 1_796_500_000_000L,
      details = "10 بسكوت ابو ولد",
    )

    val withBalances = TransactionRepository.computeRunningBalances(
      account = account,
      currencyId = 1L,
      chronological = listOf(tx1, tx2, tx3),
    )

    val summary = sampleSummary(netBalance = -30_155.0, txCount = 3)
    val options = MessageDispatcher.buildAccountNotificationOptions(
      account = summary,
      transactions = withBalances,
      settings = AppSettingsEntity(),
    )

    // خيار الرصيد فقط + 3 عمليات = 4 خيارات
    assertEquals(4, options.size)

    // الخيار الأول: إشعار بالرصيد فقط
    assertEquals("balance_only", options[0].id)
    assertTrue(options[0].isBalanceOnly)
    assertTrue(options[0].messageText.contains("الإجمالي عليك: 30,155 ريال"))
    assertFalse(options[0].messageText.contains("التفاصيل:"))

    // العمليات مرتبة من الأحدث للأقدم
    assertEquals("tx_3", options[1].id)
    assertEquals(-30_155.0, options[1].runningBalance, 0.001)
    assertTrue(options[1].titleLabel.startsWith("آخر عملية"))
    assertTrue(options[1].messageText.contains("10 بسكوت ابو ولد"))
    assertTrue(options[1].messageText.contains("الإجمالي عليك: 30,155 ريال"))

    // العملية السابقة التي قُيدت بدون إنترنت تحتفظ برصيدها اللحظي 32,155
    assertEquals("tx_2", options[2].id)
    assertEquals(-32_155.0, options[2].runningBalance, 0.001)
    assertTrue(options[2].titleLabel.startsWith("عملية سابقة"))
    assertTrue(options[2].messageText.contains("توزيع كروت بدون نت"))
    assertTrue(options[2].messageText.contains("الإجمالي عليك: 32,155 ريال"))
    assertFalse(options[2].messageText.contains("30,155"))

    assertEquals("tx_1", options[3].id)
    assertEquals(-26_655.0, options[3].runningBalance, 0.001)
    assertTrue(options[3].messageText.contains("الإجمالي عليك: 26,655 ريال"))
  }

  @Test
  fun combineSelectedNotificationsPreservesSingleMessageAndOrdersMultipleChronologically() {
    val account = AccountEntity(
      id = 50L,
      name = "بقاله الحبيشي",
      categoryId = 1L,
      currencyId = 1L,
      openingBalance = 35_155.0,
      openingBalanceType = TransactionType.DEBIT,
    )
    val txOld = TransactionEntity(
      id = 10L,
      accountId = 50L,
      currencyId = 1L,
      amount = 5_000.0,
      type = TransactionType.CREDIT, // -30,155
      timestamp = 1_796_100_000_000L,
      details = "تحصيل أول بدون نت",
    )
    val txNew = TransactionEntity(
      id = 11L,
      accountId = 50L,
      currencyId = 1L,
      amount = 1_000.0,
      type = TransactionType.DEBIT, // -31,155
      timestamp = 1_796_200_000_000L,
      details = "توزيع ثان بدون نت",
    )
    val withBalances = TransactionRepository.computeRunningBalances(
      account = account,
      currencyId = 1L,
      chronological = listOf(txOld, txNew),
    )
    val summary = sampleSummary(netBalance = -31_155.0, txCount = 2)
    val options = MessageDispatcher.buildAccountNotificationOptions(
      account = summary,
      transactions = withBalances,
      settings = AppSettingsEntity(),
    )

    // اختيار فارغ
    assertEquals("", MessageDispatcher.combineSelectedNotifications(emptyList()))

    // اختيار عملية واحدة قديمة فقط -> نصها كما هو بدون فاصل
    val singleOld = options.first { it.id == "tx_10" }
    val singleText = MessageDispatcher.combineSelectedNotifications(listOf(singleOld))
    assertEquals(singleOld.messageText, singleText)
    assertFalse(singleText.contains("━━━━━━━━━━"))

    // اختيار عدة إشعارات (بما فيها الرصيد فقط + العمليتين) -> الأقدم ثم الأحدث ثم إشعار الرصيد في النهاية
    val combined = MessageDispatcher.combineSelectedNotifications(
      listOf(
        options.first { it.id == "balance_only" },
        options.first { it.id == "tx_11" },
        options.first { it.id == "tx_10" },
      )
    )
    val oldIndex = combined.indexOf("تحصيل أول بدون نت")
    val newIndex = combined.indexOf("توزيع ثان بدون نت")
    val lastSeparatorIndex = combined.lastIndexOf("━━━━━━━━━━")
    assertTrue("يجب أن يظهر الإشعار الأقدم قبل الأحدث", oldIndex in 0 until newIndex)
    assertTrue("يجب أن يوضع إشعار الرصيد الإجمالي بعد الفاصل الأخير", lastSeparatorIndex > newIndex)
    assertTrue(combined.substring(lastSeparatorIndex).contains("الإجمالي عليك: 31,155 ريال"))
  }

  @Test
  fun accountWithNoTransactionsStillProvidesBalanceOnlyOption() {
    val summary = sampleSummary(netBalance = 1_500.0, txCount = 0)
    val options = MessageDispatcher.buildAccountNotificationOptions(
      account = summary,
      transactions = emptyList(),
      settings = AppSettingsEntity(),
    )
    assertEquals(1, options.size)
    assertEquals("balance_only", options.first().id)
    assertTrue(options.first().messageText.contains("الإجمالي لك: 1,500 ريال"))
  }
}
