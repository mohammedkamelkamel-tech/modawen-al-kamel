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
}
