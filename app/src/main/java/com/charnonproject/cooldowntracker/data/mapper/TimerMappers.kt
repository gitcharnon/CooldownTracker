/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.mapper

import com.charnonproject.cooldowntracker.data.local.CooldownTimer
import com.charnonproject.cooldowntracker.data.local.TimerGroup
import com.charnonproject.cooldowntracker.data.local.TimerPreset
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel

fun TimerGroup.toDomain(): TimerGroupModel = TimerGroupModel(
    id = id,
    name = name,
    colorHex = colorHex,
    iconName = iconName,
    displayOrder = displayOrder,
    isCollapsed = isCollapsed,
    createdAtEpoch = createdAtEpoch
)

fun TimerPreset.toDomain(): TimerPresetModel = TimerPresetModel(
    id = id,
    groupId = groupId,
    title = title,
    timerType = timerType,
    defaultDurationMillis = defaultDurationMillis,
    isAutoRepeat = isAutoRepeat,
    alertStyle = alertStyle,
    displayOrder = displayOrder
)

fun CooldownTimer.toDomain(): CooldownTimerModel = CooldownTimerModel(
    id = id,
    groupId = groupId,
    presetId = presetId,
    title = title,
    note = note,
    timerType = timerType,
    status = status,
    totalDurationMillis = totalDurationMillis,
    targetEndTimeEpoch = targetEndTimeEpoch,
    remainingMillis = remainingMillis,
    startedAtEpoch = startedAtEpoch,
    isAutoRepeat = isAutoRepeat,
    repeatCount = repeatCount,
    alertStyle = alertStyle,
    soundUri = soundUri,
    isVibrate = isVibrate,
    isPinnedToSidebar = isPinnedToSidebar,
    isPinnedToWidget = isPinnedToWidget,
    displayOrder = displayOrder,
    updatedAtEpoch = updatedAtEpoch
)