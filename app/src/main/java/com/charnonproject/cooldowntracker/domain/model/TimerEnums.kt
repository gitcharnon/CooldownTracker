package com.charnonproject.cooldowntracker.domain.model

/**
 * Project: CooldownTracker
 * File: TimerEnums
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 2:15 AM
 * * Update Logs:
 */
enum class TimerType {
    COUNTDOWN,
    STOPWATCH
}

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED
}

enum class AlertStyle {
    NOTIFICATION_ONLY,
    NOTIFICATION_AND_SOUND,
    FULL_SCREEN_ALARM,
    FLOATING_OVERLAY
}