/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.LaunchPresetUseCase
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.ResetTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.StartTimerUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber

class DashboardViewModel(
    private val repository: TimerRepository,
    private val settingsPreferences: AppSettingsPreferences,
    private val startTimerUseCase: StartTimerUseCase,
    private val pauseTimerUseCase: PauseTimerUseCase,
    private val resetTimerUseCase: ResetTimerUseCase,
    private val launchPresetUseCase: LaunchPresetUseCase
) : ViewModel() {

    private val selectedGroupId = MutableStateFlow<Long?>(null)
    private val isAddSheetVisible = MutableStateFlow(false)

    // Reactive Flow MVI: รวมท่อ SQLDelight เข้ากับ UI State
    val state: StateFlow<DashboardContract.State> = combine(
        repository.observeGroupsWithDetails(),
        selectedGroupId,
        settingsPreferences.isSidebarEnabled,
        isAddSheetVisible
    ) { groups, selectedId, sidebarEnabled, addSheetVisible ->
        DashboardContract.State(
            isLoading = false,
            groups = groups,
            selectedGroupId = selectedId ?: groups.firstOrNull()?.group?.id,
            isSidebarEnabled = sidebarEnabled,
            isAddSheetVisible = addSheetVisible
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardContract.State(isLoading = true)
    )

    private val _effect = Channel<DashboardContract.Effect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    fun onIntent(intent: DashboardContract.Intent) {
        Timber.d("Dashboard Intent: $intent")
        when (intent) {
            is DashboardContract.Intent.SelectGroup -> {
                selectedGroupId.value = intent.groupId
            }

            is DashboardContract.Intent.UpdateGroup -> {
                viewModelScope.launch { repository.updateGroup(intent.group) }
            }

            is DashboardContract.Intent.DeleteGroup -> {
                viewModelScope.launch {
                    repository.deleteGroup(intent.groupId)
                    // ถ้าลบกลุ่มที่กำลังเลือกอยู่ ให้เคลียร์กลับไปเลือกกลุ่มแรกที่เหลืออัตโนมัติ
                    if (selectedGroupId.value == intent.groupId) {
                        selectedGroupId.value = null
                    }
                }
            }

            is DashboardContract.Intent.StartTimer -> {
                viewModelScope.launch {
                    startTimerUseCase(intent.timerId)
                    _effect.send(DashboardContract.Effect.StartForegroundMonitor)
                }
            }

            is DashboardContract.Intent.PauseTimer -> {
                viewModelScope.launch { pauseTimerUseCase(intent.timerId) }
            }

            is DashboardContract.Intent.ResetTimer -> {
                viewModelScope.launch { resetTimerUseCase(intent.timerId) }
            }

            is DashboardContract.Intent.UpdateTimer -> {
                viewModelScope.launch {
                    val existing = repository.getTimerById(intent.timerId) ?: return@launch
                    val durationChanged = existing.totalDurationMillis != intent.totalDurationMillis
                    if (durationChanged && existing.status == TimerStatus.RUNNING) {
                        pauseTimerUseCase(existing.id)
                    }
                    repository.updateTimerDetails(
                        timerId = existing.id,
                        title = intent.title.trim(),
                        totalDurationMillis = intent.totalDurationMillis,
                        remainingMillis = if (durationChanged) intent.totalDurationMillis else existing.remainingMillis,
                        status = if (durationChanged) TimerStatus.IDLE else existing.status,
                        targetEndTimeEpoch = if (durationChanged) null else existing.targetEndTimeEpoch,
                        startedAtEpoch = if (durationChanged) null else existing.startedAtEpoch,
                        isAutoRepeat = intent.isAutoRepeat
                    )
                    _effect.send(DashboardContract.Effect.ShowToast("อัปเดต \"${intent.title.trim()}\" แล้ว"))
                }
            }

            is DashboardContract.Intent.DeleteTimer -> {
                viewModelScope.launch { repository.deleteTimer(intent.timerId) }
            }

            is DashboardContract.Intent.LaunchPreset -> {
                viewModelScope.launch {
                    launchPresetUseCase(intent.presetId)
                    _effect.send(DashboardContract.Effect.StartForegroundMonitor)
                }
            }

            is DashboardContract.Intent.CreateQuickGroup -> {
                viewModelScope.launch {
                    repository.insertGroup(
                        TimerGroupModel(name = intent.name, colorHex = intent.colorHex)
                    )
                    // ดึงกลุ่มที่เพิ่งสร้างล่าสุด แล้วใส่แม่แบบเริ่มต้น 30 นาที และ 1 ชม. ให้ทันที
                    val newGroup = repository.observeGroupsWithDetails().first()
                        .maxByOrNull { it.group.id }?.group
                    if (newGroup != null) {
                        repository.insertPreset(
                            TimerPresetModel(
                                groupId = newGroup.id,
                                title = "30 นาที",
                                defaultDurationMillis = 30 * 60 * 1000L
                            )
                        )
                        repository.insertPreset(
                            TimerPresetModel(
                                groupId = newGroup.id,
                                title = "1 ชม.",
                                defaultDurationMillis = 60 * 60 * 1000L
                            )
                        )
                    }
                }
            }

            is DashboardContract.Intent.CreatePreset -> {
                viewModelScope.launch {
                    repository.insertPreset(
                        TimerPresetModel(
                            groupId = intent.groupId,
                            title = intent.title,
                            defaultDurationMillis = intent.durationMillis
                        )
                    )
                }
            }

            is DashboardContract.Intent.DeletePresets -> {
                viewModelScope.launch {
                    intent.presetIds.forEach { presetId ->
                        repository.deletePreset(presetId)
                    }
                }
            }

            is DashboardContract.Intent.ToggleSidebar -> {
                viewModelScope.launch {
                    settingsPreferences.setSidebarEnabled(intent.enabled)
                    if (intent.enabled) {
                        _effect.send(DashboardContract.Effect.RequestOverlayPermission)
                    } else {
                        _effect.send(DashboardContract.Effect.StopSidebar)
                    }
                }
            }

            is DashboardContract.Intent.SetAddSheetVisible -> {
                isAddSheetVisible.value = intent.visible
            }
        }
    }
}