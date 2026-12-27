package com.billa.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val VoidBlack = Color(0xFF030712)
val DeepNavy = Color(0xFF071120)
val SurfaceCard = Color(0xFF0D1B2E)
val SurfaceElevated = Color(0xFF13253E)
val CyanGlow = Color(0xFF00E5FF)
val CyanSoft = Color(0xFF38BDF8)
val CyanMuted = Color(0xFF0891B2)
val EmeraldOk = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val RoseError = Color(0xFFF43F5E)
val TextPrimary = Color(0xFFF0F9FF)
val TextSecondary = Color(0xFF94A3B8)
val BorderCyan = Color(0x3300E5FF)

private val BillaColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = VoidBlack,
    primaryContainer = Color(0xFF0B354A),
    onPrimaryContainer = CyanGlow,
    secondary = CyanSoft,
    onSecondary = VoidBlack,
    secondaryContainer = SurfaceElevated,
    onSecondaryContainer = TextPrimary,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = DeepNavy,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    outline = BorderCyan,
    error = RoseError,
    onError = TextPrimary
)

private val BillaTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = 1.2.sp,
        color = TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        letterSpacing = 0.5.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = TextPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        color = CyanSoft
    )
)

@Composable
fun BillaAiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BillaColorScheme,
        typography = BillaTypography,
        content = content
    )
}
