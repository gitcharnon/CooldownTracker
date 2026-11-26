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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.ShiftPreset
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown
import com.charnonproject.cooldowntracker.ui.screen.dashboard.formatDuration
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

private val SurveyTeal = Color(0xFF14B8A6)
private val SurveyAmber = Color(0xFFF59E0B)

@OptIn(ExperimentalMaterial3Api::class)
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
    var showWebhookDialog by remember { mutableStateOf(false) }

    // สำหรับเลือกไฟล์ .xlsx ระหว่างกะที่เปิดอยู่
    val attachTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val fileName = resolveDisplayName(context, uri)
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
            ShiftSetupView(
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
                isSyncing = state.isSyncing,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onPickTemplate = {
                    attachTemplateLauncher.launch(
                        arrayOf(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.ms-excel",
                            "*/*"
                        )
                    )
                },
                onEditWebhook = { showWebhookDialog = true },
                onSyncGoogleSheet = { viewModel.onIntent(SurveyDashboardContract.Intent.SyncToGoogleSheet) },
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
                onEndShiftClick = { showEndShiftConfirm = true }
            )
        }
    }

    // Dialog กรอกยอดกริด 3+3 ช่อง + OCR กล้อง/แกลเลอรี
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

    if (showWebhookDialog) {
        var urlInput by remember { mutableStateOf(state.activeSession?.sheetWebhookUrl.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showWebhookDialog = false },
            title = { Text("ตั้งค่าลิงก์ Google Sheets (Apps Script)") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("https://script.google.com/macros/s/.../exec") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.onIntent(SurveyDashboardContract.Intent.UpdateWebhookUrl(urlInput))
                    showWebhookDialog = false
                }) { Text("บันทึก") }
            },
            dismissButton = {
                TextButton(onClick = { showWebhookDialog = false }) { Text("ยกเลิก") }
            }
        )
    }

    if (showEndShiftConfirm) {
        AlertDialog(
            onDismissRequest = { showEndShiftConfirm = false },
            title = { Text("ยืนยันการจบกะ") },
            text = { Text("ต้องการจบกะงานนี้ใช่ไหม? ข้อมูลที่บันทึกไว้ทั้งหมดจะยังคงเก็บอยู่ในฐานข้อมูลเครื่อง") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.onIntent(SurveyDashboardContract.Intent.EndSession)
                        showEndShiftConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("จบกะ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndShiftConfirm = false }) { Text("ยกเลิก") }
            }
        )
    }
}

@Composable
private fun ShiftSetupView(
    modifier: Modifier = Modifier,
    onStartShift: (SurveyDashboardContract.Intent.StartSession) -> Unit,
) {
    val context = LocalContext.current

    var siteCode by remember { mutableStateOf("ONBG-26-142-0768") }
    var siteName by remember { mutableStateOf("สามแยกหมู่บ้าน AP") }
    var workerName by remember { mutableStateOf("") }
    var deviceCode by remember { mutableStateOf("@9-9") }
    var dayNumber by remember { mutableStateOf(1) }
    var defaultRole by remember { mutableStateOf(SurveyRole.ROLE_12H) }

    var selectedPreset by remember { mutableStateOf<ShiftPreset?>(ShiftPreset.EVENING_12H) }
    var startHour by remember { mutableStateOf("18") }
    var startMinute by remember { mutableStateOf("30") }
    var durationHours by remember { mutableStateOf("12") }
    var minuteOffset by remember { mutableStateOf("30") }
    var lateRemark by remember { mutableStateOf("") }

    var templateUri by remember { mutableStateOf<String?>(null) }
    var templateFileName by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            templateUri = uri.toString()
            templateFileName = resolveDisplayName(context, uri)
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("ตั้งค่ากะงานใหม่", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // 1. เลือกไฟล์รายงาน .xlsx จากเครื่อง / LINE
        Surface(
            onClick = {
                filePicker.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-excel",
                        "*/*"
                    )
                )
            },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, SurveyTeal.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(14.dp)
            ) {
                Icon(Icons.Default.AttachFile, contentDescription = null, tint = SurveyTeal)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = templateFileName ?: "เลือกไฟล์รายงาน (.xlsx) จากเครื่อง / LINE",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (templateFileName != null) "แตะเพื่อเปลี่ยนไฟล์" else "ไม่บังคับ · ผูกไฟล์ทีหลังได้",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. ข้อมูลโปรไฟล์ & ไซต์งาน
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("ข้อมูลผู้ปฏิบัติงาน & ไซต์", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = workerName,
                        onValueChange = { workerName = it },
                        label = { Text("ชื่อ-นามสกุล (ตอกบัตร)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.5f)
                    )
                    OutlinedTextField(
                        value = deviceCode,
                        onValueChange = { deviceCode = it },
                        label = { Text("รหัสเครื่อง") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = siteCode,
                        onValueChange = { siteCode = it },
                        label = { Text("รหัสจับตัวเลข") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = siteName,
                        onValueChange = { siteName = it },
                        label = { Text("ชื่อไซต์") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("วันที่:", style = MaterialTheme.typography.labelMedium)
                    FilterChip(
                        selected = dayNumber == 1,
                        onClick = { dayNumber = 1 },
                        label = { Text("วันที่ 1") }
                    )
                    FilterChip(
                        selected = dayNumber == 2,
                        onClick = { dayNumber = 2 },
                        label = { Text("วันที่ 2") }
                    )
                }

                Text("ช่องประจำตัว (สำหรับไฮไลต์ในกริด 3+3)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SurveyRole.entries) { role ->
                        FilterChip(
                            selected = defaultRole == role,
                            onClick = { defaultRole = role },
                            label = { Text(role.displayName) }
                        )
                    }
                }
            }
        }

        // 3. ช่วงเวลากะ (Preset 1-Tap + Custom)
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("เวลากะทำงาน (Preset หรือกำหนดเอง)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ShiftPreset.entries) { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = {
                                selectedPreset = preset
                                startHour = preset.startHour.toString().padStart(2, '0')
                                startMinute = preset.startMinute.toString().padStart(2, '0')
                                durationHours = preset.durationHours.toString()
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = {
                            selectedPreset = null
                            startHour = it.filter(Char::isDigit).take(2)
                        },
                        label = { Text("เริ่ม(ชม.)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = startMinute,
                        onValueChange = {
                            selectedPreset = null
                            startMinute = it.filter(Char::isDigit).take(2)
                        },
                        label = { Text("นาที") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = durationHours,
                        onValueChange = {
                            selectedPreset = null
                            durationHours = it.filter(Char::isDigit).take(2)
                        },
                        label = { Text("จำนวน ชม.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minuteOffset,
                        onValueChange = { minuteOffset = it.filter(Char::isDigit).take(2) },
                        label = { Text("ลงนาทีที่") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = lateRemark,
                    onValueChange = { lateRemark = it },
                    label = { Text("หมายเหตุเริ่มกะ (เช่น มาสาย 15 นาที — ไม่บังคับ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Button(
            onClick = {
                onStartShift(
                    SurveyDashboardContract.Intent.StartSession(
                        siteCode = siteCode,
                        siteName = siteName,
                        workerName = workerName,
                        deviceCode = deviceCode,
                        dayNumber = dayNumber,
                        defaultRole = defaultRole,
                        startHour = (startHour.toIntOrNull() ?: 18).coerceIn(0, 23),
                        startMinute = (startMinute.toIntOrNull() ?: 30).coerceIn(0, 59),
                        durationHours = (durationHours.toIntOrNull() ?: 8).coerceIn(1, 24),
                        minuteOffset = (minuteOffset.toIntOrNull() ?: 30).coerceIn(0, 59),
                        lateRemark = lateRemark,
                        templateFileUri = templateUri,
                        templateFileName = templateFileName
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = SurveyTeal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("เริ่มกะ & ตอกบัตร", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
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
    isSyncing: Boolean,
    modifier: Modifier = Modifier,
    onPickTemplate: () -> Unit,
    onEditWebhook: () -> Unit,
    onSyncGoogleSheet: () -> Unit,
    onExportExcel: () -> Unit,
    onRecordClick: (SurveyRecordModel) -> Unit,
    onOvertime: (isHalfHour: Boolean) -> Unit,
    onToggleEvent: (SurveyEventType) -> Unit,
    onEndShiftClick: () -> Unit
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
        // 1. การ์ดข้อมูลกะ + ไฟล์ .xlsx + ปุ่ม Sync / Export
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
                                text = "ตอกบัตร: $stampText",
                                style = MaterialTheme.typography.bodySmall,
                                color = SurveyTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(
                            onClick = onEndShiftClick,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("จบกะ")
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
                            tint = SurveyTeal,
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

                    // ปุ่ม Sync Google Sheet + ส่งออก Excel (.xlsx)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            enabled = !isSyncing,
                            onClick = {
                                if (session.sheetWebhookUrl.isNullOrBlank()) onEditWebhook()
                                else onSyncGoogleSheet()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isSyncing) "กำลังส่ง..." else "Sync Sheet", fontSize = 12.sp)
                        }
                        Button(
                            enabled = !isSyncing,
                            onClick = onExportExcel,
                            colors = ButtonDefaults.buttonColors(containerColor = SurveyTeal),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ส่งออก Excel", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 2. การ์ดนับถอยหลังรอบถัดไป + ปุ่มลงยอด & ปุ่มต่อเวลา
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, SurveyTeal.copy(alpha = 0.65f)),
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
                                    color = if (isDue) SurveyAmber else SurveyTeal,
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
                                color = if (isDue) SurveyAmber else SurveyTeal
                            )
                        }

                        Button(
                            onClick = { onRecordClick(nextPending) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDue) SurveyAmber else SurveyTeal
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ลงยอดรอบนี้ (กริด 3+3 ช่อง)", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = "ลงยอดครบทุกชั่วโมงในกะแล้ว ($recordedCount/${records.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SurveyTeal
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { onOvertime(true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+30 นาที (ทำแทน)", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onOvertime(false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+1 ชม. (ต่อเวลา)", fontSize = 12.sp)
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
                                selectedContainerColor = SurveyAmber.copy(alpha = 0.25f),
                                selectedLabelColor = SurveyAmber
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

        // 4. รายการรอบทั้งหมดในกะ (แตะเพื่อลงยอด/แก้ไข)
        item {
            Text(
                text = "ตารางยอดในกะนี้ (แตะเพื่อลงยอดหรือแก้ไข)",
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

            Surface(
                onClick = { onRecordClick(record) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (record.isRecorded) {
                        SurveyTeal.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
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
                            .background(if (record.isRecorded) SurveyTeal else MaterialTheme.colorScheme.outlineVariant)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${timeFmt.format(Date(record.scheduledEpoch))} · ว.${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}" +
                                    if (record.isExtraHalfHour) " (+30น.)" else "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (record.isRecorded) {
                            Text(
                                text = "คน: $peopleSummary  |  รถ: $vehicleSummary",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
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
                                color = SurveyAmber
                            )
                        }
                    }
                    if (record.isRecorded) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "บันทึกแล้ว",
                            tint = SurveyTeal,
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

    // ช่องปลายทางที่จะให้ OCR หยอดตัวเลขลงไป (ค่าเริ่มต้นคือช่องประจำตัวของกะ)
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
                    text = "ลงยอด ว.${record.dayNumber} ${record.shiftType.displayName} ชม.${record.hourIndex}",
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
                // แถบ OCR: เลือกช่องปลายทาง + ปุ่มถ่ายรูป / เลือกรูป
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, SurveyTeal.copy(alpha = 0.4f)),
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
                                color = if (status.startsWith("✓")) SurveyTeal else SurveyAmber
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
                colors = ButtonDefaults.buttonColors(containerColor = SurveyTeal)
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
                unfocusedBorderColor = SurveyTeal,
                focusedBorderColor = SurveyTeal,
                unfocusedLabelColor = SurveyTeal,
                focusedLabelColor = SurveyTeal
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