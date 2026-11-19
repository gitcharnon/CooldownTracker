package com.charnonproject.cooldowntracker.core.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresPermission
import timber.log.Timber

/**
 * Project: CooldownTracker
 * File: AlarmScheduler
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 2:56 AM
 * * Update Logs:
 */
interface AlarmScheduler {
    fun scheduleExactAlarm(timerId: Long, title: String, triggerAtMillis: Long)
    fun cancelAlarm(timerId: Long)
}

class AndroidAlarmScheduler(
    private val context: Context
) : AlarmScheduler {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    @RequiresPermission(Manifest.permission.SCHEDULE_EXACT_ALARM)
    override fun scheduleExactAlarm(timerId: Long, title: String, triggerAtMillis: Long) {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_TIMER_EXPIRED
            putExtra(TimerAlarmReceiver.EXTRA_TIMER_ID, timerId)
            putExtra(TimerAlarmReceiver.EXTRA_TIMER_TITLE, title)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            timerId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            // เช็กสิทธิ์ Exact Alarm สำหรับ Android 12+ (รวมถึง Android 16)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                Timber.w("Exact alarm permission not granted, falling back to window alarm")
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                return
            }

            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
            Timber.d("Scheduled exact alarm for timerId=$timerId at $triggerAtMillis")
        } catch (e: SecurityException) {
            Timber.e(e, "Failed to schedule exact alarm")
        }
    }

    override fun cancelAlarm(timerId: Long) {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_TIMER_EXPIRED
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            timerId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            Timber.d("Cancelled alarm for timerId=$timerId")
        }
    }
}