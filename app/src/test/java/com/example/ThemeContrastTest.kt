package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkFooterSurface
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.ModawenAlKamelTheme
import com.example.ui.theme.ModawenFooterSurface
import com.example.ui.theme.modawenColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThemeContrastTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun darkAndLightThemesProvideHighContrastTokens() {
    var darkIsDark = false
    var darkBg = Color.Unspecified
    var darkSurface = Color.Unspecified
    var darkOnSurface = Color.Unspecified
    var darkOnSurfaceVariant = Color.Unspecified
    var darkFooter = Color.Unspecified
    var darkCredit = Color.Unspecified
    var darkDebit = Color.Unspecified
    var darkAccentBlue = Color.Unspecified
    var darkCardBorder = Color.Unspecified
    var darkLedgerCellText = Color.Unspecified

    var lightIsDark = true
    var lightFooter = Color.Unspecified
    var lightOnSurface = Color.Unspecified

    composeRule.setContent {
      ModawenAlKamelTheme(darkTheme = true, dynamicColor = false) {
        val ext = MaterialTheme.modawenColors
        val cs = MaterialTheme.colorScheme
        darkIsDark = ext.isDark
        darkBg = cs.background
        darkSurface = cs.surface
        darkOnSurface = cs.onSurface
        darkOnSurfaceVariant = cs.onSurfaceVariant
        darkFooter = ext.footerSurface
        darkCredit = ext.creditText
        darkDebit = ext.debitText
        darkAccentBlue = ext.accentBlue
        darkCardBorder = ext.cardBorder
        darkLedgerCellText = ext.ledgerCellText
      }
      ModawenAlKamelTheme(darkTheme = false, dynamicColor = false) {
        val ext = MaterialTheme.modawenColors
        val cs = MaterialTheme.colorScheme
        lightIsDark = ext.isDark
        lightFooter = ext.footerSurface
        lightOnSurface = cs.onSurface
      }
    }

    composeRule.waitForIdle()

    // التحقق من الوضع الليلي
    assertTrue(darkIsDark)
    assertEquals(DarkBackground, darkBg)
    assertEquals(DarkSurface, darkSurface)
    assertEquals(DarkFooterSurface, darkFooter)
    assertNotEquals(ModawenFooterSurface, darkFooter)
    assertNotEquals(darkSurface, darkCardBorder)
    assertEquals(Color.White, darkLedgerCellText)

    // التحقق من التباين العالي للنصوص والأرقام والأزرار على الخلفية الداكنة
    assertTrue("Dark onSurface should be bright", darkOnSurface.luminance() > 0.8f)
    assertTrue("Dark secondary text should be readable", darkOnSurfaceVariant.luminance() > 0.5f)
    assertTrue("Dark credit green should be bright", darkCredit.luminance() > 0.45f)
    assertTrue("Dark debit coral should have high contrast", darkDebit.luminance() > 0.35f)
    assertTrue("Dark accent blue should be bright", darkAccentBlue.luminance() > 0.4f)

    // التحقق من بقاء الوضع النهاري دون تأثر
    assertFalse(lightIsDark)
    assertEquals(ModawenFooterSurface, lightFooter)
    assertTrue("Light onSurface should stay dark", lightOnSurface.luminance() < 0.1f)
  }

  @Test
  fun darkModeAccountDetailsShowsBottomTotalsAndScrollsToNewlyAddedTransaction() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.ModawenDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val catRepo = com.example.data.repository.CategoryRepository(db.categoryDao())
      val curRepo = com.example.data.repository.CurrencyRepository(db.currencyDao())
      val accRepo = com.example.data.repository.AccountRepository(db.accountDao())
      val txRepo = com.example.data.repository.TransactionRepository(db.transactionDao(), db.accountDao())
      val setRepo = com.example.data.repository.SettingsRepository(db.settingsDao())

      var accountId = 0L
      var currencyId = 0L
      kotlinx.coroutines.runBlocking {
        val catId = db.categoryDao().insertCategory(com.example.model.CategoryEntity(name = "عام"))
        currencyId = db.currencyDao().insertCurrency(com.example.model.CurrencyEntity(name = "ريال", isDefault = true))
        setRepo.saveAppSettings(com.example.model.AppSettingsEntity())
        accountId = accRepo.insertAccount(
          com.example.model.AccountEntity(name = "الريمي", categoryId = catId, currencyId = currencyId)
        )
        // إدراج عدة عمليات أقدم لملء القائمة
        for (i in 1..6) {
          txRepo.insertTransaction(
            com.example.model.TransactionEntity(
              accountId = accountId,
              currencyId = currencyId,
              amount = (i * 1000).toDouble(),
              type = com.example.model.TransactionType.DEBIT,
              timestamp = 1_700_000_000_000L + (i * 60_000L),
              details = "قيد قديم $i",
            )
          )
        }
      }

      val vm = com.example.viewmodel.AccountDetailsViewModel(
        accountId = accountId,
        accountRepository = accRepo,
        transactionRepository = txRepo,
        currencyRepository = curRepo,
        settingsRepository = setRepo,
      )

      composeRule.setContent {
        ModawenAlKamelTheme(darkTheme = true, dynamicColor = false) {
          com.example.ui.AccountDetailsScreen(
            viewModel = vm,
            onBack = {},
          )
        }
      }

      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("details_bottom_summary"))
          .fetchSemanticsNodes().isNotEmpty()
      }

      // إضافة قيد جديد والتحقق من ظهوره الفوري في المقدمة مع بقاء شريط الإجمالي ظاهراً
      vm.addTransaction(
        currencyId = currencyId,
        amount = 4500.0,
        type = com.example.model.TransactionType.CREDIT,
        timestamp = System.currentTimeMillis(),
        details = "تحصيل جديد بيد محمد ثابت",
        attachmentUri = null,
        context = null,
        sendAutoNotification = false,
      )

      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodes(androidx.compose.ui.test.hasText("تحصيل جديد بيد محمد ثابت"))
          .fetchSemanticsNodes().isNotEmpty()
      }

      composeRule.onNode(androidx.compose.ui.test.hasText("تحصيل جديد بيد محمد ثابت"))
        .assertExists()
      composeRule.onNode(androidx.compose.ui.test.hasTestTag("details_bottom_bar_dock"))
        .assertExists()
      composeRule.onNode(androidx.compose.ui.test.hasTestTag("details_bottom_summary"))
        .assertExists()
    } finally {
      db.close()
    }
  }
}
