/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.data.ocr.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "ลงยอด วันที่ ${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "เว้นว่างช่องที่ไม่ได้กรอก (ไม่เขียน 0 ทับสูตร)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "OCR ลง:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            listOf(1, 2, 3).forEach { col ->
                                FilterChip(
                                    selected = ocrTargetCol == col,
                                    onClick = { ocrTargetCol = col },
                                    label = { Text("ช่อง $col", fontSize = 11.sp) }
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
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
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("📷 ถ่ายส่องเลข", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                enabled = !isScanning,
                                onClick = { pickImageLauncher.launch("image/*") },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("🖼️ เลือกรูป", fontSize = 12.sp)
                            }
                        }

                        ocrStatusText?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (status.startsWith("✓")) CyberColors.Teal else CyberColors.Amber
                            )
                        }
                    }
                }

                Text(
                    "คนผ่าน (${cells.peopleCol1Cell}–${cells.peopleCol3Cell})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GridNumberField(p1, { p1 = it }, "ช่อง 1", ocrTargetCol == 1, Modifier.weight(1f))
                    GridNumberField(p2, { p2 = it }, "ช่อง 2", ocrTargetCol == 2, Modifier.weight(1f))
                    GridNumberField(p3, { p3 = it }, "ช่อง 3", ocrTargetCol == 3, Modifier.weight(1f))
                }

                Text(
                    "รถผ่าน (${cells.vehicleCol1Cell}–${cells.vehicleCol3Cell})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GridNumberField(v1, { v1 = it }, "ช่อง 1", ocrTargetCol == 1, Modifier.weight(1f))
                    GridNumberField(v2, { v2 = it }, "ช่อง 2", ocrTargetCol == 2, Modifier.weight(1f))
                    GridNumberField(v3, { v3 = it }, "ช่อง 3", ocrTargetCol == 3, Modifier.weight(1f))
                }

                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    label = { Text("หมายเหตุ (${cells.remarkCell})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickRemarks) { chip ->
                        AssistChip(
                            onClick = {
                                remark = if (remark.isBlank()) chip else "$remark, $chip"
                            },
                            label = { Text(chip, fontSize = 11.sp) }
                        )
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
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal)
            ) {
                Text("บันทึกยอด")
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
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(6)) },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = if (isHighlighted) {
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = CyberColors.Teal,
                focusedBorderColor = CyberColors.Teal,
                unfocusedLabelColor = CyberColors.Teal,
                focusedLabelColor = CyberColors.Teal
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("บันทึกเหตุการณ์พิเศษ (แถว 53)") },
        text = {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("รายละเอียดเหตุการณ์") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { if (note.isNotBlank()) onSave(note) }) { Text("บันทึก") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        }
    )
}