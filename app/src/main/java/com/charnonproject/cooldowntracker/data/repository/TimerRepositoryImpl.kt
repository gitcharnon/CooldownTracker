/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.charnonproject.cooldowntracker.data.local.CooldownTimerQueries
import com.charnonproject.cooldowntracker.data.local.TimerGroupQueries
import com.charnonproject.cooldowntracker.data.local.TimerPresetQueries
import com.charnonproject.cooldowntracker.data.mapper.toDomain
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupWithDetails
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TimerRepositoryImpl(
    private val groupQueries: TimerGroupQueries,
    private val presetQueries: TimerPresetQueries,
    private val timerQueries: CooldownTimerQueries
) : TimerRepository {

    override fun observeGroupsWithDetails(): Flow<List<TimerGroupWithDetails>> {
        val groupsFlow = groupQueries.selectAllGroups().asFlow().mapToList(Dispatchers.IO)
        val timersFlow = timerQueries.selectAllTimers().asFlow().mapToList(Dispatchers.IO)

        return combine(groupsFlow, timersFlow) { groups, timers ->
            groups.map { groupEntity ->
                val presets = presetQueries.selectPresetsByGroupId(groupEntity.id)
                    .executeAsList()
                    .map { it.toDomain() }

                val groupTimers = timers
                    .filter { it.groupId == groupEntity.id }
                    .map { it.toDomain() }

                TimerGroupWithDetails(
                    group = groupEntity.toDomain(),
                    presets = presets,
                    timers = groupTimers
                )
            }
        }
    }

    override fun observeRunningTimers(): Flow<List<CooldownTimerModel>> =
        timerQueries.selectRunningTimers()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }

    override fun observeSidebarTimers(): Flow<List<CooldownTimerModel>> =
        timerQueries.selectSidebarTimers()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getTimerById(timerId: Long): CooldownTimerModel? =
        withContext(Dispatchers.IO) {
            timerQueries.selectTimerById(timerId).executeAsOneOrNull()?.toDomain()
        }

    override suspend fun getPresetById(presetId: Long): TimerPresetModel? =
        withContext(Dispatchers.IO) {
            presetQueries.selectPresetById(presetId).executeAsOneOrNull()?.toDomain()
        }

    override suspend fun insertTimerAndReturnId(timer: CooldownTimerModel): Long =
        withContext(Dispatchers.IO) {
            var insertedId = 0L
            timerQueries.transaction {
                timerQueries.insertTimer(
                    groupId = timer.groupId,
                    presetId = timer.presetId,
                    title = timer.title,
                    note = timer.note,
                    timerType = timer.timerType,
                    status = timer.status,
                    totalDurationMillis = timer.totalDurationMillis,
                    targetEndTimeEpoch = timer.targetEndTimeEpoch,
                    remainingMillis = timer.remainingMillis,
                    startedAtEpoch = timer.startedAtEpoch,
                    isAutoRepeat = timer.isAutoRepeat,
                    repeatCount = timer.repeatCount,
                    alertStyle = timer.alertStyle,
                    soundUri = timer.soundUri,
                    isVibrate = timer.isVibrate,
                    isPinnedToSidebar = timer.isPinnedToSidebar,
                    isPinnedToWidget = timer.isPinnedToWidget,
                    displayOrder = timer.displayOrder,
                    updatedAtEpoch = System.currentTimeMillis()
                )
                insertedId = timerQueries.lastInsertRowId().executeAsOne()
            }
            insertedId
        }

    override suspend fun insertGroup(group: TimerGroupModel) = withContext(Dispatchers.IO) {
        groupQueries.insertGroup(
            name = group.name,
            colorHex = group.colorHex,
            iconName = group.iconName,
            displayOrder = group.displayOrder,
            isCollapsed = group.isCollapsed,
            createdAtEpoch = group.createdAtEpoch
        )
    }

    override suspend fun updateGroup(group: TimerGroupModel) = withContext(Dispatchers.IO) {
        groupQueries.updateGroup(
            name = group.name,
            colorHex = group.colorHex,
            iconName = group.iconName,
            displayOrder = group.displayOrder,
            isCollapsed = group.isCollapsed,
            id = group.id
        )
    }

    override suspend fun deleteGroup(groupId: Long) = withContext(Dispatchers.IO) {
        groupQueries.deleteGroupById(groupId)
    }

    override suspend fun insertPreset(preset: TimerPresetModel) = withContext(Dispatchers.IO) {
        presetQueries.insertPreset(
            groupId = preset.groupId,
            title = preset.title,
            timerType = preset.timerType,
            defaultDurationMillis = preset.defaultDurationMillis,
            isAutoRepeat = preset.isAutoRepeat,
            alertStyle = preset.alertStyle,
            displayOrder = preset.displayOrder
        )
    }

    override suspend fun deletePreset(presetId: Long) = withContext(Dispatchers.IO) {
        presetQueries.deletePresetById(presetId)
    }

    override suspend fun insertTimer(timer: CooldownTimerModel) = withContext(Dispatchers.IO) {
        timerQueries.insertTimer(
            groupId = timer.groupId,
            presetId = timer.presetId,
            title = timer.title,
            note = timer.note,
            timerType = timer.timerType,
            status = timer.status,
            totalDurationMillis = timer.totalDurationMillis,
            targetEndTimeEpoch = timer.targetEndTimeEpoch,
            remainingMillis = timer.remainingMillis,
            startedAtEpoch = timer.startedAtEpoch,
            isAutoRepeat = timer.isAutoRepeat,
            repeatCount = timer.repeatCount,
            alertStyle = timer.alertStyle,
            soundUri = timer.soundUri,
            isVibrate = timer.isVibrate,
            isPinnedToSidebar = timer.isPinnedToSidebar,
            isPinnedToWidget = timer.isPinnedToWidget,
            displayOrder = timer.displayOrder,
            updatedAtEpoch = System.currentTimeMillis()
        )
    }

    override suspend fun updateTimerState(
        timerId: Long,
        status: TimerStatus,
        targetEndTimeEpoch: Long?,
        remainingMillis: Long,
        startedAtEpoch: Long?,
        repeatCount: Int
    ) = withContext(Dispatchers.IO) {
        timerQueries.updateTimerState(
            status = status,
            targetEndTimeEpoch = targetEndTimeEpoch,
            remainingMillis = remainingMillis,
            startedAtEpoch = startedAtEpoch,
            repeatCount = repeatCount,
            updatedAtEpoch = System.currentTimeMillis(),
            id = timerId
        )
    }

    override suspend fun updateTimerDetails(
        timerId: Long,
        title: String,
        totalDurationMillis: Long,
        remainingMillis: Long,
        status: TimerStatus,
        targetEndTimeEpoch: Long?,
        startedAtEpoch: Long?,
        isAutoRepeat: Boolean
    ) = withContext(Dispatchers.IO) {
        timerQueries.updateTimerDetails(
            title = title,
            totalDurationMillis = totalDurationMillis,
            remainingMillis = remainingMillis,
            status = status,
            targetEndTimeEpoch = targetEndTimeEpoch,
            startedAtEpoch = startedAtEpoch,
            isAutoRepeat = isAutoRepeat,
            updatedAtEpoch = System.currentTimeMillis(),
            id = timerId
        )
    }

    override suspend fun deleteTimer(timerId: Long) = withContext(Dispatchers.IO) {
        timerQueries.deleteTimerById(timerId)
    }
}