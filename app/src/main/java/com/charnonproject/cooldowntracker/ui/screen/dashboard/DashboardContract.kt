/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.dashboard

import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupWithDetails

interface DashboardContract {

    data class State(
        val isLoading: Boolean = true,
        val groups: List<TimerGroupWithDetails> = emptyList(),
        val selectedGroupId: Long? = null,
        val isSidebarEnabled: Boolean = false,
        val isAddSheetVisible: Boolean = false
    ) {
        val selectedGroup: TimerGroupWithDetails?
            get() = groups.find { it.group.id == selectedGroupId } ?: groups.firstOrNull()
    }

    sealed interface Intent {
        data class SelectGroup(val groupId: Long) : Intent
        data class UpdateGroup(val group: TimerGroupModel) : Intent
        data class DeleteGroup(val groupId: Long) : Intent
        data class StartTimer(val timerId: Long) : Intent
        data class PauseTimer(val timerId: Long) : Intent
        data class ResetTimer(val timerId: Long) : Intent
        data class UpdateTimer(
            val timerId: Long,
            val title: String,
            val totalDurationMillis: Long,
            val isAutoRepeat: Boolean
        ) : Intent

        data class DeleteTimer(val timerId: Long) : Intent
        data class CreatePreset(val groupId: Long, val title: String, val durationMillis: Long) :
            Intent

        data class DeletePresets(val presetIds: Set<Long>) : Intent
        data class LaunchPreset(val presetId: Long) : Intent
        data class CreateQuickGroup(val name: String, val colorHex: String) : Intent
        data class ToggleSidebar(val enabled: Boolean) : Intent
        data class SetAddSheetVisible(val visible: Boolean) : Intent
    }

    sealed interface Effect {
        data object StartForegroundMonitor : Effect
        data object RequestOverlayPermission : Effect
        data object StopSidebar : Effect
        data class ShowToast(val message: String) : Effect
    }
}