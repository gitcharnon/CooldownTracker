package com.charnonproject.cooldowntracker.ui.screen.settings

import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.AppThemeMode
import com.charnonproject.cooldowntracker.domain.model.SidebarSide

/**
 * Project: CooldownTracker
 * File: SettingsContract
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 7:34 PM
 * * Update Logs:
 */

interface SettingsContract {

    data class State(
        val settings: AppSettings = AppSettings(),
        val completedCount: Int = 0
    )

    sealed interface Intent {
        data class ToggleSidebar(val enabled: Boolean) : Intent
        data class ChangeSidebarSide(val side: SidebarSide) : Intent
        data class ChangeSidebarAlpha(val alpha: Float) : Intent
        data class ChangePopupDuration(val seconds: Int) : Intent
        data class ToggleSound(val enabled: Boolean) : Intent
        data class ToggleVibration(val enabled: Boolean) : Intent
        data object ClearCompletedTimers : Intent
        data class ChangeThemeMode(val mode: AppThemeMode) : Intent
        data class ChangeAlertSound(val uri: String?, val title: String) : Intent
    }

    sealed interface Effect {
        data object StartSidebar : Effect
        data object StopSidebar : Effect
        data class ShowToast(val message: String) : Effect
    }
}