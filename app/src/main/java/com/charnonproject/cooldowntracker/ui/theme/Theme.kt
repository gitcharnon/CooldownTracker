/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.charnonproject.cooldowntracker.domain.model.AppThemeMode

private val SidebarDarkColorScheme = darkColorScheme(
    primary = Teal300,
    onPrimary = Slate950,
    primaryContainer = Teal600,
    onPrimaryContainer = Color.White,

    secondary = Teal300,
    onSecondary = Slate950,
    secondaryContainer = Slate800,
    onSecondaryContainer = Teal300,

    tertiary = Amber300,
    onTertiary = Slate950,
    tertiaryContainer = Amber950,
    onTertiaryContainer = Amber300,

    background = Slate900,
    onBackground = Slate50,

    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate400,

    surfaceContainerLowest = Slate950,
    surfaceContainerLow = Slate800,
    surfaceContainer = Slate800,
    surfaceContainerHigh = Slate700,
    surfaceContainerHighest = Slate700,

    outline = Slate600,
    outlineVariant = Slate700,

    error = Rose400,
    onError = Slate950,
    errorContainer = Rose950,
    onErrorContainer = Rose400
)

// ชุดสีโหมดสว่าง (Tactical Aero-Frost Light: การ์ดขาวลอยเด่นบนพื้นไอซ์สเลต)
private val SidebarLightColorScheme = lightColorScheme(
    primary = Teal600,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF0F4C46),

    secondary = AeroCyan600,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),

    tertiary = SolarAmber600,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),

    background = FrostBg,
    onBackground = Slate950,

    surface = FrostBg,
    onSurface = Slate950,
    surfaceVariant = FrostPill,
    onSurfaceVariant = Slate600,

    surfaceContainerLowest = FrostCard,
    surfaceContainerLow = FrostRecessed,
    surfaceContainer = FrostSurface,
    surfaceContainerHigh = FrostCard,
    surfaceContainerHighest = FrostPill,

    outline = FrostOutline,
    outlineVariant = FrostOutlineHairline,

    error = PrecisionRed600,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

@Composable
fun CooldownTrackerTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    if (CyberColors.isDarkTheme != isDark) {
        CyberColors.isDarkTheme = isDark
    }

    val colorScheme = if (isDark) SidebarDarkColorScheme else SidebarLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = colorScheme.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colorScheme.background.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}