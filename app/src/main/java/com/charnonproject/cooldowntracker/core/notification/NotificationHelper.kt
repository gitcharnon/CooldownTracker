/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.core.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.charnonproject.cooldowntracker.MainActivity
import com.charnonproject.cooldowntracker.core.alarm.TimerAlarmReceiver
import com.charnonproject.cooldowntracker.core.service.TimerForegroundService
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerType

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        // 1. ช่องสำหรับแสดงเวลานับถอยหลังสด (Ongoing - เงียบ)
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_ID,
            "รายการคูลดาวน์ที่กำลังทำงาน",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "แสดงเวลานับถอยหลังสดบนแถบแจ้งเตือน"
            setShowBadge(false)
        }

        // 2. ช่องสำหรับแจ้งเตือนเมื่อหมดเวลา (Alert v2 - เด้งแบนเนอร์ + เสียง + สั่น)
        val alertChannel = NotificationChannel(
            CHANNEL_ALERT_ID,
            "แจ้งเตือนเมื่อหมดเวลาคูลดาวน์",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "แจ้งเตือนพร้อมเสียงเมื่อคูลดาวน์เสร็จสิ้น"
            enableVibration(true)
        }

        notificationManager.createNotificationChannels(listOf(ongoingChannel, alertChannel))
    }

    fun buildOngoingNotification(runningTimers: List<CooldownTimerModel>): Notification {
        val primaryTimer = runningTimers.first()
        val extraCount = runningTimers.size - 1

        val titleText = if (extraCount > 0) {
            "${primaryTimer.title} (และอีก $extraCount รายการ)"
        } else {
            primaryTimer.title
        }

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = PendingIntent.getService(
            context,
            primaryTimer.id.toInt(),
            Intent(context, TimerForegroundService::class.java).apply {
                action = TimerForegroundService.ACTION_PAUSE_TIMER
                putExtra(TimerForegroundService.EXTRA_TIMER_ID, primaryTimer.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(titleText)
            .setContentText("กำลังนับเวลา...")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(android.R.drawable.ic_media_pause, "หยุดชั่วคราว", pauseIntent)

        if (primaryTimer.timerType == TimerType.COUNTDOWN && primaryTimer.targetEndTimeEpoch != null) {
            builder.setWhen(primaryTimer.targetEndTimeEpoch)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else if (primaryTimer.startedAtEpoch != null) {
            builder.setWhen(primaryTimer.startedAtEpoch)
                .setUsesChronometer(true)
                .setChronometerCountDown(false)
        }

        return builder.build()
    }

    // โยนลง Notification Shade เมื่อผู้ใช้ไม่ได้กดรับทราบบน Popup ภายใน 3 วินาที
    fun showTimerExpiredAlert(timerId: Long, title: String) {
        val openAppIntent = PendingIntent.getActivity(
            context,
            timerId.toInt(),
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ackIntent = PendingIntent.getBroadcast(
            context,
            ALERT_NOTIFICATION_BASE_ID + timerId.toInt(),
            Intent(context, TimerAlarmReceiver::class.java).apply {
                action = TimerAlarmReceiver.ACTION_ACK_ALERT
                putExtra(TimerAlarmReceiver.EXTRA_TIMER_ID, timerId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("ครบเวลาคูลดาวน์แล้ว!")
            .setContentText("รายการ \"$title\" เสร็จสิ้นแล้ว (ยังไม่ได้กดรับทราบ)")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "รับทราบแล้ว", ackIntent)
            .build()

        notificationManager.notify(ALERT_NOTIFICATION_BASE_ID + timerId.toInt(), notification)
    }

    // ลบการแจ้งเตือนทิ้งเมื่อกดปุ่ม "รับทราบแล้ว"
    fun dismissExpiredAlert(timerId: Long) {
        notificationManager.cancel(ALERT_NOTIFICATION_BASE_ID + timerId.toInt())
    }

    fun buildSidebarNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            SIDEBAR_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("แถบคูลดาวน์ข้างจอกำลังทำงาน")
            .setContentText("แตะแถบขอบขวาเพื่อดูเวลา หรือแตะที่นี่เพื่อเปิดแอป")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    fun showSurveyRecordDueAlert(recordId: Long, title: String, subtitle: String) {
        val openAppIntent = PendingIntent.getActivity(
            context,
            SURVEY_ALERT_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ackIntent = PendingIntent.getBroadcast(
            context,
            SURVEY_ALERT_NOTIFICATION_ID + 1,
            Intent(context, TimerAlarmReceiver::class.java).apply {
                action = TimerAlarmReceiver.ACTION_ACK_SURVEY_ALERT
                putExtra(TimerAlarmReceiver.EXTRA_SURVEY_RECORD_ID, recordId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ ถึงเวลาลงยอด · $title")
            .setContentText(subtitle.ifBlank { "แตะเพื่อเปิดหน้ากรอกยอดรายชั่วโมง" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "รับทราบแล้ว", ackIntent)
            .build()

        notificationManager.notify(SURVEY_ALERT_NOTIFICATION_ID, notification)
    }

    fun dismissSurveyAlert() {
        notificationManager.cancel(SURVEY_ALERT_NOTIFICATION_ID)
    }

    fun showShiftHandoverAlert(siteName: String, shiftLabel: String) {
        val openAppIntent = PendingIntent.getActivity(
            context,
            SHIFT_HANDOVER_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🔄 ลงยอดครบ $shiftLabel แล้ว · $siteName")
            .setContentText("แจ้งเพื่อนเปลี่ยนผลัด / ส่งต่อไฟล์ หรือกดต่อเวลา (+30น.) บนแถบลอยหากอยู่ต่อ")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "แจ้งเพื่อนเปลี่ยนผลัด / ส่งต่อไฟล์ หรือกดต่อเวลา (+30น.) บนแถบลอยหากอยู่ต่อ"
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        notificationManager.notify(SHIFT_HANDOVER_NOTIFICATION_ID, notification)
    }

    fun dismissShiftHandoverAlert() {
        notificationManager.cancel(SHIFT_HANDOVER_NOTIFICATION_ID)
    }

    companion object {
        const val CHANNEL_ONGOING_ID = "cooldown_ongoing_channel"
        const val CHANNEL_ALERT_ID = "cooldown_alert_channel_v2"
        const val ONGOING_NOTIFICATION_ID = 1001
        private const val ALERT_NOTIFICATION_BASE_ID = 2000
        const val SIDEBAR_NOTIFICATION_ID = 1002
        private const val SURVEY_ALERT_NOTIFICATION_ID = 3001
        private const val SHIFT_HANDOVER_NOTIFICATION_ID = 3002
    }
}