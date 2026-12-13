/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.model

enum class SurveyRole(val displayName: String, val shortLabel: String, val columnIndex: Int) {
    ROLE_12H("ช่อง 1 (12ชม.)", "ช่อง 1", 1),
    ROLE_8H("ช่อง 2 (8ชม.)", "ช่อง 2", 2),
    LEADER("ช่อง 3 (หน.ทีม)", "ช่อง 3", 3)
}

enum class SurveyShiftType(val displayName: String) {
    MORNING("ผลัดเช้า"),
    AFTERNOON("ผลัดบ่าย"),
    NIGHT("ผลัดดึก")
}

enum class SurveySyncStatus {
    PENDING, SYNCED, FAILED
}

enum class SurveyEventType(val label: String, val emoji: String, val isToggle: Boolean) {
    STALL("แผงลอย", "🏪", true),
    MARKET("ตลาดนัด", "🎪", true),
    RAIN("ฝนตก", "🌧️", true),
    ROADWORK("ทำถนน", "🚧", true),
    BREAK("พัก/ห้องน้ำ", "🍜", true),
    SPECIAL("เหตุการณ์พิเศษ", "⚡", false)
}

enum class ShiftPreset(
    val label: String,
    val startHour: Int,
    val startMinute: Int,
    val durationHours: Int
) {
    MORNING_8H("เช้า", 6, 30, 8),
    AFTERNOON_8H("บ่าย", 14, 30, 8),
    NIGHT_8H("ดึก", 22, 30, 8),
    MORNING_12H("12ชม. เช้า", 6, 30, 12),
    EVENING_12H("12ชม. ดึก", 18, 30, 12)
}

data class HourlyCellRow(
    val peopleCol1Cell: String,
    val peopleCol2Cell: String,
    val peopleCol3Cell: String,
    val vehicleCol1Cell: String,
    val vehicleCol2Cell: String,
    val vehicleCol3Cell: String,
    val remarkCell: String
)

data class SurveySessionModel(
    val id: Long = 0L,
    val siteCode: String,
    val siteName: String,
    val workerName: String,
    val deviceCode: String,
    val dayNumber: Int = 1,
    val defaultRole: SurveyRole = SurveyRole.ROLE_12H,
    val startEpoch: Long,
    val endEpoch: Long,
    val minuteOffset: Int = 30,
    val sheetWebhookUrl: String? = null,
    val templateFileUri: String? = null,
    val templateFileName: String? = null,
    val isCheckedIn: Boolean = false,
    val isActive: Boolean = true
)

data class SurveyRecordModel(
    val id: Long = 0L,
    val sessionId: Long = 0L,
    val slotIndex: Int,
    val dayNumber: Int,
    val shiftType: SurveyShiftType,
    val hourIndex: Int,
    val isExtraHalfHour: Boolean = false,
    val scheduledEpoch: Long,
    val peopleCol1: Int? = null,
    val peopleCol2: Int? = null,
    val peopleCol3: Int? = null,
    val vehicleCol1: Int? = null,
    val vehicleCol2: Int? = null,
    val vehicleCol3: Int? = null,
    val remark: String? = null,
    val isRecorded: Boolean = false,
    val syncStatus: SurveySyncStatus = SurveySyncStatus.PENDING,
    val recordedAtEpoch: Long = 0L
)

data class SurveyEventLogModel(
    val id: Long = 0L,
    val sessionId: Long = 0L,
    val dayNumber: Int = 1,
    val eventType: SurveyEventType,
    val startEpoch: Long,
    val endEpoch: Long? = null,
    val note: String? = null,
    val targetCell: String,
    val syncStatus: SurveySyncStatus = SurveySyncStatus.PENDING
) {
    val isOngoing: Boolean get() = endEpoch == null && eventType.isToggle
}

data class SurveyTableRowModel(
    val recordId: Long?,
    val hourIndex: Int, // 1..8
    val peopleCol1: Int?,
    val peopleCol2: Int?,
    val peopleCol3: Int?,
    val peopleHourlyDelta: Int,
    val vehicleCol1: Int?,
    val vehicleCol2: Int?,
    val vehicleCol3: Int?,
    val vehicleHourlyDelta: Int,
    val remark: String,
    val isRecorded: Boolean
)

data class SurveyShiftTotalsModel(
    val peopleCol1: Int,
    val peopleCol2: Int,
    val peopleCol3: Int,
    val peopleAll: Int,
    val vehicleCol1: Int,
    val vehicleCol2: Int,
    val vehicleCol3: Int,
    val vehicleAll: Int
)

data class SurveyShiftTableModel(
    val dayNumber: Int,
    val shiftType: SurveyShiftType,
    val rows: List<SurveyTableRowModel>,
    val totals: SurveyShiftTotalsModel
)