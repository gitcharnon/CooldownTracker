/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.edit

interface EditTimerContract {

    data class State(
        val title: String = "",
        val hours: String = "0",
        val minutes: String = "30",
        val seconds: String = "0",
        val isAutoRepeat: Boolean = false,
        val saveAsPreset: Boolean = false,
        val titleError: String? = null
    )

    sealed interface Intent {
        data class ChangeTitle(val text: String) : Intent
        data class ChangeHours(val value: String) : Intent
        data class ChangeMinutes(val value: String) : Intent
        data class ChangeSeconds(val value: String) : Intent
        data object ToggleAutoRepeat : Intent
        data object ToggleSaveAsPreset : Intent
        data class SubmitSave(val groupId: Long) : Intent
    }

    sealed interface Effect {
        data object DismissSheet : Effect
    }
}