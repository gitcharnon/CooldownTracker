package com.charnonproject.cooldowntracker.domain.model

/**
 * Project: CooldownTracker
 * File: TimerModels
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 2:45 AM
 * * Update Logs:
 */

data class TimerGroupModel(
    val id: Long = 0,
    val name: String,
    val colorHex: String,
    val iconName: String? = null,
    val displayOrder: Int = 0,
    val isCollapsed: Boolean = false,
    val createdAtEpoch: Long = System.currentTimeMillis()
)

data class TimerPresetModel(
    val id: Long = 0,
    val groupId: Long,
    val title: String,
    val timerType: TimerType = TimerType.COUNTDOWN,
    val defaultDurationMillis: Long,
    val isAutoRepeat: Boolean = false,
    val alertStyle: AlertStyle = AlertStyle.NOTIFICATION_AND_SOUND,
    val displayOrder: Int = 0
)

data class CooldownTimerModel(
    val id: Long = 0,
    val groupId: Long,
    val presetId: Long? = null,
    val title: String,
    val note: String? = null,
    val timerType: TimerType = TimerType.COUNTDOWN,
    val status: TimerStatus = TimerStatus.IDLE,
    val totalDurationMillis: Long,
    val targetEndTimeEpoch: Long? = null,
    val remainingMillis: Long,
    val startedAtEpoch: Long? = null,
    val isAutoRepeat: Boolean = false,
    val repeatCount: Int = 0,
    val alertStyle: AlertStyle = AlertStyle.NOTIFICATION_AND_SOUND,
    val soundUri: String? = null,
    val isVibrate: Boolean = true,
    val isPinnedToSidebar: Boolean = true,
    val isPinnedToWidget: Boolean = false,
    val displayOrder: Int = 0,
    val updatedAtEpoch: Long = System.currentTimeMillis()
)

// โมเดลรวมร่างสำหรับส่งให้หน้า Dashboard และ Sidebar ใช้แสดงผลทันที
data class TimerGroupWithDetails(
    val group: TimerGroupModel,
    val presets: List<TimerPresetModel>,
    val timers: List<CooldownTimerModel>
)