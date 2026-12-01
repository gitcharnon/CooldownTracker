package com.charnonproject.cooldowntracker.data.remote

import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SurveySheetSyncClientTest {

    private val client = SurveySheetSyncClient()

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

        val patches = client.buildCellPatches(listOf(unrecorded), emptyList())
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

        val patches = client.buildCellPatches(listOf(recorded), emptyList())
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

        val patches = client.buildCellPatches(listOf(recorded), emptyList())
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

        val patches = client.buildCellPatches(emptyList(), events)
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

        val patches = client.buildCellPatches(listOf(rec), emptyList())
        assertEquals(2, patches.size)
        assertTrue(patches.contains(CellPatch("M44", 88, true)))
        assertTrue(patches.contains(CellPatch("Q44", 199, true)))
    }

    private fun epochAt(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 1, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}