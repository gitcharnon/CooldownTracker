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

class InvalidSurveyTemplateException(message: String) : IllegalArgumentException(message)

class SurveyExcelReader(
    private val context: Context
) {
    private data class ParsedSheetData(
        val cellMap: Map<String, String>,
        val formulaCells: Set<String>
    )

    /**
     * แกะไฟล์ .xlsx ที่เลือกจากเครื่อง / LINE เพื่ออ่านหัวตาราง (E1..O4)
     * ตรวจสอบความถูกต้องของรูปแบบไฟล์และโครงสร้างแบบฟอร์มใบรายงานสำรวจ
     * ตรวจวันที่ยังลงยอดไม่ครบ และหาช่องว่างจากชั่วโมงล่าสุดของทั้งวันที่ 1 และวันที่ 2
     */
    suspend fun readTemplateInfo(uri: Uri, fileName: String): Result<ParsedSurveyFileInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                validateFileExtension(fileName)

                var sharedStringsBytes: ByteArray? = null
                var sheet1Bytes: ByteArray? = null

                val input = context.contentResolver.openInputStream(uri)
                    ?: throw InvalidSurveyTemplateException("ไม่สามารถเปิดไฟล์นี้ได้ กรุณาลองเลือกไฟล์ใหม่อีกครั้ง")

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

                val sheetBytes = sheet1Bytes
                    ?: throw InvalidSurveyTemplateException("ไม่สามารถอ่านไฟล์ได้ กรุณาตรวจสอบว่าเป็นไฟล์ Excel (.xlsx) ที่สมบูรณ์")
                val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(it) }.orEmpty()
                val sheetData = parseSheetData(sheetBytes, sharedStrings)
                validateSurveyTemplateStructure(sheetData.cellMap, sheetData.formulaCells)
                val cellMap = sheetData.cellMap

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

    private fun parseSheetData(
        xmlBytes: ByteArray,
        sharedStrings: List<String>
    ): ParsedSheetData {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val cellNodes = doc.getElementsByTagNameNS("*", "c")
        val result = HashMap<String, String>(cellNodes.length)
        val formulaCells = HashSet<String>()

        for (i in 0 until cellNodes.length) {
            val cellEl = cellNodes.item(i) as? Element ?: continue
            val ref = cellEl.getAttribute("r").uppercase(Locale.US)
            if (ref.isEmpty()) continue
            if (cellEl.getElementsByTagNameNS("*", "f").length > 0) {
                formulaCells.add(ref)
            }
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
        return ParsedSheetData(cellMap = result, formulaCells = formulaCells)
    }

    companion object {
        private val DATA_ROWS: List<Int> = buildList {
            addAll(9..16)
            addAll(23..30)
            addAll(37..44)
        }

        private val SURVEY_FORMULA_COLS = setOf('E', 'I', 'O', 'S')
        private val SURVEY_SUMMARY_ROWS = setOf(17, 31, 45, 46)
        private val DAY2_COLS = setOf("K", "L", "M", "N", "O", "P", "Q", "R", "S", "T")
        private val SURVEY_TEMPLATE_KEYWORDS = listOf(
            "ผลัด", "เช้า", "บ่าย", "ดึก",
            "คน", "รถ", "หมายเหตุ", "รวม",
            "site", "วันที่", "ฝน", "ตลาด"
        )

        internal fun validateFileExtension(fileName: String) {
            val lower = fileName.trim().lowercase(Locale.US)
            if (lower.isEmpty() || !lower.contains('.')) return
            when {
                lower.endsWith(".xlsx") -> Unit
                lower.endsWith(".xls") -> throw InvalidSurveyTemplateException(
                    "ไม่รองรับไฟล์ .xls รุ่นเก่า กรุณาบันทึกเป็นไฟล์ .xlsx ก่อนนำเข้า"
                )
                else -> throw InvalidSurveyTemplateException(
                    "ไฟล์นี้ไม่ใช่ไฟล์ Excel (.xlsx) กรุณาเลือกไฟล์ใบรายงานสำรวจ (.xlsx)"
                )
            }
        }

        /**
         * ตรวจโครงสร้างภายในของไฟล์ .xlsx ว่าเป็นแบบฟอร์มใบรายงานสำรวจของระบบจริง
         * (ไม่ยึดติดกับชื่อไฟล์ เพื่อให้เปลี่ยนชื่อไฟล์ได้ แต่กันไฟล์ Excel อื่นที่ไม่เกี่ยวข้อง)
         */
        internal fun validateSurveyTemplateStructure(
            cellMap: Map<String, String>,
            formulaCells: Set<String>
        ) {
            if (cellMap.isEmpty()) {
                throw InvalidSurveyTemplateException(
                    "ไฟล์ Excel นี้ไม่มีข้อมูล ไม่ใช่แบบฟอร์มใบรายงานสำรวจ"
                )
            }

            // 1. คอลัมน์เวลา (คอลัมน์ A) ในแถวชั่วโมง 9..16, 23..30, 37..44 ต้องมีข้อมูลอย่างน้อย 12 แถว
            val populatedTimeRows = DATA_ROWS.count { row -> !cellMap["A$row"].isNullOrBlank() }

            // 2. โครงสร้างตารางกว้างครอบคลุมฝั่งวันที่ 2 (คอลัมน์ K..T แถว 1..53)
            val day2CellCount = cellMap.keys.count { ref -> isDay2SurveyCell(ref) }

            // 3. มีคำสำคัญของหัวตาราง/แบบฟอร์มสำรวจ หรือมีสูตรคำนวณในคอลัมน์สูตร/แถวผลรวมของแบบฟอร์ม
            val allText = cellMap.values.joinToString(" ").lowercase(Locale.US)
            val matchedKeywords = SURVEY_TEMPLATE_KEYWORDS.count { kw -> allText.contains(kw) }
            val hasSurveyFormulas = formulaCells.any { ref ->
                val col = ref.takeWhile { it.isLetter() }
                val row = ref.dropWhile { it.isLetter() }.toIntOrNull()
                (col.length == 1 && col[0] in SURVEY_FORMULA_COLS) || (row != null && row in SURVEY_SUMMARY_ROWS)
            } || SURVEY_SUMMARY_ROWS.any { row ->
                SURVEY_FORMULA_COLS.any { col -> !cellMap["$col$row"].isNullOrBlank() }
            }

            val isValid = populatedTimeRows >= 12 &&
                    day2CellCount >= 6 &&
                    (matchedKeywords >= 2 || hasSurveyFormulas)

            if (!isValid) {
                throw InvalidSurveyTemplateException(
                    "ไฟล์นี้ไม่ตรงกับแบบฟอร์มใบรายงานสำรวจ กรุณาเลือกไฟล์รายงานของงานให้ถูกต้อง"
                )
            }
        }

        private fun isDay2SurveyCell(ref: String): Boolean {
            val col = ref.takeWhile { it.isLetter() }
            val row = ref.dropWhile { it.isLetter() }.toIntOrNull() ?: return false
            return col in DAY2_COLS && row in 1..53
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