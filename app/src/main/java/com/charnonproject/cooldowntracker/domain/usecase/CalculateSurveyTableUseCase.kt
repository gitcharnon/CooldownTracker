/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.domain.usecase

import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftTableModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftTotalsModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.model.SurveyTableRowModel

class CalculateSurveyTableUseCase {

    companion object {
        private const val HOURS_PER_SHIFT = 8
        private const val AFTERNOON_HANDOVER_HOUR = 5
    }

    operator fun invoke(
        dayNumber: Int,
        shiftType: SurveyShiftType,
        records: List<SurveyRecordModel>
    ): SurveyShiftTableModel {
        val recordByHour = records
            .filter { it.dayNumber == dayNumber && it.shiftType == shiftType && !it.isExtraHalfHour }
            .associateBy { it.hourIndex }

        var prevP1 = 0; var prevP2 = 0; var prevP3 = 0
        var prevV1 = 0; var prevV2 = 0; var prevV3 = 0

        var sumP1 = 0; var sumP2 = 0; var sumP3 = 0
        var sumV1 = 0; var sumV2 = 0; var sumV3 = 0

        val rows = (1..HOURS_PER_SHIFT).map { hour ->
            val rec = recordByHour[hour]

            // ข้อยกเว้น: ผลัดบ่าย ชม.5 เฉพาะช่อง 1 (12ชม.) รีเซ็ตฐานเป็น 0 (ไม่ลบกับ ชม.4)
            if (shiftType == SurveyShiftType.AFTERNOON && hour == AFTERNOON_HANDOVER_HOUR) {
                prevP1 = 0
                prevV1 = 0
            }

            val dP1 = calcDelta(rec?.peopleCol1, prevP1).also { if (rec?.peopleCol1 != null) prevP1 = rec.peopleCol1 }
            val dP2 = calcDelta(rec?.peopleCol2, prevP2).also { if (rec?.peopleCol2 != null) prevP2 = rec.peopleCol2 }
            val dP3 = calcDelta(rec?.peopleCol3, prevP3).also { if (rec?.peopleCol3 != null) prevP3 = rec.peopleCol3 }

            val dV1 = calcDelta(rec?.vehicleCol1, prevV1).also { if (rec?.vehicleCol1 != null) prevV1 = rec.vehicleCol1 }
            val dV2 = calcDelta(rec?.vehicleCol2, prevV2).also { if (rec?.vehicleCol2 != null) prevV2 = rec.vehicleCol2 }
            val dV3 = calcDelta(rec?.vehicleCol3, prevV3).also { if (rec?.vehicleCol3 != null) prevV3 = rec.vehicleCol3 }

            sumP1 += dP1; sumP2 += dP2; sumP3 += dP3
            sumV1 += dV1; sumV2 += dV2; sumV3 += dV3

            SurveyTableRowModel(
                recordId = rec?.id,
                hourIndex = hour,
                peopleCol1 = rec?.peopleCol1,
                peopleCol2 = rec?.peopleCol2,
                peopleCol3 = rec?.peopleCol3,
                peopleHourlyDelta = dP1 + dP2 + dP3,
                vehicleCol1 = rec?.vehicleCol1,
                vehicleCol2 = rec?.vehicleCol2,
                vehicleCol3 = rec?.vehicleCol3,
                vehicleHourlyDelta = dV1 + dV2 + dV3,
                remark = rec?.remark.orEmpty(),
                isRecorded = rec?.isRecorded == true
            )
        }

        return SurveyShiftTableModel(
            dayNumber = dayNumber,
            shiftType = shiftType,
            rows = rows,
            totals = SurveyShiftTotalsModel(
                peopleCol1 = sumP1,
                peopleCol2 = sumP2,
                peopleCol3 = sumP3,
                peopleAll = sumP1 + sumP2 + sumP3,
                vehicleCol1 = sumV1,
                vehicleCol2 = sumV2,
                vehicleCol3 = sumV3,
                vehicleAll = sumV1 + sumV2 + sumV3
            )
        )
    }

    private fun calcDelta(current: Int?, previous: Int): Int =
        if (current == null) 0 else current - previous
}