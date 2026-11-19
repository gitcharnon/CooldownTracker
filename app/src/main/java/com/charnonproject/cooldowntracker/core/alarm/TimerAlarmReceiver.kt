package com.charnonproject.cooldowntracker.core.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.core.service.AlertOverlayService
import com.charnonproject.cooldowntracker.domain.usecase.HandleTimerExpiredUseCase
import com.charnonproject.cooldowntracker.ui.widget.CooldownGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber

/**
 * Project: CooldownTracker
 * File: TimerAlarmReceiver
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 3:01 AM
 * * Update Logs:
 */


class TimerAlarmReceiver : BroadcastReceiver(), KoinComponent {

    private val handleTimerExpiredUseCase: HandleTimerExpiredUseCase by inject()
    private val notificationHelper: NotificationHelper by inject()

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ACK_ALERT -> {
                val timerId = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
                if (timerId != -1L) notificationHelper.dismissExpiredAlert(timerId)
                return
            }
            ACTION_TIMER_EXPIRED -> {
                val timerId = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
                val title = intent.getStringExtra(EXTRA_TIMER_TITLE).orEmpty()
                if (timerId == -1L) return

                Timber.i("Alarm triggered for timerId=$timerId ($title)")

                // เด้ง Popup สไตล์ Whoscall พร้อมเสียง + สั่นทันที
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
    }
}