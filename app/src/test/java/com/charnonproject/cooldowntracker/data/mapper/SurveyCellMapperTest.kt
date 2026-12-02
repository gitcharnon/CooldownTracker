/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.mapper

import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SurveyCellMapperTest {

    // ──────────────────────────────────────────────────────────────────────────
    // 1. Slot & Cell Coordinate Mapping
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `decodeSlot maps boundaries and clamps out-of-range slots`() {
        assertEquals(SurveyCellMapper.decodeSlot(0), Triple(1, SurveyShiftType.MORNING, 1))
        assertEquals(SurveyCellMapper.decodeSlot(7), Triple(1, SurveyShiftType.MORNING, 8))
        assertEquals(SurveyCellMapper.decodeSlot(8), Triple(1, SurveyShiftType.AFTERNOON, 1))
        assertEquals(SurveyCellMapper.decodeSlot(16), Triple(1, SurveyShiftType.NIGHT, 1))
        assertEquals(SurveyCellMapper.decodeSlot(23), Triple(1, SurveyShiftType.NIGHT, 8))
        assertEquals(SurveyCellMapper.decodeSlot(24), Triple(2, SurveyShiftType.MORNING, 1))
        assertEquals(SurveyCellMapper.decodeSlot(47), Triple(2, SurveyShiftType.NIGHT, 8))

        // เกินขอบต้องถูกบีบให้อยู่ใน 0..47
        assertEquals(SurveyCellMapper.decodeSlot(-5), Triple(1, SurveyShiftType.MORNING, 1))
        assertEquals(SurveyCellMapper.decodeSlot(99), Triple(2, SurveyShiftType.NIGHT, 8))
    }

    @Test
    fun `mapHourlyRowCells never touches formula columns or summary rows across all 48 slots`() {
        val forbiddenCols = setOf("E", "I", "O", "S", "U", "V", "W", "X")
        val forbiddenRows = setOf(17, 31, 45, 46)

        for (slot in 0..47) {
            val (day, shift, hour) = SurveyCellMapper.decodeSlot(slot)
            val row = SurveyCellMapper.mapHourlyRowCells(day, shift, hour)
            val allCells = listOf(
                row.peopleCol1Cell, row.peopleCol2Cell, row.peopleCol3Cell,
                row.vehicleCol1Cell, row.vehicleCol2Cell, row.vehicleCol3Cell,
                row.remarkCell
            )

            allCells.forEach { ref ->
                val col = ref.filter { it.isLetter() }
                val rowNum = ref.filter { it.isDigit() }.toInt()
                assertFalse("Slot $slot แตะคอลัมน์สูตร $ref", col in forbiddenCols)
                assertFalse("Slot $slot แตะแถวผลรวม $ref", rowNum in forbiddenRows)
            }
        }
    }

    @Test
    fun `mapHourlyRowCells returns exact coordinates for Day 1 and Day 2`() {
        val d1Morning1 = SurveyCellMapper.mapHourlyRowCells(1, SurveyShiftType.MORNING, 1)
        assertEquals("B9", d1Morning1.peopleCol1Cell)
        assertEquals("F9", d1Morning1.vehicleCol1Cell)
        assertEquals("J9", d1Morning1.remarkCell)

        val d2Night8 = SurveyCellMapper.mapHourlyRowCells(2, SurveyShiftType.NIGHT, 8)
        assertEquals("L44", d2Night8.peopleCol1Cell)
        assertEquals("P44", d2Night8.vehicleCol1Cell)
        assertEquals("T44", d2Night8.remarkCell)
    }

    @Test
    fun `getOrderedCheckInCellsForDay prioritizes current shift before other shifts`() {
        val day1Afternoon =
            SurveyCellMapper.getOrderedCheckInCellsForDay(1, SurveyShiftType.AFTERNOON)
        assertEquals(listOf("E19", "E20", "E5", "E6", "E33", "E34"), day1Afternoon)

        val day2Night = SurveyCellMapper.getOrderedCheckInCellsForDay(2, SurveyShiftType.NIGHT)
        assertEquals(listOf("O33", "O34", "O5", "O6", "O19", "O20"), day2Night)
    }

    @Test
    fun `getShiftDetailCell maps to row 18, 32, 47 on columns C and M`() {
        assertEquals("C18", SurveyCellMapper.getShiftDetailCell(1, SurveyShiftType.MORNING))
        assertEquals("C32", SurveyCellMapper.getShiftDetailCell(1, SurveyShiftType.AFTERNOON))
        assertEquals("C47", SurveyCellMapper.getShiftDetailCell(1, SurveyShiftType.NIGHT))
        assertEquals("M18", SurveyCellMapper.getShiftDetailCell(2, SurveyShiftType.MORNING))
        assertEquals("M32", SurveyCellMapper.getShiftDetailCell(2, SurveyShiftType.AFTERNOON))
        assertEquals("M47", SurveyCellMapper.getShiftDetailCell(2, SurveyShiftType.NIGHT))
    }

    @Test
    fun `generateShiftRecords handles 8h morning and 12h overnight crossing Day 1 to Day 2`() {
        val (_, morningRecords) = SurveyCellMapper.generateShiftRecords(
            dayNumber = 1, startHour = 6, startMinute = 30, durationHours = 8, minuteOffset = 30
        )
        assertEquals(8, morningRecords.size)
        assertEquals(0, morningRecords.first().slotIndex)
        assertEquals(7, morningRecords.last().slotIndex)

        // ผลัดดึกวันที่ 1 ยาว 12 ชม. (22:30 -> 10:30) ต้องข้ามไปวันที่ 2 ผลัดเช้า ชม.4
        val (_, crossDayRecords) = SurveyCellMapper.generateShiftRecords(
            dayNumber = 1, startHour = 22, startMinute = 30, durationHours = 12, minuteOffset = 30
        )
        assertEquals(12, crossDayRecords.size)
        assertEquals(16, crossDayRecords.first().slotIndex)
        assertEquals(27, crossDayRecords.last().slotIndex)
        assertEquals(2, crossDayRecords.last().dayNumber)
        assertEquals(SurveyShiftType.MORNING, crossDayRecords.last().shiftType)
        assertEquals(4, crossDayRecords.last().hourIndex)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 2. Realtime Events Parsing & Formatting
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `parseEventsFromCellMap detects ongoing manual rain entry with trailing hyphen`() {
        val refEpoch = epochAt(15, 0)
        val events = SurveyCellMapper.parseEventsFromCellMap(
            cellMap = mapOf("C50" to "14.20 -"),
            referenceEpoch = refEpoch
        )

        assertEquals(1, events.size)
        val rain = events.first()
        assertEquals(SurveyEventType.RAIN, rain.eventType)
        assertEquals(1, rain.dayNumber)
        assertNull("ฝนยังไม่หยุด endEpoch ต้องเป็น null", rain.endEpoch)
        assertTrue(rain.isOngoing)
    }

    @Test
    fun `parseEventsFromCellMap parses mixed closed and ongoing ranges in same cell`() {
        val refEpoch = epochAt(16, 0)
        val events = SurveyCellMapper.parseEventsFromCellMap(
            cellMap = mapOf("C50" to "08.15 - 09:30, 14:20-..."),
            referenceEpoch = refEpoch
        )

        assertEquals(2, events.size)
        assertNotNull("รอบแรกปิดแล้วต้องมี endEpoch", events[0].endEpoch)
        assertFalse(events[0].isOngoing)
        assertNull("รอบสองยังไม่ปิดต้องค้างไว้", events[1].endEpoch)
        assertTrue(events[1].isOngoing)
    }

    @Test
    fun `parseEventsFromCellMap skips ongoing BREAK but preserves closed BREAK history`() {
        val refEpoch = epochAt(15, 0)
        val events = SurveyCellMapper.parseEventsFromCellMap(
            cellMap = mapOf("C52" to "11.00 - 11.30, 14.10 -"),
            referenceEpoch = refEpoch
        )

        assertEquals(1, events.size)
        assertEquals(SurveyEventType.BREAK, events.first().eventType)
        assertNotNull(events.first().endEpoch)
    }

    @Test
    fun `formatEventCellValue formats closed and ongoing events cleanly`() {
        val closed = SurveyEventLogModel(
            dayNumber = 1,
            eventType = SurveyEventType.RAIN,
            startEpoch = epochAt(8, 15),
            endEpoch = epochAt(9, 30),
            targetCell = "C50"
        )
        val ongoing = SurveyEventLogModel(
            dayNumber = 1,
            eventType = SurveyEventType.RAIN,
            startEpoch = epochAt(14, 20),
            endEpoch = null,
            targetCell = "C50"
        )

        val formatted = SurveyCellMapper.formatEventCellValue(listOf(ongoing, closed))
        assertEquals("08:15-09:30, 14:20-...", formatted)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 3. Cell Patch Generation
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `buildCellPatches skips unrecorded rows completely`() {
        val unrecorded = SurveyRecordModel(
            slotIndex = 0,
            dayNumber = 1,
            shiftType = SurveyShiftType.MORNING,
            hourIndex = 1,
            scheduledEpoch = 0L,
            peopleCol1 = 50,
            vehicleCol1 = 100,
            isRecorded = false
        )

        val patches = SurveyCellMapper.buildCellPatches(listOf(unrecorded), emptyList())
        assertTrue(patches.isEmpty())
    }

    @Test
    fun `buildCellPatches never writes null columns as zero`() {
        val recorded = SurveyRecordModel(
            slotIndex = 0,
            dayNumber = 1,
            shiftType = SurveyShiftType.MORNING,
            hourIndex = 1,
            scheduledEpoch = 0L,
            peopleCol1 = 12,
            peopleCol2 = null,
            peopleCol3 = null,
            vehicleCol1 = 34,
            vehicleCol2 = null,
            vehicleCol3 = null,
            remark = "   ",
            isRecorded = true
        )

        val patches = SurveyCellMapper.buildCellPatches(listOf(recorded), emptyList())
        assertEquals(2, patches.size)
        assertEquals(CellPatch("B9", 12, true), patches[0])
        assertEquals(CellPatch("F9", 34, true), patches[1])
    }

    @Test
    fun `buildCellPatches preserves explicit zero values and trims remark`() {
        val recorded = SurveyRecordModel(
            slotIndex = 0,
            dayNumber = 1,
            shiftType = SurveyShiftType.MORNING,
            hourIndex = 1,
            scheduledEpoch = 0L,
            peopleCol1 = 0,
            vehicleCol1 = 0,
            remark = "  เงียบมาก  ",
            isRecorded = true
        )

        val patches = SurveyCellMapper.buildCellPatches(listOf(recorded), emptyList())
        assertEquals(3, patches.size)
        assertTrue(patches.contains(CellPatch("B9", 0, true)))
        assertTrue(patches.contains(CellPatch("F9", 0, true)))
        assertTrue(patches.contains(CellPatch("J9", "เงียบมาก", false)))
    }

    @Test
    fun `buildCellPatches groups events by day and type into distinct cells`() {
        val events = listOf(
            SurveyEventLogModel(
                dayNumber = 1,
                eventType = SurveyEventType.RAIN,
                startEpoch = epochAt(8, 0),
                endEpoch = epochAt(8, 30),
                targetCell = "C50"
            ),
            SurveyEventLogModel(
                dayNumber = 1,
                eventType = SurveyEventType.RAIN,
                startEpoch = epochAt(14, 15),
                endEpoch = null,
                targetCell = "C50"
            ),
            SurveyEventLogModel(
                dayNumber = 2,
                eventType = SurveyEventType.RAIN,
                startEpoch = epochAt(9, 10),
                endEpoch = epochAt(9, 45),
                targetCell = "M50"
            )
        )

        val patches = SurveyCellMapper.buildCellPatches(emptyList(), events)
        assertEquals(2, patches.size)

        val day1Patch = patches.first { it.cell == "C50" }
        val day2Patch = patches.first { it.cell == "M50" }
        assertEquals("08:00-08:30, 14:15-...", day1Patch.value)
        assertEquals("09:10-09:45", day2Patch.value)
        assertFalse(day1Patch.isNumber)
    }

    @Test
    fun `buildCellPatches maps Day 2 Night hour 8 to exact row 44 columns`() {
        val rec = SurveyRecordModel(
            slotIndex = 47,
            dayNumber = 2,
            shiftType = SurveyShiftType.NIGHT,
            hourIndex = 8,
            scheduledEpoch = 0L,
            peopleCol2 = 88,
            vehicleCol2 = 199,
            isRecorded = true
        )

        val patches = SurveyCellMapper.buildCellPatches(listOf(rec), emptyList())
        assertEquals(2, patches.size)
        assertTrue(patches.contains(CellPatch("M44", 88, true)))
        assertTrue(patches.contains(CellPatch("Q44", 199, true)))
    }

    @Test
    fun generateShiftRecords_late30Minutes_shiftsStartTimeAndKeepsEndTime() {
        val (range, records) = SurveyCellMapper.generateShiftRecords(
            dayNumber = 1,
            startHour = 18,
            startMinute = 30,
            durationHours = 12,
            minuteOffset = 30,
            lateRemark = "สาย 30 นาที",
            lateMinutes = 30
        )

        val fmt = java.text.SimpleDateFormat("HH.mm", java.util.Locale.US)
        assertEquals("19.00", fmt.format(java.util.Date(range.first)))
        assertEquals("06.30", fmt.format(java.util.Date(range.second)))
        assertEquals(12, records.size)
        assertEquals("สาย 30 นาที", records.first().remark)
    }

    @Test
    fun generateShiftRecords_late90Minutes_skipsPassedCheckpoint() {
        val (range, records) = SurveyCellMapper.generateShiftRecords(
            dayNumber = 1,
            startHour = 18,
            startMinute = 30,
            durationHours = 12,
            minuteOffset = 30,
            lateRemark = "สาย 1 ชม. 30 นาที",
            lateMinutes = 90
        )

        val fmt = java.text.SimpleDateFormat("HH.mm", java.util.Locale.US)
        assertEquals("20.00", fmt.format(java.util.Date(range.first)))
        assertEquals("06.30", fmt.format(java.util.Date(range.second)))
        assertEquals(11, records.size)
        assertEquals("สาย 1 ชม. 30 นาที", records.first().remark)
    }

    private fun epochAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 1, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}