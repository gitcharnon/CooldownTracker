/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.charnonproject.cooldowntracker.data.local.SurveyArchive
import com.charnonproject.cooldowntracker.data.local.SurveyDatabaseQueries
import com.charnonproject.cooldowntracker.data.local.SurveyEventLog
import com.charnonproject.cooldowntracker.data.local.SurveyRecord
import com.charnonproject.cooldowntracker.data.local.SurveySession
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.model.SurveySyncStatus
import com.charnonproject.cooldowntracker.domain.repository.SurveyAlarmTarget
import com.charnonproject.cooldowntracker.domain.repository.SurveyArchiveModel
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SurveyRepositoryImpl(
    private val queries: SurveyDatabaseQueries
) : SurveyRepository {

    // ──────────────────────────────────────────────────────────────────────────
    // 1. Reactive Streams
    // ──────────────────────────────────────────────────────────────────────────

    override fun observeActiveSession(): Flow<SurveySessionModel?> =
        queries.selectActiveSession()
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.toModel() }

    override fun observeRecordsForSession(sessionId: Long): Flow<List<SurveyRecordModel>> =
        queries.selectRecordsBySession(sessionId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toModel() } }

    override fun observeEventsForSession(sessionId: Long): Flow<List<SurveyEventLogModel>> =
        queries.selectEventsBySession(sessionId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toModel() } }

    override fun observeArchives(): Flow<List<SurveyArchiveModel>> =
        queries.selectAllArchives()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toModel() } }

    // ──────────────────────────────────────────────────────────────────────────
    // 2. Session Lifecycle & Template Merge
    // ──────────────────────────────────────────────────────────────────────────

    override suspend fun startNewSession(
        session: SurveySessionModel,
        records: List<SurveyRecordModel>,
        initialEvents: List<SurveyEventLogModel>
    ): Long = withContext(Dispatchers.IO) {
        var newSessionId = 0L
        queries.transaction {
            queries.deactivateAllSessions()
            queries.insertSession(
                siteCode = session.siteCode,
                siteName = session.siteName,
                workerName = session.workerName,
                deviceCode = session.deviceCode,
                dayNumber = session.dayNumber.toLong(),
                defaultRole = session.defaultRole.name,
                startEpoch = session.startEpoch,
                endEpoch = session.endEpoch,
                minuteOffset = session.minuteOffset.toLong(),
                sheetWebhookUrl = session.sheetWebhookUrl,
                templateFileUri = session.templateFileUri,
                templateFileName = session.templateFileName,
                isCheckedIn = if (session.isCheckedIn) 1L else 0L
            )
            newSessionId = queries.lastInsertRowId().executeAsOne()

            records.forEach { rec ->
                queries.insertRecord(
                    sessionId = newSessionId,
                    slotIndex = rec.slotIndex.toLong(),
                    dayNumber = rec.dayNumber.toLong(),
                    shiftType = rec.shiftType.name,
                    hourIndex = rec.hourIndex.toLong(),
                    isExtraHalfHour = if (rec.isExtraHalfHour) 1L else 0L,
                    scheduledEpoch = rec.scheduledEpoch,
                    peopleCol1 = rec.peopleCol1?.toLong(),
                    peopleCol2 = rec.peopleCol2?.toLong(),
                    peopleCol3 = rec.peopleCol3?.toLong(),
                    vehicleCol1 = rec.vehicleCol1?.toLong(),
                    vehicleCol2 = rec.vehicleCol2?.toLong(),
                    vehicleCol3 = rec.vehicleCol3?.toLong(),
                    remark = rec.remark,
                    isRecorded = if (rec.isRecorded) 1L else 0L,
                    syncStatus = rec.syncStatus.name,
                    recordedAtEpoch = rec.recordedAtEpoch
                )
            }

            initialEvents.forEach { ev ->
                queries.insertEventLog(
                    sessionId = newSessionId,
                    dayNumber = ev.dayNumber.toLong(),
                    eventType = ev.eventType.name,
                    startEpoch = ev.startEpoch,
                    endEpoch = ev.endEpoch,
                    note = ev.note,
                    targetCell = ev.targetCell,
                    syncStatus = ev.syncStatus.name
                )
            }

            // กวาดล้างผลัดเก่าอัตโนมัติ เก็บไว้ไม่เกิน 15 ผลัดล่าสุด
            queries.deleteInactiveSessionsOverflow(15L)
            queries.deleteOrphanRecords()
            queries.deleteOrphanEvents()
        }
        newSessionId
    }

    override suspend fun updateSessionTemplate(sessionId: Long, uri: String?, fileName: String?) =
        withContext(Dispatchers.IO) {
            queries.updateSessionTemplate(
                templateFileUri = uri,
                templateFileName = fileName,
                id = sessionId
            )
        }

    override suspend fun mergeAttachedTemplate(
        sessionId: Long,
        siteCode: String?,
        siteName: String?,
        uri: String,
        fileName: String,
        existingCellMap: Map<String, String>
    ) = withContext(Dispatchers.IO) {
        val session = queries.selectActiveSession().executeAsOneOrNull() ?: return@withContext
        val currentRecords = queries.selectRecordsBySession(sessionId).executeAsList()
        val existingEvents = queries.selectEventsBySession(sessionId).executeAsList()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
        val importedEvents = SurveyCellMapper.parseEventsFromCellMap(
            cellMap = existingCellMap,
            referenceEpoch = System.currentTimeMillis()
        )
        val myRole = runCatching { SurveyRole.valueOf(session.defaultRole) }
            .getOrDefault(SurveyRole.ROLE_12H)

        val newSiteCode = siteCode?.takeIf { it.isNotBlank() && it != "-" } ?: session.siteCode
        val newSiteName = siteName?.takeIf { it.isNotBlank() && it != "-" } ?: session.siteName

        queries.transaction {
            queries.updateSessionSiteAndTemplate(
                siteCode = newSiteCode,
                siteName = newSiteName,
                templateFileUri = uri,
                templateFileName = fileName,
                id = sessionId
            )

            if (existingCellMap.isNotEmpty()) {
                currentRecords.forEach { rec ->
                    val shift = runCatching { SurveyShiftType.valueOf(rec.shiftType) }
                        .getOrDefault(SurveyShiftType.MORNING)
                    val cells = SurveyCellMapper.mapHourlyRowCells(
                        dayNumber = rec.dayNumber.toInt(),
                        shiftType = shift,
                        hourIndex = rec.hourIndex.toInt()
                    )

                    val p1 =
                        rec.peopleCol1 ?: existingCellMap[cells.peopleCol1Cell]?.toDoubleOrNull()
                            ?.toLong()
                    val p2 =
                        rec.peopleCol2 ?: existingCellMap[cells.peopleCol2Cell]?.toDoubleOrNull()
                            ?.toLong()
                    val p3 =
                        rec.peopleCol3 ?: existingCellMap[cells.peopleCol3Cell]?.toDoubleOrNull()
                            ?.toLong()
                    val v1 =
                        rec.vehicleCol1 ?: existingCellMap[cells.vehicleCol1Cell]?.toDoubleOrNull()
                            ?.toLong()
                    val v2 =
                        rec.vehicleCol2 ?: existingCellMap[cells.vehicleCol2Cell]?.toDoubleOrNull()
                            ?.toLong()
                    val v3 =
                        rec.vehicleCol3 ?: existingCellMap[cells.vehicleCol3Cell]?.toDoubleOrNull()
                            ?.toLong()
                    val fileRemark =
                        existingCellMap[cells.remarkCell]?.trim()?.takeIf { it.isNotEmpty() }
                    val mergedRemark = rec.remark?.takeIf { it.isNotBlank() } ?: fileRemark

                    val myColHasData = when (myRole.columnIndex) {
                        1 -> p1 != null || v1 != null
                        2 -> p2 != null || v2 != null
                        else -> p3 != null || v3 != null
                    }
                    val mergedIsRecorded = if (rec.isRecorded == 1L || myColHasData) 1L else 0L

                    queries.updateRecordPrefillMerge(
                        peopleCol1 = p1,
                        peopleCol2 = p2,
                        peopleCol3 = p3,
                        vehicleCol1 = v1,
                        vehicleCol2 = v2,
                        vehicleCol3 = v3,
                        remark = mergedRemark,
                        isRecorded = mergedIsRecorded,
                        id = rec.id
                    )
                }

                importedEvents.forEach { ev ->
                    val evTimeStr = timeFmt.format(Date(ev.startEpoch))
                    val alreadyExists = existingEvents.any { old ->
                        old.targetCell == ev.targetCell &&
                                (timeFmt.format(Date(old.startEpoch)) == evTimeStr ||
                                        (ev.endEpoch == null && old.endEpoch == null && old.eventType == ev.eventType.name))
                    }
                    if (!alreadyExists) {
                        queries.insertEventLog(
                            sessionId = sessionId,
                            dayNumber = ev.dayNumber.toLong(),
                            eventType = ev.eventType.name,
                            startEpoch = ev.startEpoch,
                            endEpoch = ev.endEpoch,
                            note = ev.note,
                            targetCell = ev.targetCell,
                            syncStatus = ev.syncStatus.name
                        )
                    }
                }
            }
        }
    }

    override suspend fun endActiveSession() = withContext(Dispatchers.IO) {
        queries.deactivateAllSessions()
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 3. Hourly Records & Overtime
    // ──────────────────────────────────────────────────────────────────────────

    override suspend fun recordHourlyGrid(
        recordId: Long,
        peopleCol1: Int?,
        peopleCol2: Int?,
        peopleCol3: Int?,
        vehicleCol1: Int?,
        vehicleCol2: Int?,
        vehicleCol3: Int?,
        remark: String?
    ) = withContext(Dispatchers.IO) {
        queries.updateRecordGrid(
            peopleCol1 = peopleCol1?.toLong(),
            peopleCol2 = peopleCol2?.toLong(),
            peopleCol3 = peopleCol3?.toLong(),
            vehicleCol1 = vehicleCol1?.toLong(),
            vehicleCol2 = vehicleCol2?.toLong(),
            vehicleCol3 = vehicleCol3?.toLong(),
            remark = remark?.trim()?.ifBlank { null },
            recordedAtEpoch = System.currentTimeMillis(),
            id = recordId
        )
    }

    override suspend fun recordSingleColumn(
        recordId: Long,
        columnIndex: Int,
        people: Int?,
        vehicle: Int?
    ) = withContext(Dispatchers.IO) {
        val existing = queries.selectRecordById(recordId).executeAsOneOrNull() ?: return@withContext
        queries.updateRecordGrid(
            peopleCol1 = if (columnIndex == 1) people?.toLong()
                ?: existing.peopleCol1 else existing.peopleCol1,
            peopleCol2 = if (columnIndex == 2) people?.toLong()
                ?: existing.peopleCol2 else existing.peopleCol2,
            peopleCol3 = if (columnIndex == 3) people?.toLong()
                ?: existing.peopleCol3 else existing.peopleCol3,
            vehicleCol1 = if (columnIndex == 1) vehicle?.toLong()
                ?: existing.vehicleCol1 else existing.vehicleCol1,
            vehicleCol2 = if (columnIndex == 2) vehicle?.toLong()
                ?: existing.vehicleCol2 else existing.vehicleCol2,
            vehicleCol3 = if (columnIndex == 3) vehicle?.toLong()
                ?: existing.vehicleCol3 else existing.vehicleCol3,
            remark = existing.remark,
            recordedAtEpoch = System.currentTimeMillis(),
            id = recordId
        )
    }

    override suspend fun appendOvertimeSlot(sessionId: Long, isHalfHour: Boolean) =
        withContext(Dispatchers.IO) {
            val existingRecords = queries.selectRecordsBySession(sessionId).executeAsList()
            val last = existingRecords.lastOrNull() ?: return@withContext
            val fmt = SimpleDateFormat("HH:mm", Locale.US)

            if (isHalfHour && last.isExtraHalfHour == 1L) {
                val nextScheduledEpoch = last.scheduledEpoch + 30 * 60_000L
                val hourStartEpoch = last.scheduledEpoch - 30 * 60_000L
                val autoRemark = "ต่อเวลาครบ 1 ชม. (${fmt.format(Date(hourStartEpoch))}-${
                    fmt.format(Date(nextScheduledEpoch))
                })"

                queries.transaction {
                    queries.upgradeHalfHourRecordToFullHour(
                        scheduledEpoch = nextScheduledEpoch,
                        remark = autoRemark,
                        id = last.id
                    )
                    queries.updateSessionEndEpoch(nextScheduledEpoch, sessionId)
                }
                return@withContext
            }

            val nextSlot = (last.slotIndex.toInt() + 1).coerceAtMost(47)
            val (dayNum, shift, hourIdx) = SurveyCellMapper.decodeSlot(nextSlot)

            val addedMillis = if (isHalfHour) 30 * 60_000L else 60 * 60_000L
            val nextScheduledEpoch = last.scheduledEpoch + addedMillis
            val autoRemark = if (isHalfHour) {
                "ต่อเวลา 30 นาที (${fmt.format(Date(last.scheduledEpoch))}-${
                    fmt.format(Date(nextScheduledEpoch))
                })"
            } else {
                "ต่อเวลา +1 ชม."
            }

            queries.transaction {
                queries.insertRecord(
                    sessionId = sessionId,
                    slotIndex = nextSlot.toLong(),
                    dayNumber = dayNum.toLong(),
                    shiftType = shift.name,
                    hourIndex = hourIdx.toLong(),
                    isExtraHalfHour = if (isHalfHour) 1L else 0L,
                    scheduledEpoch = nextScheduledEpoch,
                    peopleCol1 = null,
                    peopleCol2 = null,
                    peopleCol3 = null,
                    vehicleCol1 = null,
                    vehicleCol2 = null,
                    vehicleCol3 = null,
                    remark = autoRemark,
                    isRecorded = 0L,
                    syncStatus = SurveySyncStatus.PENDING.name,
                    recordedAtEpoch = 0L
                )
                queries.updateSessionEndEpoch(nextScheduledEpoch, sessionId)
            }
        }

    // ──────────────────────────────────────────────────────────────────────────
    // 4. Realtime & Special Events
    // ──────────────────────────────────────────────────────────────────────────

    override suspend fun toggleRealtimeEvent(
        sessionId: Long,
        dayNumber: Int,
        eventType: SurveyEventType
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val ongoing =
            queries.selectActiveEventByType(sessionId, eventType.name).executeAsOneOrNull()
        if (ongoing != null) {
            queries.stopEventLog(endEpoch = now, id = ongoing.id)
        } else {
            val cell = SurveyCellMapper.getEventCell(dayNumber, eventType)
            queries.insertEventLog(
                sessionId = sessionId,
                dayNumber = dayNumber.toLong(),
                eventType = eventType.name,
                startEpoch = now,
                endEpoch = null,
                note = null,
                targetCell = cell,
                syncStatus = SurveySyncStatus.PENDING.name
            )
        }
    }

    override suspend fun addSpecialEvent(sessionId: Long, dayNumber: Int, note: String) =
        withContext(Dispatchers.IO) {
            if (note.isBlank()) return@withContext
            val cell = SurveyCellMapper.getEventCell(dayNumber, SurveyEventType.SPECIAL)
            queries.insertEventLog(
                sessionId = sessionId,
                dayNumber = dayNumber.toLong(),
                eventType = SurveyEventType.SPECIAL.name,
                startEpoch = 0L,
                endEpoch = 0L,
                note = note.trim(),
                targetCell = cell,
                syncStatus = SurveySyncStatus.PENDING.name
            )
        }

    override suspend fun updateEventLog(
        eventId: Long,
        startEpoch: Long,
        endEpoch: Long?,
        note: String?
    ) {
        withContext(Dispatchers.IO) {
            queries.updateEventLog(
                startEpoch = startEpoch,
                endEpoch = endEpoch,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                id = eventId
            )
        }
    }

    override suspend fun deleteEventLog(eventId: Long) {
        withContext(Dispatchers.IO) {
            queries.deleteEventLogById(eventId)
        }
    }
    override suspend fun finalizeOngoingEventsForShiftEnd(sessionId: Long): List<SurveyEventLogModel> =
        withContext(Dispatchers.IO) {
            val session = queries.selectActiveSession().executeAsOneOrNull()
                ?: return@withContext queries.selectEventsBySession(sessionId)
                    .executeAsList()
                    .map { it.toModel() }

            val endHour = Calendar.getInstance()
                .apply { timeInMillis = session.endEpoch }
                .get(Calendar.HOUR_OF_DAY)
            val isNightShift = endHour in 0..10

            if (isNightShift) {
                val now = System.currentTimeMillis()
                val currentEvents = queries.selectEventsBySession(sessionId).executeAsList()

                queries.transaction {
                    currentEvents.forEach { ev ->
                        // ข้ามเหตุการณ์ที่ปิดไปแล้ว หรือไม่มีเวลาเริ่ม (เช่น SPECIAL)
                        if (ev.endEpoch != null || ev.startEpoch <= 0L) return@forEach

                        if (session.dayNumber == 1L && ev.dayNumber == 1L) {
                            // ผลัดดึกวันที่ 1: ถ้าเริ่มหลังเที่ยงคืน (00:00–11:59) และยังเปิดค้างจนจบผลัด → โยนไปวันที่ 2
                            val startHour = Calendar.getInstance()
                                .apply { timeInMillis = ev.startEpoch }
                                .get(Calendar.HOUR_OF_DAY)
                            if (startHour in 0..11) {
                                val eventType = runCatching {
                                    SurveyEventType.valueOf(ev.eventType)
                                }.getOrNull() ?: return@forEach
                                val day2Cell = SurveyCellMapper.getEventCell(2, eventType)
                                queries.moveEventLogToDay(
                                    dayNumber = 2L,
                                    targetCell = day2Cell,
                                    id = ev.id
                                )
                            }
                        } else if (session.dayNumber >= 2L) {
                            // ผลัดดึกวันที่ 2 (วันสุดท้าย): ปิดเวลาจบให้อัตโนมัติ (ไม่เกินเวลาจบผลัด)
                            val closeEpoch = if (now > session.endEpoch && session.endEpoch >= ev.startEpoch) {
                                session.endEpoch
                            } else {
                                maxOf(now, ev.startEpoch)
                            }
                            queries.stopEventLog(endEpoch = closeEpoch, id = ev.id)
                        }
                    }
                }
            }

            queries.selectEventsBySession(sessionId)
                .executeAsList()
                .map { it.toModel() }
        }

    // ──────────────────────────────────────────────────────────────────────────
    // 5. Report Archive & Pruning
    // ──────────────────────────────────────────────────────────────────────────

    override suspend fun saveArchiveRecord(
        archive: SurveyArchiveModel,
        maxKeepCount: Int
    ): List<String> = withContext(Dispatchers.IO) {
        val prunedPaths = mutableListOf<String>()
        queries.transaction {
            queries.insertArchive(
                fileName = archive.fileName,
                filePath = archive.filePath,
                siteCode = archive.siteCode,
                siteName = archive.siteName,
                workerName = archive.workerName,
                dayNumber = archive.dayNumber.toLong(),
                startEpoch = archive.startEpoch,
                endEpoch = archive.endEpoch,
                fileSizeBytes = archive.fileSizeBytes,
                createdAtEpoch = archive.createdAtEpoch
            )
            val overflow = queries.selectOverflowArchives(maxKeepCount.toLong()).executeAsList()
            overflow.forEach { old ->
                prunedPaths.add(old.filePath)
                queries.deleteArchiveById(old.id)
            }
        }
        prunedPaths
    }

    override suspend fun deleteArchive(archiveId: Long): String? = withContext(Dispatchers.IO) {
        val target =
            queries.selectArchiveById(archiveId).executeAsOneOrNull() ?: return@withContext null
        queries.deleteArchiveById(archiveId)
        target.filePath
    }

    override suspend fun clearAllArchives(): List<String> = withContext(Dispatchers.IO) {
        val allPaths = queries.selectAllArchives().executeAsList().map { it.filePath }
        queries.transaction {
            queries.deleteAllArchives()
            queries.deleteAllInactiveSessions()
            queries.deleteOrphanRecords()
            queries.deleteOrphanEvents()
        }
        allPaths
    }

    override suspend fun pruneOldInactiveSessions(keepLastCount: Int) =
        withContext(Dispatchers.IO) {
            queries.transaction {
                queries.deleteInactiveSessionsOverflow(keepLastCount.toLong())
                queries.deleteOrphanRecords()
                queries.deleteOrphanEvents()
            }
        }

    // ──────────────────────────────────────────────────────────────────────────
    // 6. Alarm Lookup & Entity Mappers
    // ──────────────────────────────────────────────────────────────────────────

    override suspend fun getNextPendingAlarmTarget(): SurveyAlarmTarget? =
        withContext(Dispatchers.IO) {
            val session = queries.selectActiveSession().executeAsOneOrNull()?.toModel()
                ?: return@withContext null
            val records =
                queries.selectRecordsBySession(session.id).executeAsList().map { it.toModel() }
            val now = System.currentTimeMillis()
            val next = records.firstOrNull { !it.isRecorded && it.scheduledEpoch > now }
                ?: return@withContext null
            val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date(next.scheduledEpoch))
            SurveyAlarmTarget(
                recordId = next.id,
                title = "$timeStr · วันที่ ${next.dayNumber} ${next.shiftType.displayName} ชม.${next.hourIndex}",
                subtitle = "${session.siteName} · ${session.defaultRole.shortLabel}",
                roleCol = session.defaultRole.columnIndex,
                scheduledEpoch = next.scheduledEpoch
            )
        }

    private fun SurveySession.toModel() = SurveySessionModel(
        id = id,
        siteCode = siteCode,
        siteName = siteName,
        workerName = workerName,
        deviceCode = deviceCode,
        dayNumber = dayNumber.toInt(),
        defaultRole = runCatching { SurveyRole.valueOf(defaultRole) }.getOrDefault(SurveyRole.ROLE_12H),
        startEpoch = startEpoch,
        endEpoch = endEpoch,
        minuteOffset = minuteOffset.toInt(),
        sheetWebhookUrl = sheetWebhookUrl,
        templateFileUri = templateFileUri,
        templateFileName = templateFileName,
        isCheckedIn = isCheckedIn == 1L,
        isActive = isActive == 1L
    )

    private fun SurveyRecord.toModel() = SurveyRecordModel(
        id = id,
        sessionId = sessionId,
        slotIndex = slotIndex.toInt(),
        dayNumber = dayNumber.toInt(),
        shiftType = runCatching { SurveyShiftType.valueOf(shiftType) }.getOrDefault(SurveyShiftType.MORNING),
        hourIndex = hourIndex.toInt(),
        isExtraHalfHour = isExtraHalfHour == 1L,
        scheduledEpoch = scheduledEpoch,
        peopleCol1 = peopleCol1?.toInt(),
        peopleCol2 = peopleCol2?.toInt(),
        peopleCol3 = peopleCol3?.toInt(),
        vehicleCol1 = vehicleCol1?.toInt(),
        vehicleCol2 = vehicleCol2?.toInt(),
        vehicleCol3 = vehicleCol3?.toInt(),
        remark = remark,
        isRecorded = isRecorded == 1L,
        syncStatus = runCatching { SurveySyncStatus.valueOf(syncStatus) }.getOrDefault(
            SurveySyncStatus.PENDING
        ),
        recordedAtEpoch = recordedAtEpoch
    )

    private fun SurveyEventLog.toModel() = SurveyEventLogModel(
        id = id,
        sessionId = sessionId,
        dayNumber = dayNumber.toInt(),
        eventType = runCatching { SurveyEventType.valueOf(eventType) }.getOrDefault(SurveyEventType.SPECIAL),
        startEpoch = startEpoch,
        endEpoch = endEpoch,
        note = note,
        targetCell = targetCell,
        syncStatus = runCatching { SurveySyncStatus.valueOf(syncStatus) }.getOrDefault(
            SurveySyncStatus.PENDING
        )
    )

    private fun SurveyArchive.toModel() = SurveyArchiveModel(
        id = id,
        fileName = fileName,
        filePath = filePath,
        siteCode = siteCode,
        siteName = siteName,
        workerName = workerName,
        dayNumber = dayNumber.toInt(),
        startEpoch = startEpoch,
        endEpoch = endEpoch,
        fileSizeBytes = fileSizeBytes,
        createdAtEpoch = createdAtEpoch
    )
}