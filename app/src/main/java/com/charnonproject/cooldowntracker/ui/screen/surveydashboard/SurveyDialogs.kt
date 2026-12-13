/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.data.ocr.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun HourlyGridEntryDialog(
    record: SurveyRecordModel,
    defaultRole: SurveyRole,
    ocrProcessor: SurveyOcrProcessor,
    onDismiss: () -> Unit,
    onSave: (Int?, Int?, Int?, Int?, Int?, Int?, String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var p1 by remember { mutableStateOf(record.peopleCol1?.toString().orEmpty()) }
    var p2 by remember { mutableStateOf(record.peopleCol2?.toString().orEmpty()) }
    var p3 by remember { mutableStateOf(record.peopleCol3?.toString().orEmpty()) }
    var v1 by remember { mutableStateOf(record.vehicleCol1?.toString().orEmpty()) }
    var v2 by remember { mutableStateOf(record.vehicleCol2?.toString().orEmpty()) }
    var v3 by remember { mutableStateOf(record.vehicleCol3?.toString().orEmpty()) }
    var remark by remember { mutableStateOf(record.remark.orEmpty()) }

    var ocrTargetCol by remember { mutableIntStateOf(defaultRole.columnIndex) }
    var isScanning by remember { mutableStateOf(false) }
    var ocrStatusText by remember { mutableStateOf<String?>(null) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }

    fun applyOcrUri(uri: Uri) {
        scope.launch {
            isScanning = true
            ocrStatusText = "กำลังอ่านตัวเลขจากภาพ..."
            val result = ocrProcessor.extractFromUri(uri)
            isScanning = false
            result.onSuccess { res ->
                if (!res.hasAnyValue) {
                    ocrStatusText = "ไม่พบตัวเลข 5 หลักในภาพ ลองถ่ายให้ชัดขึ้นหรือกรอกเอง"
                } else {
                    when (ocrTargetCol) {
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
                    ocrStatusText =
                        "✓ อ่านลงช่อง $ocrTargetCol แล้ว: คน=${res.peopleCount ?: "-"} · รถ=${res.vehicleCount ?: "-"} (ตรวจก่อนบันทึก)"
                }
            }.onFailure { err ->
                ocrStatusText = "อ่านภาพไม่สำเร็จ: ${err.message}"
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingPhotoUri
        if (success && uri != null) {
            applyOcrUri(uri)
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) applyOcrUri(uri)
    }

    val quickRemarks = listOf("เข้าห้องน้ำ", "ฝนตก", "ตลาดนัด", "ทำถนน")
    val cells = remember(record) {
        SurveyCellMapper.mapHourlyRowCells(record.dayNumber, record.shiftType, record.hourIndex)
    }
    val isAfternoonCol1Reset =
        record.shiftType == SurveyShiftType.AFTERNOON && record.hourIndex == 5

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(CyberColors.Teal)
                    )
                    Text(
                        text = "ลงยอด วันที่ ${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = "เว้นว่างช่องที่ไม่ได้กรอก (ไม่เขียน 0 ทับสูตร)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isAfternoonCol1Reset) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CyberColors.Amber.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, CyberColors.Amber.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "⚡ บ่าย ชม.5 · ช่อง 1 เริ่มนับรอบใหม่จาก 0",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberColors.Amber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Tactical OCR Scanner Box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "สแกนตัวเลข OCR",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = CyberColors.Teal
                            )
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = CyberColors.Teal.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "TARGET: ช่อง $ocrTargetCol",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = CyberColors.Teal,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // 3-Column Target Selector
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(1, 2, 3).forEach { col ->
                                val selected = ocrTargetCol == col
                                Surface(
                                    onClick = { ocrTargetCol = col },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) {
                                        CyberColors.Teal.copy(alpha = 0.2f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) {
                                            CyberColors.Teal
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        }
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "ช่อง $col",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (selected) CyberColors.Teal else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        // Camera & Gallery Action Buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                enabled = !isScanning,
                                onClick = {
                                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    val photoFile =
                                        File(dir, "ocr_capture_${System.currentTimeMillis()}.jpg")
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        photoFile
                                    )
                                    pendingPhotoUri = uri
                                    takePictureLauncher.launch(uri)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("📷 ถ่ายส่องเลข", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                enabled = !isScanning,
                                onClick = { pickImageLauncher.launch("image/*") },
                                border = BorderStroke(1.dp, CyberColors.Cyan.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "🖼️ เลือกรูป",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CyberColors.Cyan
                                )
                            }
                        }

                        if (isScanning) {
                            LinearProgressIndicator(
                                color = CyberColors.Teal,
                                trackColor = CyberColors.Teal.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }

                        ocrStatusText?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (status.startsWith("✓")) CyberColors.Teal else CyberColors.Amber
                            )
                        }
                    }
                }

                // People 3-Column Input Group
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CyberColors.Cyan)
                            )
                            Text(
                                text = "คนผ่าน",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = CyberColors.Cyan.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${cells.peopleCol1Cell}–${cells.peopleCol3Cell}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = CyberColors.Cyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GridNumberField(
                            value = p1,
                            onValueChange = { p1 = it },
                            label = if (isAfternoonCol1Reset) "ช1·RST" else "ช่อง 1",
                            isHighlighted = ocrTargetCol == 1,
                            accentColor = CyberColors.Cyan,
                            modifier = Modifier.weight(1f)
                        )
                        GridNumberField(
                            value = p2,
                            onValueChange = { p2 = it },
                            label = "ช่อง 2",
                            isHighlighted = ocrTargetCol == 2,
                            accentColor = CyberColors.Cyan,
                            modifier = Modifier.weight(1f)
                        )
                        GridNumberField(
                            value = p3,
                            onValueChange = { p3 = it },
                            label = "ช่อง 3",
                            isHighlighted = ocrTargetCol == 3,
                            accentColor = CyberColors.Cyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Vehicle 3-Column Input Group
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CyberColors.Amber)
                            )
                            Text(
                                text = "รถผ่าน",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = CyberColors.Amber.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${cells.vehicleCol1Cell}–${cells.vehicleCol3Cell}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = CyberColors.Amber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GridNumberField(
                            value = v1,
                            onValueChange = { v1 = it },
                            label = "ช่อง 1",
                            isHighlighted = ocrTargetCol == 1,
                            accentColor = CyberColors.Amber,
                            modifier = Modifier.weight(1f)
                        )
                        GridNumberField(
                            value = v2,
                            onValueChange = { v2 = it },
                            label = "ช่อง 2",
                            isHighlighted = ocrTargetCol == 2,
                            accentColor = CyberColors.Amber,
                            modifier = Modifier.weight(1f)
                        )
                        GridNumberField(
                            value = v3,
                            onValueChange = { v3 = it },
                            label = "ช่อง 3",
                            isHighlighted = ocrTargetCol == 3,
                            accentColor = CyberColors.Amber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Remark Input + Quick Remark Pills
                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    label = { Text("หมายเหตุ (${cells.remarkCell})") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickRemarks) { chip ->
                        Surface(
                            onClick = {
                                remark = if (remark.isBlank()) chip else "$remark, $chip"
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = CyberColors.Amber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, CyberColors.Amber.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "+ $chip",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = CyberColors.Amber,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        p1.toIntOrNull(), p2.toIntOrNull(), p3.toIntOrNull(),
                        v1.toIntOrNull(), v2.toIntOrNull(), v3.toIntOrNull(),
                        remark
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("บันทึกยอด", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        }
    )
}

@Composable
private fun GridNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isHighlighted: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(6)) },
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        textStyle = LocalTextStyle.current.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = if (isHighlighted) {
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = accentColor.copy(alpha = 0.85f),
                focusedBorderColor = accentColor,
                unfocusedLabelColor = accentColor,
                focusedLabelColor = accentColor
            )
        } else {
            OutlinedTextFieldDefaults.colors()
        },
        modifier = modifier
    )
}

@Composable
internal fun SpecialEventDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }
    val quickNotes = listOf("อุบัติเหตุ", "รถติดหนัก", "ปิดถนนชั่วคราว", "ไฟดับ")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(CyberColors.Amber)
                    )
                    Text(
                        text = "เหตุการณ์พิเศษ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = CyberColors.Amber.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "ROW 53",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberColors.Amber,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("รายละเอียดเหตุการณ์") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickNotes) { chip ->
                        Surface(
                            onClick = {
                                note = if (note.isBlank()) chip else "$note, $chip"
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = CyberColors.Amber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, CyberColors.Amber.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "+ $chip",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = CyberColors.Amber,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = note.isNotBlank(),
                onClick = { onSave(note.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Amber),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("บันทึก", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        }
    )
}