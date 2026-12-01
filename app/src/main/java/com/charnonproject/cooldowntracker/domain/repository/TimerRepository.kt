/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.repository

import app.cash.sqldelight.db.QueryResult
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupWithDetails
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import kotlinx.coroutines.flow.Flow

interface TimerRepository {
    // Reactive Streams (ท่อข้อมูลสดสำหรับ MVI)
    fun observeGroupsWithDetails(): Flow<List<TimerGroupWithDetails>>
    fun observeRunningTimers(): Flow<List<CooldownTimerModel>>
    fun observeSidebarTimers(): Flow<List<CooldownTimerModel>>

    // Single Lookups
    suspend fun getTimerById(timerId: Long): CooldownTimerModel?
    suspend fun getPresetById(presetId: Long): TimerPresetModel?
    suspend fun insertTimerAndReturnId(timer: CooldownTimerModel): Long

    // Mutations (Group & Preset)
    suspend fun insertGroup(group: TimerGroupModel): QueryResult<Long>
    suspend fun updateGroup(group: TimerGroupModel): QueryResult<Long>
    suspend fun deleteGroup(groupId: Long): QueryResult<Long>
    suspend fun insertPreset(preset: TimerPresetModel): QueryResult<Long>
    suspend fun deletePreset(presetId: Long): QueryResult<Long>

    // Mutations (Timer)
    suspend fun insertTimer(timer: CooldownTimerModel): QueryResult<Long>
    suspend fun updateTimerState(
        timerId: Long,
        status: TimerStatus,
        targetEndTimeEpoch: Long?,
        remainingMillis: Long,
        startedAtEpoch: Long?,
        repeatCount: Int
    ): QueryResult<Long>

    suspend fun updateTimerDetails(
        timerId: Long,
        title: String,
        totalDurationMillis: Long,
        remainingMillis: Long,
        status: TimerStatus,
        targetEndTimeEpoch: Long?,
        startedAtEpoch: Long?,
        isAutoRepeat: Boolean
    ): QueryResult<Long>

    suspend fun deleteTimer(timerId: Long): QueryResult<Long>
}