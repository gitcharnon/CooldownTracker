/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.repository.SurveyArchiveModel

data class HourlyCardMetrics(
    val peopleHourlyDelta: Int = 0,
    val vehicleHourlyDelta: Int = 0,
    val hasNegativeAnomaly: Boolean = false,
    val isAfternoonCol1Reset: Boolean = false,
    val peoplePeakRatio: Float = 0f,
    val vehiclePeakRatio: Float = 0f
)

object SurveyDashboardContract {

    data class State(
        val isLoading: Boolean = true,
        val isExporting: Boolean = false,
        val activeSession: SurveySessionModel? = null,
        val records: List<SurveyRecordModel> = emptyList(),
        val events: List<SurveyEventLogModel> = emptyList(),
        val archives: List<SurveyArchiveModel> = emptyList(),
        val isSidebarEnabled: Boolean = false,
        val shiftPeopleTotal: Int = 0,
        val shiftVehicleTotal: Int = 0,
        val anomalyCount: Int = 0,
        val rowMetricsByRecordId: Map<Long, HourlyCardMetrics> = emptyMap()
    ) {
        val nextPendingRecord: SurveyRecordModel?
            get() = records.firstOrNull { !it.isRecorded }

        val recordedCount: Int
            get() = records.count { it.isRecorded }

        val ongoingEventsByType: Map<SurveyEventType, SurveyEventLogModel>
            get() = events.filter { it.isOngoing }.associateBy { it.eventType }
    }

    sealed interface Intent {
        data class StartSession(
            val siteCode: String,
            val siteName: String,
            val workerName: String,
            val deviceCode: String,
            val dayNumber: Int,
            val defaultRole: SurveyRole,
            val startHour: Int,
            val startMinute: Int,
            val durationHours: Int,
            val minuteOffset: Int,
            val lateRemark: String?,
            val lateMinutes: Int = 0,
            val templateFileUri: String?,
            val templateFileName: String?,
            val existingCellMap: Map<String, String> = emptyMap()
        ) : Intent

        data class AttachTemplateFile(val uri: String, val fileName: String) : Intent
        data object OpenExcelInExternalApp : Intent
        data object ExportExcelAndShare : Intent

        data class RecordHourlyGrid(
            val recordId: Long,
            val peopleCol1: Int?,
            val peopleCol2: Int?,
            val peopleCol3: Int?,
            val vehicleCol1: Int?,
            val vehicleCol2: Int?,
            val vehicleCol3: Int?,
            val remark: String?
        ) : Intent

        data class AppendOvertime(val isHalfHour: Boolean) : Intent
        data class ToggleRealtimeEvent(val eventType: SurveyEventType) : Intent
        data class AddSpecialEvent(val note: String) : Intent
        data class UpdateEventLog(
            val eventId: Long,
            val startEpoch: Long,
            val endEpoch: Long?,
            val note: String?
        ) : Intent

        data class DeleteEventLog(val eventId: Long) : Intent
        data object EndSession : Intent
        data object ExportAndEndSession : Intent
        data class ToggleSidebar(val enabled: Boolean) : Intent

        data class OpenArchiveFile(val archive: SurveyArchiveModel) : Intent
        data class ShareArchiveFile(val archive: SurveyArchiveModel) : Intent
        data class DeleteArchiveFile(val archive: SurveyArchiveModel) : Intent
    }

    sealed interface Effect {
        data object RequestOverlayPermission : Effect
        data object StopSidebar : Effect
        data class OpenExcelUri(val uriString: String) : Effect
        data class ShareExcelUri(val uriString: String) : Effect
        data class ShareExcelThenConfirmEnd(val uriString: String) : Effect
        data class ShowToast(val message: String) : Effect
    }
}