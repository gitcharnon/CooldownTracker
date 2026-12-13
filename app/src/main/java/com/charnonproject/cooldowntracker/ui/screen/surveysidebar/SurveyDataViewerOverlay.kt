/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveysidebar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftTableModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.model.SurveyTableRowModel
import com.charnonproject.cooldowntracker.domain.usecase.CalculateSurveyTableUseCase
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DeltaRed = Color(0xFFF87171)
private val GridLine = Color(0xFF334155)
private val HeaderBg = Color(0xFF0F172A)
private val TotalRowBg = Color(0xFF1E293B)

@Composable
fun SurveyDataViewerOverlay(
    initialDay: Int,
    initialShift: SurveyShiftType,
    records: List<SurveyRecordModel>,
    events: List<SurveyEventLogModel>,
    calculateTableUseCase: CalculateSurveyTableUseCase,
    onSaveHourlyGrid: (
        recordId: Long,
        p1: Int?, p2: Int?, p3: Int?,
        v1: Int?, v2: Int?, v3: Int?,
        remark: String?
    ) -> Unit,
    onUpdateEventLog: (eventId: Long, startEpoch: Long, endEpoch: Long?, note: String?) -> Unit,
    onDeleteEventLog: (eventId: Long) -> Unit,
    onClose: () -> Unit
) {
    var selectedDay by remember(initialDay) { mutableIntStateOf(initialDay.coerceIn(1, 2)) }
    var selectedShift by remember(initialShift) { mutableStateOf(initialShift) }
    var shiftMenuExpanded by remember { mutableStateOf(false) }

    var editingRecord by remember { mutableStateOf<SurveyRecordModel?>(null) }
    var editingEvent by remember { mutableStateOf<SurveyEventLogModel?>(null) }

    val tableData = remember(selectedDay, selectedShift, records) {
        calculateTableUseCase(
            dayNumber = selectedDay,
            shiftType = selectedShift,
            records = records
        )
    }

    val dayEvents = remember(selectedDay, events) {
        events.filter { it.dayNumber == selectedDay }.sortedBy { it.startEpoch }
    }

    val activePending = remember(records) {
        records.firstOrNull { !it.isRecorded && it.id > 0L && !it.isExtraHalfHour }
    }
    val highlightedHour = if (
        activePending != null &&
        activePending.dayNumber == selectedDay &&
        activePending.shiftType == selectedShift
    ) {
        activePending.hourIndex
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CyberColors.HudBg,
        border = BorderStroke(1.5.dp, CyberColors.Teal.copy(alpha = 0.75f)),
        tonalElevation = 12.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. แถบหัว: กดป้ายวันเพื่อสลับ 1↔2 + Dropdown ผลัด + ปุ่มปิดกะทัดรัด
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = { selectedDay = if (selectedDay == 1) 2 else 1 },
                    shape = RoundedCornerShape(8.dp),
                    color = CyberColors.HudSurface,
                    border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "‹",
                            color = if (selectedDay > 1) CyberColors.Neon else Color(0xFF475569),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "วันที่ $selectedDay",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "›",
                            color = if (selectedDay < 2) CyberColors.Neon else Color(0xFF475569),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { shiftMenuExpanded = true },
                        shape = RoundedCornerShape(8.dp),
                        color = CyberColors.HudSurface,
                        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = selectedShift.displayName,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "▼",
                                color = CyberColors.Neon,
                                fontSize = 10.sp
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = shiftMenuExpanded,
                        onDismissRequest = { shiftMenuExpanded = false }
                    ) {
                        SurveyShiftType.entries.forEach { shift ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = shift.displayName,
                                        fontWeight = if (shift == selectedShift) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    selectedShift = shift
                                    shiftMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Surface(
                    onClick = onClose,
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF991B1B).copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.65f)),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ปิด",
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = GridLine)

            when {
                editingRecord != null -> {
                    val rec = editingRecord!!
                    ViewerEditRecordForm(
                        record = rec,
                        onCancel = { editingRecord = null },
                        onSave = { p1, p2, p3, v1, v2, v3, remark ->
                            onSaveHourlyGrid(rec.id, p1, p2, p3, v1, v2, v3, remark)
                            editingRecord = null
                        }
                    )
                }

                editingEvent != null -> {
                    val ev = editingEvent!!
                    ViewerEditEventForm(
                        event = ev,
                        onCancel = { editingEvent = null },
                        onDelete = {
                            onDeleteEventLog(ev.id)
                            editingEvent = null
                        },
                        onSave = { startEpoch, endEpoch, note ->
                            onUpdateEventLog(ev.id, startEpoch, endEpoch, note)
                            editingEvent = null
                        }
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SurveyStickyTenColumnTable(
                            table = tableData,
                            highlightedHour = highlightedHour,
                            onRowClick = { row ->
                                val id = row.recordId ?: return@SurveyStickyTenColumnTable
                                if (id > 0L) {
                                    records.firstOrNull { it.id == id }?.let { editingRecord = it }
                                }
                            }
                        )

                        Text(
                            text = "← ปัดซ้าย-ขวาเพื่อดูทุกช่อง · แตะแถวชั่วโมงเพื่อแก้ไขยอด →",
                            color = CyberColors.HudMutedText,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider(color = GridLine)

                        SurveyDayEventsSection(
                            dayNumber = selectedDay,
                            events = dayEvents,
                            onEditClick = { editingEvent = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SurveyStickyTenColumnTable(
    table: SurveyShiftTableModel,
    highlightedHour: Int?,
    onRowClick: (SurveyTableRowModel) -> Unit
) {
    val hScroll = rememberScrollState()
    val stickyW = 46.dp
    val colW = 62.dp
    val deltaW = 66.dp
    val noteW = 110.dp
    val headerRowH = 26.dp
    val dataRowH = 30.dp

    val shiftShortLabel = when (table.shiftType) {
        SurveyShiftType.MORNING -> "เช้า"
        SurveyShiftType.AFTERNOON -> "บ่าย"
        SurveyShiftType.NIGHT -> "ดึก"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GridLine, RoundedCornerShape(6.dp))
    ) {
        // คอลัมน์ซ้ายที่ตรึงไว้ (ชม.)
        Column(modifier = Modifier.width(stickyW)) {
            TableCell(
                text = shiftShortLabel,
                width = stickyW,
                height = headerRowH,
                bg = HeaderBg,
                color = CyberColors.Neon,
                weight = FontWeight.Bold
            )
            TableCell(
                text = "ชม.",
                width = stickyW,
                height = headerRowH,
                bg = HeaderBg,
                color = Color.White,
                weight = FontWeight.Bold
            )
            table.rows.forEach { row ->
                val isCurrent = row.hourIndex == highlightedHour
                TableCell(
                    modifier = Modifier.clickable(
                        enabled = (row.recordId ?: -1L) > 0L
                    ) { onRowClick(row) },
                    text = if (isCurrent) "▶${row.hourIndex}" else row.hourIndex.toString(),
                    width = stickyW,
                    height = dataRowH,
                    bg = if (isCurrent) CyberColors.TealDark else HeaderBg,
                    color = if (isCurrent) CyberColors.Neon else Color.White,
                    weight = FontWeight.Bold
                )
            }
            TableCell(
                text = "รวม",
                width = stickyW,
                height = dataRowH,
                bg = TotalRowBg,
                color = CyberColors.Amber,
                weight = FontWeight.ExtraBold
            )
        }

        // คอลัมน์ขวา 9 ช่อง เลื่อนแนวนอนได้
        Column(modifier = Modifier.horizontalScroll(hScroll)) {
            Row {
                TableCell(
                    text = "คนผ่าน",
                    width = colW * 3,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color.White,
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "ผลต่าง",
                    width = deltaW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = DeltaRed,
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "รถผ่าน",
                    width = colW * 3,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color.White,
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "ผลต่าง",
                    width = deltaW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = DeltaRed,
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "หมายเหตุ",
                    width = noteW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color.White,
                    weight = FontWeight.Bold
                )
            }
            Row {
                TableCell(
                    text = "12ชม.",
                    width = colW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "8ชม.",
                    width = colW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "หน.ทีม",
                    width = colW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "รายชม.",
                    width = deltaW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = DeltaRed,
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "12ชม.",
                    width = colW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "8ชม.",
                    width = colW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "หน.ทีม",
                    width = colW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "รายชม.",
                    width = deltaW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = DeltaRed,
                    weight = FontWeight.Bold
                )
                TableCell(
                    text = "",
                    width = noteW,
                    height = headerRowH,
                    bg = HeaderBg,
                    color = Color(0xFFCBD5E1),
                    weight = FontWeight.Normal
                )
            }

            table.rows.forEachIndexed { idx, row ->
                val isCurrent = row.hourIndex == highlightedHour
                val rowBg = when {
                    isCurrent -> CyberColors.Teal.copy(alpha = 0.24f)
                    idx % 2 == 0 -> Color(0xFF0B1120)
                    else -> Color(0xFF111827)
                }
                val clickableMod =
                    Modifier.clickable(enabled = (row.recordId ?: -1L) > 0L) { onRowClick(row) }
                Row(modifier = clickableMod) {
                    TableCell(
                        text = row.peopleCol1?.toString().orEmpty(),
                        width = colW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color.White,
                        weight = FontWeight.SemiBold,
                        isMono = true
                    )
                    TableCell(
                        text = row.peopleCol2?.toString().orEmpty(),
                        width = colW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color.White,
                        weight = FontWeight.SemiBold,
                        isMono = true
                    )
                    TableCell(
                        text = row.peopleCol3?.toString().orEmpty(),
                        width = colW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color.White,
                        weight = FontWeight.SemiBold,
                        isMono = true
                    )
                    TableCell(
                        text = row.peopleHourlyDelta.toString(),
                        width = deltaW,
                        height = dataRowH,
                        bg = rowBg,
                        color = DeltaRed,
                        weight = FontWeight.Bold,
                        isMono = true
                    )

                    TableCell(
                        text = row.vehicleCol1?.toString().orEmpty(),
                        width = colW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color.White,
                        weight = FontWeight.SemiBold,
                        isMono = true
                    )
                    TableCell(
                        text = row.vehicleCol2?.toString().orEmpty(),
                        width = colW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color.White,
                        weight = FontWeight.SemiBold,
                        isMono = true
                    )
                    TableCell(
                        text = row.vehicleCol3?.toString().orEmpty(),
                        width = colW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color.White,
                        weight = FontWeight.SemiBold,
                        isMono = true
                    )
                    TableCell(
                        text = row.vehicleHourlyDelta.toString(),
                        width = deltaW,
                        height = dataRowH,
                        bg = rowBg,
                        color = DeltaRed,
                        weight = FontWeight.Bold,
                        isMono = true
                    )

                    TableCell(
                        text = row.remark,
                        width = noteW,
                        height = dataRowH,
                        bg = rowBg,
                        color = Color(0xFFE2E8F0),
                        weight = FontWeight.Normal
                    )
                }
            }

            val t = table.totals
            Row {
                TableCell(
                    text = t.peopleCol1.toString(),
                    width = colW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = if (t.peopleCol1 == 0) DeltaRed else Color.White,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )
                TableCell(
                    text = t.peopleCol2.toString(),
                    width = colW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = if (t.peopleCol2 == 0) DeltaRed else Color.White,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )
                TableCell(
                    text = t.peopleCol3.toString(),
                    width = colW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = if (t.peopleCol3 == 0) DeltaRed else Color.White,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )
                TableCell(
                    text = t.peopleAll.toString(),
                    width = deltaW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = DeltaRed,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )

                TableCell(
                    text = t.vehicleCol1.toString(),
                    width = colW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = if (t.vehicleCol1 == 0) DeltaRed else Color.White,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )
                TableCell(
                    text = t.vehicleCol2.toString(),
                    width = colW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = if (t.vehicleCol2 == 0) DeltaRed else Color.White,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )
                TableCell(
                    text = t.vehicleCol3.toString(),
                    width = colW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = if (t.vehicleCol3 == 0) DeltaRed else Color.White,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )
                TableCell(
                    text = t.vehicleAll.toString(),
                    width = deltaW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = DeltaRed,
                    weight = FontWeight.ExtraBold,
                    isMono = true
                )

                TableCell(
                    text = "",
                    width = noteW,
                    height = dataRowH,
                    bg = TotalRowBg,
                    color = Color.White,
                    weight = FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun TableCell(
    modifier: Modifier = Modifier,
    text: String,
    width: Dp,
    height: Dp,
    bg: Color,
    color: Color,
    weight: FontWeight,
    isMono: Boolean = false
) {
    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .background(bg)
            .border(0.5.dp, GridLine)
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = weight,
            fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SurveyDayEventsSection(
    dayNumber: Int,
    events: List<SurveyEventLogModel>,
    onEditClick: (SurveyEventLogModel) -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "เหตุการณ์ของวันที่ $dayNumber (${events.size} รายการ)",
            color = CyberColors.Amber,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )

        if (events.isEmpty()) {
            Text(
                text = "ยังไม่มีเหตุการณ์บันทึกไว้ในวันที่ $dayNumber",
                color = CyberColors.HudMutedText,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            events.forEach { ev ->
                val startStr = timeFmt.format(Date(ev.startEpoch))
                val rangeStr = when {
                    ev.endEpoch != null -> "$startStr–${timeFmt.format(Date(ev.endEpoch))}"
                    ev.eventType.isToggle -> "$startStr–กำลังเกิด..."
                    else -> startStr
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CyberColors.HudSurface,
                    border = BorderStroke(1.dp, GridLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${ev.eventType.emoji} ${ev.eventType.label} ($rangeStr)",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (!ev.note.isNullOrBlank()) {
                                Text(
                                    text = ev.note,
                                    color = Color(0xFFCBD5E1),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = { onEditClick(ev) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "แก้ไข",
                                tint = CyberColors.Neon,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "แก้ไข",
                                color = CyberColors.Neon,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerEditRecordForm(
    record: SurveyRecordModel,
    onCancel: () -> Unit,
    onSave: (Int?, Int?, Int?, Int?, Int?, Int?, String?) -> Unit
) {
    var p1 by remember(record.id) { mutableStateOf(record.peopleCol1?.toString().orEmpty()) }
    var p2 by remember(record.id) { mutableStateOf(record.peopleCol2?.toString().orEmpty()) }
    var p3 by remember(record.id) { mutableStateOf(record.peopleCol3?.toString().orEmpty()) }
    var v1 by remember(record.id) { mutableStateOf(record.vehicleCol1?.toString().orEmpty()) }
    var v2 by remember(record.id) { mutableStateOf(record.vehicleCol2?.toString().orEmpty()) }
    var v3 by remember(record.id) { mutableStateOf(record.vehicleCol3?.toString().orEmpty()) }
    var remark by remember(record.id) { mutableStateOf(record.remark.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "แก้ไขยอด: วันที่ ${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}",
            color = CyberColors.Neon,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        Text(
            "คนผ่าน (12ชม. / 8ชม. / หน.ทีม)",
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.labelSmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ViewerNumField(p1, { p1 = it }, "12ชม.", Modifier.weight(1f))
            ViewerNumField(p2, { p2 = it }, "8ชม.", Modifier.weight(1f))
            ViewerNumField(p3, { p3 = it }, "หน.ทีม", Modifier.weight(1f))
        }

        Text(
            "รถผ่าน (12ชม. / 8ชม. / หน.ทีม)",
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.labelSmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ViewerNumField(v1, { v1 = it }, "12ชม.", Modifier.weight(1f))
            ViewerNumField(v2, { v2 = it }, "8ชม.", Modifier.weight(1f))
            ViewerNumField(v3, { v3 = it }, "หน.ทีม", Modifier.weight(1f))
        }

        OutlinedTextField(
            value = remark,
            onValueChange = { remark = it },
            label = { Text("หมายเหตุ", fontSize = 11.sp) },
            singleLine = true,
            colors = viewerFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("ยกเลิก", color = CyberColors.HudMutedText)
            }
            Button(
                onClick = {
                    onSave(
                        p1.toIntOrNull(), p2.toIntOrNull(), p3.toIntOrNull(),
                        v1.toIntOrNull(), v2.toIntOrNull(), v3.toIntOrNull(),
                        remark.ifBlank { null }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                modifier = Modifier.weight(1f)
            ) {
                Text("บันทึก", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ViewerEditEventForm(
    event: SurveyEventLogModel,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onSave: (startEpoch: Long, endEpoch: Long?, note: String?) -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    var startText by remember(event.id) { mutableStateOf(timeFmt.format(Date(event.startEpoch))) }
    var endText by remember(event.id) {
        mutableStateOf(event.endEpoch?.let { timeFmt.format(Date(it)) }.orEmpty())
    }
    var note by remember(event.id) { mutableStateOf(event.note.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "แก้ไขเหตุการณ์: ${event.eventType.emoji} ${event.eventType.label}",
                color = CyberColors.Amber,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "ลบ", tint = DeltaRed)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = startText,
                onValueChange = { startText = it.take(5) },
                label = { Text("เวลาเริ่ม (HH:mm)", fontSize = 11.sp) },
                singleLine = true,
                colors = viewerFieldColors(),
                modifier = Modifier.weight(1f)
            )
            if (event.eventType.isToggle) {
                OutlinedTextField(
                    value = endText,
                    onValueChange = { endText = it.take(5) },
                    label = { Text("เวลาจบ (HH:mm)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = viewerFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("รายละเอียด / หมายเหตุ", fontSize = 11.sp) },
            colors = viewerFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("ยกเลิก", color = CyberColors.HudMutedText)
            }
            Button(
                onClick = {
                    val newStart =
                        parseTimeOnSameDay(event.startEpoch, startText) ?: event.startEpoch
                    val newEnd = if (endText.isBlank()) null else parseTimeOnSameDay(
                        event.endEpoch ?: event.startEpoch, endText
                    )
                    onSave(newStart, newEnd, note.ifBlank { null })
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                modifier = Modifier.weight(1f)
            ) {
                Text("บันทึก", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ViewerNumField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(6)) },
        label = { Text(label, fontSize = 10.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = viewerFieldColors(),
        modifier = modifier
    )
}

@Composable
private fun viewerFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CyberColors.Neon,
    unfocusedBorderColor = GridLine,
    focusedLabelColor = CyberColors.Neon,
    unfocusedLabelColor = CyberColors.HudMutedText
)

private fun parseTimeOnSameDay(baseEpoch: Long, hhmm: String): Long? {
    val parts = hhmm.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return Calendar.getInstance().apply {
        timeInMillis = baseEpoch
        set(Calendar.HOUR_OF_DAY, h)
        set(Calendar.MINUTE, m)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}