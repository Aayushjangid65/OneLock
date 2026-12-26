package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.ThemeMode

data class AjSemanticColors(
    val isDark: Boolean,
    val cardSurface: Color,
    val cardSubtle: Color,
    val divider: Color,
    val emerald: Color,
    val emeraldSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val coral: Color,
    val coralSoft: Color
)

val LocalAjColors = staticCompositionLocalOf {
    AjSemanticColors(
        isDark = false,
        cardSurface = SamsungCardLight,
        cardSubtle = SamsungCardSubtleLight,
        divider = SamsungDividerLight,
        emerald = StatusEmerald,
        emeraldSoft = StatusEmeraldSoftLight,
        amber = StatusAmber,
        amberSoft = StatusAmberSoftLight,
        coral = StatusCoral,
        coralSoft = StatusCoralSoftLight
    )
}

private val AjDarkColorScheme = darkColorScheme(
    primary = SamsungBlueDark,
    onPrimary = Color.White,
    primaryContainer = SamsungBlueContainerDark,
    onPrimaryContainer = Color(0xFFD6EAFF),
    secondary = SamsungCatIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF232540),
    onSecondaryContainer = Color(0xFFDDE1FF),
    tertiary = AccentCyan,
    background = SamsungCanvasDark,
    onBackground = SamsungTextPrimaryDark,
    surface = SamsungCardDark,
    onSurface = SamsungTextPrimaryDark,
    surfaceVariant = SamsungCardSubtleDark,
    onSurfaceVariant = SamsungTextSecondaryDark,
    outline = SamsungDividerDark,
    outlineVariant = SamsungDividerDark,
    error = StatusCoral,
    onError = Color.White,
    errorContainer = StatusCoralSoftDark,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val AjLightColorScheme = lightColorScheme(
    primary = SamsungBlueLight,
    onPrimary = Color.White,
    primaryContainer = SamsungBlueContainerLight,
    onPrimaryContainer = Color(0xFF004C9E),
    secondary = SamsungCatIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6E8FF),
    onSecondaryContainer = Color(0xFF1D2266),
    tertiary = AccentCyan,
    background = SamsungCanvasLight,
    onBackground = SamsungTextPrimaryLight,
    surface = SamsungCardLight,
    onSurface = SamsungTextPrimaryLight,
    surfaceVariant = SamsungCardSubtleLight,
    onSurfaceVariant = SamsungTextSecondaryLight,
    outline = SamsungDividerLight,
    outlineVariant = SamsungDividerLight,
    error = StatusCoral,
    onError = Color.White,
    errorContainer = StatusCoralSoftLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val AjShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun AjLockTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) AjDarkColorScheme else AjLightColorScheme
    val semanticColors = if (useDark) {
        AjSemanticColors(
            isDark = true,
            cardSurface = SamsungCardDark,
            cardSubtle = SamsungCardSubtleDark,
            divider = SamsungDividerDark,
            emerald = StatusEmerald,
            emeraldSoft = StatusEmeraldSoftDark,
            amber = StatusAmber,
            amberSoft = StatusAmberSoftDark,
            coral = StatusCoral,
            coralSoft = StatusCoralSoftDark
        )
    } else {
        AjSemanticColors(
            isDark = false,
            cardSurface = SamsungCardLight,
            cardSubtle = SamsungCardSubtleLight,
            divider = SamsungDividerLight,
            emerald = StatusEmerald,
            emeraldSoft = StatusEmeraldSoftLight,
            amber = StatusAmber,
            amberSoft = StatusAmberSoftLight,
            coral = StatusCoral,
            coralSoft = StatusCoralSoftLight
        )
    }

    CompositionLocalProvider(LocalAjColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AjLockTypography,
            shapes = AjShapes,
            content = content
        )
    }
}
