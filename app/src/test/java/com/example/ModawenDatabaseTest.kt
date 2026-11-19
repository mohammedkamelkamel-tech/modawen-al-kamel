package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MessageDispatcher
import com.example.data.ModawenDatabase
import com.example.data.PdfReportSection
import com.example.data.SmartPdfReportParser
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

  @Test
  fun testSmartPdfParsingMatchingAndAutoPosting() = runTest {
    val catId = db.categoryDao().insertCategory(CategoryEntity(name = "عام"))
    val curId = db.currencyDao().insertCurrency(CurrencyEntity(name = "ريال", isDefault = true))

    val raimiId = accountRepository.insertAccount(
      AccountEntity(name = "الريمي", categoryId = catId, currencyId = curId)
    )
    val habishiId = accountRepository.insertAccount(
      AccountEntity(name = "إبراهيم حبيشي", categoryId = catId, currencyId = curId)
    )
    val wasabiId = accountRepository.insertAccount(
      AccountEntity(name = "عبدة وصابي", categoryId = catId, currencyId = curId)
    )
    val madeenId = accountRepository.insertAccount(
      AccountEntity(name = "مدين", categoryId = catId, currencyId = curId)
    )
    val mohammedWasabiId = accountRepository.insertAccount(
      AccountEntity(name = "محمد وصابي", categoryId = catId, currencyId = curId)
    )
    val barakaId = accountRepository.insertAccount(
      AccountEntity(name = "البركة", categoryId = catId, currencyId = curId)
    )
    val farwaId = accountRepository.insertAccount(
      AccountEntity(name = "بقالة فروة", categoryId = catId, currencyId = curId)
    )

    val page1 = """
      الكامل للتوزيع والتحصيل
      الصفحة الأولى: تقرير التحصيل
      التاريخ: 2026-11-17
      الوقت: PM 11:49
      محمد وصابي
      7,000 ريال
      البركة
      6,000 ريال
      بقالة فروة
      2,000 ريال
      ابراهيم حبيشي
      1,750 ريال
      مدين
      7,225 ريال
      إجمالي التحصيل الفعلي: 23,975 ريال
    """.trimIndent()

    val page2 = """
      الكامل للتوزيع والتحصيل
      الصفحة الثانية: تفاصيل التوزيع
      التاريخ: 2026-11-17
      الوقت: PM 11:49
      ترتيب الأعداد: 500 - 250 - 200 - 100 ريال
      تفاصيل التوزيع (عدد الكروت)
      الريمي
      0-0-0-13
      عبدة وصابي
      100-0-0-0
      ابراهيم حبيشي
      10-5-0-0
      مدين
      40-15-5-0
    """.trimIndent()

    val page3 = """
      الكامل للتوزيع والتحصيل
      الصفحة الثالثة: قيمة التوزيع لكل محل
      التاريخ: 2026-11-17
      الوقت: PM 11:49
      الريمي
      5,850 ريال
      عبدة وصابي
      8,500 ريال
      100 - 0 - 0 - 0
      ابراهيم حبيشي
      1,750 ريال
      10 - 5 - 0 - 0
      مدين
      7,225 ريال
      40 - 15 - 5 - 0
      إجمالي قيمة التوزيع لجميع المحلات: 23,325 ريال
    """.trimIndent()

    val parsed = SmartPdfReportParser.parseExtractedPages(listOf(page1, page2, page3))
    assertEquals("2026-11-17", parsed.reportDateString)

    // التحقق من قسم التحصيل (له + عبارة التفاصيل فقط دون خلط كروت التوزيع)
    val collectionEntries = parsed.entries.filter { it.section == PdfReportSection.COLLECTION }
    assertEquals(5, collectionEntries.size)
    collectionEntries.forEach { entry ->
      assertEquals(TransactionType.CREDIT, entry.transactionType)
      assertEquals("", entry.cardDetails)
      assertEquals("بيد محمد ثابت", entry.formattedDetails)
    }

    // التحقق من قسم قيمة التوزيع لكل محل (عليه + أعداد الكروت من الصفحة الثانية + عبارة التفاصيل)
    val distEntries = parsed.entries.filter { it.section == PdfReportSection.DISTRIBUTION }
    assertEquals(4, distEntries.size)
    distEntries.forEach { entry ->
      assertEquals(TransactionType.DEBIT, entry.transactionType)
    }

    val raimiEntry = distEntries.first { it.shopName == "الريمي" }
    assertEquals(5850.0, raimiEntry.amount, 0.001)
    // حتى لو لم تظهر أعداد الكروت في الصفحة الثالثة، يتم إثراؤها تلقائياً من الصفحة الثانية (تفاصيل التوزيع)
    assertEquals("0 - 0 - 0 - 13", raimiEntry.cardDetails)
    assertEquals("0 - 0 - 0 - 13 بيد محمد ثابت", raimiEntry.formattedDetails)
    assertEquals(TransactionType.DEBIT, raimiEntry.transactionType)

    // محاكاة تقييد تبويب "الكل" (التحصيل كـ له + التوزيع كـ عليه معاً في دفعة واحدة)
    assertEquals(9, parsed.entries.size)
    val allAccounts = accountRepository.getAllAccountsList()
    val toPostAll = parsed.entries.mapNotNull { entry ->
      val matched = SmartPdfReportParser.matchAccount(entry.shopName, allAccounts) ?: return@mapNotNull null
      TransactionEntity(
        accountId = matched.account.id,
        currencyId = matched.account.currencyId,
        amount = entry.amount,
        type = entry.transactionType,
        timestamp = parsed.reportDateMillis,
        details = entry.formattedDetails,
      )
    }
    assertEquals(9, toPostAll.size)
    assertEquals(5, toPostAll.count { it.type == TransactionType.CREDIT })
    assertEquals(4, toPostAll.count { it.type == TransactionType.DEBIT })
    val inserted = transactionRepository.insertTransactionsBatch(toPostAll)
    assertEquals(9, inserted)

    // الريمي: توزيع فقط (عليه 5850)
    val raimiSummary = accountRepository.getAccountSummaryById(raimiId).first()!!
    assertEquals(-5850.0, raimiSummary.netBalance, 0.001)
    assertEquals(5850.0, raimiSummary.totalDebit, 0.001)
    assertEquals(0.0, raimiSummary.totalCredit, 0.001)

    // محمد وصابي والبركة وبقالة فروة: تحصيل فقط (له)
    val mohammedWasabiSummary = accountRepository.getAccountSummaryById(mohammedWasabiId).first()!!
    assertEquals(7000.0, mohammedWasabiSummary.netBalance, 0.001)
    assertEquals(7000.0, mohammedWasabiSummary.totalCredit, 0.001)

    val barakaSummary = accountRepository.getAccountSummaryById(barakaId).first()!!
    assertEquals(6000.0, barakaSummary.netBalance, 0.001)

    val farwaSummary = accountRepository.getAccountSummaryById(farwaId).first()!!
    assertEquals(2000.0, farwaSummary.netBalance, 0.001)

    // إبراهيم حبيشي ومدين: موجودان في التحصيل (له) والتوزيع (عليه) بنفس اليوم والمبلغ دون تضارب
    val habishiSummary = accountRepository.getAccountSummaryById(habishiId).first()!!
    assertEquals(1750.0, habishiSummary.totalCredit, 0.001)
    assertEquals(1750.0, habishiSummary.totalDebit, 0.001)
    assertEquals(0.0, habishiSummary.netBalance, 0.001)

    val madeenSummary = accountRepository.getAccountSummaryById(madeenId).first()!!
    assertEquals(7225.0, madeenSummary.totalCredit, 0.001)
    assertEquals(7225.0, madeenSummary.totalDebit, 0.001)
    assertEquals(0.0, madeenSummary.netBalance, 0.001)

    val wasabiSummary = accountRepository.getAccountSummaryById(wasabiId).first()!!
    assertEquals(-8500.0, wasabiSummary.netBalance, 0.001)

    // التحقق من تفاصيل العمليات المخزنة في Room
    val habishiTxs = transactionRepository.getTransactionsForAccount(habishiId).first()
    assertEquals(2, habishiTxs.size)
    assertEquals("بيد محمد ثابت", habishiTxs.first { it.type == TransactionType.CREDIT }.details)
    assertEquals("10 - 5 - 0 - 0 بيد محمد ثابت", habishiTxs.first { it.type == TransactionType.DEBIT }.details)

    // التحقق من التحليل الحقيقي لملف PDF المرفق إن وجد في بيئة العمل
    val attachedPdf = listOf(
      java.io.File("public/assets/aistudio/2026-11-17_9acedb59.pdf"),
      java.io.File("../public/assets/aistudio/2026-11-17_9acedb59.pdf"),
    ).firstOrNull { it.exists() }
    if (attachedPdf != null) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
      val realParsed = attachedPdf.inputStream().use { SmartPdfReportParser.parseFromInputStream(it) }
      assertEquals("2026-11-17", realParsed.reportDateString)

      val realCollection = realParsed.entries.filter { it.section == PdfReportSection.COLLECTION }
      assertEquals(6, realCollection.size)
      assertEquals(25475.0, realCollection.sumOf { it.amount }, 0.001)
      realCollection.forEach { entry ->
        assertEquals(TransactionType.CREDIT, entry.transactionType)
        assertEquals("", entry.cardDetails)
        assertEquals("بيد محمد ثابت", entry.formattedDetails)
      }

      val realDist = realParsed.entries.filter { it.section == PdfReportSection.DISTRIBUTION }
      assertEquals(4, realDist.size)
      assertEquals(23325.0, realDist.sumOf { it.amount }, 0.001)
      realDist.forEach { entry ->
        assertEquals(TransactionType.DEBIT, entry.transactionType)
      }
      val raimiReal = realDist.first { it.shopName == "الريمي" }
      assertEquals(5850.0, raimiReal.amount, 0.001)
      assertEquals("0 - 0 - 0 - 13 بيد محمد ثابت", raimiReal.formattedDetails)
      val habishiReal = realDist.first { it.shopName == "ابراهيم حبيشي" }
      assertEquals(1750.0, habishiReal.amount, 0.001)
      assertEquals("10 - 5 - 0 - 0 بيد محمد ثابت", habishiReal.formattedDetails)
      val wasabiReal = realDist.first { it.shopName == "عبدة وصابي" }
      assertEquals(8500.0, wasabiReal.amount, 0.001)
      assertEquals("100 - 0 - 0 - 0 بيد محمد ثابت", wasabiReal.formattedDetails)
      val madeenReal = realDist.first { it.shopName == "مدين" }
      assertEquals(7225.0, madeenReal.amount, 0.001)
      assertEquals("40 - 15 - 5 - 0 بيد محمد ثابت", madeenReal.formattedDetails)
    }
  }

  @Test
  fun testAutoNotificationChannelResolutionAndPostSaveFormatting() = runTest {
    val enabledWaDetails = com.example.model.AutoMessageRuleEntity(
      channel = com.example.model.AutoMessageChannel.WHATSAPP_WITH_DETAILS,
      isEnabled = true,
    )
    assertEquals(
      com.example.model.AutoMessageChannel.WHATSAPP_WITH_DETAILS,
      MessageDispatcher.resolveAutoDispatchChannel(
        com.example.model.AutoMessageAccountMode.GLOBAL_DEFAULT,
        enabledWaDetails,
      ),
    )
    assertEquals(
      null,
      MessageDispatcher.resolveAutoDispatchChannel(
        com.example.model.AutoMessageAccountMode.ALWAYS_DISABLED,
        enabledWaDetails,
      ),
    )

    val disabledGlobalRule = com.example.model.AutoMessageRuleEntity(
      channel = com.example.model.AutoMessageChannel.SMS_BALANCE,
      isEnabled = false,
    )
    assertEquals(
      null,
      MessageDispatcher.resolveAutoDispatchChannel(
        com.example.model.AutoMessageAccountMode.GLOBAL_DEFAULT,
        disabledGlobalRule,
      ),
    )
    assertEquals(
      com.example.model.AutoMessageChannel.SMS_BALANCE,
      MessageDispatcher.resolveAutoDispatchChannel(
        com.example.model.AutoMessageAccountMode.ALWAYS_ENABLED,
        disabledGlobalRule,
      ),
    )

    val catId = db.categoryDao().insertCategory(CategoryEntity(name = "عام"))
    val curId = db.currencyDao().insertCurrency(CurrencyEntity(name = "ريال", isDefault = true))
    val accountId = accountRepository.insertAccount(
      AccountEntity(name = "الريمي", categoryId = catId, currencyId = curId, phoneNumber = "776050808")
    )
    val tx = TransactionEntity(
      accountId = accountId,
      currencyId = curId,
      amount = 5850.0,
      type = TransactionType.DEBIT,
      timestamp = 10_000L,
      details = "0 - 0 - 0 - 13 بيد محمد ثابت",
    )
    transactionRepository.insertTransaction(tx)
    val postSaveSummary = accountRepository.getAccountSummaryById(accountId).first()!!
    val settings = AppSettingsEntity(
      msgIntro = "مؤسسة",
      msgBusinessName = "شبكة الكامل",
      msgDebitPhrase = "عليكم",
      msgTotalDebitPhrase = "الرصيد عليكم",
    )

    val withDetails = MessageDispatcher.formatBalanceNotification(
      account = postSaveSummary,
      settings = settings,
      latestTransaction = tx,
      includeDetails = true,
    )
    assertTrue(withDetails.contains("عليكم: 5,850 ريال"))
    assertTrue(withDetails.contains("0 - 0 - 0 - 13 بيد محمد ثابت"))
    assertTrue(withDetails.contains("الرصيد عليكم: 5,850 ريال"))

    val balanceOnly = MessageDispatcher.formatBalanceNotification(
      account = postSaveSummary,
      settings = settings,
      latestTransaction = tx,
      includeDetails = false,
    )
    assertTrue(!balanceOnly.contains("التفاصيل:"))
    assertTrue(balanceOnly.contains("الرصيد عليكم: 5,850 ريال"))
  }

  @Test
  fun testBatchPostingNotificationQueueCreationAndProgression() = runTest {
    val catId = db.categoryDao().insertCategory(CategoryEntity(name = "عام"))
    val curId = db.currencyDao().insertCurrency(CurrencyEntity(name = "ريال", isDefault = true))
    val acc1Id = accountRepository.insertAccount(
      AccountEntity(name = "الريمي", categoryId = catId, currencyId = curId, phoneNumber = "776050808")
    )
    val acc2Id = accountRepository.insertAccount(
      AccountEntity(
        name = "عبدة وصابي",
        categoryId = catId,
        currencyId = curId,
        phoneNumber = "777112233",
        autoMessageMode = com.example.model.AutoMessageAccountMode.ALWAYS_DISABLED,
      )
    )
    val acc3Id = accountRepository.insertAccount(
      AccountEntity(name = "مدين", categoryId = catId, currencyId = curId, phoneNumber = "771223344")
    )

    val saved = transactionRepository.insertTransactionsBatchReturningSaved(
      listOf(
        TransactionEntity(
          accountId = acc1Id,
          currencyId = curId,
          amount = 5850.0,
          type = TransactionType.DEBIT,
          timestamp = 10_000L,
          details = "0 - 0 - 0 - 13 بيد محمد ثابت",
        ),
        TransactionEntity(
          accountId = acc2Id,
          currencyId = curId,
          amount = 8500.0,
          type = TransactionType.DEBIT,
          timestamp = 10_000L,
          details = "100 - 0 - 0 - 0 بيد محمد ثابت",
        ),
        TransactionEntity(
          accountId = acc3Id,
          currencyId = curId,
          amount = 7225.0,
          type = TransactionType.DEBIT,
          timestamp = 10_000L,
          details = "40 - 15 - 5 - 0 بيد محمد ثابت",
        ),
      )
    )

    assertEquals(3, saved.size)
    assertTrue(saved.all { it.id > 0L })

    val globalRule = com.example.model.AutoMessageRuleEntity(
      channel = com.example.model.AutoMessageChannel.WHATSAPP_WITH_DETAILS,
      isEnabled = true,
    )
    val settings = AppSettingsEntity()
    val accountsMap = accountRepository.getAllAccountsList().associateBy { it.id }

    val queued = saved.mapNotNull { tx ->
      val entity = accountsMap[tx.accountId] ?: return@mapNotNull null
      val channel = MessageDispatcher.resolveAutoDispatchChannel(entity.autoMessageMode, globalRule)
        ?: return@mapNotNull null
      val summary = accountRepository.getAccountSummaryById(tx.accountId, tx.currencyId).first()!!
      com.example.viewmodel.PendingBatchNotification(
        id = tx.id,
        account = summary,
        latestTransaction = tx,
        settings = settings,
        channel = channel,
        previewMessage = MessageDispatcher.formatBalanceNotification(
          account = summary,
          settings = settings,
          latestTransaction = tx,
          includeDetails = true,
        ),
      )
    }

    // الحساب المعطّل تلقائياً يتم استثناؤه، ويبقى الحسابان المفعّلان
    assertEquals(2, queued.size)
    assertTrue(queued[0].previewMessage.contains("5,850"))
    assertTrue(queued[1].previewMessage.contains("7,225"))

    val queueInitial = com.example.viewmodel.BatchNotificationQueueState(items = queued)
    assertEquals(0, queueInitial.nextPendingIndex)
    assertEquals(2, queueInitial.pendingCount)
    assertEquals(false, queueInitial.isCompleted)

    val queueAfterFirst = queueInitial.copy(
      items = queueInitial.items.mapIndexed { idx, item ->
        if (idx == 0) item.copy(status = com.example.viewmodel.BatchDispatchStatus.DISPATCHED) else item
      }
    )
    assertEquals(1, queueAfterFirst.nextPendingIndex)
    assertEquals(1, queueAfterFirst.dispatchedCount)
    assertEquals(1, queueAfterFirst.pendingCount)

    val queueCompleted = queueAfterFirst.copy(
      items = queueAfterFirst.items.mapIndexed { idx, item ->
        if (idx == 1) item.copy(status = com.example.viewmodel.BatchDispatchStatus.DISPATCHED) else item
      }
    )
    assertEquals(null, queueCompleted.nextPendingIndex)
    assertEquals(2, queueCompleted.dispatchedCount)
    assertEquals(true, queueCompleted.isCompleted)

    assertEquals("967776050808", MessageDispatcher.normalizeWhatsAppPhone("776050808"))
    assertEquals("967776050808", MessageDispatcher.normalizeWhatsAppPhone("00967776050808"))
    assertEquals("967776050808", MessageDispatcher.normalizeWhatsAppPhone("+967 776-050-808"))
  }

  @Test
  fun testAccountEditAndDeleteCascade() = runTest {
    val cat1Id = db.categoryDao().insertCategory(CategoryEntity(name = "عام"))
    val cat2Id = db.categoryDao().insertCategory(CategoryEntity(name = "كبار العملاء"))
    val curId = db.currencyDao().insertCurrency(CurrencyEntity(name = "ريال", isDefault = true))

    val accountId = accountRepository.insertAccount(
      AccountEntity(
        name = "متجر النور",
        categoryId = cat1Id,
        currencyId = curId,
        phoneNumber = "770112233",
        openingBalance = 500.0,
        openingBalanceType = TransactionType.DEBIT,
      )
    )

    transactionRepository.insertTransaction(
      TransactionEntity(
        accountId = accountId,
        currencyId = curId,
        amount = 1500.0,
        type = TransactionType.DEBIT,
        timestamp = 5_000L,
        details = "بضاعة",
      )
    )

    val updated = accountRepository.updateAccountInfo(
      accountId = accountId,
      name = "مركز النور التجاري",
      phoneNumber = "777998877",
      categoryId = cat2Id,
      currencyId = curId,
    )
    assertTrue(updated)

    val refreshedEntity = accountRepository.getAccountById(accountId).first()!!
    assertEquals("مركز النور التجاري", refreshedEntity.name)
    assertEquals("777998877", refreshedEntity.phoneNumber)
    assertEquals(cat2Id, refreshedEntity.categoryId)
    assertEquals(500.0, refreshedEntity.openingBalance, 0.001)

    val summaryAfterEdit = accountRepository.getAccountSummaryById(accountId).first()!!
    assertEquals(-2000.0, summaryAfterEdit.netBalance, 0.001)
    assertEquals(1, summaryAfterEdit.transactionCount)

    val deletedRows = accountRepository.deleteAccountById(accountId)
    assertEquals(1, deletedRows)
    assertEquals(null, accountRepository.getAccountById(accountId).first())
    val remainingTxs = transactionRepository.getTransactionsWithRunningBalance(accountId).first()
    assertTrue(remainingTxs.isEmpty())
  }

  @Test
  fun testContactPickerPhoneCleaningAndBackupDelayCalculation() {
    assertEquals(
      "+967776050808",
      com.example.data.ContactPickerHelper.cleanPhoneNumber("\u202A+967 776-050-808\u202C"),
    )
    assertEquals(
      "00967776050808",
      com.example.data.ContactPickerHelper.cleanPhoneNumber("\u200F00967 776 050 808\u200E"),
    )
    assertEquals(
      "",
      com.example.data.ContactPickerHelper.cleanPhoneNumber("   ---   "),
    )

    val cal = java.util.Calendar.getInstance().apply {
      set(java.util.Calendar.YEAR, 2026)
      set(java.util.Calendar.MONTH, java.util.Calendar.NOVEMBER)
      set(java.util.Calendar.DAY_OF_MONTH, 18)
      set(java.util.Calendar.HOUR_OF_DAY, 10)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val nowMillis = cal.timeInMillis

    // وقت لاحق في نفس اليوم (14:30) -> 4.5 ساعات
    val upcomingDelay = com.example.data.AutoBackupScheduler.computeInitialDelayMillis(
      timeString = "14:30:00",
      nowMillis = nowMillis,
    )
    assertEquals(4 * 3_600_000L + 30 * 60_000L, upcomingDelay)

    // وقت مضى اليوم (08:00) -> يُرحّل لليوم التالي (22 ساعة)
    val nextDayDelay = com.example.data.AutoBackupScheduler.computeInitialDelayMillis(
      timeString = "08:00:00",
      nowMillis = nowMillis,
    )
    assertEquals(22 * 3_600_000L, nextDayDelay)
  }

  @Test
  fun testOfflineDriveRetryStateCustomLocalFolderAndWorkConstraints() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.AutoBackupPreferences.clearLocalBackupFolderUri(context)
    com.example.data.AutoBackupPreferences.clearDriveOfflineError(context)

    // 1. تنسيق مسارات ذاكرة الهاتف من SAF DocumentTree
    assertEquals(
      "ذاكرة الهاتف / Documents/ModawenBackups",
      com.example.data.AutoBackupPreferences.formatTreeFolderLabel(
        "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FModawenBackups"
      ),
    )

    val customTreeUri = android.net.Uri.parse(
      "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FAlKamelBackups"
    )
    com.example.data.AutoBackupPreferences.saveLocalBackupFolderUri(context, customTreeUri)
    val prefsWithLocal = com.example.data.AutoBackupPreferences.getState(context)
    assertEquals("ذاكرة الهاتف / Download/AlKamelBackups", prefsWithLocal.localFolderLabel)
    assertNotNull(prefsWithLocal.localFolderUri)

    com.example.data.AutoBackupPreferences.clearLocalBackupFolderUri(context)
    assertEquals(null, com.example.data.AutoBackupPreferences.getLocalBackupFolderUri(context))

    // 2. حالة الخطأ وإعادة المحاولة التلقائية عند انقطاع الإنترنت
    com.example.data.AutoBackupPreferences.markDriveOfflineRetryPending(
      context = context,
      errorMessage = "فشل الرفع لعدم توفر الإنترنت",
      timestamp = 123_456_789L,
    )
    val offlineState = com.example.data.AutoBackupPreferences.getState(context)
    assertTrue(offlineState.isDriveRetryPending)
    assertEquals("فشل الرفع لعدم توفر الإنترنت", offlineState.lastDriveErrorMessage)
    assertEquals(123_456_789L, offlineState.lastDriveErrorAt)

    com.example.data.AutoBackupPreferences.clearDriveOfflineError(context)
    val clearedState = com.example.data.AutoBackupPreferences.getState(context)
    assertEquals(false, clearedState.isDriveRetryPending)
    assertEquals(null, clearedState.lastDriveErrorMessage)

    // 3. التحقق من قيود WorkManager (اتصال الإنترنت إلزامي + بيانات إعادة المحاولة)
    val retryRequest = com.example.data.AutoBackupScheduler.buildDriveRetryWorkRequest()
    assertEquals(
      androidx.work.NetworkType.CONNECTED,
      retryRequest.workSpec.constraints.requiredNetworkType,
    )
    assertEquals(
      androidx.work.BackoffPolicy.EXPONENTIAL,
      retryRequest.workSpec.backoffPolicy,
    )
    assertTrue(
      retryRequest.workSpec.input.getBoolean(
        com.example.data.DailyDriveBackupWorker.KEY_IS_RETRY_UPLOAD,
        false,
      )
    )
    assertTrue(
      retryRequest.workSpec.input.getBoolean(
        com.example.data.DailyDriveBackupWorker.KEY_FORCE_DRIVE_SYNC,
        false,
      )
    )
  }

  @Test
  fun testAccountAutoMessageConfigTransfersRemindersAndDriveRestore() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. ترميز وفك ترميز إعدادات الرسائل التلقائية على مستوى الحساب
    val configSmsBalance = com.example.data.AccountAutoMessageConfig(
      detailLevel = com.example.data.AccountDetailLevel.BALANCE_ONLY,
      preferredApp = com.example.data.PreferredSendApp.SMS,
      applyOnSendButtonTap = true,
    )
    val template = com.example.data.MessageDispatcher.encodeConfigToTemplate(configSmsBalance)
    val ruleSmsBalance = com.example.model.AutoMessageRuleEntity(
      accountId = 1L,
      channel = com.example.model.AutoMessageChannel.SMS_BALANCE,
      sendOnButtonTap = true,
      isEnabled = true,
      customTemplate = template,
    )
    val decoded = com.example.data.MessageDispatcher.decodeAccountAutoMessageConfig(
      accountMode = com.example.model.AutoMessageAccountMode.ALWAYS_ENABLED,
      accountRule = ruleSmsBalance,
    )
    assertEquals(com.example.data.AccountDetailLevel.BALANCE_ONLY, decoded.detailLevel)
    assertEquals(com.example.data.PreferredSendApp.SMS, decoded.preferredApp)
    assertTrue(decoded.applyOnSendButtonTap)

    val globalWa = com.example.model.AutoMessageRuleEntity(
      channel = com.example.model.AutoMessageChannel.WHATSAPP_WITH_DETAILS,
      isEnabled = true,
    )
    assertEquals(
      com.example.model.AutoMessageChannel.SMS_BALANCE,
      com.example.data.MessageDispatcher.resolveAutoDispatchChannel(
        accountMode = com.example.model.AutoMessageAccountMode.ALWAYS_ENABLED,
        accountRule = ruleSmsBalance,
        globalRule = globalWa,
      ),
    )

    val manualSms = com.example.data.MessageDispatcher.resolveManualSendAction(
      accountMode = com.example.model.AutoMessageAccountMode.ALWAYS_ENABLED,
      accountRule = ruleSmsBalance,
      globalRule = globalWa,
    )
    assertEquals(
      com.example.data.ManualSendResolution.SendDirect(com.example.model.AutoMessageChannel.SMS_BALANCE),
      manualSms,
    )

    val chooseOnSendRule = com.example.model.AutoMessageRuleEntity(
      accountId = 1L,
      channel = com.example.model.AutoMessageChannel.WHATSAPP_WITH_DETAILS,
      sendOnButtonTap = true,
      isEnabled = true,
      customTemplate = com.example.data.MessageDispatcher.encodeConfigToTemplate(
        com.example.data.AccountAutoMessageConfig(
          detailLevel = com.example.data.AccountDetailLevel.DETAILED,
          preferredApp = com.example.data.PreferredSendApp.CHOOSE_ON_SEND,
          applyOnSendButtonTap = true,
        )
      ),
    )
    val manualPrompt = com.example.data.MessageDispatcher.resolveManualSendAction(
      accountMode = com.example.model.AutoMessageAccountMode.ALWAYS_ENABLED,
      accountRule = chooseOnSendRule,
      globalRule = globalWa,
    )
    assertEquals(
      com.example.data.ManualSendResolution.PromptUser(includeDetails = true),
      manualPrompt,
    )

    // 2. التحويل بين الحسابات والتذكير
    val catId = db.categoryDao().insertCategory(CategoryEntity(name = "عام"))
    val curId = db.currencyDao().insertCurrency(CurrencyEntity(name = "ريال", isDefault = true))
    val sourceId = accountRepository.insertAccount(
      AccountEntity(name = "بقاله الريمي", categoryId = catId, currencyId = curId)
    )
    val targetId = accountRepository.insertAccount(
      AccountEntity(name = "عبدة وصابي", categoryId = catId, currencyId = curId)
    )

    val transferOk = transactionRepository.transferBetweenAccounts(
      fromAccountId = sourceId,
      fromAccountName = "بقاله الريمي",
      toAccountId = targetId,
      toAccountName = "عبدة وصابي",
      currencyId = curId,
      amount = 3500.0,
      details = "سداد مشترك",
      timestamp = 50_000L,
    )
    assertTrue(transferOk)

    val sourceSummary = accountRepository.getAccountSummaryById(sourceId).first()!!
    val targetSummary = accountRepository.getAccountSummaryById(targetId).first()!!
    assertEquals(-3500.0, sourceSummary.netBalance, 0.001)
    assertEquals(3500.0, targetSummary.netBalance, 0.001)

    accountRepository.updateAccountReminder(sourceId, 999_000L)
    assertEquals(999_000L, accountRepository.getAccountById(sourceId).first()!!.reminderTimestamp)
    accountRepository.updateAccountReminder(sourceId, null)
    assertEquals(null, accountRepository.getAccountById(sourceId).first()!!.reminderTimestamp)

    // 3. التحقق من توجيه منتقي الاسترجاع السحابي لجوجل درايف وعدم فتح ذاكرة الهاتف
    val driveIntent = com.example.data.DatabaseBackupManager.createGoogleDrivePickerIntent()
    assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT, driveIntent.action)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
      val initialUri = driveIntent.getParcelableExtra<android.net.Uri>(
        android.provider.DocumentsContract.EXTRA_INITIAL_URI
      )
      assertEquals(
        "content://com.google.android.apps.docs.storage/root",
        initialUri?.toString(),
      )
    }

    val snapshotEntry = com.example.data.DatabaseBackupManager.createDriveSyncSnapshot(
      context = context,
      database = db,
      frequency = com.example.model.SyncFrequency.DAILY,
    )
    val candidates = com.example.data.DatabaseBackupManager.listGoogleDriveRestoreCandidates(context)
    assertTrue(candidates.any { it.name == snapshotEntry.name })
  }

  @Test
  fun hourlyDriveSync_workRequest_autoBackupPrefs_andDriveRestClientParsing() {
    val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    // 1. التحقق من طلب المزامنة الساعية عبر WorkManager (كل ساعة + اشتراط الإنترنت)
    val hourlyRequest = com.example.data.AutoBackupScheduler.buildHourlySyncWorkRequest()
    assertTrue(
      hourlyRequest.tags.contains(com.example.data.AutoBackupScheduler.TAG_HOURLY_SYNC_WORK)
    )
    assertEquals(
      androidx.work.NetworkType.CONNECTED,
      hourlyRequest.workSpec.constraints.requiredNetworkType,
    )
    assertEquals(3_600_000L, hourlyRequest.workSpec.intervalDuration)

    // 2. التحقق من تخزين حالة مجلد التطبيق والمزامنة الساعية في AutoBackupPreferences
    com.example.data.AutoBackupPreferences.saveDriveAppFolder(
      context = context,
      folderId = "folder_abc_123",
      folderName = com.example.data.GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
    )
    com.example.data.AutoBackupPreferences.setHourlySyncEnabled(context, true)
    com.example.data.AutoBackupPreferences.recordSyncOutcome(
      context = context,
      isSuccess = true,
      message = "نجحت المزامنة الساعية",
      isHourly = true,
      timestamp = 123_456_789L,
    )
    val prefsState = com.example.data.AutoBackupPreferences.getState(context)
    assertEquals("folder_abc_123", prefsState.driveAppFolderId)
    assertEquals(com.example.data.GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME, prefsState.driveAppFolderName)
    assertTrue(prefsState.isDriveAuthorized)
    assertTrue(prefsState.isHourlySyncEnabled)
    assertEquals(123_456_789L, prefsState.lastHourlySyncAt)
    assertEquals(true, prefsState.lastSyncIsSuccess)

    // 3. التحقق من دوال بناء وقراءة JSON لـ Google Drive REST API v3 وتفسير الأخطاء
    val folderJsonObj = org.json.JSONObject(
      com.example.data.GoogleDriveRestClient.buildCreateFolderJson("Modawen Al-Kamel")
    )
    assertEquals("Modawen Al-Kamel", folderJsonObj.getString("name"))
    assertEquals("application/vnd.google-apps.folder", folderJsonObj.getString("mimeType"))

    val uploadMetaObj = org.json.JSONObject(
      com.example.data.GoogleDriveRestClient.buildUploadMetadataJson(
        fileName = "Modawen_AlKamel_Drive_2026-11-18.db.bin",
        parentFolderId = "folder_abc_123",
      )
    )
    assertEquals("Modawen_AlKamel_Drive_2026-11-18.db", uploadMetaObj.getString("name"))
    assertEquals(com.example.data.DatabaseBackupManager.BACKUP_MIME_TYPE, uploadMetaObj.getString("mimeType"))
    assertEquals("folder_abc_123", uploadMetaObj.getJSONArray("parents").getString(0))

    val searchJson = """
      {"files":[{"id":"drv_folder_99","name":"Modawen Al-Kamel"}]}
    """.trimIndent()
    assertEquals("drv_folder_99", com.example.data.GoogleDriveRestClient.parseFolderIdFromSearchJson(searchJson))

    val listJson = """
      {"files":[
        {"id":"f1","name":"Modawen_AlKamel_Drive_2026-11-18.db","size":"24576","modifiedTime":"2026-11-18T10:15:30.000Z"},
        {"id":"f2","name":"modawen_other_note.txt","size":"100","modifiedTime":"2026-11-18T10:00:00Z"},
        {"id":"f3","name":"modawen_backup.zip","size":"500","modifiedTime":"2026-11-18T09:00:00Z"}
      ]}
    """.trimIndent()
    val remoteFiles = com.example.data.GoogleDriveRestClient.parseRemoteFilesJson(listJson)
    assertEquals(1, remoteFiles.size)
    assertEquals("f1", remoteFiles.first().id)
    assertTrue(remoteFiles.first().name.endsWith(".db"))
    assertEquals(24576L, remoteFiles.first().sizeBytes)
    assertTrue(remoteFiles.first().modifiedTimeMillis > 0L)

    val authFailure = com.example.data.GoogleDriveRestClient.mapHttpFailure(
      401,
      """{"error":{"message":"Invalid Credentials"}}""",
    )
    assertTrue(authFailure.isAuthError)
    assertTrue(authFailure.reasonAr.contains("401"))

    val serverFailure = com.example.data.GoogleDriveRestClient.mapHttpFailure(503, "")
    assertTrue(serverFailure.isNetworkError)
    assertTrue(serverFailure.reasonAr.contains("503"))
  }

  @Test
  fun unifiedBackupFormat_allLocalAndDriveBackupsAreExclusivelyDb() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. التحقق من توحيد التسمية والامتداد (.db) لجميع أنواع النسخ الاحتياطي
    val localName = com.example.data.DatabaseBackupManager.buildLocalBackupFileName()
    val safName = com.example.data.DatabaseBackupManager.buildSafExportFileName()
    val restoreName = com.example.data.DatabaseBackupManager.buildRestorePointFileName("manual")
    val driveDailyName = com.example.data.DatabaseBackupManager.buildDriveBackupFileName(
      com.example.model.SyncFrequency.DAILY
    )
    val driveMonthlyName = com.example.data.DatabaseBackupManager.buildDriveBackupFileName(
      com.example.model.SyncFrequency.MONTHLY
    )

    listOf(localName, safName, restoreName, driveDailyName, driveMonthlyName).forEach { name ->
      assertTrue("Backup name $name must start with Modawen_AlKamel", name.startsWith("Modawen_AlKamel_"))
      assertTrue("Backup name $name must end strictly with .db", name.endsWith(".db"))
    }

    // 2. التحقق من معالجة وتصحيح أي امتدادات دخيلة أو مزدوجة مثل (.bin / .zip / .json)
    assertEquals(
      "Modawen_AlKamel_2026.db",
      com.example.data.DatabaseBackupManager.ensureDbFileName("Modawen_AlKamel_2026.db.bin"),
    )
    assertEquals(
      "Modawen_AlKamel_2026.db",
      com.example.data.DatabaseBackupManager.ensureDbFileName("Modawen_AlKamel_2026.json"),
    )
    assertEquals(
      "Modawen_AlKamel_2026.db",
      com.example.data.DatabaseBackupManager.ensureDbFileName("Modawen_AlKamel_2026.zip"),
    )
    assertEquals(
      "Modawen_AlKamel_2026.db",
      com.example.data.DatabaseBackupManager.ensureDbFileName("Modawen_AlKamel_2026"),
    )

    // 3. التحقق من الإنشاء الفعلي وحصر العرض على ملفات .db فقط
    val createdLocal = com.example.data.DatabaseBackupManager.createLocalBackup(context, db)
    assertTrue(createdLocal.name.endsWith(".db"))
    val createdRestore = com.example.data.DatabaseBackupManager.createRestorePoint(context, db, reason = "test")
    assertTrue(createdRestore.name.endsWith(".db"))
    val createdDrive = com.example.data.DatabaseBackupManager.createDriveSyncSnapshot(
      context,
      db,
      com.example.model.SyncFrequency.DAILY,
    )
    assertTrue(createdDrive.name.endsWith(".db"))

    val strayZipFile = java.io.File(createdLocal.file.parentFile, "stray_backup.zip").apply {
      writeText("not a db")
    }
    try {
      val localEntries = com.example.data.DatabaseBackupManager.listLocalBackups(context)
      assertTrue(localEntries.any { it.name == createdLocal.name })
      assertTrue(localEntries.all { it.name.endsWith(".db") })
      assertTrue(localEntries.none { it.name == strayZipFile.name })
    } finally {
      strayZipFile.delete()
      createdLocal.file.delete()
      createdRestore.file.delete()
      createdDrive.file.delete()
    }
  }

  @Test
  fun backupValidation_supportsMyEncDbGzipZipAndEmbeddedSqliteFormats() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val fakeSqliteBytes = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(256) { 0x42 }

    // 1. صيغة SQLite القياسية
    val rawFile = java.io.File(context.cacheDir, "test_raw_backup.db").apply {
      writeBytes(fakeSqliteBytes)
    }
    // 2. صيغة MYENCDB المشفرة عبر التطبيق (MYENCDB1 + IV + AES-GCM)
    val myEncV1File = java.io.File(context.cacheDir, "test_app_encrypted.myencdb").apply {
      writeBytes(com.example.data.DatabaseBackupManager.encryptBytesWithMyEncDbEnvelope(fakeSqliteBytes))
    }
    // 3. صيغة MYENCDB مغلفة لبيانات SQLite بإزاحة ترويسة مخصصة
    val myEncOffsetFile = java.io.File(context.cacheDir, "test_offset_myencdb.db").apply {
      writeBytes("MYENCDB\u0001\u0000\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII) + fakeSqliteBytes)
    }
    // 4. صيغة MYENCDB + ضغط GZIP
    val gzippedPayload = java.io.ByteArrayOutputStream().use { bos ->
      java.util.zip.GZIPOutputStream(bos).use { it.write(fakeSqliteBytes) }
      bos.toByteArray()
    }
    val myEncGzipFile = java.io.File(context.cacheDir, "test_gzip_myencdb.bak").apply {
      writeBytes("MYENCDB".toByteArray(Charsets.US_ASCII) + gzippedPayload)
    }
    // 5. أرشيف ZIP يحتوي على ملف .db
    val zipFile = java.io.File(context.cacheDir, "test_archive_backup.zip").apply {
      java.util.zip.ZipOutputStream(outputStream()).use { zos ->
        zos.putNextEntry(java.util.zip.ZipEntry("Modawen_AlKamel_Backup.db"))
        zos.write(fakeSqliteBytes)
        zos.closeEntry()
      }
    }
    // 6. ملف غير صالح (نص عشوائي)
    val invalidFile = java.io.File(context.cacheDir, "not_a_backup.txt").apply {
      writeText("hello world plain text file")
    }

    try {
      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.RAW_SQLITE,
        com.example.data.DatabaseBackupManager.detectBackupFormat(rawFile),
      )
      assertTrue(com.example.data.DatabaseBackupManager.isValidBackupFile(rawFile))

      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.MYENCDB,
        com.example.data.DatabaseBackupManager.detectBackupFormat(myEncV1File),
      )
      assertTrue(com.example.data.DatabaseBackupManager.isValidBackupFile(myEncV1File))

      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.MYENCDB,
        com.example.data.DatabaseBackupManager.detectBackupFormat(myEncOffsetFile),
      )
      assertTrue(com.example.data.DatabaseBackupManager.isValidBackupFile(myEncOffsetFile))

      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.MYENCDB,
        com.example.data.DatabaseBackupManager.detectBackupFormat(myEncGzipFile),
      )
      assertTrue(com.example.data.DatabaseBackupManager.isValidBackupFile(myEncGzipFile))

      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.ZIP,
        com.example.data.DatabaseBackupManager.detectBackupFormat(zipFile),
      )
      assertTrue(com.example.data.DatabaseBackupManager.isValidBackupFile(zipFile))

      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.UNKNOWN,
        com.example.data.DatabaseBackupManager.detectBackupFormat(invalidFile),
      )
      assertEquals(false, com.example.data.DatabaseBackupManager.isValidBackupFile(invalidFile))

      // التحقق من الاسترجاع الفعلي لملف MYENCDB المشفر عبر التطبيق دون خطأ البنية
      com.example.data.DatabaseBackupManager.restoreFromFile(
        context = context,
        database = db,
        sourceFile = myEncV1File,
        createUndoSnapshot = false,
      )
      val restoredTargetDb = context.getDatabasePath(com.example.data.ModawenDatabase.DATABASE_NAME)
      assertTrue(restoredTargetDb.exists())
      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.RAW_SQLITE,
        com.example.data.DatabaseBackupManager.detectBackupFormat(restoredTargetDb),
      )

      // التحقق من الاسترجاع الفعلي لملف MYENCDB + GZIP
      com.example.data.DatabaseBackupManager.restoreFromFile(
        context = context,
        database = db,
        sourceFile = myEncGzipFile,
        createUndoSnapshot = false,
      )
      assertEquals(
        com.example.data.DatabaseBackupManager.BackupPayloadFormat.RAW_SQLITE,
        com.example.data.DatabaseBackupManager.detectBackupFormat(restoredTargetDb),
      )
    } finally {
      rawFile.delete()
      myEncV1File.delete()
      myEncOffsetFile.delete()
      myEncGzipFile.delete()
      zipFile.delete()
      invalidFile.delete()
    }
  }

  @Test
  fun driveAuthTokenPersistence_andErrorCategorySeparation() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.data.DriveAuthTokenManager.clearAll(context)
    com.example.data.AutoBackupPreferences.clearDriveOfflineError(context)

    val baseNow = 1_760_000_000_000L
    // 1. حفظ التوكن بشكل مشفر ودائم في SharedPreferences
    com.example.data.DriveAuthTokenManager.saveToken(
      context = context,
      accessToken = "ya29.test-persistent-drive-token-123",
      accountEmail = "mohammedkamel.kamel@gmail.com",
      grantMethod = "AUTHORIZATION_CLIENT",
      expiresInSeconds = 3_300L,
      nowMillis = baseNow,
    )

    assertTrue(com.example.data.DriveAuthTokenManager.hasPersistentGrant(context))
    assertEquals(
      "mohammedkamel.kamel@gmail.com",
      com.example.data.DriveAuthTokenManager.getAuthorizedEmail(context),
    )
    assertEquals(
      "ya29.test-persistent-drive-token-123",
      com.example.data.DriveAuthTokenManager.getValidCachedToken(
        context = context,
        expectedEmail = "MohammedKamel.Kamel@gmail.com",
        nowMillis = baseNow + 60_000L,
      ),
    )

    // 2. تغيير البريد يمنع استخدام توكن حساب آخر، وانتهاء المدة يرفض التوكن المنتهي
    assertEquals(
      null,
      com.example.data.DriveAuthTokenManager.getValidCachedToken(
        context = context,
        expectedEmail = "other@gmail.com",
        nowMillis = baseNow + 60_000L,
      ),
    )
    assertEquals(
      null,
      com.example.data.DriveAuthTokenManager.getValidCachedToken(
        context = context,
        expectedEmail = "mohammedkamel.kamel@gmail.com",
        nowMillis = baseNow + 3_300_000L,
      ),
    )

    // 3. عند وجود توكن صالح حديث، authorize() يعيد التوكن فوراً دون مطالبة المستخدم بإعادة التفويض
    com.example.data.DriveAuthTokenManager.saveToken(
      context = context,
      accessToken = "ya29.fresh-live-token-xyz",
      accountEmail = "mohammedkamel.kamel@gmail.com",
      grantMethod = "GOOGLE_SIGN_IN",
      expiresInSeconds = 3_600L,
      nowMillis = System.currentTimeMillis(),
    )
    val authRes = com.example.data.GoogleDriveRestClient.authorize(
      context = context,
      accountEmail = "mohammedkamel.kamel@gmail.com",
    )
    assertTrue(authRes is com.example.data.DriveAuthResult.Authorized)
    assertEquals(
      "ya29.fresh-live-token-xyz",
      (authRes as com.example.data.DriveAuthResult.Authorized).accessToken,
    )

    // 4. إبطال التوكن المؤقت (عند 401) يزيل التوكن فقط مع الإبقاء على البريد وحالة التفويض الدائمة للتجديد الصامت
    com.example.data.DriveAuthTokenManager.invalidateAccessToken(context)
    assertEquals(
      null,
      com.example.data.DriveAuthTokenManager.getValidCachedToken(context),
    )
    assertTrue(com.example.data.DriveAuthTokenManager.hasPersistentGrant(context))
    assertEquals(
      "mohammedkamel.kamel@gmail.com",
      com.example.data.DriveAuthTokenManager.getAuthorizedEmail(context),
    )

    // 5. التفريق الواضح بين خطأ التفويض (AUTH_REQUIRED) وخطأ انقطاع الإنترنت (NETWORK_OFFLINE)
    com.example.data.AutoBackupPreferences.markDriveAuthRequired(
      context = context,
      errorMessage = "يتطلب تفويض Google Drive",
      timestamp = 500_000L,
    )
    val authErrorState = com.example.data.AutoBackupPreferences.getState(context)
    assertEquals(com.example.data.DriveErrorCategory.AUTH_REQUIRED, authErrorState.driveErrorCategory)
    assertEquals(false, authErrorState.isDriveRetryPending)
    assertEquals(false, authErrorState.isDriveAuthorized)
    assertEquals("يتطلب تفويض Google Drive", authErrorState.lastDriveErrorMessage)

    com.example.data.AutoBackupPreferences.markDriveOfflineRetryPending(
      context = context,
      errorMessage = "لا يوجد اتصال بالإنترنت",
      timestamp = 600_000L,
      retryWhenConnected = true,
    )
    val networkErrorState = com.example.data.AutoBackupPreferences.getState(context)
    assertEquals(com.example.data.DriveErrorCategory.NETWORK_OFFLINE, networkErrorState.driveErrorCategory)
    assertTrue(networkErrorState.isDriveRetryPending)

    com.example.data.DriveAuthTokenManager.clearAll(context)
    com.example.data.AutoBackupPreferences.clearDriveOfflineError(context)
  }

  @Test
  fun oauthDiagnostics_developerErrorIncludesPackageAndSha1AndSafGuidance() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val devError = com.google.android.gms.common.api.ApiException(
      com.google.android.gms.common.api.Status(
        com.google.android.gms.common.api.CommonStatusCodes.DEVELOPER_ERROR,
      )
    )
    val mappedDev = com.example.data.GoogleDriveRestClient.mapAuthorizationApiException(devError, context)
    assertTrue(mappedDev.reasonAr.contains(context.packageName))
    assertTrue(mappedDev.reasonAr.contains("SAF"))
    assertTrue(mappedDev.reasonAr.contains(com.example.data.GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME))
    assertEquals(false, mappedDev.isRecoverableOffline)

    val signInFailed = com.google.android.gms.common.api.ApiException(
      com.google.android.gms.common.api.Status(12500)
    )
    val mappedSignIn = com.example.data.GoogleDriveRestClient.mapAuthorizationApiException(signInFailed, context)
    assertTrue(mappedSignIn.reasonAr.contains("12500"))
    assertTrue(mappedSignIn.reasonAr.contains("SAF"))

    // التأكد من عدم حدوث انهيار عند استخراج بصمة SHA-1 أو تحليل Intent فارغ
    com.example.data.GoogleDriveRestClient.getAppSigningSha1Fingerprint(context)
    assertEquals(null, com.example.data.GoogleDriveRestClient.extractFailureFromIntent(context, null))
  }

  @Test
  fun safPermanentFolder_zeroOAuthBackup_writesDbInsideModawenSubfolder() = runTest {
    val app = ApplicationProvider.getApplicationContext<ModawenApplication>()
    val rootDir = java.io.File(app.cacheDir, "fake_saf_root_${System.currentTimeMillis()}").apply {
      mkdirs()
    }
    val authority = "com.example.test.safdocs"
    val providerInfo = android.content.pm.ProviderInfo().apply {
      this.authority = authority
      this.grantUriPermissions = true
      this.exported = true
    }
    val provider = FakeSafDocumentsProvider(rootDir).apply {
      attachInfo(app, providerInfo)
    }
    org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)

    val treeUri = android.provider.DocumentsContract.buildTreeDocumentUri(authority, "root")
    try {
      com.example.data.DriveAuthTokenManager.clearAll(app)
      com.example.data.AutoBackupPreferences.clearDriveOfflineError(app)
      com.example.data.AutoBackupPreferences.saveLinkedFolderUri(app, treeUri)
      assertTrue(com.example.data.AutoBackupPreferences.hasLinkedFolderUri(app))

      // ضمان عدم بقاء خطأ OAuth عائقاً عند تنفيذ النسخ الاحتياطي عبر SAF الدائم
      val sourceSnapshot = com.example.data.DatabaseBackupManager.createLocalBackup(app, db)
      val mirroredOk = com.example.data.DatabaseBackupManager.mirrorBackupToSafTree(
        context = app,
        sourceFile = sourceSnapshot.file,
        treeUriString = treeUri.toString(),
        appSubfolderName = com.example.data.GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
      )
      assertTrue(mirroredOk)

      val expectedSubdir = java.io.File(
        rootDir,
        com.example.data.GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME,
      )
      assertTrue("Modawen Al-Kamel subfolder must be created inside SAF root", expectedSubdir.isDirectory)
      val storedDbFiles = expectedSubdir.listFiles()?.filter { it.name.endsWith(".db") }.orEmpty()
      assertTrue("Mirrored .db file must exist in SAF subfolder", storedDbFiles.any { it.name == sourceSnapshot.name })

      // تنفيذ BackupExecutionCoordinator بدون OAuth وبوجود SAF الدائم يجب أن ينجح ويعيد driveUploaded = true
      val coordResult = com.example.data.BackupExecutionCoordinator.executeScheduledBackupWithResult(
        context = app,
        forceDriveSync = true,
      )
      assertTrue(coordResult.success)
      assertTrue(coordResult.driveUploaded)
      assertEquals(false, coordResult.driveAuthMissing)
      assertEquals(com.example.data.GoogleDriveRestClient.APP_DRIVE_FOLDER_NAME, coordResult.folderName)

      val prefsAfter = com.example.data.AutoBackupPreferences.getState(app)
      assertEquals(com.example.data.DriveErrorCategory.NONE, prefsAfter.driveErrorCategory)
      assertEquals(true, prefsAfter.lastSyncIsSuccess)

      val candidates = com.example.data.DatabaseBackupManager.listGoogleDriveRestoreCandidates(app)
      assertTrue(candidates.any { it.name == sourceSnapshot.name && it.sourceLabel.contains("Modawen Al-Kamel") })
      sourceSnapshot.file.delete()
    } finally {
      com.example.data.AutoBackupPreferences.clearLinkedFolderUri(app)
      com.example.data.AutoBackupPreferences.clearDriveOfflineError(app)
      rootDir.deleteRecursively()
    }
  }
}

private class FakeSafDocumentsProvider(
  private val rootDir: java.io.File,
) : android.content.ContentProvider() {

  override fun onCreate(): Boolean = true

  private fun resolveDocFile(documentId: String): java.io.File {
    if (documentId == "root" || documentId.isBlank()) return rootDir
    return java.io.File(rootDir, documentId)
  }

  private fun toDocId(file: java.io.File): String {
    if (file.canonicalPath == rootDir.canonicalPath) return "root"
    return file.relativeTo(rootDir).path
  }

  private fun defaultColumns(): Array<String> = arrayOf(
    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
    android.provider.DocumentsContract.Document.COLUMN_SIZE,
    android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    android.provider.DocumentsContract.Document.COLUMN_FLAGS,
  )

  private fun appendRow(cursor: android.database.MatrixCursor, file: java.io.File) {
    val isDir = file.isDirectory
    val mime = if (isDir) {
      android.provider.DocumentsContract.Document.MIME_TYPE_DIR
    } else {
      com.example.data.DatabaseBackupManager.BACKUP_MIME_TYPE
    }
    val flags = if (isDir) {
      android.provider.DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE
    } else {
      android.provider.DocumentsContract.Document.FLAG_SUPPORTS_WRITE
    }
    cursor.newRow()
      .add(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, toDocId(file))
      .add(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME, if (file == rootDir) "DriveRoot" else file.name)
      .add(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE, mime)
      .add(android.provider.DocumentsContract.Document.COLUMN_SIZE, if (isDir) 0L else file.length())
      .add(android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED, file.lastModified())
      .add(android.provider.DocumentsContract.Document.COLUMN_FLAGS, flags)
  }

  override fun query(
    uri: android.net.Uri,
    projection: Array<out String>?,
    selection: String?,
    selectionArgs: Array<out String>?,
    sortOrder: String?,
  ): android.database.Cursor {
    val cursor = android.database.MatrixCursor(defaultColumns())
    val segments = uri.pathSegments
    val isChildrenQuery = segments.lastOrNull() == "children"
    val docId = runCatching {
      android.provider.DocumentsContract.getDocumentId(uri)
    }.getOrElse {
      runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("root")
    }
    val target = resolveDocFile(docId)
    if (isChildrenQuery) {
      target.listFiles()?.forEach { appendRow(cursor, it) }
    } else if (target.exists()) {
      appendRow(cursor, target)
    }
    return cursor
  }

  override fun call(
    method: String,
    arg: String?,
    extras: android.os.Bundle?,
  ): android.os.Bundle? {
    if (method == "android:createDocument" && extras != null) {
      @Suppress("DEPRECATION")
      val parentUri = extras.getParcelable<android.net.Uri>("uri")
        ?: return null
      val mimeType = extras.getString(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE).orEmpty()
      val displayName = extras.getString(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME).orEmpty()
      val parentDocId = runCatching {
        android.provider.DocumentsContract.getDocumentId(parentUri)
      }.getOrDefault("root")
      val parentDir = resolveDocFile(parentDocId).apply { mkdirs() }
      val createdFile = java.io.File(parentDir, displayName)
      if (mimeType == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) {
        createdFile.mkdirs()
      } else {
        createdFile.parentFile?.mkdirs()
        if (!createdFile.exists()) createdFile.createNewFile()
      }
      val newDocUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(
        parentUri,
        toDocId(createdFile),
      )
      return android.os.Bundle().apply {
        putParcelable("uri", newDocUri)
      }
    }
    return super.call(method, arg, extras)
  }

  override fun openFile(uri: android.net.Uri, mode: String): android.os.ParcelFileDescriptor {
    val docId = android.provider.DocumentsContract.getDocumentId(uri)
    val file = resolveDocFile(docId)
    file.parentFile?.mkdirs()
    if (!file.exists()) file.createNewFile()
    val pfdMode = android.os.ParcelFileDescriptor.parseMode(mode)
    return android.os.ParcelFileDescriptor.open(file, pfdMode)
  }

  override fun openAssetFile(uri: android.net.Uri, mode: String): android.content.res.AssetFileDescriptor {
    val pfd = openFile(uri, mode)
    return android.content.res.AssetFileDescriptor(pfd, 0, android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH)
  }

  override fun getType(uri: android.net.Uri): String = com.example.data.DatabaseBackupManager.BACKUP_MIME_TYPE
  override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
  override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
  override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
