package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

/**
 * Project: CooldownTracker
 * File: SurveyDashboardViewModel
 * * Description: [...]
 * * Created by lakec on 11/25/2026 at 3:27 PM
 * * Update Logs:
 */

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.local.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.data.remote.SurveySheetSyncClient
import com.charnonproject.cooldowntracker.data.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SurveyDashboardViewModel(
    private val repository: SurveyRepository,
    private val settingsPreferences: AppSettingsPreferences,
    private val syncClient: SurveySheetSyncClient,
    private val excelExporter: SurveyExcelExporter
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)

    private val sessionWithDetails = repository.observeActiveSession().flatMapLatest { session ->
        if (session == null) {
            flowOf(Triple(null, emptyList(), emptyList()))
        } else {
            combine(
                repository.observeRecordsForSession(session.id),
                repository.observeEventsForSession(session.id)
            ) { records, events ->
                Triple(session, records, events)
            }
        }
    }

    val state: StateFlow<SurveyDashboardContract.State> = combine(
        sessionWithDetails,
        settingsPreferences.isSidebarEnabled,
        isSyncing
    ) { (session, records, events), sidebarEnabled, syncing ->
        SurveyDashboardContract.State(
            isLoading = false,
            isSyncing = syncing,
            activeSession = session,
            records = records,
            events = events,
            isSidebarEnabled = sidebarEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SurveyDashboardContract.State(isLoading = true)
    )

    private val _effect = Channel<SurveyDashboardContract.Effect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    fun onIntent(intent: SurveyDashboardContract.Intent) {
        when (intent) {
            is SurveyDashboardContract.Intent.StartSession -> startSession(intent)
            is SurveyDashboardContract.Intent.AttachTemplateFile -> {
                val session = state.value.activeSession ?: return
                viewModelScope.launch {
                    repository.updateSessionTemplate(session.id, intent.uri, intent.fileName)
                    _effect.send(SurveyDashboardContract.Effect.ShowToast("ผูกไฟล์ ${intent.fileName} แล้ว"))
                }
            }
            is SurveyDashboardContract.Intent.UpdateWebhookUrl -> {
                val session = state.value.activeSession ?: return
                viewModelScope.launch {
                    repository.updateWebhookUrl(session.id, intent.url)
                    _effect.send(SurveyDashboardContract.Effect.ShowToast("บันทึก Google Sheet URL แล้ว"))
                }
            }
            SurveyDashboardContract.Intent.SyncToGoogleSheet -> syncToGoogleSheet()
            SurveyDashboardContract.Intent.ExportExcelAndShare -> exportExcel()
            is SurveyDashboardContract.Intent.RecordHourlyGrid -> {
                viewModelScope.launch {
                    repository.recordHourlyGrid(
                        recordId = intent.recordId,
                        peopleCol1 = intent.peopleCol1,
                        peopleCol2 = intent.peopleCol2,
                        peopleCol3 = intent.peopleCol3,
                        vehicleCol1 = intent.vehicleCol1,
                        vehicleCol2 = intent.vehicleCol2,
                        vehicleCol3 = intent.vehicleCol3,
                        remark = intent.remark
                    )
                    _effect.send(SurveyDashboardContract.Effect.ShowToast("บันทึกยอดเรียบร้อย"))
                }
            }
            is SurveyDashboardContract.Intent.AppendOvertime -> {
                val session = state.value.activeSession ?: return
                viewModelScope.launch {
                    repository.appendOvertimeSlot(session.id, intent.isHalfHour)
                    val label = if (intent.isHalfHour) "+30 นาที" else "+1 ชม."
                    _effect.send(SurveyDashboardContract.Effect.ShowToast("เพิ่มรอบต่อเวลา $label แล้ว"))
                }
            }
            is SurveyDashboardContract.Intent.ToggleRealtimeEvent -> {
                val session = state.value.activeSession ?: return
                val currentDay = state.value.nextPendingRecord?.dayNumber ?: session.dayNumber
                viewModelScope.launch {
                    repository.toggleRealtimeEvent(session.id, currentDay, intent.eventType)
                }
            }
            is SurveyDashboardContract.Intent.AddSpecialEvent -> {
                val session = state.value.activeSession ?: return
                val currentDay = state.value.nextPendingRecord?.dayNumber ?: session.dayNumber
                viewModelScope.launch {
                    repository.addSpecialEvent(session.id, currentDay, intent.note)
                    _effect.send(SurveyDashboardContract.Effect.ShowToast("บันทึกเหตุการณ์พิเศษแล้ว"))
                }
            }
            SurveyDashboardContract.Intent.EndSession -> {
                viewModelScope.launch {
                    repository.endActiveSession()
                    _effect.send(SurveyDashboardContract.Effect.ShowToast("จบกะเรียบร้อย"))
                }
            }
            is SurveyDashboardContract.Intent.ToggleSidebar -> {
                viewModelScope.launch {
                    settingsPreferences.setSidebarEnabled(intent.enabled)
                    if (intent.enabled) {
                        _effect.send(SurveyDashboardContract.Effect.RequestOverlayPermission)
                    } else {
                        _effect.send(SurveyDashboardContract.Effect.StopSidebar)
                    }
                }
            }
        }
    }

    private fun syncToGoogleSheet() {
        val current = state.value
        val session = current.activeSession ?: return
        val url = session.sheetWebhookUrl
        if (url.isNullOrBlank()) {
            viewModelScope.launch {
                _effect.send(SurveyDashboardContract.Effect.ShowToast("กรุณาวางลิงก์ Apps Script ก่อน Sync"))
            }
            return
        }
        viewModelScope.launch {
            isSyncing.value = true
            val result = syncClient.syncSessionToGoogleSheet(
                webhookUrl = url,
                session = session,
                records = current.records,
                events = current.events
            )
            isSyncing.value = false
            result.onSuccess { count ->
                repository.markAllSynced(session.id)
                _effect.send(SurveyDashboardContract.Effect.ShowToast("Sync Google Sheet สำเร็จ ($count ช่อง)"))
            }.onFailure { err ->
                _effect.send(SurveyDashboardContract.Effect.ShowToast("Sync ไม่สำเร็จ: ${err.message}"))
            }
        }
    }

    private fun exportExcel() {
        val current = state.value
        val session = current.activeSession ?: return
        viewModelScope.launch {
            isSyncing.value = true
            val result = excelExporter.exportPatchedExcel(
                session = session,
                records = current.records,
                events = current.events
            )
            isSyncing.value = false
            result.onSuccess { uri ->
                _effect.send(SurveyDashboardContract.Effect.ShareExcelUri(uri.toString()))
            }.onFailure { err ->
                _effect.send(SurveyDashboardContract.Effect.ShowToast("ส่งออก Excel ไม่สำเร็จ: ${err.message}"))
            }
        }
    }

    private fun startSession(intent: SurveyDashboardContract.Intent.StartSession) {
        if (intent.workerName.isBlank()) {
            viewModelScope.launch {
                _effect.send(SurveyDashboardContract.Effect.ShowToast("กรุณากรอกชื่อผู้ปฏิบัติงาน"))
            }
            return
        }
        viewModelScope.launch {
            val (timeRange, records) = SurveyCellMapper.generateShiftRecords(
                dayNumber = intent.dayNumber,
                startHour = intent.startHour,
                startMinute = intent.startMinute,
                durationHours = intent.durationHours,
                minuteOffset = intent.minuteOffset,
                lateRemark = intent.lateRemark?.trim()?.ifBlank { null }
            )
            val session = SurveySessionModel(
                siteCode = intent.siteCode.trim().ifBlank { "SITE-01" },
                siteName = intent.siteName.trim().ifBlank { "ไซต์หน้างาน" },
                workerName = intent.workerName.trim(),
                deviceCode = intent.deviceCode.trim(),
                dayNumber = intent.dayNumber,
                defaultRole = intent.defaultRole,
                startEpoch = timeRange.first,
                endEpoch = timeRange.second,
                minuteOffset = intent.minuteOffset,
                templateFileUri = intent.templateFileUri,
                templateFileName = intent.templateFileName,
                isCheckedIn = true,
                isActive = true
            )
            repository.startNewSession(session, records)
            val stamp = SurveyCellMapper.buildCheckInStamp(
                session.workerName, session.deviceCode, session.startEpoch, session.endEpoch
            )
            _effect.send(SurveyDashboardContract.Effect.ShowToast("เริ่มกะแล้ว · $stamp"))
        }
    }
}