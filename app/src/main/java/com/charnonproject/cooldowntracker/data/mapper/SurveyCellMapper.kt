package com.charnonproject.cooldowntracker.data.mapper

/**
 * Project: CooldownTracker
 * File: SurveyCellMapper
 * * Description: [...]
 * * Created by lakec on 11/25/2026 at 3:16 PM
 * * Update Logs:
 */

import com.charnonproject.cooldowntracker.domain.model.HourlyCellRow
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object SurveyCellMapper {

    /**
     * แปลง slotIndex (0..47) เป็น (dayNumber 1..2, SurveyShiftType, hourIndex 1..8)
     * - Slot 0..7   = วันที่ 1 ผลัดเช้า ชม.1..8 (07:30..14:30)
     * - Slot 8..15  = วันที่ 1 ผลัดบ่าย ชม.1..8 (15:30..22:30)
     * - Slot 16..23 = วันที่ 1 ผลัดดึก ชม.1..8 (23:30..06:30)
     * - Slot 24..47 = วันที่ 2 (ต่อเนื่องข้ามวันไร้รอยต่อ)
     */
    fun decodeSlot(slotIndex: Int): Triple<Int, SurveyShiftType, Int> {
        val safeSlot = slotIndex.coerceIn(0, 47)
        val dayNumber = if (safeSlot < 24) 1 else 2
        val inDay = safeSlot % 24
        val shift = when {
            inDay < 8 -> SurveyShiftType.MORNING
            inDay < 16 -> SurveyShiftType.AFTERNOON
            else -> SurveyShiftType.NIGHT
        }
        val hourIndex = (inDay % 8) + 1
        return Triple(dayNumber, shift, hourIndex)
    }

    /**
     * พิกัดทั้ง 7 ช่องของ 1 แถวชั่วโมง (3 คน + 3 รถ + 1 หมายเหตุ)
     * ป้องกันไม่แตะคอลัมน์สูตร (E, I, O, S, U..X) และแถวผลรวม (17, 31, 45, 46)
     */
    fun mapHourlyRowCells(
        dayNumber: Int,
        shiftType: SurveyShiftType,
        hourIndex: Int
    ): HourlyCellRow {
        val safeHour = hourIndex.coerceIn(1, 8)
        val row = when (shiftType) {
            SurveyShiftType.MORNING -> 8 + safeHour    // แถว 9..16
            SurveyShiftType.AFTERNOON -> 22 + safeHour // แถว 23..30
            SurveyShiftType.NIGHT -> 36 + safeHour     // แถว 37..44
        }

        return if (dayNumber == 1) {
            HourlyCellRow(
                peopleCol1Cell = "B$row",
                peopleCol2Cell = "C$row",
                peopleCol3Cell = "D$row",
                vehicleCol1Cell = "F$row",
                vehicleCol2Cell = "G$row",
                vehicleCol3Cell = "H$row",
                remarkCell = "J$row"
            )
        } else {
            HourlyCellRow(
                peopleCol1Cell = "L$row",
                peopleCol2Cell = "M$row",
                peopleCol3Cell = "N$row",
                vehicleCol1Cell = "P$row",
                vehicleCol2Cell = "Q$row",
                vehicleCol3Cell = "R$row",
                remarkCell = "T$row"
            )
        }
    }

    /** พิกัดช่องตอกบัตรลงชื่อ (ช่อง 1 / ช่อง 2 กันทับชื่อเพื่อน) */
    fun getCheckInCells(dayNumber: Int, shiftType: SurveyShiftType): Pair<String, String> {
        val col = if (dayNumber == 1) "E" else "O"
        return when (shiftType) {
            SurveyShiftType.MORNING -> "${col}5" to "${col}6"
            SurveyShiftType.AFTERNOON -> "${col}19" to "${col}20"
            SurveyShiftType.NIGHT -> "${col}33" to "${col}34"
        }
    }

    /** พิกัดช่องเหตุการณ์เรียลไทม์ แถว 48–53 */
    fun getEventCell(dayNumber: Int, eventType: SurveyEventType): String {
        val col = if (dayNumber == 1) "C" else "M"
        val row = when (eventType) {
            SurveyEventType.STALL -> 48
            SurveyEventType.MARKET -> 49
            SurveyEventType.RAIN -> 50
            SurveyEventType.ROADWORK -> 51
            SurveyEventType.BREAK -> 52
            SurveyEventType.SPECIAL -> 53
        }
        return "$col$row"
    }

    /** รวมช่วงเวลาเหตุการณ์ชนิดเดียวกันในวันเดียวกัน เช่น "07:13-07:32, 11:40-12:05" */
    fun formatEventCellValue(events: List<SurveyEventLogModel>): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return events.sortedBy { it.startEpoch }.joinToString(", ") { ev ->
            val startStr = fmt.format(Date(ev.startEpoch))
            when {
                !ev.eventType.isToggle -> {
                    val text = ev.note?.trim().orEmpty()
                    if (text.isNotEmpty()) "$startStr $text" else startStr
                }
                ev.endEpoch != null -> "$startStr-${fmt.format(Date(ev.endEpoch))}"
                else -> "$startStr-..."
            }
        }
    }

    /** สร้างข้อความตอกบัตรมาตรฐาน เช่น "ชานนท์ มีสวัสดิ์ @9-9 18.30-06.30" */
    fun buildCheckInStamp(
        workerName: String,
        deviceCode: String,
        startEpoch: Long,
        endEpoch: Long
    ): String {
        val fmt = SimpleDateFormat("HH.mm", Locale.US)
        val range = "${fmt.format(Date(startEpoch))}-${fmt.format(Date(endEpoch))}"
        return listOf(workerName.trim(), deviceCode.trim(), range)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    fun resolveFirstCheckpointSlot(
        dayNumber: Int,
        startHour: Int,
        startMinute: Int,
        minuteOffset: Int
    ): Int {
        val effectiveStartHour = if (startMinute > minuteOffset) (startHour + 1) % 24 else startHour
        val firstLogHour = (effectiveStartHour + 1) % 24
        val inDaySlot = ((firstLogHour - 7) + 24) % 24
        val dayBase = if (dayNumber == 1) 0 else 24
        return (dayBase + inDaySlot).coerceIn(0, 47)
    }

    /** สร้างคิวรอบปลุกและบันทึกยอดสำหรับกะที่เลือก (รองรับข้ามผลัด/ข้ามวันอัตโนมัติ) */
    fun generateShiftRecords(
        dayNumber: Int,
        startHour: Int,
        startMinute: Int,
        durationHours: Int,
        minuteOffset: Int,
        lateRemark: String? = null
    ): Pair<Pair<Long, Long>, List<SurveyRecordModel>> {
        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, startHour)
            set(Calendar.MINUTE, startMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startEpoch = startCal.timeInMillis

        val firstLogCal = (startCal.clone() as Calendar).apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, minuteOffset)
        }

        val firstSlot = resolveFirstCheckpointSlot(dayNumber, startHour, startMinute, minuteOffset)
        val records = mutableListOf<SurveyRecordModel>()

        for (i in 0 until durationHours.coerceIn(1, 24)) {
            val slot = (firstSlot + i).coerceAtMost(47)
            val (recDay, shift, hourIdx) = decodeSlot(slot)
            val scheduledTime = firstLogCal.timeInMillis + (i * 3_600_000L)

            records.add(
                SurveyRecordModel(
                    slotIndex = slot,
                    dayNumber = recDay,
                    shiftType = shift,
                    hourIndex = hourIdx,
                    isExtraHalfHour = false,
                    scheduledEpoch = scheduledTime,
                    remark = if (i == 0) lateRemark else null
                )
            )
        }

        val endEpoch = records.lastOrNull()?.scheduledEpoch ?: (startEpoch + durationHours * 3_600_000L)
        return (startEpoch to endEpoch) to records
    }
}