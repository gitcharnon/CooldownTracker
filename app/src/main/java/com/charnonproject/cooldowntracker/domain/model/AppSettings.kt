package com.charnonproject.cooldowntracker.domain.model

/**
 * Project: CooldownTracker
 * File: AppSettings
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 6:12 PM
 * * Update Logs:
 */

enum class SidebarSide {
    LEFT, RIGHT
}

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val isSidebarEnabled: Boolean = false,
    val sidebarSide: SidebarSide = SidebarSide.RIGHT,
    val sidebarCollapsedAlpha: Float = 0.85f,
    val popupDurationSeconds: Int = 6,
    val isSoundEnabled: Boolean = true,
    val isVibrationEnabled: Boolean = true
)