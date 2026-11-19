package com.charnonproject.cooldowntracker.data.local

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.adapter.primitive.IntColumnAdapter
import com.charnonproject.cooldowntracker.domain.model.AlertStyle
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.model.TimerType

/**
 * Project: CooldownTracker
 * File: DatabaseAdapters
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 2:33 AM
 * * Update Logs:
 */

object DatabaseAdapters {

    val timerTypeAdapter = object : ColumnAdapter<TimerType, String> {
        override fun decode(databaseValue: String): TimerType =
            runCatching { TimerType.valueOf(databaseValue) }.getOrDefault(TimerType.COUNTDOWN)

        override fun encode(value: TimerType): String = value.name
    }

    val timerStatusAdapter = object : ColumnAdapter<TimerStatus, String> {
        override fun decode(databaseValue: String): TimerStatus =
            runCatching { TimerStatus.valueOf(databaseValue) }.getOrDefault(TimerStatus.IDLE)

        override fun encode(value: TimerStatus): String = value.name
    }

    val alertStyleAdapter = object : ColumnAdapter<AlertStyle, String> {
        override fun decode(databaseValue: String): AlertStyle =
            runCatching { AlertStyle.valueOf(databaseValue) }.getOrDefault(AlertStyle.NOTIFICATION_AND_SOUND)

        override fun encode(value: AlertStyle): String = value.name
    }

    // มัดรวม Adapter ของแต่ละตารางไว้พร้อมเสียบเข้า Koin
    val timerGroupTableAdapter = TimerGroup.Adapter(
        displayOrderAdapter = IntColumnAdapter
    )

    val timerPresetTableAdapter = TimerPreset.Adapter(
        timerTypeAdapter = timerTypeAdapter,
        alertStyleAdapter = alertStyleAdapter,
        displayOrderAdapter = IntColumnAdapter
    )

    val cooldownTimerTableAdapter = CooldownTimer.Adapter(
        timerTypeAdapter = timerTypeAdapter,
        statusAdapter = timerStatusAdapter,
        repeatCountAdapter = IntColumnAdapter,
        alertStyleAdapter = alertStyleAdapter,
        displayOrderAdapter = IntColumnAdapter
    )
}