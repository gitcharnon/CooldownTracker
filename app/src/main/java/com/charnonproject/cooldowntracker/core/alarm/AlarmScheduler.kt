/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.core.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.RequiresPermission
import timber.log.Timber

interface AlarmScheduler {
    fun scheduleExactAlarm(timerId: Long, title: String, triggerAtMillis: Long)
    fun cancelAlarm(timerId: Long)
    fun scheduleSurveyRecordAlarm(
        recordId: Long,
        title: String,
        subtitle: String,
        roleCol: Int,
        triggerAtMillis: Long
    )

    fun cancelSurveyAlarm()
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

        scheduleInternal(pendingIntent, triggerAtMillis, "timerId=$timerId")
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

    @RequiresPermission(Manifest.permission.SCHEDULE_EXACT_ALARM)
    override fun scheduleSurveyRecordAlarm(
        recordId: Long,
        title: String,
        subtitle: String,
        roleCol: Int,
        triggerAtMillis: Long
    ) {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_SURVEY_RECORD_DUE
            putExtra(TimerAlarmReceiver.EXTRA_SURVEY_RECORD_ID, recordId)
            putExtra(TimerAlarmReceiver.EXTRA_SURVEY_TITLE, title)
            putExtra(TimerAlarmReceiver.EXTRA_SURVEY_SUBTITLE, subtitle)
            putExtra(TimerAlarmReceiver.EXTRA_SURVEY_ROLE_COL, roleCol)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            SURVEY_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleInternal(pendingIntent, triggerAtMillis, "surveyRecordId=$recordId")
    }

    override fun cancelSurveyAlarm() {
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_SURVEY_RECORD_DUE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            SURVEY_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            Timber.d("Cancelled survey hourly alarm")
        }
    }

    private fun scheduleInternal(pendingIntent: PendingIntent, triggerAtMillis: Long, tag: String) {
        try {
            if (!alarmManager.canScheduleExactAlarms()) {
                Timber.w("Exact alarm permission not granted, falling back to window alarm ($tag)")
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            }
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
            Timber.d("Scheduled exact alarm for $tag at $triggerAtMillis")
        } catch (e: SecurityException) {
            Timber.e(e, "Failed to schedule exact alarm for $tag")
        }
    }

    companion object {
        private const val SURVEY_ALARM_REQUEST_CODE = 900_001
    }
}