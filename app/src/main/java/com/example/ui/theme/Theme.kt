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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val DarkColorScheme = darkColorScheme(
  primary = ModawenBlue,
  onPrimary = Color.White,
  primaryContainer = ModawenBlueDark,
  onPrimaryContainer = Color.White,
  secondary = CreditGreenSoft,
  tertiary = DebitRedSoft,
  background = Color(0xFF10151A),
  surface = Color(0xFF171F26),
  onBackground = Color(0xFFEAF0F5),
  onSurface = Color(0xFFEAF0F5),
)

private val LightColorScheme = lightColorScheme(
  primary = ModawenBlue,
  onPrimary = Color.White,
  primaryContainer = ModawenBlueContainer,
  onPrimaryContainer = ModawenOnBlueContainer,
  secondary = CreditGreen,
  onSecondary = Color.White,
  secondaryContainer = CreditContainer,
  tertiary = DebitRed,
  tertiaryContainer = DebitContainer,
  background = ModawenSurface,
  surface = ModawenCard,
  surfaceVariant = ModawenFooterSurface,
  onBackground = NeutralText,
  onSurface = NeutralText,
  onSurfaceVariant = SecondaryText,
  outline = OutlineSubtle,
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

  // فرض اتجاه الواجهة من اليمين إلى اليسار (RTL) لدعم اللغة العربية بشكل كامل
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
