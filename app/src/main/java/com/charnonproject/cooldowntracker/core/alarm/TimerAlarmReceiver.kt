/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.core.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.core.service.AlertOverlayService
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.usecase.HandleTimerExpiredUseCase
import com.charnonproject.cooldowntracker.ui.widget.CooldownGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber

class TimerAlarmReceiver : BroadcastReceiver(), KoinComponent {

    private val handleTimerExpiredUseCase: HandleTimerExpiredUseCase by inject()
    private val notificationHelper: NotificationHelper by inject()
    private val surveyRepository: SurveyRepository by inject()
    private val alarmScheduler: AlarmScheduler by inject()

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ACK_ALERT -> {
                val timerId = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
                if (timerId != -1L) notificationHelper.dismissExpiredAlert(timerId)
                return
            }

            ACTION_ACK_SURVEY_ALERT -> {
                notificationHelper.dismissSurveyAlert()
                return
            }

            ACTION_SURVEY_RECORD_DUE -> {
                val recordId = intent.getLongExtra(EXTRA_SURVEY_RECORD_ID, -1L)
                val title = intent.getStringExtra(EXTRA_SURVEY_TITLE).orEmpty()
                val subtitle = intent.getStringExtra(EXTRA_SURVEY_SUBTITLE).orEmpty()
                if (recordId == -1L) return

                Timber.i("Survey hourly alarm triggered for recordId=$recordId ($title)")

                // ถ้า Sidebar ปิดอยู่ ให้เด้ง Notification เสียง+สั่นทันที กันกรณี Android บล็อกเปิด Sidebar ตอนปัดปิดแอป
                if (!OverlaySidebarService.isRunning) {
                    notificationHelper.showSurveyRecordDueAlert(recordId, title, subtitle)
                }

                // ปลุก Sidebar พร้อมเสียง+สั่น
                OverlaySidebarService.alertSurveyDue(
                    context = context,
                    recordId = recordId,
                    title = title,
                    subtitle = subtitle,
                    onFallbackNotify = {
                        notificationHelper.showSurveyRecordDueAlert(recordId, title, subtitle)
                    }
                )

                // ตั้งปลุกรอบชั่วโมงถัดไปรอไว้เลย (ต่อให้รอบนี้ยังไม่กรอก รอบหน้าก็ยังเตือนปกติ)
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val nextTarget = surveyRepository.getNextPendingAlarmTarget()
                        if (nextTarget != null) {
                            alarmScheduler.scheduleSurveyRecordAlarm(
                                recordId = nextTarget.recordId,
                                title = nextTarget.title,
                                subtitle = nextTarget.subtitle,
                                roleCol = nextTarget.roleCol,
                                triggerAtMillis = nextTarget.scheduledEpoch
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_TIMER_EXPIRED -> {
                val timerId = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
                val title = intent.getStringExtra(EXTRA_TIMER_TITLE).orEmpty()
                if (timerId == -1L) return

                Timber.i("Alarm triggered for timerId=$timerId ($title)")
                AlertOverlayService.show(context, timerId, title)

                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        handleTimerExpiredUseCase(timerId)
                        runCatching { CooldownGlanceWidget().updateAll(context) }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_TIMER_EXPIRED = "com.charnonproject.cooldowntracker.ACTION_TIMER_EXPIRED"
        const val EXTRA_TIMER_ID = "extra_timer_id"
        const val EXTRA_TIMER_TITLE = "extra_timer_title"
        const val ACTION_ACK_ALERT = "com.charnonproject.cooldowntracker.ACTION_ACK_ALERT"

        const val ACTION_SURVEY_RECORD_DUE =
            "com.charnonproject.cooldowntracker.ACTION_SURVEY_RECORD_DUE"
        const val ACTION_ACK_SURVEY_ALERT =
            "com.charnonproject.cooldowntracker.ACTION_ACK_SURVEY_ALERT"
        const val EXTRA_SURVEY_RECORD_ID = "extra_survey_record_id"
        const val EXTRA_SURVEY_TITLE = "extra_survey_title"
        const val EXTRA_SURVEY_SUBTITLE = "extra_survey_subtitle"
        const val EXTRA_SURVEY_ROLE_COL = "extra_survey_role_col"
    }
}