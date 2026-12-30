package com.hyperchart.dev.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class CandlePalette(
    val label: String,
    val bullColor: Color,
    val bearColor: Color
) {
    TRADINGVIEW("TradingView (Teal / Coral)", Color(0xFF089981), Color(0xFFF23645)),
    CLASSIC("Classic (Green / Red)", Color(0xFF26A69A), Color(0xFFEF5350)),
    COLORBLIND("Colorblind (Blue / Orange)", Color(0xFF2962FF), Color(0xFFFF9800)),
    NEON("Neon (Cyan / Magenta)", Color(0xFF00E5FF), Color(0xFFFF4081)),
    MONOCHROME("Monochrome (White / Gray)", Color(0xFFE0E3EB), Color(0xFF6A6D78))
}

@Immutable
data class HyperChartColors(
    val background: Color,
    val chartCanvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceCard: Color,
    val border: Color,
    val gridLine: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val bullish: Color,
    val bearish: Color,
    val bullishSubtle: Color,
    val bearishSubtle: Color,
    val accent: Color,
    val accentSubtle: Color,
    val warning: Color,
    val crosshair: Color,
    val floatingPillBg: Color,
    val floatingPillBorder: Color,
    val isDark: Boolean
)

val LocalHyperChartColors = staticCompositionLocalOf {
    darkHyperChartColors(CandlePalette.TRADINGVIEW)
}

fun darkHyperChartColors(palette: CandlePalette) = HyperChartColors(
    background = Color(0xFF090A0D),
    chartCanvas = Color(0xFF0D0E12),
    surface = Color(0xFF13151B),
    surfaceElevated = Color(0xFF1A1C24),
    surfaceCard = Color(0xFF1F222B),
    border = Color(0xFF2A2E39),
    gridLine = Color(0xFF1A1D26),
    textPrimary = Color(0xFFF0F3FA),
    textSecondary = Color(0xFFB2B5BE),
    textMuted = Color(0xFF787B86),
    bullish = palette.bullColor,
    bearish = palette.bearColor,
    bullishSubtle = palette.bullColor.copy(alpha = 0.16f),
    bearishSubtle = palette.bearColor.copy(alpha = 0.16f),
    accent = Color(0xFF2962FF),
    accentSubtle = Color(0xFF2962FF).copy(alpha = 0.18f),
    warning = Color(0xFFFFA726),
    crosshair = Color(0xFF9598A1),
    floatingPillBg = Color(0xF0181A22),
    floatingPillBorder = Color(0xFF2E323E),
    isDark = true
)

fun lightHyperChartColors(palette: CandlePalette) = HyperChartColors(
    background = Color(0xFFF8F9FD),
    chartCanvas = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF0F3FA),
    surfaceCard = Color(0xFFF2F4FA),
    border = Color(0xFFE0E3EB),
    gridLine = Color(0xFFF0F3FA),
    textPrimary = Color(0xFF131722),
    textSecondary = Color(0xFF434651),
    textMuted = Color(0xFF787B86),
    bullish = palette.bullColor,
    bearish = palette.bearColor,
    bullishSubtle = palette.bullColor.copy(alpha = 0.12f),
    bearishSubtle = palette.bearColor.copy(alpha = 0.12f),
    accent = Color(0xFF2962FF),
    accentSubtle = Color(0xFF2962FF).copy(alpha = 0.12f),
    warning = Color(0xFFEF6C00),
    crosshair = Color(0xFF5D606B),
    floatingPillBg = Color(0xF5FFFFFF),
    floatingPillBorder = Color(0xFFD6DBE6),
    isDark = false
)

val HyperChartTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun HyperChartTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    candlePalette: CandlePalette = CandlePalette.TRADINGVIEW,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val hcColors = if (isDark) darkHyperChartColors(candlePalette) else lightHyperChartColors(candlePalette)

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = hcColors.accent,
            onPrimary = Color.White,
            background = hcColors.background,
            onBackground = hcColors.textPrimary,
            surface = hcColors.surface,
            onSurface = hcColors.textPrimary,
            surfaceVariant = hcColors.surfaceCard,
            onSurfaceVariant = hcColors.textSecondary,
            outline = hcColors.border,
            error = hcColors.bearish
        )
    } else {
        lightColorScheme(
            primary = hcColors.accent,
            onPrimary = Color.White,
            background = hcColors.background,
            onBackground = hcColors.textPrimary,
            surface = hcColors.surface,
            onSurface = hcColors.textPrimary,
            surfaceVariant = hcColors.surfaceCard,
            onSurfaceVariant = hcColors.textSecondary,
            outline = hcColors.border,
            error = hcColors.bearish
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = hcColors.background.toArgb()
            window.navigationBarColor = hcColors.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalHyperChartColors provides hcColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = HyperChartTypography,
            content = content
        )
    }
}
