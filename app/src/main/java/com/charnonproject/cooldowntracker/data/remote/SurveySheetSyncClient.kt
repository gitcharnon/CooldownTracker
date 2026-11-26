package com.charnonproject.cooldowntracker.data.remote

/**
 * Project: CooldownTracker
 * File: SurveySheetSyncClient
 * * Description: [...]
 * * Created by lakec on 11/26/2026 at 9:19 AM
 * * Update Logs:
 */

import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class CellPatch(
    val cell: String,
    val value: Any,
    val isNumber: Boolean
)

class SurveySheetSyncClient {

    /**
     * รวบรวมเซลล์ทั้งหมดที่ต้องเขียนจากกะปัจจุบัน (ใช้ร่วมกันได้ทั้ง Google Sheets และ Excel Exporter)
     */
    fun buildCellPatches(
        records: List<SurveyRecordModel>,
        events: List<SurveyEventLogModel>
    ): List<CellPatch> {
        val patches = mutableListOf<CellPatch>()

        // 1. ยอดรายชั่วโมง (เฉพาะช่องที่ไม่ใช่ null — ไม่เขียน 0 ทับเซลล์ว่าง)
        records.filter { it.isRecorded }.forEach { rec ->
            val row = SurveyCellMapper.mapHourlyRowCells(rec.dayNumber, rec.shiftType, rec.hourIndex)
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

        // 2. เหตุการณ์เรียลไทม์แถว 48–53 (รวมตามวัน + ประเภทเหตุการณ์)
        events.groupBy { it.dayNumber to it.eventType }.forEach { (key, groupEvents) ->
            val (dayNum, eventType) = key
            val cell = SurveyCellMapper.getEventCell(dayNum, eventType)
            val text = SurveyCellMapper.formatEventCellValue(groupEvents)
            if (text.isNotBlank()) {
                patches.add(CellPatch(cell, text, false))
            }
        }

        return patches
    }

    /**
     * ส่งข้อมูลขึ้น Google Sheets ผ่าน Apps Script Web App URL
     */
    suspend fun syncSessionToGoogleSheet(
        webhookUrl: String,
        session: SurveySessionModel,
        records: List<SurveyRecordModel>,
        events: List<SurveyEventLogModel>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = webhookUrl.trim()
            require(cleanUrl.startsWith("https://")) { "URL ของ Apps Script ต้องขึ้นต้นด้วย https://" }

            val patches = buildCellPatches(records, events)
            val firstRecord = records.firstOrNull()
            val checkInShift = firstRecord?.shiftType
                ?: SurveyCellMapper.decodeSlot(0).second
            val checkInDay = firstRecord?.dayNumber ?: session.dayNumber
            val (cell1, cell2) = SurveyCellMapper.getCheckInCells(checkInDay, checkInShift)
            val stamp = SurveyCellMapper.buildCheckInStamp(
                session.workerName, session.deviceCode, session.startEpoch, session.endEpoch
            )

            val payload = JSONObject().apply {
                put("checkIn", JSONObject().apply {
                    put("cell1", cell1)
                    put("cell2", cell2)
                    put("workerName", session.workerName.trim())
                    put("stamp", stamp)
                })
                put("updates", JSONArray().apply {
                    patches.forEach { patch ->
                        put(JSONObject().apply {
                            put("cell", patch.cell)
                            put("value", patch.value)
                        })
                    }
                })
            }

            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val body = runCatching {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            conn.disconnect()

            Timber.d("Google Sheet sync HTTP $code: $body")
            if (code !in 200..399) {
                error("ส่งข้อมูลไม่สำเร็จ (HTTP $code)")
            }
            patches.size
        }
    }
}