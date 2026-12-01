/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.model

enum class SidebarSide {
    LEFT, RIGHT
}

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class AppMode(
    val title: String,
    val subtitle: String,
    val isPro: Boolean = false
) {
    COOLDOWN(
        title = "Cooldown",
        subtitle = "นับถอยหลังเกม & งานทั่วไป",
        isPro = false
    ),
    TRAFFIC_SURVEY(
        title = "Field Survey",
        subtitle = "บันทึกยอดรายชั่วโมง & Sheet",
        isPro = true
    )
}

data class AppSettings(
    val activeMode: AppMode = AppMode.COOLDOWN,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val isSidebarEnabled: Boolean = false,
    val sidebarSide: SidebarSide = SidebarSide.RIGHT,
    val sidebarCollapsedAlpha: Float = 0.85f,
    val popupDurationSeconds: Int = 6,
    val isSoundEnabled: Boolean = true,
    val isVibrationEnabled: Boolean = true,
    val alertSoundUri: String? = null,
    val alertSoundTitle: String = "เสียงเริ่มต้นของระบบ"
)