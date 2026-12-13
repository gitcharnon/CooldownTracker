/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.usecase

import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateSurveyTableUseCaseTest {

    private val useCase = CalculateSurveyTableUseCase()

    private fun mockRecord(
        hourIndex: Int,
        dayNumber: Int = 1,
        shiftType: SurveyShiftType = SurveyShiftType.AFTERNOON,
        isExtraHalfHour: Boolean = false,
        p1: Int? = null,
        p2: Int? = null,
        p3: Int? = null,
        v1: Int? = null,
        v2: Int? = null,
        v3: Int? = null,
        remark: String? = null,
        isRecorded: Boolean = true
    ) = SurveyRecordModel(
        id = hourIndex.toLong(),
        sessionId = 1L,
        slotIndex = hourIndex,
        dayNumber = dayNumber,
        shiftType = shiftType,
        hourIndex = hourIndex,
        isExtraHalfHour = isExtraHalfHour,
        scheduledEpoch = 1_700_000_000_000L + (hourIndex * 3_600_000L),
        peopleCol1 = p1,
        peopleCol2 = p2,
        peopleCol3 = p3,
        vehicleCol1 = v1,
        vehicleCol2 = v2,
        vehicleCol3 = v3,
        remark = remark,
        isRecorded = isRecorded
    )

    @Test
    fun `matches excel sample values for hours 1 to 4 and leaves 5 to 8 as zero`() {
        val records = listOf(
            mockRecord(hourIndex = 1, p1 = 55, v1 = 152),
            mockRecord(hourIndex = 2, p1 = 323, v1 = 335),
            mockRecord(hourIndex = 3, p1 = 699, v1 = 522),
            mockRecord(hourIndex = 4, p1 = 736, v1 = 704)
        )

        val result = useCase(dayNumber = 1, shiftType = SurveyShiftType.AFTERNOON, records = records)

        assertEquals(listOf(55, 268, 376, 37, 0, 0, 0, 0), result.rows.map { it.peopleHourlyDelta })
        assertEquals(listOf(152, 183, 187, 182, 0, 0, 0, 0), result.rows.map { it.vehicleHourlyDelta })
        assertEquals(736, result.totals.peopleCol1)
        assertEquals(736, result.totals.peopleAll)
        assertEquals(704, result.totals.vehicleCol1)
        assertEquals(704, result.totals.vehicleAll)
    }

    @Test
    fun `afternoon shift resets col1 at hour 5 while col2 and col3 subtract continuously`() {
        val records = listOf(
            mockRecord(hourIndex = 4, p1 = 736, p2 = 100, p3 = 40, v1 = 704, v2 = 50),
            mockRecord(hourIndex = 5, p1 = 120, p2 = 150, p3 = 65, v1 = 90, v2 = 80),
            mockRecord(hourIndex = 6, p1 = 300, p2 = 210, p3 = 80, v1 = 200, v2 = 110)
        )

        val result = useCase(dayNumber = 1, shiftType = SurveyShiftType.AFTERNOON, records = records)

        // ชม.4: คน 736+100+40 = 876, รถ 704+50 = 754
        assertEquals(876, result.rows[3].peopleHourlyDelta)
        assertEquals(754, result.rows[3].vehicleHourlyDelta)

        // ชม.5: ช่อง 1 เริ่มใหม่ (คน 120, รถ 90), ช่อง 2-3 ลบต่อ (คน 50+25, รถ 30)
        assertEquals(195, result.rows[4].peopleHourlyDelta)
        assertEquals(120, result.rows[4].vehicleHourlyDelta)

        // ชม.6: ลบต่อจาก ชม.5 ทุกช่อง (คน 180+60+15 = 255, รถ 110+30 = 140)
        assertEquals(255, result.rows[5].peopleHourlyDelta)
        assertEquals(140, result.rows[5].vehicleHourlyDelta)

        // แถวรวม: ช่อง 1 = ยอดก่อนต่อผลัด + ยอดหลังต่อผลัด (736+300=1036, 704+200=904)
        assertEquals(1036, result.totals.peopleCol1)
        assertEquals(210, result.totals.peopleCol2)
        assertEquals(80, result.totals.peopleCol3)
        assertEquals(1326, result.totals.peopleAll)
        assertEquals(904, result.totals.vehicleCol1)
        assertEquals(110, result.totals.vehicleCol2)
        assertEquals(1014, result.totals.vehicleAll)
    }

    @Test
    fun `morning and night shifts do not reset col1 at hour 5`() {
        val morningRecords = listOf(
            mockRecord(hourIndex = 4, shiftType = SurveyShiftType.MORNING, p1 = 200, v1 = 100),
            mockRecord(hourIndex = 5, shiftType = SurveyShiftType.MORNING, p1 = 350, v1 = 180)
        )
        val nightRecords = listOf(
            mockRecord(hourIndex = 4, shiftType = SurveyShiftType.NIGHT, p1 = 200, v1 = 100),
            mockRecord(hourIndex = 5, shiftType = SurveyShiftType.NIGHT, p1 = 350, v1 = 180)
        )

        val morning = useCase(dayNumber = 1, shiftType = SurveyShiftType.MORNING, records = morningRecords)
        val night = useCase(dayNumber = 1, shiftType = SurveyShiftType.NIGHT, records = nightRecords)

        assertEquals(150, morning.rows[4].peopleHourlyDelta)
        assertEquals(80, morning.rows[4].vehicleHourlyDelta)
        assertEquals(350, morning.totals.peopleAll)

        assertEquals(150, night.rows[4].peopleHourlyDelta)
        assertEquals(80, night.rows[4].vehicleHourlyDelta)
        assertEquals(350, night.totals.peopleAll)
    }

    @Test
    fun `filters by dayNumber shiftType and ignores extra half hour records`() {
        val records = listOf(
            mockRecord(hourIndex = 1, dayNumber = 1, shiftType = SurveyShiftType.MORNING, p1 = 100),
            mockRecord(hourIndex = 1, dayNumber = 2, shiftType = SurveyShiftType.MORNING, p1 = 999),
            mockRecord(hourIndex = 1, dayNumber = 1, shiftType = SurveyShiftType.AFTERNOON, p1 = 888),
            mockRecord(hourIndex = 1, dayNumber = 1, shiftType = SurveyShiftType.MORNING, isExtraHalfHour = true, p1 = 777)
        )

        val result = useCase(dayNumber = 1, shiftType = SurveyShiftType.MORNING, records = records)

        assertEquals(100, result.rows[0].peopleCol1)
        assertEquals(100, result.totals.peopleAll)
    }
}