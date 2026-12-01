/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.excel

import android.content.Context
import android.net.Uri
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class ParsedSurveyFileInfo(
    val fileUri: String,
    val fileName: String,
    val siteCode: String,
    val siteName: String,
    val targetPoint: String,
    val pedestrianType: String,
    val vehicleType: String,
    val leaderName: String,
    val day1Date: String,
    val day2Date: String,
    val suggestedDayNumber: Int = 1,
    val suggestedDay1Role: SurveyRole,
    val suggestedDay2Role: SurveyRole,
    val existingCellMap: Map<String, String> = emptyMap()
)

class SurveyExcelReader(
    private val context: Context
) {
    /**
     * แกะไฟล์ .xlsx ที่เลือกจากเครื่อง / LINE เพื่ออ่านหัวตาราง (E1..O4)
     * ตรวจวันที่ยังลงยอดไม่ครบ และหาช่องว่างจากชั่วโมงล่าสุดของทั้งวันที่ 1 และวันที่ 2
     */
    suspend fun readTemplateInfo(uri: Uri, fileName: String): Result<ParsedSurveyFileInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                var sharedStringsBytes: ByteArray? = null
                var sheet1Bytes: ByteArray? = null

                val input = context.contentResolver.openInputStream(uri)
                    ?: error("ไม่สามารถเปิดไฟล์นี้ได้")

                input.use { rawIn ->
                    ZipInputStream(rawIn).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            when (entry.name) {
                                "xl/sharedStrings.xml" -> sharedStringsBytes = zis.readBytes()
                                "xl/worksheets/sheet1.xml" -> sheet1Bytes = zis.readBytes()
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }

                val sheetBytes = sheet1Bytes ?: error("ไม่พบแผ่นงาน sheet1.xml ในไฟล์ .xlsx")
                val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(it) }.orEmpty()
                val cellMap = parseSheetCells(sheetBytes, sharedStrings)

                fun getTextOrDash(ref: String): String =
                    cellMap[ref]?.trim()?.takeIf { it.isNotEmpty() } ?: "-"

                fun getDateOrDash(ref: String): String {
                    val raw = cellMap[ref]?.trim().orEmpty()
                    if (raw.isEmpty()) return "-"
                    val serial = raw.toDoubleOrNull()
                    return if (serial != null && serial > 30_000.0) {
                        formatExcelSerialDate(serial.toInt())
                    } else {
                        raw
                    }
                }

                val rawSiteName = getTextOrDash("K1")
                    .removePrefix("site ")
                    .removePrefix("Site ")
                    .trim()
                    .ifEmpty { "-" }

                val leader1 = getTextOrDash("E3")
                val leader2 = getTextOrDash("O3")
                val leaderDisplay = if (leader1 != "-") leader1 else leader2

                ParsedSurveyFileInfo(
                    fileUri = uri.toString(),
                    fileName = fileName,
                    siteCode = getTextOrDash("E1"),
                    siteName = rawSiteName,
                    targetPoint = getTextOrDash("O1"),
                    pedestrianType = getTextOrDash("E2"),
                    vehicleType = getTextOrDash("O2"),
                    leaderName = leaderDisplay,
                    day1Date = getDateOrDash("E4"),
                    day2Date = getDateOrDash("O4"),
                    suggestedDayNumber = detectSuggestedDayNumber(cellMap),
                    suggestedDay1Role = detectFirstEmptyRole(cellMap, dayNumber = 1),
                    suggestedDay2Role = detectFirstEmptyRole(cellMap, dayNumber = 2),
                    existingCellMap = cellMap
                )
            }
        }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val siNodes = doc.getElementsByTagNameNS("*", "si")
        val list = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val siEl = siNodes.item(i) as? Element ?: continue
            val tNodes = siEl.getElementsByTagNameNS("*", "t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            list.add(sb.toString())
        }
        return list
    }

    private fun parseSheetCells(
        xmlBytes: ByteArray,
        sharedStrings: List<String>
    ): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val cellNodes = doc.getElementsByTagNameNS("*", "c")
        val result = HashMap<String, String>(cellNodes.length)

        for (i in 0 until cellNodes.length) {
            val cellEl = cellNodes.item(i) as? Element ?: continue
            val ref = cellEl.getAttribute("r").uppercase(Locale.US)
            if (ref.isEmpty()) continue
            val type = cellEl.getAttribute("t")

            val value = when (type) {
                "s" -> {
                    val vText = cellEl.getElementsByTagNameNS("*", "v").item(0)?.textContent?.trim()
                    val idx = vText?.toIntOrNull()
                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                }
                "inlineStr" -> {
                    cellEl.getElementsByTagNameNS("*", "t").item(0)?.textContent.orEmpty()
                }
                else -> {
                    cellEl.getElementsByTagNameNS("*", "v").item(0)?.textContent.orEmpty()
                }
            }.trim()

            if (value.isNotEmpty()) {
                result[ref] = value
            }
        }
        return result
    }

    companion object {
        private val DATA_ROWS: List<Int> = buildList {
            addAll(9..16)
            addAll(23..30)
            addAll(37..44)
        }

        /**
         * ถ้าวันที่ 1 ยังลงยอดไม่ครบทั้ง 24 ชั่วโมง -> แนะนำวันที่ 1
         * ถ้าวันที่ 1 ลงครบทุกชั่วโมงแล้ว -> แนะนำวันที่ 2
         */
        internal fun detectSuggestedDayNumber(cellMap: Map<String, String>): Int {
            val day1Cols = listOf("B", "C", "D", "F", "G", "H")
            val isDay1Complete = DATA_ROWS.all { row ->
                day1Cols.any { col -> !cellMap["$col$row"].isNullOrBlank() }
            }
            return if (isDay1Complete) 2 else 1
        }

        /**
         * หาแถวชั่วโมงล่าสุดที่มีข้อมูลในวันนั้น (9..16, 23..30, 37..44)
         * แล้วเช็กเฉพาะช่อง 1 และช่อง 2 (ตัดช่อง 3 ของหัวหน้าออก) ว่าช่องไหนยังว่างอยู่
         */
        internal fun detectFirstEmptyRole(
            cellMap: Map<String, String>,
            dayNumber: Int
        ): SurveyRole {
            val col1Cols = if (dayNumber == 1) listOf("B", "F") else listOf("L", "P")
            val col2Cols = if (dayNumber == 1) listOf("C", "G") else listOf("M", "Q")
            val allCols = if (dayNumber == 1) {
                listOf("B", "C", "D", "F", "G", "H")
            } else {
                listOf("L", "M", "N", "P", "Q", "R")
            }

            // หาแถวชั่วโมงล่าสุดที่มีข้อมูลลงไว้แล้ว
            val latestRecordedRow = DATA_ROWS.lastOrNull { row ->
                allCols.any { col -> !cellMap["$col$row"].isNullOrBlank() }
            } ?: return SurveyRole.ROLE_12H

            val col1HasData =
                col1Cols.any { col -> !cellMap["$col$latestRecordedRow"].isNullOrBlank() }
            val col2HasData =
                col2Cols.any { col -> !cellMap["$col$latestRecordedRow"].isNullOrBlank() }

            return when {
                !col1HasData -> SurveyRole.ROLE_12H
                !col2HasData -> SurveyRole.ROLE_8H
                else -> SurveyRole.ROLE_12H
            }
        }

        internal fun formatExcelSerialDate(serialDays: Int): String {
            val cal = Calendar.getInstance().apply {
                set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, serialDays)
            }
            val day = cal.get(Calendar.DAY_OF_MONTH)
            val monthStr = SimpleDateFormat("MMM", Locale.US).format(cal.time)
            val buddhistShortYear = (cal.get(Calendar.YEAR) + 543) % 100
            return String.format(Locale.US, "%02d-%s-%02d", day, monthStr, buddhistShortYear)
        }
    }
}