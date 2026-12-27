package com.finnuen.lemonary.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF0E0E12)
val InkRaised = Color(0xFF17171E)
val InkCard = Color(0xFF20202A)
val InkHigh = Color(0xFF2A2A36)
val InkOutline = Color(0xFF363543)
val Lavender = Color(0xFFC9C3FF)
val OnLavender = Color(0xFF34343E)
val LavenderSoft = Color(0xFF3A3560)
val TextMain = Color(0xFFECEAE5)
val TextMuted = Color(0xFFA5A3B3)
val TextFaint = Color(0xFF777587)
val BlueDot = Color(0xFF8FB4FF)
val ErrorRed = Color(0xFFFFB4AB)
val WarningAmber = Color(0xFFF4D47C)
val SuccessGreen = Color(0xFF9CD8A8)

private val LemonaryColors = darkColorScheme(
  primary = Lavender,
  onPrimary = OnLavender,
  primaryContainer = LavenderSoft,
  onPrimaryContainer = Color(0xFFE9E5FF),
  secondary = Color(0xFFC4C0DB),
  onSecondary = Color(0xFF262337),
  secondaryContainer = InkHigh,
  onSecondaryContainer = TextMain,
  tertiary = BlueDot,
  background = Ink,
  onBackground = TextMain,
  surface = InkRaised,
  onSurface = TextMain,
  surfaceVariant = InkCard,
  onSurfaceVariant = TextMuted,
  surfaceContainer = InkRaised,
  surfaceContainerLow = InkRaised,
  surfaceContainerHigh = InkCard,
  surfaceContainerHighest = InkHigh,
  outline = InkOutline,
  outlineVariant = Color(0xFF2A2935),
  error = ErrorRed,
  onError = Color(0xFF3B0907),
  scrim = Color(0xCC000000),
)

private val LemonaryTypography = Typography(
  headlineMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 28.sp,
    lineHeight = 34.sp,
    color = TextMain,
  ),
  headlineSmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 24.sp,
    lineHeight = 30.sp,
    color = TextMain,
  ),
  titleLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    color = TextMain,
  ),
  titleMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    color = TextMain,
  ),
  titleSmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 19.sp,
    color = TextMain,
  ),
  bodyLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    lineHeight = 23.sp,
    color = TextMain,
  ),
  bodyMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    color = TextMain,
  ),
  bodySmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 17.sp,
    color = TextMuted,
  ),
  labelLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    color = TextMain,
  ),
  labelMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    color = TextMuted,
  ),
  labelSmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    color = TextMuted,
  ),
)

@Composable
fun LemonaryTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = LemonaryColors,
    typography = LemonaryTypography,
    content = content,
  )
}
