/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.excel

import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import org.junit.Assert.assertEquals
import org.junit.Test

class SurveyExcelReaderTest {

    @Test
    fun `detectSuggestedDayNumber returns 1 when Day 1 is empty or partially filled`() {
        assertEquals(1, SurveyExcelReader.detectSuggestedDayNumber(emptyMap()))
        assertEquals(1, SurveyExcelReader.detectSuggestedDayNumber(mapOf("B9" to "10", "B10" to "20")))
    }

    @Test
    fun `detectSuggestedDayNumber returns 2 when all 24 hourly rows of Day 1 have data`() {
        val allDay1Rows = (9..16).toList() + (23..30).toList() + (37..44).toList()
        val fullDay1 = allDay1Rows.associate { row -> "B$row" to "15" }

        assertEquals(2, SurveyExcelReader.detectSuggestedDayNumber(fullDay1))
    }

    @Test
    fun `detectFirstEmptyRole returns ROLE_12H on empty sheet`() {
        assertEquals(SurveyRole.ROLE_12H, SurveyExcelReader.detectFirstEmptyRole(emptyMap(), dayNumber = 1))
        assertEquals(SurveyRole.ROLE_12H, SurveyExcelReader.detectFirstEmptyRole(emptyMap(), dayNumber = 2))
    }

    @Test
    fun `detectFirstEmptyRole returns ROLE_8H when latest hour has Col 1 filled and Col 2 empty`() {
        // แถว 9 มีทั้งคู่ แต่แถว 10 (ชั่วโมงล่าสุด) มีแค่ช่อง 1 (B10) -> ต้องแนะนำช่อง 2
        val cells = mapOf(
            "B9" to "10", "C9" to "12",
            "B10" to "25"
        )
        assertEquals(SurveyRole.ROLE_8H, SurveyExcelReader.detectFirstEmptyRole(cells, dayNumber = 1))
    }

    @Test
    fun `detectFirstEmptyRole never returns LEADER when both Col 1 and Col 2 are filled`() {
        val cells = mapOf(
            "B16" to "100",
            "C16" to "105"
        )
        assertEquals(SurveyRole.ROLE_12H, SurveyExcelReader.detectFirstEmptyRole(cells, dayNumber = 1))
    }

    @Test
    fun `detectFirstEmptyRole inspects Day 2 columns independently from Day 1`() {
        val cells = mapOf(
            "B9" to "50",
            "L23" to "80" // วันที่ 2 ผลัดบ่าย ชม.1 ช่อง 1 มีข้อมูลแล้ว -> ช่อง 2 ว่าง
        )
        assertEquals(SurveyRole.ROLE_8H, SurveyExcelReader.detectFirstEmptyRole(cells, dayNumber = 2))
    }

    @Test
    fun `formatExcelSerialDate formats to Thai Buddhist short date dd-MMM-yy`() {
        // 46357 = 1 Dec 2026 -> พ.ศ. 2569 -> "01-Dec-69"
        assertEquals("01-Dec-69", SurveyExcelReader.formatExcelSerialDate(46357))
    }
}