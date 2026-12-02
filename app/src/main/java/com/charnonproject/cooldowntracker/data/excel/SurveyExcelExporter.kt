/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.excel

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.charnonproject.cooldowntracker.data.mapper.CellPatch
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.repository.SurveyArchiveModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

data class NewReportHeaderRequest(
    val siteCode: String,
    val siteName: String,
    val targetPoint: String,
    val pedestrianType: String,
    val vehicleType: String,
    val leaderName: String,
    val day1Date: String,
    val day2Date: String
)

class SurveyExcelExporter(
    private val context: Context
) {
    /**
     * สร้างไฟล์ใบรายงาน .xlsx ใหม่จากต้นแบบใน assets/survey_template.xlsx
     * พร้อมเติมข้อมูลหัวตาราง E1..O4 แล้วคืนค่า Pair(fileUri, fileName)
     */
    suspend fun createNewReportFromAsset(
        request: NewReportHeaderRequest,
        assetFileName: String = "survey_template.xlsx"
    ): Result<Pair<Uri, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val headerPatches = buildList {
                request.siteCode.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("E1", it, isNumber = false))
                }
                request.siteName.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("K1", "site $it", isNumber = false))
                }
                request.targetPoint.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("O1", it, isNumber = false))
                }
                request.pedestrianType.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("E2", it, isNumber = false))
                }
                request.vehicleType.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("O2", it, isNumber = false))
                }
                request.leaderName.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("E3", it, isNumber = false))
                    add(CellPatch("O3", it, isNumber = false))
                }
                request.day1Date.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("E4", it, isNumber = false))
                }
                request.day2Date.trim().takeIf { it.isNotEmpty() }?.let {
                    add(CellPatch("O4", it, isNumber = false))
                }
            }

            val templateDir = File(context.filesDir, "survey_templates").apply { mkdirs() }
            val safeName = request.siteName.trim()
                .ifBlank { request.siteCode.trim() }
                .ifBlank { "รายงานหน้างาน" }
                .replace(Regex("[^a-zA-Z0-9ก-๙ _-]"), "_")
            val fileName = "$safeName.xlsx"
            val outFile = File(templateDir, fileName)

            context.assets.open(assetFileName).use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                        var entry: ZipEntry? = zis.nextEntry
                        while (entry != null) {
                            val entryName = entry.name
                            val entryBytes = zis.readBytes()

                            val finalBytes = if (entryName == "xl/worksheets/sheet1.xml") {
                                patchSheetXml(
                                    xmlBytes = entryBytes,
                                    patches = headerPatches
                                )
                            } else {
                                entryBytes
                            }

                            zos.putNextEntry(ZipEntry(entryName))
                            zos.write(finalBytes)
                            zos.closeEntry()
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                }
            }

            Uri.fromFile(outFile) to fileName
        }
    }

    /**
     * ก๊อปปี้ไฟล์ .xlsx ต้นฉบับจาก templateFileUri -> แทรกเฉพาะเซลล์ที่บันทึก -> คืน FileProvider Uri สำหรับแชร์เข้า LINE
     */
    suspend fun exportPatchedExcel(
        session: SurveySessionModel,
        records: List<SurveyRecordModel>,
        events: List<SurveyEventLogModel>
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val uriString = session.templateFileUri
                ?: error("กรุณาเลือกไฟล์รายงาน (.xlsx) ต้นฉบับก่อนส่งออก")
            val templateUri = uriString.toUri()

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            cleanupOldTempExports(exportDir)

            val baseName = (session.templateFileName ?: session.siteName)
                .removeSuffix(".xlsx")
                .replace(Regex("[^a-zA-Z0-9ก-๙ _-]"), "_")
            val timeTag = SimpleDateFormat("ddMM_HHmm", Locale.US).format(Date())
            val outFile = File(exportDir, "${baseName}_$timeTag.xlsx")

            val inputStream = context.contentResolver.openInputStream(templateUri)
                ?: error("ไม่สามารถเปิดไฟล์ต้นฉบับได้ กรุณาเลือกไฟล์ใหม่อีกครั้ง")

            inputStream.use { rawIn ->
                writePatchedWorkbook(
                    rawInputStream = rawIn,
                    outFile = outFile,
                    session = session,
                    records = records,
                    events = events
                )
            }

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        }
    }

    /**
     * บันทึกไฟล์ .xlsx ฉบับสมบูรณ์เข้าคลังถาวรในเครื่อง (filesDir/survey_archive) ตอนจบงาน
     * หาก user กดข้ามไม่ได้แนบไฟล์ต้นฉบับมา จะสร้างจาก assets/survey_template.xlsx ให้อัตโนมัติ
     */
    suspend fun saveSessionToArchive(
        session: SurveySessionModel,
        records: List<SurveyRecordModel>,
        events: List<SurveyEventLogModel>,
        assetFileName: String = "survey_template.xlsx"
    ): Result<SurveyArchiveModel> = withContext(Dispatchers.IO) {
        runCatching {
            val archiveDir = File(context.filesDir, "survey_archive").apply { mkdirs() }
            val baseName = (session.templateFileName ?: session.siteName)
                .removeSuffix(".xlsx")
                .ifBlank { session.siteCode }
                .ifBlank { "รายงานหน้างาน" }
                .replace(Regex("[^a-zA-Z0-9ก-๙ _-]"), "_")
            val now = System.currentTimeMillis()
            val timeTag = SimpleDateFormat("ddMM_HHmmss", Locale.US).format(Date(now))
            val fileName = "${baseName}_$timeTag.xlsx"
            val outFile = File(archiveDir, fileName)

            val templateStream = session.templateFileUri?.let { uriStr ->
                runCatching { context.contentResolver.openInputStream(uriStr.toUri()) }.getOrNull()
            }

            val extraHeaderPatches = if (templateStream == null) {
                buildList {
                    session.siteCode.trim().takeIf { it.isNotEmpty() }?.let {
                        add(CellPatch("E1", it, isNumber = false))
                    }
                    session.siteName.trim().takeIf { it.isNotEmpty() }?.let {
                        add(CellPatch("K1", "site $it", isNumber = false))
                    }
                }
            } else {
                emptyList()
            }

            (templateStream ?: context.assets.open(assetFileName)).use { rawIn ->
                writePatchedWorkbook(
                    rawInputStream = rawIn,
                    outFile = outFile,
                    session = session,
                    records = records,
                    events = events,
                    extraHeaderPatches = extraHeaderPatches
                )
            }

            SurveyArchiveModel(
                fileName = fileName,
                filePath = outFile.absolutePath,
                siteCode = session.siteCode,
                siteName = session.siteName,
                workerName = session.workerName,
                dayNumber = session.dayNumber,
                startEpoch = session.startEpoch,
                endEpoch = session.endEpoch,
                fileSizeBytes = outFile.length(),
                createdAtEpoch = now
            )
        }
    }

    /** คืน FileProvider Uri สำหรับเปิดดูหรือแชร์ไฟล์จากคลัง */
    fun getShareableArchiveUri(filePath: String): Uri? {
        val srcFile = File(filePath)
        if (!srcFile.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", srcFile)
        }.getOrElse {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            cleanupOldTempExports(exportDir)
            val tempFile = File(exportDir, srcFile.name)
            srcFile.copyTo(tempFile, overwrite = true)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        }
    }

    fun deleteArchiveFiles(paths: List<String>) {
        paths.forEach { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) f.delete()
            }
        }
    }

    fun clearAllArchiveFiles() {
        runCatching {
            val archiveDir = File(context.filesDir, "survey_archive")
            if (archiveDir.exists()) {
                archiveDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun cleanupOldTempExports(exportDir: File) {
        val cutoff = System.currentTimeMillis() - (24 * 3_600_000L)
        runCatching {
            exportDir.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }

    private fun writePatchedWorkbook(
        rawInputStream: java.io.InputStream,
        outFile: File,
        session: SurveySessionModel,
        records: List<SurveyRecordModel>,
        events: List<SurveyEventLogModel>,
        extraHeaderPatches: List<CellPatch> = emptyList()
    ) {
        val patches = extraHeaderPatches + SurveyCellMapper.buildCellPatches(records, events)

        val firstRecord = records.firstOrNull()
        val checkInShift = firstRecord?.shiftType ?: SurveyCellMapper.decodeSlot(0).second
        val checkInDay = firstRecord?.dayNumber ?: session.dayNumber
        val orderedCheckInCells =
            SurveyCellMapper.getOrderedCheckInCellsForDay(checkInDay, checkInShift)
        val detailFallbackCell = SurveyCellMapper.getShiftDetailCell(checkInDay, checkInShift)
        val stampText = SurveyCellMapper.buildCheckInStamp(
            session.workerName, session.deviceCode, session.startEpoch, session.endEpoch
        )

        val zipEntries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(rawInputStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                zipEntries[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = zipEntries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(it) }
            .orEmpty()

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            zipEntries.forEach { (entryName, entryBytes) ->
                val finalBytes = if (entryName == "xl/worksheets/sheet1.xml") {
                    patchSheetXml(
                        xmlBytes = entryBytes,
                        patches = patches,
                        sharedStrings = sharedStrings,
                        orderedCheckInCells = orderedCheckInCells,
                        detailFallbackCell = detailFallbackCell,
                        workerName = session.workerName,
                        stampText = stampText
                    )
                } else {
                    entryBytes
                }

                zos.putNextEntry(ZipEntry(entryName))
                zos.write(finalBytes)
                zos.closeEntry()
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // XML Patching & Helper Functions
    // ──────────────────────────────────────────────────────────────────────────

    private fun patchSheetXml(
        xmlBytes: ByteArray,
        patches: List<CellPatch>,
        sharedStrings: List<String> = emptyList(),
        orderedCheckInCells: List<String> = emptyList(),
        detailFallbackCell: String = "",
        workerName: String = "",
        stampText: String = ""
    ): ByteArray {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val sheetData = doc.getElementsByTagNameNS("*", "sheetData").item(0) as? Element
            ?: return xmlBytes

        val ns = sheetData.namespaceURI

        // 1. ลงชื่อตอกบัตรตามลำดับ: ซ้ำชื่อเดิม(ทับเลย) -> ว่างในผลัดนี้ -> ว่างในผลัดอื่น -> ช่องรายละเอียดท้ายผลัด
        if (stampText.isNotBlank() && orderedCheckInCells.isNotEmpty()) {
            val existingMap = orderedCheckInCells.associateWith { ref ->
                readCellText(sheetData, ref, sharedStrings)
            }
            val duplicateCell = orderedCheckInCells.firstOrNull { ref ->
                containsWorkerName(existingMap[ref].orEmpty(), workerName)
            }
            val emptyCell = orderedCheckInCells.firstOrNull { ref ->
                existingMap[ref].isNullOrBlank()
            }

            when {
                duplicateCell != null -> {
                    upsertCell(doc, sheetData, ns, duplicateCell, stampText, isNumber = false)
                }

                emptyCell != null -> {
                    upsertCell(doc, sheetData, ns, emptyCell, stampText, isNumber = false)
                }

                detailFallbackCell.isNotBlank() -> {
                    val existingDetail = readCellText(sheetData, detailFallbackCell, sharedStrings)
                    val mergedDetail = if (existingDetail.isBlank()) {
                        stampText
                    } else {
                        val parts = existingDetail.split(" | ")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .toMutableList()
                        val dupIdx = parts.indexOfFirst { containsWorkerName(it, workerName) }
                        if (dupIdx >= 0) {
                            parts[dupIdx] = stampText
                        } else {
                            parts.add(stampText)
                        }
                        parts.joinToString(" | ")
                    }
                    upsertCell(
                        doc,
                        sheetData,
                        ns,
                        detailFallbackCell,
                        mergedDetail,
                        isNumber = false
                    )
                }
            }
        }

        // 2. เขียนทับเฉพาะเซลล์ข้อมูล (หัวตาราง / คน / รถ / หมายเหตุ / เหตุการณ์แถว 48-53)
        patches.forEach { patch ->
            upsertCell(doc, sheetData, ns, patch.cell, patch.value.toString(), patch.isNumber)
        }

        // 3. ลบค่าแคช <v> ออกจากเซลล์ที่มีสูตร <f> เพื่อให้ Excel คำนวณผลรวม/ผลต่างใหม่ทันทีที่เปิด
        val allCells = sheetData.getElementsByTagNameNS("*", "c")
        for (i in 0 until allCells.length) {
            val cellEl = allCells.item(i) as? Element ?: continue
            val hasFormula = cellEl.getElementsByTagNameNS("*", "f").length > 0
            if (hasFormula) {
                removeChildByLocalName(cellEl, "v")
            }
        }

        val out = ByteArrayOutputStream()
        TransformerFactory.newInstance().newTransformer().transform(
            DOMSource(doc),
            StreamResult(out)
        )
        return out.toByteArray()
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

    private fun readCellText(
        sheetData: Element,
        cellRef: String,
        sharedStrings: List<String>
    ): String {
        val rowNum = extractRowNumber(cellRef)
        val rowEl = findRowElement(sheetData, rowNum) ?: return ""
        val cellEl = findCellElement(rowEl, cellRef) ?: return ""
        return when (cellEl.getAttribute("t")) {
            "s" -> {
                val idx = cellEl.getElementsByTagNameNS("*", "v").item(0)?.textContent?.trim()
                    ?.toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
            }

            "inlineStr" -> {
                val tNodes = cellEl.getElementsByTagNameNS("*", "t")
                buildString {
                    for (i in 0 until tNodes.length) append(tNodes.item(i).textContent.orEmpty())
                }
            }

            else -> cellEl.getElementsByTagNameNS("*", "v").item(0)?.textContent.orEmpty()
        }.trim()
    }

    private fun containsWorkerName(cellText: String, workerName: String): Boolean {
        val cleanName = workerName.trim().replace(Regex("\\s+"), " ")
        if (cleanName.isEmpty() || cellText.isBlank()) return false
        val cleanCell = cellText.trim().replace(Regex("\\s+"), " ")
        return cleanCell.contains(cleanName, ignoreCase = true)
    }

    private fun upsertCell(
        doc: Document,
        sheetData: Element,
        ns: String?,
        cellRef: String,
        valueStr: String,
        isNumber: Boolean
    ) {
        val rowNum = extractRowNumber(cellRef)
        val rowEl =
            findRowElement(sheetData, rowNum) ?: createRowElement(doc, sheetData, ns, rowNum)
        val cellEl = findCellElement(rowEl, cellRef) ?: createCellElement(doc, rowEl, ns, cellRef)

        removeChildByLocalName(cellEl, "v")
        removeChildByLocalName(cellEl, "is")
        removeChildByLocalName(cellEl, "f")

        if (isNumber) {
            cellEl.removeAttribute("t")
            val vEl = doc.createElementNS(ns, "v").apply { textContent = valueStr }
            cellEl.appendChild(vEl)
        } else {
            cellEl.setAttribute("t", "inlineStr")
            val isEl = doc.createElementNS(ns, "is")
            val tEl = doc.createElementNS(ns, "t").apply { textContent = valueStr }
            isEl.appendChild(tEl)
            cellEl.appendChild(isEl)
        }
    }

    private fun findRowElement(sheetData: Element, rowNum: Int): Element? {
        val rows = sheetData.getElementsByTagNameNS("*", "row")
        for (i in 0 until rows.length) {
            val el = rows.item(i) as? Element ?: continue
            if (el.getAttribute("r") == rowNum.toString()) return el
        }
        return null
    }

    private fun createRowElement(
        doc: Document,
        sheetData: Element,
        ns: String?,
        rowNum: Int
    ): Element {
        val newRow = doc.createElementNS(ns, "row").apply { setAttribute("r", rowNum.toString()) }
        val rows = sheetData.getElementsByTagNameNS("*", "row")
        for (i in 0 until rows.length) {
            val existing = rows.item(i) as? Element ?: continue
            val existingNum = existing.getAttribute("r").toIntOrNull() ?: continue
            if (existingNum > rowNum) {
                sheetData.insertBefore(newRow, existing)
                return newRow
            }
        }
        sheetData.appendChild(newRow)
        return newRow
    }

    private fun findCellElement(rowEl: Element, cellRef: String): Element? {
        val cells = rowEl.getElementsByTagNameNS("*", "c")
        for (i in 0 until cells.length) {
            val el = cells.item(i) as? Element ?: continue
            if (el.getAttribute("r").equals(cellRef, ignoreCase = true)) return el
        }
        return null
    }

    private fun createCellElement(
        doc: Document,
        rowEl: Element,
        ns: String?,
        cellRef: String
    ): Element {
        val newCell = doc.createElementNS(ns, "c").apply { setAttribute("r", cellRef) }
        val targetCol = colToIndex(extractColLetters(cellRef))
        val cells = rowEl.getElementsByTagNameNS("*", "c")
        for (i in 0 until cells.length) {
            val existing = cells.item(i) as? Element ?: continue
            val existingCol = colToIndex(extractColLetters(existing.getAttribute("r")))
            if (existingCol > targetCol) {
                rowEl.insertBefore(newCell, existing)
                return newCell
            }
        }
        rowEl.appendChild(newCell)
        return newCell
    }

    private fun removeChildByLocalName(parent: Element, localName: String) {
        val list = parent.getElementsByTagNameNS("*", localName)
        for (i in list.length - 1 downTo 0) {
            val node = list.item(i)
            node.parentNode?.removeChild(node)
        }
    }

    private fun extractRowNumber(cellRef: String): Int =
        cellRef.filter { it.isDigit() }.toInt()

    private fun extractColLetters(cellRef: String): String =
        cellRef.filter { it.isLetter() }.uppercase(Locale.US)

    private fun colToIndex(col: String): Int {
        var result = 0
        for (ch in col) {
            result = result * 26 + (ch - 'A' + 1)
        }
        return result
    }
}