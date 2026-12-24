/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveysidebar

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.charnonproject.cooldowntracker.core.service.ScreenCaptureBus
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.ui.screen.dashboard.formatDuration
import com.charnonproject.cooldowntracker.ui.screen.ocr.ScreenCaptureActivity
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds

@Composable
fun SurveySidebarContent(
    alertTrigger: Long = 0L,
    onConsumeAlertTrigger: () -> Unit = {},
    session: SurveySessionModel?,
    records: List<SurveyRecordModel>,
    events: List<SurveyEventLogModel>,
    sidebarSide: SidebarSide,
    collapsedAlpha: Float,
    onDragY: (Float) -> Unit,
    onToggleInputMode: (Boolean) -> Unit,
    onSaveHourlyGrid: (
        recordId: Long,
        p1: Int?, p2: Int?, p3: Int?,
        v1: Int?, v2: Int?, v3: Int?,
        remark: String?
    ) -> Unit,
    onToggleRealtimeEvent: (SurveyEventType) -> Unit,
    onAddSpecialEvent: (String) -> Unit,
    onOpenApp: () -> Unit,
    isExporting: Boolean = false,
    onOpenDataViewer: () -> Unit,
    onOpenExcelFile: () -> Unit,
    onExportAndShareForEnd: () -> Unit,
    onConfirmEndSession: () -> Unit,
    onAppendOvertime: (isHalfHour: Boolean) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    var isQuickLogMode by remember { mutableStateOf(false) }
    var isSpecialNoteMode by remember { mutableStateOf(false) }
    var isConfirmEndMode by remember { mutableStateOf(false) }

    LaunchedEffect(alertTrigger) {
        if (alertTrigger > 0L) {
            isExpanded = true
            isSpecialNoteMode = false
            isQuickLogMode = true
            onConsumeAlertTrigger()
        }
    }

    LaunchedEffect(isExpanded, isQuickLogMode, isSpecialNoteMode) {
        onToggleInputMode(isExpanded && (isQuickLogMode || isSpecialNoteMode))
    }

    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1.seconds)
        }
    }

    val nextPending = remember(records) { records.firstOrNull { !it.isRecorded } }
    val ongoingByType = remember(events) {
        events.filter { it.isOngoing }.associateBy { it.eventType }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    val panelShape = if (sidebarSide == SidebarSide.LEFT) {
        RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    }

    // 1. แถบตอนย่อเก็บติดขอบจอ
    if (!isExpanded) {
        val remaining = nextPending?.let { max(0L, it.scheduledEpoch - nowMillis) }
        val isDue = remaining == 0L
        val hasOngoingEvent = ongoingByType.isNotEmpty()
        val handleColor = when {
            isConfirmEndMode -> CyberColors.Amber
            isDue -> CyberColors.Amber
            hasOngoingEvent -> Color(0xFFB45309)
            session != null -> CyberColors.TealDark
            else -> CyberColors.HudSurface
        }
        val timerText = when {
            session == null -> "📊"
            isConfirmEndMode -> "🏁 จบงาน?"
            isDue -> "🔔 ลงยอด"
            remaining != null -> {
                if (remaining < 60_000L) {
                    val secs = ((remaining + 999L) / 1000L).coerceIn(1L, 59L)
                    "📊 ${secs}วิ"
                } else {
                    val mins = (remaining / 60_000L).coerceAtMost(99)
                    "📊 ${mins}น."
                }
            }

            else -> "✓ ครบ"
        }

        Box(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDragY(dragAmount.y)
                    }
                }
                .clip(panelShape)
                .background(handleColor.copy(alpha = collapsedAlpha))
                .clickable { isExpanded = true }
                .padding(
                    horizontal = 10.dp,
                    vertical = if (hasOngoingEvent) 12.dp else 18.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = timerText,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                if (hasOngoingEvent) {
                    val ongoingCount = ongoingByType.size
                    val latestEmoji = ongoingByType.keys.first().emoji
                    Text(
                        text = if (ongoingCount == 1) latestEmoji else "$ongoingCount $latestEmoji",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        return
    }

    // 2. หน้าต่าง HUD ตอนกางออก
    Surface(
        shape = panelShape,
        color = CyberColors.HudBg,
        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.55f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .width(304.dp)
            .heightIn(max = 560.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // ปุ่มเปิดแอปหลัก (สไตล์โปร่งแสงขอบเรืองแสง)
                Surface(
                    onClick = {
                        isConfirmEndMode = false
                        isQuickLogMode = false
                        isSpecialNoteMode = false
                        isExpanded = false
                        onOpenApp()
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = CyberColors.Teal.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, CyberColors.Neon.copy(alpha = 0.65f)),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "⛶",
                            color = CyberColors.Neon,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = when {
                        isQuickLogMode -> "ลงยอดด่วน (กริด 3+3)"
                        isSpecialNoteMode -> "เหตุการณ์พิเศษ (แถว 53)"
                        session != null -> session.siteName
                        else -> "Field Survey HUD"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // ปุ่มย่อแถบ (เข้าชุดกัน)
                Surface(
                    onClick = {
                        isConfirmEndMode = false
                        isQuickLogMode = false
                        isSpecialNoteMode = false
                        isExpanded = false
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "−",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(8.dp))

            when {
                session == null -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = "ยังไม่ได้เริ่มผลัดในโหมด Field Survey",
                            color = CyberColors.HudMutedText,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                isExpanded = false
                                onOpenApp()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("เปิดแอปเพื่อตั้งค่าผลัด", color = Color.White)
                        }
                    }
                }

                isQuickLogMode && nextPending != null -> {
                    SidebarQuickGridForm(
                        record = nextPending,
                        defaultRole = session.defaultRole,
                        onCancel = { isQuickLogMode = false },
                        onSharedCollapse = {
                            isQuickLogMode = false
                            isExpanded = false
                        },
                        onSave = { p1, p2, p3, v1, v2, v3, remark ->
                            onSaveHourlyGrid(nextPending.id, p1, p2, p3, v1, v2, v3, remark)
                            isQuickLogMode = false
                        }
                    )
                }

                isSpecialNoteMode -> {
                    SidebarSpecialNoteForm(
                        onCancel = { isSpecialNoteMode = false },
                        onSave = { note ->
                            onAddSpecialEvent(note)
                            isSpecialNoteMode = false
                        }
                    )
                }

                else -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        // ก. การ์ดรอบถัดไป + ปุ่มลงยอดด่วน
                        if (nextPending != null) {
                            val remaining = max(0L, nextPending.scheduledEpoch - nowMillis)
                            val isDue = remaining == 0L
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDue) CyberColors.Amber.copy(alpha = 0.2f) else CyberColors.Teal.copy(
                                    alpha = 0.16f
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDue) CyberColors.Amber else CyberColors.Teal.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "วันที่${nextPending.dayNumber} ${nextPending.shiftType.displayName} ชม.${nextPending.hourIndex}",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "รอบ ${timeFmt.format(Date(nextPending.scheduledEpoch))}",
                                                color = CyberColors.HudMutedText,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Text(
                                            text = formatDuration(remaining),
                                            color = if (isDue) CyberColors.Amber else CyberColors.Neon,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }

                                    Button(
                                        onClick = { isQuickLogMode = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isDue) CyberColors.Amber else CyberColors.Teal
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(vertical = 6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "ลงยอดรอบนี้",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            // ลงยอดครบทุกชั่วโมงแล้ว -> แสดงแบนเนอร์เปลี่ยนผลัด (ยกเว้นผลัดดึกวันสุดท้าย) + ปุ่มจบงาน
                            val lastRecord =
                                remember(records) { records.maxByOrNull { it.slotIndex } }
                            val isFinalClosingShift = lastRecord != null &&
                                    lastRecord.dayNumber >= 2 &&
                                    lastRecord.shiftType == SurveyShiftType.NIGHT

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isFinalClosingShift) {
                                    CyberColors.Teal.copy(alpha = 0.2f)
                                } else {
                                    CyberColors.Amber.copy(alpha = 0.18f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isFinalClosingShift) CyberColors.Neon else CyberColors.Amber
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (isFinalClosingShift) {
                                            "✓ ลงยอดครบผลัดดึกวันสุดท้ายแล้ว พร้อมจบงาน"
                                        } else {
                                            "🔄 ลงยอดครบผลัดแล้ว — แจ้งเปลี่ยนผลัด / ส่งต่อไฟล์"
                                        },
                                        color = if (isFinalClosingShift) CyberColors.Neon else CyberColors.Amber,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )

                                    if (isConfirmEndMode) {
                                        Text(
                                            text = "ส่งไฟล์เรียบร้อยแล้ว จบงานและสำรองไฟล์เข้าคลังเลยไหม?",
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedButton(
                                                onClick = { isConfirmEndMode = false },
                                                contentPadding = PaddingValues(vertical = 4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    "ยกเลิก",
                                                    color = CyberColors.HudMutedText,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            Button(
                                                onClick = {
                                                    isConfirmEndMode = false
                                                    isExpanded = false
                                                    onConfirmEndSession()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(
                                                        0xFFB91C1C
                                                    )
                                                ),
                                                contentPadding = PaddingValues(vertical = 4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    "🏁 จบงานเลย",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    } else {
                                        // ปุ่ม ดูไฟล์
                                        OutlinedButton(
                                            onClick = {
                                                isExpanded = false
                                                onOpenExcelFile()
                                            },
                                            enabled = !isExporting,
                                            border = BorderStroke(
                                                1.dp,
                                                CyberColors.Neon.copy(alpha = 0.7f)
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                if (isExporting) "กำลังสร้างไฟล์..." else "📄 ดูไฟล์ Excel",
                                                color = CyberColors.Neon,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }

                                        // ปุ่ม ส่งต่อไฟล์ & จบงาน (กดรอบแรกส่งไฟล์ทันที แล้วย่อแถบรอถามจบงาน)
                                        Button(
                                            onClick = {
                                                isConfirmEndMode = true
                                                isExpanded = false
                                                onExportAndShareForEnd()
                                            },
                                            enabled = !isExporting,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(
                                                    0xFF991B1B
                                                )
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                "📤 ส่งต่อไฟล์ & จบงาน",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                                        // Label + ปุ่มต่อเวลาทำงาน
                                        Text(
                                            text = "⏱️ ต่อเวลาทำงาน (เพื่อนร่วมงานมาสาย)",
                                            color = CyberColors.HudMutedText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedButton(
                                                onClick = { onAppendOvertime(true) },
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(vertical = 4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    "+30 นาที",
                                                    color = Color.White,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onAppendOvertime(false) },
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(vertical = 4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    "+1 ชม.",
                                                    color = Color.White,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

// ปุ่ม "ดูข้อมูล" พร้อมปุ่มลูกศร ‹ หน้าไอคอน
                        Surface(
                            onClick = {
                                isQuickLogMode = false
                                isSpecialNoteMode = false
                                isConfirmEndMode = false
                                onOpenDataViewer()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = CyberColors.TealDark.copy(alpha = 0.78f),
                            border = BorderStroke(1.2.dp, CyberColors.Neon.copy(alpha = 0.8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = CyberColors.Neon.copy(alpha = 0.18f),
                                    border = BorderStroke(
                                        1.dp,
                                        CyberColors.Neon.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "‹",
                                            color = CyberColors.Neon,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                Text(text = "📊", fontSize = 18.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ดูตารางข้อมูล & เหตุการณ์",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "เช็กยอดรายชม. · ผลรวม · แก้ไข",
                                        color = CyberColors.Neon,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        // ข. ปุ่ม Toggle เหตุการณ์เรียลไทม์ (3 คอลัมน์ × 2 แถว เห็นครบไม่ต้องเลื่อน)
                        Text(
                            text = "เหตุการณ์เรียลไทม์ (แตะเปิด / แตะปิด)",
                            color = CyberColors.HudMutedText,
                            style = MaterialTheme.typography.labelSmall
                        )

                        val toggleTypes = SurveyEventType.entries.filter { it.isToggle }
                        val allItems: List<SurveyEventType?> =
                            toggleTypes + null // null = ปุ่ม ⚡ พิเศษ
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            allItems.chunked(3).forEach { rowItems ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    rowItems.forEach { type ->
                                        if (type != null) {
                                            val activeLog = ongoingByType[type]
                                            val isOn = activeLog != null
                                            Surface(
                                                onClick = { onToggleRealtimeEvent(type) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isOn) CyberColors.Amber.copy(alpha = 0.28f) else CyberColors.HudSurface,
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = if (isOn) CyberColors.Amber else Color.White.copy(
                                                        alpha = 0.14f
                                                    )
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(
                                                        horizontal = 4.dp,
                                                        vertical = 6.dp
                                                    ),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        text = "${type.emoji} ${type.label}",
                                                        color = if (isOn) CyberColors.Amber else Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (isOn) {
                                                        Text(
                                                            text = "${timeFmt.format(Date(activeLog.startEpoch))}...",
                                                            color = Color.White,
                                                            fontSize = 9.sp
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Surface(
                                                onClick = { isSpecialNoteMode = true },
                                                shape = RoundedCornerShape(8.dp),
                                                color = CyberColors.HudSurface,
                                                border = BorderStroke(
                                                    1.dp,
                                                    CyberColors.Neon.copy(alpha = 0.35f)
                                                ),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(
                                                        horizontal = 4.dp,
                                                        vertical = 6.dp
                                                    ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "⚡ พิเศษ",
                                                        color = CyberColors.Neon,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarQuickGridForm(
    record: SurveyRecordModel,
    defaultRole: SurveyRole,
    onCancel: () -> Unit,
    onSharedCollapse: () -> Unit,
    onSave: (Int?, Int?, Int?, Int?, Int?, Int?, String?) -> Unit
) {
    val context = LocalContext.current
    var p1 by remember { mutableStateOf(record.peopleCol1?.toString().orEmpty()) }
    var p2 by remember { mutableStateOf(record.peopleCol2?.toString().orEmpty()) }
    var p3 by remember { mutableStateOf(record.peopleCol3?.toString().orEmpty()) }
    var v1 by remember { mutableStateOf(record.vehicleCol1?.toString().orEmpty()) }
    var v2 by remember { mutableStateOf(record.vehicleCol2?.toString().orEmpty()) }
    var v3 by remember { mutableStateOf(record.vehicleCol3?.toString().orEmpty()) }
    var remark by remember { mutableStateOf(record.remark.orEmpty()) }
    var ocrMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ScreenCaptureBus.results.collectLatest { result ->
            result.onSuccess { res ->
                if (res.hasAnyValue) {
                    when (defaultRole.columnIndex) {
                        1 -> {
                            res.peopleCount?.let { p1 = it.toString() }
                            res.vehicleCount?.let { v1 = it.toString() }
                        }

                        2 -> {
                            res.peopleCount?.let { p2 = it.toString() }
                            res.vehicleCount?.let { v2 = it.toString() }
                        }

                        3 -> {
                            res.peopleCount?.let { p3 = it.toString() }
                            res.vehicleCount?.let { v3 = it.toString() }
                        }
                    }
                    ocrMsg =
                        "✓ อ่านได้: คน ${res.peopleCount ?: "-"} · รถ ${res.vehicleCount ?: "-"}"
                } else {
                    ocrMsg = "ไม่พบเลข 5 หลัก ลองกรอกเอง"
                }
            }.onFailure { err ->
                ocrMsg = err.message ?: "แคปจอไม่สำเร็จ"
            }
        }
    }

    val shareText = buildShareNumbersText(
        defaultCol = defaultRole.columnIndex,
        p1 = p1, p2 = p2, p3 = p3,
        v1 = v1, v2 = v2, v3 = v3
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "วันที่${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}",
            color = CyberColors.Neon,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )

        FilledTonalButton(
            onClick = {
                ocrMsg = "กำลังแคปหน้าจอ..."
                ScreenCaptureActivity.launch(context)
            },
            contentPadding = PaddingValues(vertical = 6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📸 แคปจออ่านเลข (แท็บเล็ต)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        ocrMsg?.let { msg ->
            Text(
                text = msg,
                color = if (msg.startsWith("✓")) CyberColors.Neon else CyberColors.Amber,
                style = MaterialTheme.typography.labelSmall
            )
        }

        Text(
            "คนผ่าน (ช่อง 1 / 2 / 3)",
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.labelSmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SidebarNumField(p1, { p1 = it }, "1", defaultRole.columnIndex == 1, Modifier.weight(1f))
            SidebarNumField(p2, { p2 = it }, "2", defaultRole.columnIndex == 2, Modifier.weight(1f))
            SidebarNumField(p3, { p3 = it }, "3", defaultRole.columnIndex == 3, Modifier.weight(1f))
        }

        Text(
            "รถผ่าน (ช่อง 1 / 2 / 3)",
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.labelSmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SidebarNumField(v1, { v1 = it }, "1", defaultRole.columnIndex == 1, Modifier.weight(1f))
            SidebarNumField(v2, { v2 = it }, "2", defaultRole.columnIndex == 2, Modifier.weight(1f))
            SidebarNumField(v3, { v3 = it }, "3", defaultRole.columnIndex == 3, Modifier.weight(1f))
        }

        OutlinedTextField(
            value = remark,
            onValueChange = { remark = it },
            label = { Text("หมายเหตุ", fontSize = 11.sp) },
            singleLine = true,
            colors = sidebarFieldColors(false),
            modifier = Modifier.fillMaxWidth()
        )

        val parsedP1 = p1.toIntOrNull()
        val parsedP2 = p2.toIntOrNull()
        val parsedP3 = p3.toIntOrNull()
        val parsedV1 = v1.toIntOrNull()
        val parsedV2 = v2.toIntOrNull()
        val parsedV3 = v3.toIntOrNull()
        val hasAnyNumber = listOf(parsedP1, parsedP2, parsedP3, parsedV1, parsedV2, parsedV3).any { it != null }
        val canSaveAndShare = shareText != null && hasAnyNumber

        OutlinedButton(
            onClick = {
                if (!canSaveAndShare) {
                    Toast.makeText(
                        context,
                        "กรุณากรอกหรือแคปตัวเลขอย่างน้อย 1 ช่องก่อนส่ง",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    onSave(
                        parsedP1, parsedP2, parsedP3,
                        parsedV1, parsedV2, parsedV3,
                        remark
                    )
                    shareNumbersToFriend(context, shareText)
                    onSharedCollapse()
                }
            },
            border = BorderStroke(
                1.dp,
                if (canSaveAndShare) CyberColors.Neon.copy(alpha = 0.7f) else Color(0xFF475569)
            ),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                tint = if (canSaveAndShare) CyberColors.Neon else CyberColors.HudMutedText,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (canSaveAndShare) "บันทึก & ส่งให้เพื่อน: $shareText" else "บันทึก & ส่งตัวเลขให้เพื่อน (LINE / แชท)",
                color = if (canSaveAndShare) CyberColors.Neon else CyberColors.HudMutedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("ยกเลิก", color = CyberColors.HudMutedText, fontSize = 12.sp)
            }
            Button(
                onClick = {
                    onSave(
                        p1.toIntOrNull(), p2.toIntOrNull(), p3.toIntOrNull(),
                        v1.toIntOrNull(), v2.toIntOrNull(), v3.toIntOrNull(),
                        remark
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                modifier = Modifier.weight(1f)
            ) {
                Text("บันทึก", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

private fun buildShareNumbersText(
    defaultCol: Int,
    p1: String, p2: String, p3: String,
    v1: String, v2: String, v3: String
): String? {
    val peopleCols = listOf(p1.trim(), p2.trim(), p3.trim())
    val vehicleCols = listOf(v1.trim(), v2.trim(), v3.trim())
    val idx = (defaultCol - 1).coerceIn(0, 2)

    val people = peopleCols[idx].ifBlank { peopleCols.firstOrNull { it.isNotBlank() }.orEmpty() }
    val vehicle = vehicleCols[idx].ifBlank { vehicleCols.firstOrNull { it.isNotBlank() }.orEmpty() }

    if (vehicle.isBlank() && people.isBlank()) return null

    return buildList {
        if (vehicle.isNotBlank()) add("รถ $vehicle")
        if (people.isNotBlank()) add("คน $people")
    }.joinToString(" ")
}

private fun shareNumbersToFriend(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        @Suppress("UsePropertyAccessSyntax")
        clipboard?.setPrimaryClip(ClipData.newPlainText("survey_numbers", text))
    }
    Toast.makeText(context, "คัดลอกแล้ว: $text", Toast.LENGTH_SHORT).show()

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, "ส่งตัวเลขให้เพื่อน").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(chooser)
    }.onFailure {
        Toast.makeText(context, "ไม่พบแอปสำหรับแชร์ (คัดลอกข้อความไว้แล้ว)", Toast.LENGTH_SHORT)
            .show()
    }
}

@Composable
private fun SidebarNumField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(6)) },
        label = { Text(label, fontSize = 10.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = sidebarFieldColors(highlighted),
        modifier = modifier
    )
}

@Composable
private fun SidebarSpecialNoteForm(
    onCancel: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("รายละเอียดเหตุการณ์พิเศษ", fontSize = 11.sp) },
            colors = sidebarFieldColors(true),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("ยกเลิก", color = CyberColors.HudMutedText)
            }
            Button(
                onClick = { if (note.isNotBlank()) onSave(note) },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                modifier = Modifier.weight(1f)
            ) {
                Text("บันทึก", color = Color.White)
            }
        }
    }
}

@Composable
private fun sidebarFieldColors(highlighted: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = CyberColors.Neon,
    unfocusedBorderColor = if (highlighted) CyberColors.Teal else Color(0xFF475569),
    focusedLabelColor = CyberColors.Neon,
    unfocusedLabelColor = if (highlighted) CyberColors.Neon else CyberColors.HudMutedText
)