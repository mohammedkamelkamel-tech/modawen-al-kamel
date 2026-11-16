package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MessageDispatcher
import com.example.data.ModawenDatabase
import com.example.data.repository.AccountRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.CurrencyRepository
import com.example.data.repository.SettingsRepository
import com.example.data.repository.TransactionRepository
import com.example.model.AccountEntity
import com.example.model.AppSettingsEntity
import com.example.model.CategoryEntity
import com.example.model.CurrencyEntity
import com.example.model.TransactionEntity
import com.example.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModawenDatabaseTest {

  private lateinit var db: ModawenDatabase
  private lateinit var categoryRepository: CategoryRepository
  private lateinit var currencyRepository: CurrencyRepository
  private lateinit var accountRepository: AccountRepository
  private lateinit var transactionRepository: TransactionRepository
  private lateinit var settingsRepository: SettingsRepository

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, ModawenDatabase::class.java)
      .allowMainThreadQueries()
      .build()

    categoryRepository = CategoryRepository(db.categoryDao())
    currencyRepository = CurrencyRepository(db.currencyDao())
    accountRepository = AccountRepository(db.accountDao())
    transactionRepository = TransactionRepository(db.transactionDao(), db.accountDao())
    settingsRepository = SettingsRepository(db.settingsDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun testLedgerCreditDebitAndRunningBalanceCalculations() = runTest {
    val catId = db.categoryDao().insertCategory(CategoryEntity(name = "نقاط البيع"))
    val curId = db.currencyDao().insertCurrency(CurrencyEntity(name = "ريال", isDefault = true))

    val accountId = accountRepository.insertAccount(
      AccountEntity(
        name = "بقاله الريمي",
        categoryId = catId,
        currencyId = curId,
        phoneNumber = "776050808",
        creditCeiling = 9000.0,
        isCreditCeilingEnabled = true,
        debitCeiling = 100000.0,
        isDebitCeilingEnabled = true,
        openingBalance = 1000.0,
        openingBalanceType = TransactionType.DEBIT,
      )
    )

    transactionRepository.insertTransaction(
      TransactionEntity(
        accountId = accountId,
        currencyId = curId,
        amount = 26500.0,
        type = TransactionType.DEBIT,
        timestamp = 1000L,
        details = "بيد محمد ثابت",
      )
    )
    transactionRepository.insertTransaction(
      TransactionEntity(
        accountId = accountId,
        currencyId = curId,
        amount = 4000.0,
        type = TransactionType.CREDIT,
        timestamp = 2000L,
        details = "بيد محمد ثابت",
      )
    )

    val summary = accountRepository.getAccountSummaryById(accountId).first()
    assertNotNull(summary)
    assertEquals(4000.0, summary!!.totalCredit, 0.001)
    assertEquals(27500.0, summary.totalDebit, 0.001)
    assertEquals(-23500.0, summary.netBalance, 0.001)
    assertEquals(2, summary.transactionCount)

    val totals = accountRepository.getLedgerTotals(categoryId = catId).first()
    assertEquals(4000.0, totals.totalCredit, 0.001)
    assertEquals(27500.0, totals.totalDebit, 0.001)
    assertEquals(-23500.0, totals.netBalance, 0.001)

    val ledgerRows = transactionRepository.getTransactionsWithRunningBalance(accountId).first()
    assertEquals(2, ledgerRows.size)
    // Latest row first: -1000 - 26500 + 4000 = -23500
    assertEquals(-23500.0, ledgerRows[0].runningBalance, 0.001)
    // First chronological row: -1000 - 26500 = -27500
    assertEquals(-27500.0, ledgerRows[1].runningBalance, 0.001)

    settingsRepository.saveAppSettings(AppSettingsEntity(businessNameAr = "شبكة الكامل نت"))
    val savedSettings = settingsRepository.appSettings.first()
    assertEquals("شبكة الكامل نت", savedSettings.businessNameAr)

    // Verify transaction update & ceiling updates recalculate balances cleanly
    val firstTx = ledgerRows[1].transaction
    transactionRepository.updateTransaction(firstTx.copy(amount = 20000.0, details = "تعديل"))
    val updatedSummary = accountRepository.getAccountSummaryById(accountId).first()!!
    assertEquals(-17000.0, updatedSummary.netBalance, 0.001)

    accountRepository.updateAccountCeilings(
      accountId = accountId,
      creditCeiling = 15000.0,
      isCreditCeilingEnabled = true,
      debitCeiling = 120000.0,
      isDebitCeilingEnabled = false,
    )
    val updatedEntity = accountRepository.getAccountById(accountId).first()!!
    assertEquals(15000.0, updatedEntity.creditCeiling, 0.001)
    assertEquals(false, updatedEntity.isDebitCeilingEnabled)

    transactionRepository.deleteTransaction(firstTx)
    val afterDelete = accountRepository.getAccountSummaryById(accountId).first()!!
    assertEquals(1, afterDelete.transactionCount)
    assertEquals(3000.0, afterDelete.netBalance, 0.001)

    // Verify Phase 4 report range query & notification message formatting
    val rangeResults = transactionRepository.getTransactionsForReport(
      startTimestamp = 1500L,
      endTimestamp = 2500L,
    )
    assertEquals(1, rangeResults.size)

    val formattedNotification = MessageDispatcher.formatBalanceNotification(
      account = afterDelete,
      settings = savedSettings,
      latestTransaction = rangeResults.first(),
      includeDetails = true,
    )
    assertTrue(formattedNotification.contains("شبكة الكامل"))
    assertTrue(formattedNotification.contains("بقاله الريمي"))
    assertTrue(formattedNotification.contains("4,000"))

    // Verify Phase 5 annual closing rolls old transactions into openingBalance while preserving netBalance
    val archivedCount = transactionRepository.performAnnualClosing(cutoffTimestamp = 2500L)
    assertEquals(1, archivedCount)
    val postClosingSummary = accountRepository.getAccountSummaryById(accountId).first()!!
    assertEquals(3000.0, postClosingSummary.netBalance, 0.001)
    assertEquals(0, postClosingSummary.transactionCount)

    // Verify Phase 5 security, Arabic words, and backup scheduler helpers
    val words = com.example.data.ArabicNumberToWords.convert(1500.0, "ريال")
    assertTrue(words.contains("ألف") && words.contains("خمسمائة"))

    val hash = com.example.data.AppSecurityManager.hashPassword("1234")
    assertTrue(com.example.data.AppSecurityManager.verifyPassword("1234", hash))
    assertEquals(false, com.example.data.AppSecurityManager.verifyPassword("9999", hash))

    val (hour, minute) = com.example.data.AutoBackupScheduler.parseTime("02:30:00")
    assertEquals(2, hour)
    assertEquals(30, minute)
    assertEquals("02:30:00", com.example.data.AutoBackupScheduler.formatTime(hour, minute))
  }
}
