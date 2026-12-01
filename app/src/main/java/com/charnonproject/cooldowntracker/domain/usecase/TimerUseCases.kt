/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.usecase

import com.charnonproject.cooldowntracker.core.alarm.AlarmScheduler
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.model.TimerType
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import kotlin.math.max

// 1. สมองกลกดเริ่ม / เดินเวลาต่อ (Start / Resume)
class StartTimerUseCase(
    private val repository: TimerRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(timerId: Long, nowMillis: Long = System.currentTimeMillis()) {
        val timer = repository.getTimerById(timerId) ?: return
        if (timer.status == TimerStatus.RUNNING) return

        val baseRemaining =
            if (timer.status == TimerStatus.COMPLETED || timer.remainingMillis <= 0L) {
                timer.totalDurationMillis
            } else {
                timer.remainingMillis
            }

        val targetEnd = if (timer.timerType == TimerType.COUNTDOWN) {
            nowMillis + baseRemaining
        } else null

        repository.updateTimerState(
            timerId = timer.id,
            status = TimerStatus.RUNNING,
            targetEndTimeEpoch = targetEnd,
            remainingMillis = baseRemaining,
            startedAtEpoch = nowMillis,
            repeatCount = timer.repeatCount
        )

        if (targetEnd != null) {
            alarmScheduler.scheduleExactAlarm(timer.id, timer.title, targetEnd)
        }
    }
}

// 2. สมองกลหยุดเวลาชั่วคราว (Pause)
class PauseTimerUseCase(
    private val repository: TimerRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(timerId: Long, nowMillis: Long = System.currentTimeMillis()) {
        val timer = repository.getTimerById(timerId) ?: return
        if (timer.status != TimerStatus.RUNNING) return

        val updatedRemaining = when (timer.timerType) {
            TimerType.COUNTDOWN -> {
                val target = timer.targetEndTimeEpoch ?: nowMillis
                max(0L, target - nowMillis)
            }

            TimerType.STOPWATCH -> {
                val started = timer.startedAtEpoch ?: nowMillis
                timer.remainingMillis + (nowMillis - started)
            }
        }

        alarmScheduler.cancelAlarm(timer.id)

        repository.updateTimerState(
            timerId = timer.id,
            status = TimerStatus.PAUSED,
            targetEndTimeEpoch = null,
            remainingMillis = updatedRemaining,
            startedAtEpoch = null,
            repeatCount = timer.repeatCount
        )
    }
}

// 3. สมองกลรีเซ็ตเวลากลับจุดเริ่มต้น (Reset)
class ResetTimerUseCase(
    private val repository: TimerRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(timerId: Long) {
        val timer = repository.getTimerById(timerId) ?: return
        alarmScheduler.cancelAlarm(timer.id)

        val initialRemaining = if (timer.timerType == TimerType.COUNTDOWN) {
            timer.totalDurationMillis
        } else 0L

        repository.updateTimerState(
            timerId = timer.id,
            status = TimerStatus.IDLE,
            targetEndTimeEpoch = null,
            remainingMillis = initialRemaining,
            startedAtEpoch = null,
            repeatCount = 0
        )
    }
}

// 4. สมองกลกดปุ่มแม่แบบ 1-Tap (Launch Preset)
class LaunchPresetUseCase(
    private val repository: TimerRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(presetId: Long, nowMillis: Long = System.currentTimeMillis()) {
        val preset = repository.getPresetById(presetId) ?: return
        val targetEnd = if (preset.timerType == TimerType.COUNTDOWN) {
            nowMillis + preset.defaultDurationMillis
        } else null

        val newTimer = CooldownTimerModel(
            groupId = preset.groupId,
            presetId = preset.id,
            title = preset.title,
            timerType = preset.timerType,
            status = TimerStatus.RUNNING,
            totalDurationMillis = preset.defaultDurationMillis,
            targetEndTimeEpoch = targetEnd,
            remainingMillis = preset.defaultDurationMillis,
            startedAtEpoch = nowMillis,
            isAutoRepeat = preset.isAutoRepeat,
            alertStyle = preset.alertStyle,
            updatedAtEpoch = nowMillis
        )
        val newId = repository.insertTimerAndReturnId(newTimer)
        if (targetEnd != null && newId > 0L) {
            alarmScheduler.scheduleExactAlarm(newId, preset.title, targetEnd)
        }
    }
}

// 5. สมองกลจัดการเมื่อเวลาหมด (เช็ก Auto-Repeat หรือจบงาน)
class HandleTimerExpiredUseCase(
    private val repository: TimerRepository,
    private val alarmScheduler: AlarmScheduler
) {
    suspend operator fun invoke(timerId: Long, nowMillis: Long = System.currentTimeMillis()) {
        val timer = repository.getTimerById(timerId) ?: return

        if (timer.isAutoRepeat && timer.timerType == TimerType.COUNTDOWN) {
            // ถ้าเปิด Auto-Repeat ไว้ ให้บวกรอบเพิ่มและเริ่มนับรอบใหม่ทันที
            val nextTargetEnd = nowMillis + timer.totalDurationMillis
            val nextRepeatCount = timer.repeatCount + 1

            repository.updateTimerState(
                timerId = timer.id,
                status = TimerStatus.RUNNING,
                targetEndTimeEpoch = nextTargetEnd,
                remainingMillis = timer.totalDurationMillis,
                startedAtEpoch = nowMillis,
                repeatCount = nextRepeatCount
            )
            alarmScheduler.scheduleExactAlarm(timer.id, timer.title, nextTargetEnd)
        } else {
            // ถ้าไม่ได้เปิด Auto-Repeat ให้เปลี่ยนสถานะเป็น COMPLETED
            repository.updateTimerState(
                timerId = timer.id,
                status = TimerStatus.COMPLETED,
                targetEndTimeEpoch = null,
                remainingMillis = 0L,
                startedAtEpoch = null,
                repeatCount = timer.repeatCount
            )
        }
    }
}