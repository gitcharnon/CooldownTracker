/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.charnonproject.cooldowntracker.core.alarm.AlarmScheduler
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelReader
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.usecase.CalculateSurveyTableUseCase
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.SurveyDashboardContract.Effect.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    private val excelExporter: SurveyExcelExporter,
    private val excelReader: SurveyExcelReader,
    private val alarmScheduler: AlarmScheduler,
    private val calculateSurveyTableUseCase: CalculateSurveyTableUseCase
) : ViewModel() {

    private val isExporting = MutableStateFlow(false)
    private val _setupDraft = MutableStateFlow(SetupWizardDraft())
    internal val setupDraft: StateFlow<SetupWizardDraft> = _setupDraft.asStateFlow()

    private val _invalidTemplateAlert = MutableStateFlow<InvalidTemplateAlert?>(null)
    internal val invalidTemplateAlert: StateFlow<InvalidTemplateAlert?> =
        _invalidTemplateAlert.asStateFlow()

    internal fun showInvalidTemplateAlert(fileName: String, reason: String) {
        _invalidTemplateAlert.value = InvalidTemplateAlert(fileName, reason)
    }

    internal fun dismissInvalidTemplateAlert() {
        _invalidTemplateAlert.value = null
    }

    internal fun updateSetupDraft(transform: (SetupWizardDraft) -> SetupWizardDraft) {
        _setupDraft.update(transform)
    }

    internal fun resetSetupDraft() {
        _setupDraft.value = SetupWizardDraft()
    }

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
        isExporting,
        repository.observeArchives()
    ) { [session, records, events], sidebarEnabled, exporting, archives ->
        val telemetry = computeDashboardTelemetry(records)
        SurveyDashboardContract.State(
            isLoading = false,
            isExporting = exporting,
            activeSession = session,
            records = records,
            events = events,
            archives = archives,
            isSidebarEnabled = sidebarEnabled,
            shiftPeopleTotal = telemetry.shiftPeopleTotal,
            shiftVehicleTotal = telemetry.shiftVehicleTotal,
            anomalyCount = telemetry.anomalyCount,
            rowMetricsByRecordId = telemetry.rowMetricsByRecordId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SurveyDashboardContract.State(isLoading = true)
    )

    private val _effect = Channel<SurveyDashboardContract.Effect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    init {
        viewModelScope.launch { syncNextSurveyAlarm() }
    }

    fun onIntent(intent: SurveyDashboardContract.Intent) {
        when (intent) {
            is SurveyDashboardContract.Intent.StartSession -> startSession(intent)
            is SurveyDashboardContract.Intent.AttachTemplateFile -> {
                val session = state.value.activeSession ?: return
                viewModelScope.launch {
                    val readResult =
                        excelReader.readTemplateInfo(intent.uri.toUri(), intent.fileName)
                    readResult.onSuccess { parsed ->
                        repository.mergeAttachedTemplate(
                            sessionId = session.id,
                            siteCode = parsed.siteCode,
                            siteName = parsed.siteName,
                            uri = intent.uri,
                            fileName = intent.fileName,
                            existingCellMap = parsed.existingCellMap
                        )
                        syncNextSurveyAlarm()
                        _effect.send(
                            ShowToast(
                                "ผูกไฟล์ ${intent.fileName} และอัปเดตยอดเดิมเรียบร้อย"
                            )
                        )
                    }.onFailure { err ->
                        val message = err.message?.takeIf { it.isNotBlank() }
                            ?: "ไฟล์นี้ไม่ตรงกับแบบฟอร์มใบรายงานสำรวจ กรุณาเลือกไฟล์รายงานของงานให้ถูกต้อง"
                        showInvalidTemplateAlert(intent.fileName, message)
                    }
                }
            }

            SurveyDashboardContract.Intent.OpenExcelInExternalApp -> exportExcel(openExternally = true)
            SurveyDashboardContract.Intent.ExportExcelAndShare -> exportExcel(openExternally = false)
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
                    syncNextSurveyAlarm()
                    _effect.send(ShowToast("บันทึกยอดเรียบร้อย"))
                }
            }

            is SurveyDashboardContract.Intent.AppendOvertime -> {
                val session = state.value.activeSession ?: return
                viewModelScope.launch {
                    repository.appendOvertimeSlot(session.id, intent.isHalfHour)
                    syncNextSurveyAlarm()
                    val label = if (intent.isHalfHour) "+30 นาที" else "+1 ชม."
                    _effect.send(ShowToast("เพิ่มรอบต่อเวลา $label แล้ว"))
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
                    _effect.send(ShowToast("บันทึกเหตุการณ์พิเศษแล้ว"))
                }
            }

            SurveyDashboardContract.Intent.EndSession -> endSessionAndArchive()

            SurveyDashboardContract.Intent.ExportAndEndSession -> exportAndEndSession()
            is SurveyDashboardContract.Intent.ToggleSidebar -> {
                viewModelScope.launch {
                    settingsPreferences.setSidebarEnabled(intent.enabled)
                    if (intent.enabled) {
                        _effect.send(RequestOverlayPermission)
                    } else {
                        _effect.send(StopSidebar)
                    }
                }
            }

            is SurveyDashboardContract.Intent.OpenArchiveFile -> {
                viewModelScope.launch {
                    val uri = excelExporter.getShareableArchiveUri(intent.archive.filePath)
                    if (uri != null) {
                        _effect.send(OpenExcelUri(uri.toString()))
                    } else {
                        _effect.send(ShowToast("ไม่พบไฟล์ในเครื่องแล้ว"))
                    }
                }
            }

            is SurveyDashboardContract.Intent.ShareArchiveFile -> {
                viewModelScope.launch {
                    val uri = excelExporter.getShareableArchiveUri(intent.archive.filePath)
                    if (uri != null) {
                        _effect.send(ShareExcelUri(uri.toString()))
                    } else {
                        _effect.send(ShowToast("ไม่พบไฟล์ในเครื่องแล้ว"))
                    }
                }
            }

            is SurveyDashboardContract.Intent.DeleteArchiveFile -> {
                viewModelScope.launch {
                    val path = repository.deleteArchive(intent.archive.id)
                    if (path != null) {
                        excelExporter.deleteArchiveFiles(listOf(path))
                    }
                    _effect.send(ShowToast("ลบใบรายงานออกจากคลังแล้ว"))
                }
            }

            is SurveyDashboardContract.Intent.UpdateEventLog -> {
                viewModelScope.launch {
                    repository.updateEventLog(
                        eventId = intent.eventId,
                        startEpoch = intent.startEpoch,
                        endEpoch = intent.endEpoch,
                        note = intent.note
                    )
                    _effect.send(ShowToast("แก้ไขเหตุการณ์แล้ว"))
                }
            }

            is SurveyDashboardContract.Intent.DeleteEventLog -> {
                viewModelScope.launch {
                    repository.deleteEventLog(intent.eventId)
                    _effect.send(ShowToast("ลบเหตุการณ์แล้ว"))
                }
            }
        }
    }

    private fun endSessionAndArchive() {
        val current = state.value
        val session = current.activeSession
        viewModelScope.launch {
            var archivedOk = false
            if (session != null) {
                val finalizedEvents = repository.finalizeOngoingEventsForShiftEnd(session.id)
                excelExporter.saveSessionToArchive(
                    session = session,
                    records = current.records,
                    events = finalizedEvents
                ).onSuccess { archive ->
                    val prunedPaths = repository.saveArchiveRecord(archive, maxKeepCount = 30)
                    excelExporter.deleteArchiveFiles(prunedPaths)
                    archivedOk = true
                }
            }
            repository.endActiveSession()
            repository.pruneOldInactiveSessions(keepLastCount = 15)
            alarmScheduler.cancelSurveyAlarm()
            val msg = if (archivedOk) {
                "จบงานและสำรองไฟล์เข้าคลังเรียบร้อย"
            } else {
                "จบงานเรียบร้อย"
            }
            _effect.send(ShowToast(msg))
        }
    }

    private fun exportExcel(openExternally: Boolean) {
        val current = state.value
        val session = current.activeSession ?: return
        viewModelScope.launch {
            isExporting.value = true
            val result = excelExporter.exportPatchedExcel(
                session = session,
                records = current.records,
                events = current.events
            )
            isExporting.value = false
            result.onSuccess { uri ->
                if (openExternally) {
                    _effect.send(OpenExcelUri(uri.toString()))
                } else {
                    _effect.send(ShareExcelUri(uri.toString()))
                }
            }.onFailure { err ->
                _effect.send(ShowToast("เปิด/ส่งออกไฟล์ไม่สำเร็จ: ${err.message}"))
            }
        }
    }

    private fun exportAndEndSession() {
        val current = state.value
        val session = current.activeSession ?: return
        viewModelScope.launch {
            isExporting.value = true
            val finalizedEvents = repository.finalizeOngoingEventsForShiftEnd(session.id)
            val result = excelExporter.exportPatchedExcel(
                session = session,
                records = current.records,
                events = finalizedEvents
            )
            isExporting.value = false
            result.onSuccess { uri ->
                _effect.send(ShareExcelThenConfirmEnd(uri.toString()))
            }.onFailure { err ->
                _effect.send(
                    ShowToast(
                        "ส่งออกไฟล์ไม่สำเร็จ: ${err.message}"
                    )
                )
            }
        }
    }

    private fun startSession(intent: SurveyDashboardContract.Intent.StartSession) {
        if (intent.workerName.isBlank()) {
            viewModelScope.launch {
                _effect.send(ShowToast("กรุณากรอกชื่อผู้ปฏิบัติงาน"))
            }
            return
        }
        viewModelScope.launch {
            settingsPreferences.addWorkerProfileToHistory(intent.workerName, intent.deviceCode)

            val [timeRange, rawRecords] = SurveyCellMapper.generateShiftRecords(
                dayNumber = intent.dayNumber,
                startHour = intent.startHour,
                startMinute = intent.startMinute,
                durationHours = intent.durationHours,
                minuteOffset = intent.minuteOffset,
                lateRemark = intent.lateRemark?.trim()?.ifBlank { null },
                lateMinutes = intent.lateMinutes
            )

            val cellMap = intent.existingCellMap
            val prefilledRecords = if (cellMap.isEmpty()) {
                rawRecords
            } else {
                rawRecords.map { rec ->
                    val cells = SurveyCellMapper.mapHourlyRowCells(
                        rec.dayNumber,
                        rec.shiftType,
                        rec.hourIndex
                    )
                    val p1 = cellMap[cells.peopleCol1Cell]?.toDoubleOrNull()?.toInt()
                    val p2 = cellMap[cells.peopleCol2Cell]?.toDoubleOrNull()?.toInt()
                    val p3 = cellMap[cells.peopleCol3Cell]?.toDoubleOrNull()?.toInt()
                    val v1 = cellMap[cells.vehicleCol1Cell]?.toDoubleOrNull()?.toInt()
                    val v2 = cellMap[cells.vehicleCol2Cell]?.toDoubleOrNull()?.toInt()
                    val v3 = cellMap[cells.vehicleCol3Cell]?.toDoubleOrNull()?.toInt()
                    val existingRemark =
                        cellMap[cells.remarkCell]?.trim()?.takeIf { it.isNotEmpty() }
                    val newRemark = rec.remark?.trim()?.takeIf { it.isNotEmpty() }
                    val mergedRemark = when {
                        newRemark == null -> existingRemark
                        existingRemark == null -> newRemark
                        existingRemark.contains(newRemark, ignoreCase = true) -> existingRemark
                        else -> "$existingRemark · $newRemark"
                    }

                    val myColHasData = when (intent.defaultRole.columnIndex) {
                        1 -> p1 != null || v1 != null
                        2 -> p2 != null || v2 != null
                        else -> p3 != null || v3 != null
                    }

                    rec.copy(
                        peopleCol1 = p1,
                        peopleCol2 = p2,
                        peopleCol3 = p3,
                        vehicleCol1 = v1,
                        vehicleCol2 = v2,
                        vehicleCol3 = v3,
                        remark = mergedRemark,
                        isRecorded = myColHasData
                    )
                }
            }

            val initialEvents = if (cellMap.isEmpty()) {
                emptyList()
            } else {
                SurveyCellMapper.parseEventsFromCellMap(
                    cellMap = cellMap,
                    referenceEpoch = maxOf(timeRange.first, System.currentTimeMillis())
                )
            }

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

            repository.startNewSession(session, prefilledRecords, initialEvents)
            resetSetupDraft()
            syncNextSurveyAlarm()
            val stamp = SurveyCellMapper.buildCheckInStamp(
                session.workerName, session.deviceCode, session.startEpoch, session.endEpoch
            )
            _effect.send(ShowToast("เริ่มผลัดแล้ว · $stamp"))
        }
    }

    private suspend fun syncNextSurveyAlarm() {
        val next = repository.getNextPendingAlarmTarget()
        if (next != null) {
            alarmScheduler.scheduleSurveyRecordAlarm(
                recordId = next.recordId,
                title = next.title,
                subtitle = next.subtitle,
                roleCol = next.roleCol,
                triggerAtMillis = next.scheduledEpoch
            )
        } else {
            alarmScheduler.cancelSurveyAlarm()
        }
    }

    private data class DashboardTelemetry(
        val shiftPeopleTotal: Int = 0,
        val shiftVehicleTotal: Int = 0,
        val anomalyCount: Int = 0,
        val rowMetricsByRecordId: Map<Long, HourlyCardMetrics> = emptyMap()
    )

    private fun computeDashboardTelemetry(records: List<SurveyRecordModel>): DashboardTelemetry {
        if (records.isEmpty()) return DashboardTelemetry()

        val shiftKeys = records
            .map { it.dayNumber to it.shiftType }
            .distinct()

        var totalPeople = 0
        var totalVehicle = 0
        val rawMetrics = mutableMapOf<Long, HourlyCardMetrics>()

        shiftKeys.forEach { [dayNumber, shiftType] ->
            val table = calculateSurveyTableUseCase(dayNumber, shiftType, records)
            totalPeople += table.totals.peopleAll
            totalVehicle += table.totals.vehicleAll

            table.rows.forEach { row ->
                val recordId = row.recordId ?: return@forEach
                val isAfternoonReset =
                    shiftType == SurveyShiftType.AFTERNOON && row.hourIndex == 5
                val hasAnomaly =
                    row.isRecorded && (row.peopleHourlyDelta < 0 || row.vehicleHourlyDelta < 0)

                rawMetrics[recordId] = HourlyCardMetrics(
                    peopleHourlyDelta = row.peopleHourlyDelta,
                    vehicleHourlyDelta = row.vehicleHourlyDelta,
                    hasNegativeAnomaly = hasAnomaly,
                    isAfternoonCol1Reset = isAfternoonReset
                )
            }
        }

        val recordedIds = records.filter { it.isRecorded }.map { it.id }.toSet()
        val peakPeople = rawMetrics
            .filterKeys { it in recordedIds }
            .values
            .maxOfOrNull { it.peopleHourlyDelta.coerceAtLeast(0) } ?: 0
        val peakVehicle = rawMetrics
            .filterKeys { it in recordedIds }
            .values
            .maxOfOrNull { it.vehicleHourlyDelta.coerceAtLeast(0) } ?: 0

        val finalMetrics = rawMetrics.mapValues { [recordId, metric] ->
            val isRecorded = recordId in recordedIds
            metric.copy(
                peoplePeakRatio = if (isRecorded && peakPeople > 0) {
                    (metric.peopleHourlyDelta.coerceAtLeast(0).toFloat() / peakPeople.toFloat())
                        .coerceIn(0f, 1f)
                } else 0f,
                vehiclePeakRatio = if (isRecorded && peakVehicle > 0) {
                    (metric.vehicleHourlyDelta.coerceAtLeast(0).toFloat() / peakVehicle.toFloat())
                        .coerceIn(0f, 1f)
                } else 0f
            )
        }

        return DashboardTelemetry(
            shiftPeopleTotal = totalPeople,
            shiftVehicleTotal = totalVehicle,
            anomalyCount = finalMetrics.values.count { it.hasNegativeAnomaly },
            rowMetricsByRecordId = finalMetrics
        )
    }
}