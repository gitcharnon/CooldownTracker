/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.repository

import app.cash.sqldelight.db.QueryResult
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import kotlinx.coroutines.flow.Flow

data class SurveyAlarmTarget(
    val recordId: Long,
    val title: String,
    val subtitle: String,
    val roleCol: Int,
    val scheduledEpoch: Long
)

data class SurveyArchiveModel(
    val id: Long = 0L,
    val fileName: String,
    val filePath: String,
    val siteCode: String,
    val siteName: String,
    val workerName: String,
    val dayNumber: Int,
    val startEpoch: Long,
    val endEpoch: Long,
    val fileSizeBytes: Long,
    val createdAtEpoch: Long
)

interface SurveyRepository {
    fun observeActiveSession(): Flow<SurveySessionModel?>
    fun observeRecordsForSession(sessionId: Long): Flow<List<SurveyRecordModel>>
    fun observeEventsForSession(sessionId: Long): Flow<List<SurveyEventLogModel>>
    fun observeArchives(): Flow<List<SurveyArchiveModel>>

    suspend fun startNewSession(
        session: SurveySessionModel,
        records: List<SurveyRecordModel>,
        initialEvents: List<SurveyEventLogModel> = emptyList()
    ): Long

    suspend fun updateSessionTemplate(
        sessionId: Long,
        uri: String?,
        fileName: String?
    ): QueryResult<Long>

    suspend fun mergeAttachedTemplate(
        sessionId: Long,
        siteCode: String?,
        siteName: String?,
        uri: String,
        fileName: String,
        existingCellMap: Map<String, String>
    )

    suspend fun recordHourlyGrid(
        recordId: Long,
        peopleCol1: Int?,
        peopleCol2: Int?,
        peopleCol3: Int?,
        vehicleCol1: Int?,
        vehicleCol2: Int?,
        vehicleCol3: Int?,
        remark: String?
    ): QueryResult<Long>

    suspend fun recordSingleColumn(recordId: Long, columnIndex: Int, people: Int?, vehicle: Int?)
    suspend fun appendOvertimeSlot(sessionId: Long, isHalfHour: Boolean)

    suspend fun toggleRealtimeEvent(
        sessionId: Long,
        dayNumber: Int,
        eventType: SurveyEventType
    ): QueryResult<Long>

    suspend fun addSpecialEvent(sessionId: Long, dayNumber: Int, note: String)
    suspend fun updateEventLog(
        eventId: Long,
        startEpoch: Long,
        endEpoch: Long?,
        note: String?
    )

    suspend fun deleteEventLog(eventId: Long)
    suspend fun finalizeOngoingEventsForShiftEnd(sessionId: Long): List<SurveyEventLogModel>

    suspend fun getNextPendingAlarmTarget(): SurveyAlarmTarget?
    suspend fun endActiveSession(): QueryResult<Long>

    suspend fun saveArchiveRecord(archive: SurveyArchiveModel, maxKeepCount: Int = 30): List<String>
    suspend fun deleteArchive(archiveId: Long): String?
    suspend fun clearAllArchives(): List<String>
    suspend fun pruneOldInactiveSessions(keepLastCount: Int = 15)
}