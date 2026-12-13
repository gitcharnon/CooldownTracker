/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.HourlyCardMetrics
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

// ============================================================================
// ZONE 1: Shift Command Header + 3-Column KPI Telemetry Strip
// ============================================================================
@Composable
fun ShiftCommandHeaderCard(
    session: SurveySessionModel,
    stampText: String,
    recordedCount: Int,
    totalCount: Int,
    shiftPeopleTotal: Int,
    shiftVehicleTotal: Int,
    anomalyCount: Int,
    isExporting: Boolean,
    onPickTemplate: () -> Unit,
    onOpenExcel: () -> Unit,
    onExportExcel: () -> Unit,
    onEndShiftClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (totalCount > 0) recordedCount.toFloat() / totalCount.toFloat() else 0f
    val numFmt = NumberFormat.getIntegerInstance(Locale.US)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar: LIVE badge + Site Info + End Shift button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CyberColors.Teal.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(CyberColors.Teal)
                                )
                                Text(
                                    text = "LIVE · วันที่ ${session.dayNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CyberColors.Teal
                                )
                            }
                        }
                        Text(
                            text = session.defaultRole.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "${session.siteName} (${session.siteCode})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stampText,
                        style = MaterialTheme.typography.bodySmall,
                        color = CyberColors.Teal,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    onClick = onEndShiftClick,
                    shape = RoundedCornerShape(10.dp),
                    color = CyberColors.Crimson.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CyberColors.Crimson.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "จบงาน",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = CyberColors.Crimson,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            // Interactive .xlsx file chip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onPickTemplate)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = null,
                    tint = CyberColors.Teal,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = session.templateFileName
                        ?: "ยังไม่ผูกไฟล์ .xlsx (แตะเพื่อเลือกจากเครื่อง/LINE)",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // 3-Column KPI Telemetry Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // KPI 1: Progress
                    Column(
                        modifier = Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ความคืบหน้า",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$recordedCount/$totalCount ชม.",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = CyberColors.Teal
                        )
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = CyberColors.Teal,
                            trackColor = CyberColors.Teal.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(36.dp)
                            .padding(horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    // KPI 2: People Total
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "คนผ่านกะนี้",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = numFmt.format(shiftPeopleTotal),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = CyberColors.Cyan,
                            maxLines = 1
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(36.dp)
                            .padding(horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    // KPI 3: Vehicle Total
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "รถผ่านกะนี้",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = numFmt.format(shiftVehicleTotal),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = CyberColors.Amber,
                            maxLines = 1
                        )
                    }
                }
            }

            // Anomaly warning banner (if any negative delta exists)
            if (anomalyCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberColors.Crimson.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = CyberColors.Crimson,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "พบยอดติดลบ $anomalyCount ช่วงเวลา · ตรวจสอบการ์ดแถบแดงด้านล่าง",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberColors.Crimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Action Buttons: Open & Share
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    enabled = !isExporting,
                    onClick = onOpenExcel,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isExporting) "กำลังเตรียม..." else "เปิดดูไฟล์",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    enabled = !isExporting,
                    onClick = onExportExcel,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ส่งต่อไฟล์",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ============================================================================
// ZONE 2: Next-Round Cockpit Card + End-of-Shift Command Card
// ============================================================================
@Composable
fun NextRoundCockpitCard(
    nextPending: SurveyRecordModel?,
    recordedCount: Int,
    totalCount: Int,
    nowMillis: Long,
    timeFmt: SimpleDateFormat,
    isExporting: Boolean,
    isFinalShiftOfSurvey: Boolean,
    onRecordClick: (SurveyRecordModel) -> Unit,
    onOvertime: (isHalfHour: Boolean) -> Unit,
    onEndAndExportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (nextPending != null) {
        val remaining = max(0L, nextPending.scheduledEpoch - nowMillis)
        val isDue = remaining == 0L
        val accentColor by animateColorAsState(
            targetValue = if (isDue) CyberColors.Amber else CyberColors.Teal,
            label = "cockpitAccent"
        )
        val windowMillis = if (nextPending.isExtraHalfHour) 1_800_000f else 3_600_000f
        val elapsedFraction = (1f - (remaining.toFloat() / windowMillis)).coerceIn(0f, 1f)

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isDue) {
                CyberColors.Amber.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = BorderStroke(if (isDue) 2.dp else 1.5.dp, accentColor.copy(alpha = 0.75f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "รอบถัดไป · วันที่ ${nextPending.dayNumber} ${nextPending.shiftType.displayName} ชม.${nextPending.hourIndex}" +
                                    if (nextPending.isExtraHalfHour) " (+30น.)" else "",
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (isDue) {
                                "ถึงเวลาลงยอดแล้ว! (${timeFmt.format(Date(nextPending.scheduledEpoch))})"
                            } else {
                                "เป้าหมาย ${timeFmt.format(Date(nextPending.scheduledEpoch))} · เสร็จแล้ว $recordedCount/$totalCount"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (isDue) "DUE NOW" else formatCockpitCountdown(remaining),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { elapsedFraction },
                    color = accentColor,
                    trackColor = accentColor.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )

                Button(
                    onClick = { onRecordClick(nextPending) },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isDue) "ลงยอดรอบนี้ทันที" else "ลงยอดรอบนี้",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    } else {
        // End-of-Shift Command Card
        val finishAccent = if (isFinalShiftOfSurvey) CyberColors.Teal else CyberColors.Amber
        val headline = if (isFinalShiftOfSurvey) {
            "จบภารกิจครบทุกผลัดแล้ว ($recordedCount/$totalCount)"
        } else {
            "ลงยอดครบทุกชั่วโมงในผลัดแล้ว ($recordedCount/$totalCount)"
        }
        val subtitle = if (isFinalShiftOfSurvey) {
            "ตรวจสอบยอดสุดท้ายแล้วส่งต่อไฟล์รายงานฉบับสมบูรณ์ได้เลย"
        } else {
            "เลือกต่อเวลารอกะถัดไป หรือส่งต่อไฟล์ .xlsx ให้ผลัดต่อไป"
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = finishAccent.copy(alpha = 0.10f),
            border = BorderStroke(1.5.dp, finishAccent.copy(alpha = 0.7f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = finishAccent
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onOvertime(true) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+30 นาที", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onOvertime(false) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+1 ชม.", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    enabled = !isExporting,
                    onClick = onEndAndExportClick,
                    colors = ButtonDefaults.buttonColors(containerColor = finishAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isExporting) "กำลังเตรียมไฟล์..." else "ส่งต่อไฟล์ & จบงาน",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ============================================================================
// ZONE 3: Event Matrix 3x2 Grid + Event Summary Card
// ============================================================================
@Composable
fun EventMatrixGrid(
    ongoingEvents: Map<SurveyEventType, SurveyEventLogModel>,
    allEvents: List<SurveyEventLogModel>,
    timeFmt: SimpleDateFormat,
    onToggleEvent: (SurveyEventType) -> Unit,
    onManageEventsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = SurveyEventType.entries.chunked(3)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "บันทึกเหตุการณ์เรียลไทม์ (แถว 48–53)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (ongoingEvents.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = CyberColors.Amber.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = "กำลังเกิด ${ongoingEvents.size} รายการ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyberColors.Amber,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // 3x2 Matrix (no horizontal scroll needed)
        rows.forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowItems.forEach { eventType ->
                    val ongoing = ongoingEvents[eventType]
                    val isRunning = ongoing != null
                    Surface(
                        onClick = { onToggleEvent(eventType) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isRunning) {
                            CyberColors.Amber.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = if (isRunning) 1.5.dp else 1.dp,
                            color = if (isRunning) {
                                CyberColors.Amber
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(text = eventType.emoji, fontSize = 18.sp)
                            Text(
                                text = eventType.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isRunning) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isRunning) CyberColors.Amber else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (isRunning) {
                                    "${timeFmt.format(Date(ongoing.startEpoch))}..."
                                } else {
                                    if (eventType.isToggle) "แตะเริ่ม" else "เพิ่มบันทึก"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontFamily = if (isRunning) FontFamily.Monospace else FontFamily.Default
                                ),
                                color = if (isRunning) {
                                    CyberColors.Amber
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (allEvents.isNotEmpty()) {
            val grouped = allEvents.groupBy { it.eventType }
            Surface(
                onClick = onManageEventsClick,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "สรุปเหตุการณ์ที่บันทึกไว้ (${allEvents.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberColors.Teal,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "แก้ไขเหตุการณ์",
                                tint = CyberColors.Teal,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "แตะเพื่อแก้ไข",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberColors.Teal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    grouped.forEach { [type, list] ->
                        Text(
                            text = "${type.emoji} ${type.label}: ${SurveyCellMapper.formatEventCellValue(list)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// ZONE 4: Hourly Telemetry Card (Tactical 3+3 Matrix + Delta + Peak Micro-Bar)
// ============================================================================
@Composable
fun HourlyTelemetryCard(
    record: SurveyRecordModel,
    metrics: HourlyCardMetrics?,
    isNextPending: Boolean,
    isCompact: Boolean,
    activeRoleCol: Int,
    timeFmt: SimpleDateFormat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasAnyValue = listOf(
        record.peopleCol1, record.peopleCol2, record.peopleCol3,
        record.vehicleCol1, record.vehicleCol2, record.vehicleCol3
    ).any { it != null }

    val hasAnomaly = metrics?.hasNegativeAnomaly == true
    val accentColor = when {
        hasAnomaly -> CyberColors.Crimson
        isNextPending -> CyberColors.Amber
        record.isRecorded -> CyberColors.Teal
        hasAnyValue -> CyberColors.Amber
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = when {
            hasAnomaly -> CyberColors.Crimson.copy(alpha = 0.08f)
            isNextPending -> CyberColors.Amber.copy(alpha = 0.08f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (hasAnomaly || isNextPending) 1.5.dp else 1.dp,
            color = accentColor.copy(alpha = if (record.isRecorded || isNextPending || hasAnomaly) 0.65f else 0.4f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // Left vertical status accent bar
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header Row: Time Pill + Shift/Hour Title + Status Indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = timeFmt.format(Date(record.scheduledEpoch)),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (record.isRecorded || isNextPending || hasAnomaly) {
                                    accentColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "วันที่ ${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}" +
                                    if (record.isExtraHalfHour) " (+30น.)" else "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    when {
                        hasAnomaly -> {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyberColors.Crimson.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "ยอดลด",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CyberColors.Crimson,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        isNextPending -> {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyberColors.Amber.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = "▶ รอบถัดไป",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CyberColors.Amber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        record.isRecorded -> {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "บันทึกแล้ว",
                                tint = CyberColors.Teal,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        else -> {
                            Text(
                                text = "รอลงยอด",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Body Content: Compact vs Detailed 3+3 Matrix
                if (record.isRecorded || hasAnyValue) {
                    if (isCompact) {
                        val pStr = listOf(record.peopleCol1, record.peopleCol2, record.peopleCol3)
                            .joinToString("/") { it?.toString() ?: "-" }
                        val vStr = listOf(record.vehicleCol1, record.vehicleCol2, record.vehicleCol3)
                            .joinToString("/") { it?.toString() ?: "-" }
                        val pDelta = metrics?.peopleHourlyDelta?.let { formatSignedDelta(it) } ?: ""
                        val vDelta = metrics?.vehicleHourlyDelta?.let { formatSignedDelta(it) } ?: ""

                        Text(
                            text = "คน $pStr ${if (record.isRecorded && pDelta.isNotEmpty()) "($pDelta)" else ""}  ·  รถ $vStr ${if (record.isRecorded && vDelta.isNotEmpty()) "($vDelta)" else ""}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (hasAnomaly) CyberColors.Crimson else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        // Row 1: People 3 Columns + Delta
                        MetricMatrixRow(
                            label = "คน",
                            col1 = record.peopleCol1,
                            col2 = record.peopleCol2,
                            col3 = record.peopleCol3,
                            activeRoleCol = activeRoleCol,
                            delta = if (record.isRecorded) metrics?.peopleHourlyDelta else null,
                            deltaColor = CyberColors.Cyan,
                            showCol1ResetBadge = metrics?.isAfternoonCol1Reset == true
                        )

                        // Row 2: Vehicle 3 Columns + Delta
                        MetricMatrixRow(
                            label = "รถ",
                            col1 = record.vehicleCol1,
                            col2 = record.vehicleCol2,
                            col3 = record.vehicleCol3,
                            activeRoleCol = activeRoleCol,
                            delta = if (record.isRecorded) metrics?.vehicleHourlyDelta else null,
                            deltaColor = CyberColors.Amber,
                            showCol1ResetBadge = false
                        )

                        // Peak-Hour Micro-Bars (only for recorded rows with positive peak ratio)
                        val pRatio = metrics?.peoplePeakRatio ?: 0f
                        val vRatio = metrics?.vehiclePeakRatio ?: 0f
                        if (record.isRecorded && (pRatio > 0f || vRatio > 0f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LinearProgressIndicator(
                                    progress = { pRatio },
                                    color = CyberColors.Cyan,
                                    trackColor = CyberColors.Cyan.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                                LinearProgressIndicator(
                                    progress = { vRatio },
                                    color = CyberColors.Amber,
                                    trackColor = CyberColors.Amber.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }

                    if (hasAnomaly) {
                        Text(
                            text = "⚠ ยอดสะสมน้อยกว่าชั่วโมงก่อนหน้า · แตะเพื่อตรวจสอบและแก้ไข",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberColors.Crimson,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (!record.isRecorded) {
                        Text(
                            text = "มีข้อมูลเดิมในไฟล์ · รอลงยอดช่องของคุณ",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberColors.Amber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        text = if (isNextPending) "แตะเพื่อลงยอดรอบนี้" else "ยังไม่มีข้อมูล · แตะเพื่อลงยอดล่วงหน้าหรือแก้ไข",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Remark Tag
                if (!record.remark.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CyberColors.Amber.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "หมายเหตุ: ${record.remark}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberColors.Amber,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricMatrixRow(
    label: String,
    col1: Int?,
    col2: Int?,
    col3: Int?,
    activeRoleCol: Int,
    delta: Int?,
    deltaColor: Color,
    showCol1ResetBadge: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = deltaColor,
            modifier = Modifier.width(22.dp)
        )

        MetricCellChip(
            colLabel = if (showCol1ResetBadge) "ช1·RST" else "ช1",
            value = col1,
            isActiveRole = activeRoleCol == 1,
            highlightReset = showCol1ResetBadge,
            modifier = Modifier.weight(1f)
        )
        MetricCellChip(
            colLabel = "ช2",
            value = col2,
            isActiveRole = activeRoleCol == 2,
            highlightReset = false,
            modifier = Modifier.weight(1f)
        )
        MetricCellChip(
            colLabel = "ช3",
            value = col3,
            isActiveRole = activeRoleCol == 3,
            highlightReset = false,
            modifier = Modifier.weight(1f)
        )

        // Hourly Delta Pill
        val isNegative = (delta ?: 0) < 0
        val pillColor = when {
            delta == null -> MaterialTheme.colorScheme.onSurfaceVariant
            isNegative -> CyberColors.Crimson
            else -> deltaColor
        }
        Surface(
            shape = RoundedCornerShape(7.dp),
            color = pillColor.copy(alpha = if (delta == null) 0.08f else 0.16f),
            modifier = Modifier.width(56.dp)
        ) {
            Text(
                text = delta?.let { formatSignedDelta(it) } ?: "--",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace
                ),
                fontWeight = FontWeight.ExtraBold,
                color = pillColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun MetricCellChip(
    colLabel: String,
    value: Int?,
    isActiveRole: Boolean,
    highlightReset: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        highlightReset -> CyberColors.Amber.copy(alpha = 0.16f)
        isActiveRole -> CyberColors.Teal.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        highlightReset -> CyberColors.Amber.copy(alpha = 0.6f)
        isActiveRole -> CyberColors.Teal.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = colLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (highlightReset) CyberColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isActiveRole || highlightReset) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
            Text(
                text = value?.toString() ?: "-",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace
                ),
                fontWeight = if (value != null) FontWeight.Bold else FontWeight.Normal,
                color = if (value != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
                maxLines = 1
            )
        }
    }
}

private fun formatSignedDelta(delta: Int): String = if (delta >= 0) "+$delta" else "$delta"

private fun formatCockpitCountdown(millis: Long): String {
    val totalSeconds = max(0L, millis / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}