/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsPreferences: AppSettingsPreferences,
    private val repository: TimerRepository,
    private val surveyRepository: SurveyRepository,
    private val excelExporter: SurveyExcelExporter
) : ViewModel() {

    val state: StateFlow<SettingsContract.State> = combine(
        settingsPreferences.settingsFlow,
        repository.observeGroupsWithDetails(),
        surveyRepository.observeArchives()
    ) { settings, groups, archives ->
        val completedCount = groups.flatMap { it.timers }
            .count { it.status == TimerStatus.COMPLETED }
        SettingsContract.State(
            settings = settings,
            completedCount = completedCount,
            archiveCount = archives.size,
            archiveTotalBytes = archives.sumOf { it.fileSizeBytes }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsContract.State()
    )

    private val _effect = Channel<SettingsContract.Effect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    fun onIntent(intent: SettingsContract.Intent) {
        viewModelScope.launch {
            when (intent) {
                is SettingsContract.Intent.ToggleSidebar -> {
                    settingsPreferences.setSidebarEnabled(intent.enabled)
                    _effect.send(
                        if (intent.enabled) SettingsContract.Effect.StartSidebar
                        else SettingsContract.Effect.StopSidebar
                    )
                }

                is SettingsContract.Intent.ChangeSidebarSide -> {
                    settingsPreferences.setSidebarSide(intent.side)
                }

                is SettingsContract.Intent.ChangeSidebarAlpha -> {
                    settingsPreferences.setSidebarCollapsedAlpha(intent.alpha)
                }

                is SettingsContract.Intent.ChangePopupDuration -> {
                    settingsPreferences.setPopupDurationSeconds(intent.seconds)
                }

                is SettingsContract.Intent.ToggleSound -> {
                    settingsPreferences.setSoundEnabled(intent.enabled)
                }

                is SettingsContract.Intent.ToggleVibration -> {
                    settingsPreferences.setVibrationEnabled(intent.enabled)
                }

                SettingsContract.Intent.ClearCompletedTimers -> {
                    val completedTimers = repository.observeGroupsWithDetails().first()
                        .flatMap { it.timers }
                        .filter { it.status == TimerStatus.COMPLETED }
                    completedTimers.forEach { repository.deleteTimer(it.id) }
                    _effect.send(
                        SettingsContract.Effect.ShowToast("ล้างรายการที่เสร็จแล้ว ${completedTimers.size} รายการ")
                    )
                }

                SettingsContract.Intent.ClearSurveyArchives -> {
                    val paths = surveyRepository.clearAllArchives()
                    excelExporter.deleteArchiveFiles(paths)
                    excelExporter.clearAllArchiveFiles()
                    _effect.send(
                        SettingsContract.Effect.ShowToast("ล้างคลังใบรายงานทั้งหมดแล้ว")
                    )
                }

                is SettingsContract.Intent.ChangeThemeMode -> {
                    settingsPreferences.setThemeMode(intent.mode)
                }

                is SettingsContract.Intent.ChangeAlertSound -> {
                    settingsPreferences.setAlertSound(intent.uri, intent.title)
                }
            }
        }
    }
}