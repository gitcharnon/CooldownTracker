/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.model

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