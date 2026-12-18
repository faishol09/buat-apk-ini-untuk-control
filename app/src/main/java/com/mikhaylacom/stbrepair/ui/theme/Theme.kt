package com.mikhaylacom.stbrepair.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class StbPalette(
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val navy: Color,
    val orange: Color,
    val orangeDark: Color,
    val blue: Color,
    val sky: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val purple: Color,
    val successBg: Color,
    val warningBg: Color,
    val dangerBg: Color,
    val orangeBg: Color,
    val blueBg: Color,
    val isDark: Boolean,
)

private val LightPalette = StbPalette(
    background = Color(0xFFF4F7FC),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF7FAFE),
    border = Color(0xFFDCE5F2),
    textPrimary = Color(0xFF14204A),
    textSecondary = Color(0xFF64748B),
    navy = Color(0xFF14204A),
    orange = Color(0xFFFF8A00),
    orangeDark = Color(0xFFE96F00),
    blue = Color(0xFF168BEE),
    sky = Color(0xFFE8F3FF),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    purple = Color(0xFF7C3AED),
    successBg = Color(0xFFE9F9EF),
    warningBg = Color(0xFFFFF4E5),
    dangerBg = Color(0xFFFDECEC),
    orangeBg = Color(0xFFFFF3E3),
    blueBg = Color(0xFFE8F3FF),
    isDark = false,
)

private val DarkPalette = StbPalette(
    background = Color(0xFF0A1120),
    surface = Color(0xFF111B2E),
    surfaceAlt = Color(0xFF16233A),
    border = Color(0xFF253650),
    textPrimary = Color(0xFFEAF1FB),
    textSecondary = Color(0xFF9DB0C9),
    navy = Color(0xFFEAF1FB),
    orange = Color(0xFFFF9D2E),
    orangeDark = Color(0xFFF08A1A),
    blue = Color(0xFF4AA8F5),
    sky = Color(0xFF172A45),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    purple = Color(0xFFA78BFA),
    successBg = Color(0xFF12301F),
    warningBg = Color(0xFF352711),
    dangerBg = Color(0xFF3A1818),
    orangeBg = Color(0xFF36240E),
    blueBg = Color(0xFF142B46),
    isDark = true,
)

val LocalStbPalette = staticCompositionLocalOf { LightPalette }

object StbTheme {
    val colors: StbPalette
        @Composable get() = LocalStbPalette.current
}

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

@Composable
fun StbRepairTheme(themeMode: String, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "dark" -> true
        "system" -> systemDark
        else -> false
    }
    val palette = if (useDark) DarkPalette else LightPalette
    val scheme = if (useDark) {
        darkColorScheme(
            primary = palette.orange,
            onPrimary = Color.White,
            secondary = palette.blue,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = palette.orange,
            onPrimary = Color.White,
            secondary = palette.blue,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger,
            onError = Color.White,
        )
    }
    CompositionLocalProvider(LocalStbPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            content = content,
        )
    }
}
