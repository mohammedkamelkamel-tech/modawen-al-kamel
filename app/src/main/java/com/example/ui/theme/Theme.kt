package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class ModawenExtendedColors(
  val isDark: Boolean,
  val topBarStart: Color,
  val topBarEnd: Color,
  val accentBlue: Color,
  val blueContainer: Color,
  val onBlueContainer: Color,
  val creditText: Color,
  val creditContainer: Color,
  val creditLedgerBg: Color,
  val debitText: Color,
  val debitContainer: Color,
  val debitLedgerBg: Color,
  val ledgerNeutralCellBg: Color,
  val ledgerCellText: Color,
  val footerSurface: Color,
  val bottomBarDockBg: Color,
  val footerBorder: Color,
  val cardBorder: Color,
  val chipContainer: Color,
  val chipBorder: Color,
  val neutralBadgeBg: Color,
  val callButtonBg: Color,
  val driveBannerBg: Color,
  val driveBannerTitle: Color,
  val driveBannerSubtitle: Color,
)

private val LightExtendedColors = ModawenExtendedColors(
  isDark = false,
  topBarStart = LightTopBarStart,
  topBarEnd = LightTopBarEnd,
  accentBlue = ModawenBlue,
  blueContainer = ModawenBlueContainer,
  onBlueContainer = ModawenOnBlueContainer,
  creditText = CreditGreen,
  creditContainer = CreditContainer,
  creditLedgerBg = CreditGreenSoft,
  debitText = DebitRed,
  debitContainer = DebitContainer,
  debitLedgerBg = DebitRedSoft,
  ledgerNeutralCellBg = LightLedgerNeutralBg,
  ledgerCellText = Color(0xFF0E171D),
  footerSurface = ModawenFooterSurface,
  bottomBarDockBg = LightBottomBarDock,
  footerBorder = LightFooterBorder,
  cardBorder = OutlineSubtle,
  chipContainer = ModawenCard,
  chipBorder = OutlineStrong,
  neutralBadgeBg = ModawenSurfaceLow,
  callButtonBg = Color.White,
  driveBannerBg = Color(0xFFD2F8CE),
  driveBannerTitle = Color(0xFF102A12),
  driveBannerSubtitle = Color(0xFF1B4D1E),
)

private val DarkExtendedColors = ModawenExtendedColors(
  isDark = true,
  topBarStart = DarkTopBarStart,
  topBarEnd = DarkTopBarEnd,
  accentBlue = ModawenBlueLight,
  blueContainer = DarkBlueContainer,
  onBlueContainer = DarkOnBlueContainer,
  creditText = CreditGreenDarkTheme,
  creditContainer = DarkCreditContainer,
  creditLedgerBg = DarkCreditRowBg,
  debitText = DebitRedDarkTheme,
  debitContainer = DarkDebitContainer,
  debitLedgerBg = DarkDebitRowBg,
  ledgerNeutralCellBg = DarkLedgerNeutralBg,
  ledgerCellText = Color.White,
  footerSurface = DarkFooterSurface,
  bottomBarDockBg = DarkBottomBarDock,
  footerBorder = DarkFooterBorder,
  cardBorder = DarkOutlineSubtle,
  chipContainer = DarkSurfaceElevated,
  chipBorder = DarkOutline,
  neutralBadgeBg = DarkSurfaceVariant,
  callButtonBg = DarkSurfaceElevated,
  driveBannerBg = Color(0xFF173A26),
  driveBannerTitle = Color(0xFFE6F8EB),
  driveBannerSubtitle = Color(0xFFA5DFB6),
)

private val LocalModawenColors = staticCompositionLocalOf { LightExtendedColors }

val MaterialTheme.modawenColors: ModawenExtendedColors
  @Composable
  @ReadOnlyComposable
  get() = LocalModawenColors.current

private val DarkColorScheme = darkColorScheme(
  primary = ModawenBlue,
  onPrimary = Color.White,
  primaryContainer = DarkBlueContainer,
  onPrimaryContainer = DarkOnBlueContainer,
  secondary = CreditGreenDarkTheme,
  onSecondary = Color(0xFF05210E),
  secondaryContainer = DarkCreditContainer,
  onSecondaryContainer = CreditGreenDarkTheme,
  tertiary = DebitRedDarkTheme,
  onTertiary = Color(0xFF2B0709),
  tertiaryContainer = DarkDebitContainer,
  onTertiaryContainer = DebitRedDarkTheme,
  background = DarkBackground,
  onBackground = DarkTextPrimary,
  surface = DarkSurface,
  onSurface = DarkTextPrimary,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkTextSecondary,
  surfaceContainerLowest = DarkBackground,
  surfaceContainerLow = DarkSurfaceLow,
  surfaceContainer = DarkSurface,
  surfaceContainerHigh = DarkSurfaceElevated,
  surfaceContainerHighest = DarkSurfaceVariant,
  outline = DarkOutline,
  outlineVariant = DarkOutlineSubtle,
)

private val LightColorScheme = lightColorScheme(
  primary = ModawenBlue,
  onPrimary = Color.White,
  primaryContainer = ModawenBlueContainer,
  onPrimaryContainer = ModawenOnBlueContainer,
  secondary = CreditGreen,
  onSecondary = Color.White,
  secondaryContainer = CreditContainer,
  onSecondaryContainer = CreditGreen,
  tertiary = DebitRed,
  onTertiary = Color.White,
  tertiaryContainer = DebitContainer,
  onTertiaryContainer = DebitRed,
  background = ModawenSurface,
  surface = ModawenCard,
  surfaceVariant = ModawenSurfaceLow,
  surfaceContainerLowest = ModawenCard,
  surfaceContainerLow = ModawenSurfaceElevated,
  surfaceContainer = ModawenCard,
  surfaceContainerHigh = ModawenSurfaceLow,
  surfaceContainerHighest = LightBottomBarDock,
  onBackground = NeutralText,
  onSurface = NeutralText,
  onSurfaceVariant = SecondaryText,
  outline = OutlineStrong,
  outlineVariant = OutlineSubtle,
)

@Composable
fun ModawenAlKamelTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    darkTheme -> DarkColorScheme
    else -> LightColorScheme
  }
  val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

  // فرض اتجاه الواجهة من اليمين إلى اليسار (RTL) لدعم اللغة العربية بشكل كامل
  CompositionLocalProvider(
    LocalLayoutDirection provides LayoutDirection.Rtl,
    LocalModawenColors provides extendedColors,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
