/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.mapper

import com.charnonproject.cooldowntracker.domain.model.HourlyCellRow
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.model.SurveySyncStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

data class CellPatch(
    val cell: String,
    val value: Any,
    val isNumber: Boolean
)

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

    /** พิกัดช่องลงชื่อทั้งหมดของวันนั้น โดยเรียงผลัดปัจจุบันขึ้นก่อน แล้วตามด้วยผลัดอื่น */
    fun getOrderedCheckInCellsForDay(
        dayNumber: Int,
        preferredShift: SurveyShiftType
    ): List<String> {
        val orderedShifts =
            listOf(preferredShift) + SurveyShiftType.entries.filter { it != preferredShift }
        return orderedShifts.flatMap { shift ->
            val (c1, c2) = getCheckInCells(dayNumber, shift)
            listOf(c1, c2)
        }
    }

    /** พิกัดช่อง "รายละเอียด" ท้ายผลัด (แถว 18 / 32 / 47) สำหรับลงชื่อสำรองเมื่อช่องตอกบัตรเต็มทุกผลัด */
    fun getShiftDetailCell(dayNumber: Int, shiftType: SurveyShiftType): String {
        val col = if (dayNumber == 1) "C" else "M"
        val row = when (shiftType) {
            SurveyShiftType.MORNING -> 18
            SurveyShiftType.AFTERNOON -> 32
            SurveyShiftType.NIGHT -> 47
        }
        return "$col$row"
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

    /**
     * รวมช่วงเวลาเหตุการณ์ชนิดเดียวกันในวันเดียวกัน เช่น "07:13-07:32, 11:40-12:05"
     * - เหตุการณ์พิเศษ (SPECIAL) หรือข้อความเดิมที่ไม่มีเวลา (startEpoch == 0L) จะแสดงข้อความตรงๆ โดยไม่เติมเวลาเพิ่ม
     */
    fun formatEventCellValue(events: List<SurveyEventLogModel>): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return events.sortedBy { it.startEpoch }.mapNotNull { ev ->
            val text = ev.note?.trim().orEmpty()
            when {
                !ev.eventType.isToggle -> {
                    when {
                        text.isNotEmpty() -> text
                        ev.startEpoch > 0L -> fmt.format(Date(ev.startEpoch))
                        else -> null
                    }
                }

                ev.startEpoch <= 0L && text.isNotEmpty() -> text
                ev.endEpoch != null -> "${fmt.format(Date(ev.startEpoch))}-${fmt.format(Date(ev.endEpoch))}"
                else -> "${fmt.format(Date(ev.startEpoch))}-..."
            }
        }.joinToString(", ")
    }

    /** รวบรวมเซลล์ทั้งหมดที่ต้องเขียนลงไฟล์ Excel (คน/รถ/หมายเหตุ/เหตุการณ์แถว 48–53) */
    fun buildCellPatches(
        records: List<SurveyRecordModel>,
        events: List<SurveyEventLogModel>
    ): List<CellPatch> {
        val patches = mutableListOf<CellPatch>()

        records.filter { it.isRecorded }.forEach { rec ->
            val row = mapHourlyRowCells(rec.dayNumber, rec.shiftType, rec.hourIndex)
            rec.peopleCol1?.let { patches.add(CellPatch(row.peopleCol1Cell, it, true)) }
            rec.peopleCol2?.let { patches.add(CellPatch(row.peopleCol2Cell, it, true)) }
            rec.peopleCol3?.let { patches.add(CellPatch(row.peopleCol3Cell, it, true)) }
            rec.vehicleCol1?.let { patches.add(CellPatch(row.vehicleCol1Cell, it, true)) }
            rec.vehicleCol2?.let { patches.add(CellPatch(row.vehicleCol2Cell, it, true)) }
            rec.vehicleCol3?.let { patches.add(CellPatch(row.vehicleCol3Cell, it, true)) }
            if (!rec.remark.isNullOrBlank()) {
                patches.add(CellPatch(row.remarkCell, rec.remark.trim(), false))
            }
        }

        events.groupBy { it.dayNumber to it.eventType }.forEach { (key, groupEvents) ->
            val (dayNum, eventType) = key
            val cell = getEventCell(dayNum, eventType)
            val text = formatEventCellValue(groupEvents)
            if (text.isNotBlank()) {
                patches.add(CellPatch(cell, text, false))
            }
        }

        return patches
    }

    /** สร้างข้อความตอกบัตรมาตรฐาน เช่น "สมชาย ใจดี @9-9 18.30-06.30" */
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

    /** สร้างคิวรอบปลุกและบันทึกยอดสำหรับผลัดที่เลือก (รองรับมาสายและข้ามวันอัตโนมัติ) */
    fun generateShiftRecords(
        dayNumber: Int,
        startHour: Int,
        startMinute: Int,
        durationHours: Int,
        minuteOffset: Int,
        lateRemark: String? = null,
        lateMinutes: Int = 0,
        nowEpoch: Long = System.currentTimeMillis()
    ): Pair<Pair<Long, Long>, List<SurveyRecordModel>> {
        val safeDuration = durationHours.coerceIn(1, 24)
        val shiftStartCal = Calendar.getInstance().apply {
            timeInMillis = nowEpoch
            set(Calendar.HOUR_OF_DAY, startHour)
            set(Calendar.MINUTE, startMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // รองรับกะข้ามเที่ยงคืน (เช่น ผลัดดึก 22:30-06:30 หรือ 18:30-06:30) ที่กดเริ่มหลัง 00:00 น.
        // หากเวลาปัจจุบันยังอยู่ในช่วงเวลาของกะที่เริ่มตั้งแต่เมื่อวาน ให้ยึดวันเริ่มกะเป็นเมื่อวาน
        val yesterdayStartCal = (shiftStartCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterdayEndEpoch = yesterdayStartCal.timeInMillis + (safeDuration * 3_600_000L)
        if (nowEpoch < shiftStartCal.timeInMillis &&
            nowEpoch in yesterdayStartCal.timeInMillis..yesterdayEndEpoch
        ) {
            shiftStartCal.timeInMillis = yesterdayStartCal.timeInMillis
        }

        val shiftStartEpoch = shiftStartCal.timeInMillis
        val safeLateMinutes = lateMinutes.coerceAtLeast(0)
        val actualStartEpoch = shiftStartEpoch + (safeLateMinutes * 60_000L)

        val firstLogCal = (shiftStartCal.clone() as Calendar).apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, minuteOffset)
        }

        val firstSlot = resolveFirstCheckpointSlot(dayNumber, startHour, startMinute, minuteOffset)
        val candidateRecords = mutableListOf<SurveyRecordModel>()

        for (i in 0 until safeDuration) {
            val slot = (firstSlot + i).coerceAtMost(47)
            val (recDay, shift, hourIdx) = decodeSlot(slot)
            val scheduledTime = firstLogCal.timeInMillis + (i * 3_600_000L)

            candidateRecords.add(
                SurveyRecordModel(
                    slotIndex = slot,
                    dayNumber = recDay,
                    shiftType = shift,
                    hourIndex = hourIdx,
                    isExtraHalfHour = false,
                    scheduledEpoch = scheduledTime,
                    remark = null
                )
            )
        }

        val endEpoch = candidateRecords.lastOrNull()?.scheduledEpoch
            ?: (shiftStartEpoch + durationHours * 3_600_000L)

        val activeRecords = candidateRecords
            .filter { it.scheduledEpoch > actualStartEpoch }
            .ifEmpty { candidateRecords.takeLast(1) }
            .mapIndexed { idx, rec ->
                if (idx == 0) rec.copy(remark = lateRemark) else rec
            }

        return (actualStartEpoch to endEpoch) to activeRecords
    }

    /**
     * แปลงเลขทศนิยม Serial Time ของ Excel เช่น "0.2708333333333333" -> Pair(6, 30)
     * รองรับทั้งเลขสัดส่วนวัน (0.25, 0.5, 0.75, 0.270833...) และเลขวัน+เวลา (46357.270833...)
     */
    fun parseExcelSerialTime(raw: String): Pair<Int, Int>? {
        val trimmed = raw.trim()
        val isExactQuarter = trimmed == "0.25" || trimmed == "0.5" || trimmed == "0.75"
        val isLongFraction = Regex("""^0?\.\d{3,}$""").matches(trimmed)
        val isDateTimeSerial = Regex("""^\d{4,5}\.\d{3,}$""").matches(trimmed)
        if (!isExactQuarter && !isLongFraction && !isDateTimeSerial) return null

        val value = trimmed.toDoubleOrNull() ?: return null
        val frac = value - floor(value)
        if (frac !in 0.0..<1.0) return null
        val totalMinutes = (frac * 24.0 * 60.0).roundToInt() % (24 * 60)
        return (totalMinutes / 60) to (totalMinutes % 60)
    }

    /**
     * แกะเหตุการณ์เดิมจากเซลล์ C48..C53 (วันที่ 1) และ M48..M53 (วันที่ 2)
     * - รองรับเลข Serial Time ของ Excel (เช่น 0.27083333... -> 06:30)
     * - รองรับข้อความเวลาปกติ ("08:15-09:30", "14.20 -", "14:20-...")
     * - เหตุการณ์พิเศษ (SPECIAL) คงข้อความเดิมไว้ตรงๆ ไม่เติมเวลาเพิ่ม
     * - พัก/ห้องน้ำ (BREAK) เก็บเฉพาะรอบที่ปิดแล้วหรือข้อความเดิม (ไม่ค้างปุ่มข้ามผลัด)
     */
    fun parseEventsFromCellMap(
        cellMap: Map<String, String>,
        referenceEpoch: Long
    ): List<SurveyEventLogModel> {
        if (cellMap.isEmpty()) return emptyList()

        val result = mutableListOf<SurveyEventLogModel>()
        val rangeRegex =
            Regex("""(?<!\d)(\d{1,2})\s*[:.]\s*(\d{2})(?!\d)(?:\s*[-–—]\s*(?:(?<!\d)(\d{1,2})\s*[:.]\s*(\d{2})(?!\d))?)?""")

        for (day in listOf(1, 2)) {
            for (eventType in SurveyEventType.entries) {
                val cell = getEventCell(day, eventType)
                val raw = cellMap[cell]?.trim().orEmpty()
                if (raw.isEmpty()) continue

                // 1. เหตุการณ์พิเศษ (แถว 53): เก็บข้อความเดิมตรงๆ ไม่ต้องสร้างหรือเติมเลขเวลา
                if (!eventType.isToggle) {
                    val chunks =
                        raw.split(Regex("[,;\n]+")).map { it.trim() }.filter { it.isNotEmpty() }
                    chunks.forEach { chunk ->
                        result.add(
                            SurveyEventLogModel(
                                dayNumber = day,
                                eventType = eventType,
                                startEpoch = 0L,
                                endEpoch = 0L,
                                note = chunk,
                                targetCell = cell,
                                syncStatus = SurveySyncStatus.SYNCED
                            )
                        )
                    }
                    continue
                }

                // 2. กรณี Excel แปลงเวลาที่กรอก (เช่น 06:30) เป็นเลข Serial Time (0.2708333...)
                val serialTime = parseExcelSerialTime(raw)
                if (serialTime != null) {
                    if (eventType != SurveyEventType.BREAK) {
                        val startEpoch = resolveImportedTime(
                            referenceEpoch,
                            serialTime.first,
                            serialTime.second
                        )
                        result.add(
                            SurveyEventLogModel(
                                dayNumber = day,
                                eventType = eventType,
                                startEpoch = startEpoch,
                                endEpoch = null,
                                note = null,
                                targetCell = cell,
                                syncStatus = SurveySyncStatus.SYNCED
                            )
                        )
                    }
                    continue
                }

                // 3. ข้อความช่วงเวลาปกติ (เช่น "06:30-20:30", "14.20 -", "08:15-09:30, 14:20-...")
                val matches = rangeRegex.findAll(raw).toList()
                if (matches.isEmpty()) {
                    // ถ้าช่อง BREAK มีข้อความเดิมที่ไม่ได้เป็นรูปแบบเวลา ให้เก็บไว้ตรงๆ ไม่เติมเวลา
                    if (eventType == SurveyEventType.BREAK) {
                        result.add(
                            SurveyEventLogModel(
                                dayNumber = day,
                                eventType = eventType,
                                startEpoch = 0L,
                                endEpoch = 0L,
                                note = raw,
                                targetCell = cell,
                                syncStatus = SurveySyncStatus.SYNCED
                            )
                        )
                    }
                    continue
                }

                matches.forEach { m ->
                    val startH = m.groupValues[1].toIntOrNull() ?: return@forEach
                    val startM = m.groupValues[2].toIntOrNull() ?: return@forEach
                    if (startH !in 0..23 || startM !in 0..59) return@forEach

                    val endHStr = m.groupValues[3]
                    val endMStr = m.groupValues[4]
                    val startEpoch = resolveImportedTime(referenceEpoch, startH, startM)

                    val endEpoch: Long? = if (endHStr.isNotEmpty() && endMStr.isNotEmpty()) {
                        val endH = endHStr.toIntOrNull()
                        val endM = endMStr.toIntOrNull()
                        if (endH != null && endM != null && endH in 0..23 && endM in 0..59) {
                            var candidateEnd = resolveImportedTime(referenceEpoch, endH, endM)
                            if (candidateEnd < startEpoch) {
                                candidateEnd += 24 * 3_600_000L
                            }
                            candidateEnd
                        } else {
                            null
                        }
                    } else {
                        null
                    }

                    if (eventType == SurveyEventType.BREAK && endEpoch == null) {
                        return@forEach
                    }

                    result.add(
                        SurveyEventLogModel(
                            dayNumber = day,
                            eventType = eventType,
                            startEpoch = startEpoch,
                            endEpoch = endEpoch,
                            note = null,
                            targetCell = cell,
                            syncStatus = SurveySyncStatus.SYNCED
                        )
                    )
                }
            }
        }
        return result
    }

    private fun resolveImportedTime(referenceEpoch: Long, hour: Int, minute: Int): Long {
        val cutoff = referenceEpoch + 30 * 60_000L
        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceEpoch
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis > cutoff) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return cal.timeInMillis
    }
}