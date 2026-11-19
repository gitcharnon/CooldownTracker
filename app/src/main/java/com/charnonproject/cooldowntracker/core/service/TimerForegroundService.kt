package com.charnonproject.cooldowntracker.core.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.glance.appwidget.updateAll
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.ui.widget.CooldownGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import timber.log.Timber
/**
 * Project: CooldownTracker
 * File: TimerForegroundService
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 3:10 AM
 * * Update Logs:
 */


class TimerForegroundService : Service() {

    private val repository: TimerRepository by inject()
    private val pauseTimerUseCase: PauseTimerUseCase by inject()
    private val notificationHelper: NotificationHelper by inject()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_TIMER -> {
                val timerId = intent.getLongExtra(EXTRA_TIMER_ID, -1L)
                if (timerId != -1L) {
                    serviceScope.launch { pauseTimerUseCase(timerId) }
                }
            }
            else -> startObservingTimers()
        }
        return START_STICKY
    }

    private fun startObservingTimers() {
        if (isStarted) return
        isStarted = true

        serviceScope.launch {
            repository.observeRunningTimers().collectLatest { runningTimers ->
                Timber.d("Updating Glance Widget with ${runningTimers.size} running timers")
                runCatching {
                    CooldownGlanceWidget().updateAll(applicationContext)
                }.onFailure { e ->
                    Timber.e(e, "Failed to update Glance Widget")
                }

                if (runningTimers.isEmpty()) {
                    Timber.d("No running timers left, stopping TimerForegroundService")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    isStarted = false
                } else {
                    val notification = notificationHelper.buildOngoingNotification(runningTimers)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceCompat.startForeground(
                            this@TimerForegroundService,
                            NotificationHelper.ONGOING_NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        )
                    } else {
                        startForeground(NotificationHelper.ONGOING_NOTIFICATION_ID, notification)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_MONITOR = "com.charnonproject.cooldowntracker.ACTION_START_MONITOR"
        const val ACTION_PAUSE_TIMER = "com.charnonproject.cooldowntracker.ACTION_PAUSE_TIMER"
        const val EXTRA_TIMER_ID = "extra_timer_id"

        fun startService(context: Context) {
            val intent = Intent(context, TimerForegroundService::class.java).apply {
                action = ACTION_START_MONITOR
            }
            context.startForegroundService(intent)
        }
    }
}