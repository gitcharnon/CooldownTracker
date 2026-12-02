/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.settings

import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.AppThemeMode
import com.charnonproject.cooldowntracker.domain.model.SidebarSide

interface SettingsContract {

    data class State(
        val settings: AppSettings = AppSettings(),
        val completedCount: Int = 0,
        val archiveCount: Int = 0,
        val archiveTotalBytes: Long = 0L
    )

    sealed interface Intent {
        data class ToggleSidebar(val enabled: Boolean) : Intent
        data class ChangeSidebarSide(val side: SidebarSide) : Intent
        data class ChangeSidebarAlpha(val alpha: Float) : Intent
        data class ChangePopupDuration(val seconds: Int) : Intent
        data class ToggleSound(val enabled: Boolean) : Intent
        data class ToggleVibration(val enabled: Boolean) : Intent
        data object ClearCompletedTimers : Intent
        data object ClearSurveyArchives : Intent
        data class ChangeThemeMode(val mode: AppThemeMode) : Intent
        data class ChangeAlertSound(val uri: String?, val title: String) : Intent
    }

    sealed interface Effect {
        data object StartSidebar : Effect
        data object StopSidebar : Effect
        data class ShowToast(val message: String) : Effect
    }
}