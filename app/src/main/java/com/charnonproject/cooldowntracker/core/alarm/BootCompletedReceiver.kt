package com.charnonproject.cooldowntracker.core.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.charnonproject.cooldowntracker.data.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.HandleTimerExpiredUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
/**
 * Project: CooldownTracker
 * File: BootCompletedReceiver
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 3:48 AM
 * * Update Logs:
 */


class BootCompletedReceiver : BroadcastReceiver(), KoinComponent {

    private val repository: TimerRepository by inject()
    private val alarmScheduler: AlarmScheduler by inject()
    private val handleTimerExpiredUseCase: HandleTimerExpiredUseCase by inject()
    private val surveyRepository: SurveyRepository by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        Timber.i("Device rebooted: restoring running cooldown timers")
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val now = System.currentTimeMillis()
                val runningTimers = repository.observeRunningTimers().first()

                runningTimers.forEach { timer ->
                    val targetEnd = timer.targetEndTimeEpoch ?: return@forEach
                    if (targetEnd <= now) {
                        // ถ้าเวลาหมดไปตอนเครื่องปิดอยู่ ให้จัดการจบเวลาทันที
                        handleTimerExpiredUseCase(timer.id, now)
                    } else {
                        // ถ้ายังไม่หมดเวลา ให้ตั้งปลุก Exact Alarm กลับเข้าไปใหม่
                        alarmScheduler.scheduleExactAlarm(timer.id, timer.title, targetEnd)
                    }
                }

                val surveyTarget = surveyRepository.getNextPendingAlarmTarget()
                if (surveyTarget != null) {
                    alarmScheduler.scheduleSurveyRecordAlarm(
                        recordId = surveyTarget.recordId,
                        title = surveyTarget.title,
                        subtitle = surveyTarget.subtitle,
                        roleCol = surveyTarget.roleCol,
                        triggerAtMillis = surveyTarget.scheduledEpoch
                    )
                }

            } finally {
                pendingResult.finish()
            }
        }
    }
}