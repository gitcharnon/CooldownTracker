package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown
import com.charnonproject.cooldowntracker.ui.screen.dashboard.formatDuration
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds

@Composable
fun SurveyDashboardScreen(
    onModeChange: (AppMode) -> Unit,
    onOpenSettings: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    viewModel: SurveyDashboardViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ocrProcessor: SurveyOcrProcessor = koinInject()

    var editingRecord by remember { mutableStateOf<SurveyRecordModel?>(null) }
    var showSpecialEventDialog by remember { mutableStateOf(false) }
    var showEndShiftConfirm by remember { mutableStateOf(false) }
    var pendingConfirmEndUri by remember { mutableStateOf<String?>(null) }
    var showPostShareEndDialog by remember { mutableStateOf(false) }

    val shareForEndLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // พอกลับมาจากหน้าแชร์ LINE ค่อยถามยืนยันว่าส่งเรียบร้อยแล้วใช่ไหม
        if (pendingConfirmEndUri != null) {
            showPostShareEndDialog = true
        }
    }

    // สำหรับเลือกไฟล์ .xlsx ระหว่างผลัดที่เปิดอยู่
    val attachTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            if (!fileName.endsWith(".xlsx", ignoreCase = true)) {
                Toast.makeText(
                    context,
                    "ไม่รองรับไฟล์นี้ กรุณาเลือกไฟล์ Excel (.xlsx) เท่านั้น",
                    Toast.LENGTH_LONG
                ).show()
                return@rememberLauncherForActivityResult
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.onIntent(SurveyDashboardContract.Intent.AttachTemplateFile(uri.toString(), fileName))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effect.collectLatest { effect ->
            when (effect) {
                SurveyDashboardContract.Effect.RequestOverlayPermission -> onRequestOverlayPermission()
                SurveyDashboardContract.Effect.StopSidebar -> OverlaySidebarService.stop(context)
                is SurveyDashboardContract.Effect.ShowToast -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
                is SurveyDashboardContract.Effect.OpenExcelUri -> {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(
                            Uri.parse(effect.uriString),
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        )
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(viewIntent, "เปิดดูไฟล์ด้วย..."))
                    }.onFailure {
                        Toast.makeText(
                            context,
                            "ไม่พบแอปเปิดไฟล์ Excel / Google Sheets ในเครื่อง",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                is SurveyDashboardContract.Effect.ShareExcelThenConfirmEnd -> {
                    pendingConfirmEndUri = effect.uriString
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        putExtra(Intent.EXTRA_STREAM, Uri.parse(effect.uriString))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    shareForEndLauncher.launch(Intent.createChooser(shareIntent, "ส่งต่อไฟล์รายงาน (.xlsx)"))
                }
                is SurveyDashboardContract.Effect.ShareExcelUri -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        putExtra(Intent.EXTRA_STREAM, Uri.parse(effect.uriString))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "ส่งต่อไฟล์รายงาน (.xlsx)"))
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    ModeSwitcherDropdown(
                        activeMode = AppMode.TRAFFIC_SURVEY,
                        onModeSelected = onModeChange
                    )
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text("Sidebar", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(6.dp))
                        Switch(
                            checked = state.isSidebarEnabled,
                            onCheckedChange = {
                                viewModel.onIntent(SurveyDashboardContract.Intent.ToggleSidebar(it))
                            }
                        )
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "ตั้งค่า")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val session = state.activeSession
        if (session == null && !state.isLoading) {
            SurveySetupWizard(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onStartShift = { intent -> viewModel.onIntent(intent) }
            )
        } else if (session != null) {
            ActiveShiftView(
                session = session,
                records = state.records,
                nextPending = state.nextPendingRecord,
                recordedCount = state.recordedCount,
                ongoingEvents = state.ongoingEventsByType,
                allEvents = state.events,
                isExporting = state.isExporting,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onPickTemplate = {
                    attachTemplateLauncher.launch(
                        arrayOf(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.ms-excel"
                        )
                    )
                },
                onOpenExcel = { viewModel.onIntent(SurveyDashboardContract.Intent.OpenExcelInExternalApp) },
                onExportExcel = { viewModel.onIntent(SurveyDashboardContract.Intent.ExportExcelAndShare) },
                onRecordClick = { editingRecord = it },
                onOvertime = { isHalfHour ->
                    viewModel.onIntent(SurveyDashboardContract.Intent.AppendOvertime(isHalfHour))
                },
                onToggleEvent = { type ->
                    if (type.isToggle) {
                        viewModel.onIntent(SurveyDashboardContract.Intent.ToggleRealtimeEvent(type))
                    } else {
                        showSpecialEventDialog = true
                    }
                },
                onEndShiftClick = { showEndShiftConfirm = true },
                onEndAndExportClick = {
                    if (!session.templateFileUri.isNullOrBlank()) {
                        viewModel.onIntent(SurveyDashboardContract.Intent.ExportAndEndSession)
                    } else {
                        showEndShiftConfirm = true
                    }
                }
            )
        }
    }

    // Dialog กรอกยอด + OCR กล้อง/แกลเลอรี
    val activeRole = state.activeSession?.defaultRole ?: SurveyRole.ROLE_12H
    editingRecord?.let { record ->
        HourlyGridEntryDialog(
            record = record,
            defaultRole = activeRole,
            ocrProcessor = ocrProcessor,
            onDismiss = { editingRecord = null },
            onSave = { p1, p2, p3, v1, v2, v3, remark ->
                viewModel.onIntent(
                    SurveyDashboardContract.Intent.RecordHourlyGrid(
                        recordId = record.id,
                        peopleCol1 = p1,
                        peopleCol2 = p2,
                        peopleCol3 = p3,
                        vehicleCol1 = v1,
                        vehicleCol2 = v2,
                        vehicleCol3 = v3,
                        remark = remark
                    )
                )
                editingRecord = null
            }
        )
    }

    if (showSpecialEventDialog) {
        SpecialEventDialog(
            onDismiss = { showSpecialEventDialog = false },
            onSave = { note ->
                viewModel.onIntent(SurveyDashboardContract.Intent.AddSpecialEvent(note))
                showSpecialEventDialog = false
            }
        )
    }

    if (showEndShiftConfirm) {
        val hasTemplate = !state.activeSession?.templateFileUri.isNullOrBlank()
        AlertDialog(
            onDismissRequest = { showEndShiftConfirm = false },
            title = { Text("ยืนยันการจบงาน", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (hasTemplate) {
                            "ต้องการบันทึกยอดทั้งหมดลงไฟล์ .xlsx แล้วส่งต่อให้ผลัดถัดไปเลยไหม?"
                        } else {
                            "ยังไม่ได้ผูกไฟล์ .xlsx ต้นฉบับ ต้องการจบงานเลยไหม? (ข้อมูลยังคงเก็บอยู่ในเครื่อง)"
                        }
                    )

                    if (hasTemplate) {
                        Button(
                            enabled = !state.isExporting,
                            onClick = {
                                showEndShiftConfirm = false
                                viewModel.onIntent(SurveyDashboardContract.Intent.ExportAndEndSession)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("บันทึก & ส่งต่อไฟล์ (.xlsx)", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showEndShiftConfirm = false
                            viewModel.onIntent(SurveyDashboardContract.Intent.EndSession)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("จบงานเลย (ไม่ส่งไฟล์)")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showEndShiftConfirm = false }) { Text("ยกเลิก") }
            }
        )
    }

    if (showPostShareEndDialog) {
        AlertDialog(
            onDismissRequest = { showPostShareEndDialog = false },
            title = { Text("ส่งไฟล์เรียบร้อยแล้วใช่ไหม?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("หากส่งไฟล์เข้า LINE เรียบร้อยแล้ว กด \"ยืนยันจบงาน\" เพื่อกลับหน้าเริ่มต้นได้เลย")
                    Button(
                        onClick = {
                            showPostShareEndDialog = false
                            pendingConfirmEndUri = null
                            viewModel.onIntent(SurveyDashboardContract.Intent.EndSession)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ยืนยันจบงาน", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showPostShareEndDialog = false
                            pendingConfirmEndUri?.let { uriStr ->
                                val retryIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                    putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                shareForEndLauncher.launch(
                                    Intent.createChooser(retryIntent, "ส่งต่อไฟล์รายงาน (.xlsx)")
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ส่งไฟล์อีกครั้ง")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    showPostShareEndDialog = false
                    pendingConfirmEndUri = null
                }) { Text("อยู่หน้านี้ต่อ") }
            }
        )
    }
}

@Composable
private fun ActiveShiftView(
    session: SurveySessionModel,
    records: List<SurveyRecordModel>,
    nextPending: SurveyRecordModel?,
    recordedCount: Int,
    ongoingEvents: Map<SurveyEventType, SurveyEventLogModel>,
    allEvents: List<SurveyEventLogModel>,
    isExporting: Boolean,
    modifier: Modifier = Modifier,
    onPickTemplate: () -> Unit,
    onOpenExcel: () -> Unit,
    onExportExcel: () -> Unit,
    onRecordClick: (SurveyRecordModel) -> Unit,
    onOvertime: (isHalfHour: Boolean) -> Unit,
    onToggleEvent: (SurveyEventType) -> Unit,
    onEndShiftClick: () -> Unit,
    onEndAndExportClick: () -> Unit
) {
    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1.seconds)
        }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val stampText = remember(session) {
        SurveyCellMapper.buildCheckInStamp(
            session.workerName, session.deviceCode, session.startEpoch, session.endEpoch
        )
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. การ์ดข้อมูลผลัด + ไฟล์ .xlsx + ปุ่มเปิดดูไฟล์ / ส่งต่อไฟล์
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${session.siteName} (${session.siteCode})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ผู้ปฏิบัติงาน: $stampText",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberColors.Teal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(
                            onClick = onEndShiftClick,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("จบงาน")
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable(onClick = onPickTemplate)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            Icons.Default.AttachFile,
                            contentDescription = null,
                            tint = CyberColors.Teal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = session.templateFileName ?: "ยังไม่ผูกไฟล์ .xlsx (แตะเพื่อเลือกจากเครื่อง/LINE)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // ปุ่มเปิดดูไฟล์ใน Sheets/Excel + ปุ่มส่งต่อไฟล์ (LINE)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            enabled = !isExporting,
                            onClick = onOpenExcel,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isExporting) "กำลังเตรียม..." else "เปิดดูไฟล์", fontSize = 12.sp)
                        }
                        Button(
                            enabled = !isExporting,
                            onClick = onExportExcel,
                            colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ส่งต่อไฟล์", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 2. การ์ดนับถอยหลังรอบถัดไป + ปุ่มลงยอด (และปุ่มต่อเวลา/จบงานเมื่อลงครบทุกชั่วโมง)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, CyberColors.Teal.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (nextPending != null) {
                        val remaining = max(0L, nextPending.scheduledEpoch - nowMillis)
                        val isDue = remaining == 0L

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "รอบถัดไป · วันที่ ${nextPending.dayNumber} ${nextPending.shiftType.displayName} ชม.${nextPending.hourIndex}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isDue) CyberColors.Amber else CyberColors.Teal,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isDue) "ถึงเวลาลงยอดแล้ว! (${timeFmt.format(Date(nextPending.scheduledEpoch))})"
                                    else "เป้าหมาย ${timeFmt.format(Date(nextPending.scheduledEpoch))} · เสร็จแล้ว $recordedCount/${records.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatDuration(remaining),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDue) CyberColors.Amber else CyberColors.Teal
                            )
                        }

                        Button(
                            onClick = { onRecordClick(nextPending) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDue) CyberColors.Amber else CyberColors.Teal
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ลงยอดรอบนี้", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = "ลงยอดครบทุกชั่วโมงในผลัดแล้ว ($recordedCount/${records.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CyberColors.Teal
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { onOvertime(true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("+30 นาที (ต่อเวลา)", fontSize = 12.sp)
                            }
                            Button(
                                enabled = !isExporting,
                                onClick = onEndAndExportClick,
                                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (isExporting) "กำลังเตรียม..." else "จบงาน/ส่งไฟล์",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. แถบปุ่มเหตุการณ์เรียลไทม์ (แถว 48–53)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "บันทึกเหตุการณ์เรียลไทม์ (แถว 48–53)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SurveyEventType.entries) { eventType ->
                        val ongoing = ongoingEvents[eventType]
                        val isRunning = ongoing != null
                        val label = if (isRunning) {
                            "${eventType.emoji} ${eventType.label} (${timeFmt.format(Date(ongoing.startEpoch))}...)"
                        } else {
                            "${eventType.emoji} ${eventType.label}"
                        }
                        FilterChip(
                            selected = isRunning,
                            onClick = { onToggleEvent(eventType) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (isRunning) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyberColors.Amber.copy(alpha = 0.25f),
                                selectedLabelColor = CyberColors.Amber
                            )
                        )
                    }
                }
                if (allEvents.isNotEmpty()) {
                    val grouped = allEvents.groupBy { it.eventType }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            grouped.forEach { (type, list) ->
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

        // 4. รายการรอบทั้งหมดในผลัด (แตะเพื่อลงยอด/แก้ไข)
        item {
            Text(
                text = "ตารางยอดในผลัดนี้ (แตะเพื่อลงยอดหรือแก้ไข)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(records, key = { it.id }) { record ->
            val peopleSummary = listOf(record.peopleCol1, record.peopleCol2, record.peopleCol3)
                .map { it?.toString() ?: "-" }
                .joinToString(" / ")
            val vehicleSummary = listOf(record.vehicleCol1, record.vehicleCol2, record.vehicleCol3)
                .map { it?.toString() ?: "-" }
                .joinToString(" / ")
            val hasAnyValue = listOf(
                record.peopleCol1, record.peopleCol2, record.peopleCol3,
                record.vehicleCol1, record.vehicleCol2, record.vehicleCol3
            ).any { it != null }

            Surface(
                onClick = { onRecordClick(record) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        record.isRecorded -> CyberColors.Teal.copy(alpha = 0.5f)
                        hasAnyValue -> CyberColors.Amber.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    record.isRecorded -> CyberColors.Teal
                                    hasAnyValue -> CyberColors.Amber
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${timeFmt.format(Date(record.scheduledEpoch))} · วันที่ ${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}" +
                                    if (record.isExtraHalfHour) " (+30น.)" else "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (record.isRecorded || hasAnyValue) {
                            Text(
                                text = "คน: $peopleSummary  |  รถ: $vehicleSummary",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (record.isRecorded) MaterialTheme.colorScheme.primary else CyberColors.Amber
                            )
                            if (!record.isRecorded) {
                                Text(
                                    text = "มีข้อมูลเดิมในไฟล์ · รอลงช่องของคุณ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberColors.Amber
                                )
                            }
                        } else {
                            Text(
                                text = "รอลงยอด",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!record.remark.isNullOrBlank()) {
                            Text(
                                text = "หมายเหตุ: ${record.remark}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberColors.Amber
                            )
                        }
                    }
                    if (record.isRecorded) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "บันทึกแล้ว",
                            tint = CyberColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyGridEntryDialog(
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

    var ocrTargetCol by remember { mutableStateOf(defaultRole.columnIndex) }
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
                    ocrStatusText = "✓ อ่านลงช่อง $ocrTargetCol แล้ว: คน=${res.peopleCount ?: "-"} · รถ=${res.vehicleCount ?: "-"} (ตรวจก่อนบันทึก)"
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
                            Text("OCR ลง:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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
                                    val photoFile = File(dir, "ocr_capture_${System.currentTimeMillis()}.jpg")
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

                Text("คนผ่าน (${cells.peopleCol1Cell}–${cells.peopleCol3Cell})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GridNumberField(p1, { p1 = it }, "ช่อง 1", ocrTargetCol == 1, Modifier.weight(1f))
                    GridNumberField(p2, { p2 = it }, "ช่อง 2", ocrTargetCol == 2, Modifier.weight(1f))
                    GridNumberField(p3, { p3 = it }, "ช่อง 3", ocrTargetCol == 3, Modifier.weight(1f))
                }

                Text("รถผ่าน (${cells.vehicleCol1Cell}–${cells.vehicleCol3Cell})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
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
private fun SpecialEventDialog(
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

private fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx) ?: "report.xlsx"
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "report.xlsx"
}