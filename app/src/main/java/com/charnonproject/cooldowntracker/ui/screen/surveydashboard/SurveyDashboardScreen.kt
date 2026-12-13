/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.data.ocr.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.repository.SurveyArchiveModel
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown
import com.charnonproject.cooldowntracker.ui.screen.dashboard.formatDuration
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds
import androidx.compose.foundation.lazy.grid.items as gridItems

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
    var showManageEventsDialog by remember { mutableStateOf(false) }
    var showEndShiftConfirm by remember { mutableStateOf(false) }
    var pendingConfirmEndUri by remember { mutableStateOf<String?>(null) }
    var showPostShareEndDialog by remember { mutableStateOf(false) }
    var showArchiveScreen by remember { mutableStateOf(false) }

    BackHandler(enabled = showArchiveScreen) {
        showArchiveScreen = false
    }

    val shareForEndLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (pendingConfirmEndUri != null) {
            showPostShareEndDialog = true
        }
    }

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
            viewModel.onIntent(
                SurveyDashboardContract.Intent.AttachTemplateFile(uri.toString(), fileName)
            )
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
                            effect.uriString.toUri(),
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
                        putExtra(Intent.EXTRA_STREAM, effect.uriString.toUri())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    shareForEndLauncher.launch(
                        Intent.createChooser(shareIntent, "ส่งต่อไฟล์รายงาน (.xlsx)")
                    )
                }

                is SurveyDashboardContract.Effect.ShareExcelUri -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        putExtra(Intent.EXTRA_STREAM, effect.uriString.toUri())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, "ส่งต่อไฟล์รายงาน (.xlsx)")
                    )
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        if (state.isSidebarEnabled) {
                            FilledTonalButton(
                                onClick = {
                                    Toast.makeText(
                                        context,
                                        "พับจอแล้ว · ใช้ต่อผ่านแถบลอยข้างจอ",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    (context as? Activity)?.moveTaskToBack(true)
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = CyberColors.Teal.copy(alpha = 0.18f),
                                    contentColor = CyberColors.Teal
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(width = 86.dp, height = 36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloseFullscreen,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "พับจอ",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        FilledTonalIconToggleButton(
                            checked = state.isSidebarEnabled,
                            onCheckedChange = {
                                viewModel.onIntent(SurveyDashboardContract.Intent.ToggleSidebar(it))
                            },
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                checkedContainerColor = CyberColors.Teal.copy(alpha = 0.22f),
                                checkedContentColor = CyberColors.Teal
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ViewSidebar,
                                contentDescription = if (state.isSidebarEnabled) "ปิด Sidebar" else "เปิด Sidebar"
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "ตั้งค่า")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val session = state.activeSession
        if (showArchiveScreen) {
            ArchiveReportsView(
                archives = state.archives,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onBack = { showArchiveScreen = false },
                onOpenArchive = {
                    viewModel.onIntent(SurveyDashboardContract.Intent.OpenArchiveFile(it))
                },
                onShareArchive = {
                    viewModel.onIntent(SurveyDashboardContract.Intent.ShareArchiveFile(it))
                },
                onDeleteArchive = {
                    viewModel.onIntent(SurveyDashboardContract.Intent.DeleteArchiveFile(it))
                }
            )
        } else if (session == null && !state.isLoading) {
            SurveySetupWizard(
                archiveCount = state.archives.size,
                onOpenArchive = { showArchiveScreen = true },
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
                },
                onManageEventsClick = { showManageEventsDialog = true }
            )
        }
    }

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

    if (showManageEventsDialog) {
        ManageEventsDialog(
            events = state.events,
            onDismiss = { showManageEventsDialog = false },
            onUpdateEvent = { id, startEpoch, endEpoch, note ->
                viewModel.onIntent(
                    SurveyDashboardContract.Intent.UpdateEventLog(
                        eventId = id,
                        startEpoch = startEpoch,
                        endEpoch = endEpoch,
                        note = note
                    )
                )
            },
            onDeleteEvent = { id ->
                viewModel.onIntent(SurveyDashboardContract.Intent.DeleteEventLog(id))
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
                            "ยังไม่ได้ผูกไฟล์ .xlsx ต้นฉบับ ต้องการจบงานเลยไหม? (ระบบจะสำรองไฟล์เข้าคลังให้อัตโนมัติ)"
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
                                    type =
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                    putExtra(Intent.EXTRA_STREAM, uriStr.toUri())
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
    onEndAndExportClick: () -> Unit,
    onManageEventsClick: () -> Unit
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
                            text = session.templateFileName
                                ?: "ยังไม่ผูกไฟล์ .xlsx (แตะเพื่อเลือกจากเครื่อง/LINE)",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            enabled = !isExporting,
                            onClick = onOpenExcel,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (isExporting) "กำลังเตรียม..." else "เปิดดูไฟล์",
                                fontSize = 12.sp
                            )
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

        // 2. การ์ดนับถอยหลังรอบถัดไป + ปุ่มลงยอด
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
                                    text = if (isDue) {
                                        "ถึงเวลาลงยอดแล้ว! (${timeFmt.format(Date(nextPending.scheduledEpoch))})"
                                    } else {
                                        "เป้าหมาย ${timeFmt.format(Date(nextPending.scheduledEpoch))} · เสร็จแล้ว $recordedCount/${records.size}"
                                    },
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
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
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
                        onClick = onManageEventsClick,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "สรุปเหตุการณ์ที่บันทึกไว้",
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
                                        color = CyberColors.Teal
                                    )
                                }
                            }
                            grouped.forEach { [type, list] ->
                                Text(
                                    text = "${type.emoji} ${type.label}: ${
                                        SurveyCellMapper.formatEventCellValue(
                                            list
                                        )
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. รายการรอบทั้งหมดในผลัด
        item {
            Text(
                text = "ตารางยอดในผลัดนี้ (แตะเพื่อลงยอดหรือแก้ไข)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(records, key = { it.id }) { record ->
            val peopleSummary = listOf(
                record.peopleCol1,
                record.peopleCol2,
                record.peopleCol3
            ).joinToString(" / ") { it?.toString() ?: "-" }
            val vehicleSummary = listOf(
                record.vehicleCol1,
                record.vehicleCol2,
                record.vehicleCol3
            ).joinToString(" / ") { it?.toString() ?: "-" }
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
private fun ArchiveReportsView(
    archives: List<SurveyArchiveModel>,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onOpenArchive: (SurveyArchiveModel) -> Unit,
    onShareArchive: (SurveyArchiveModel) -> Unit,
    onDeleteArchive: (SurveyArchiveModel) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<SurveyArchiveModel?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.US) }
    val timeFmt = remember { SimpleDateFormat("HH.mm", Locale.US) }

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "กลับ")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "คลังใบรายงานเก่า (${archives.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "แตะการ์ดเพื่อเปิดดูในแอปอื่น หรือกดแชร์เข้า LINE ได้ทันที",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (archives.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = "ยังไม่มีใบรายงานที่จบงานแล้ว",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "เมื่อกดจบงาน ระบบจะสำรองไฟล์ .xlsx ไว้ที่นี่ให้อัตโนมัติ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                gridItems(archives, key = { it.id }) { item ->
                    val shiftTime =
                        "${timeFmt.format(Date(item.startEpoch))}-${timeFmt.format(Date(item.endEpoch))}"
                    Surface(
                        onClick = { onOpenArchive(item) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CyberColors.Teal.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = CyberColors.Teal,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = dateFmt.format(Date(item.createdAtEpoch)),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Text(
                                text = item.siteName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "${item.workerName} · วันที่ ${item.dayNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = CyberColors.Teal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "$shiftTime · ${formatArchiveFileSize(item.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onShareArchive(item) },
                                    contentPadding = PaddingValues(
                                        horizontal = 6.dp,
                                        vertical = 0.dp
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "แชร์",
                                        tint = CyberColors.Teal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("แชร์", fontSize = 11.sp, color = CyberColors.Teal)
                                }

                                IconButton(
                                    onClick = { pendingDelete = item },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "ลบไฟล์",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("ลบใบรายงานนี้?", fontWeight = FontWeight.Bold) },
            text = { Text("ต้องการลบไฟล์ \"${target.fileName}\" ออกจากคลังใช่ไหม?") },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("ยกเลิก") }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteArchive(target)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("ลบ", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun ManageEventsDialog(
    events: List<SurveyEventLogModel>,
    onDismiss: () -> Unit,
    onUpdateEvent: (id: Long, startEpoch: Long, endEpoch: Long?, note: String?) -> Unit,
    onDeleteEvent: (id: Long) -> Unit
) {
    var editingEvent by remember { mutableStateOf<SurveyEventLogModel?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "จัดการเหตุการณ์ (${events.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (events.isEmpty()) {
                Text(
                    text = "ไม่มีรายการเหตุการณ์ในผลัดนี้",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(events, key = { it.id }) { ev ->
                        val summaryText = SurveyCellMapper.formatEventCellValue(listOf(ev))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${ev.eventType.emoji} ${ev.eventType.label} (วันที่ ${ev.dayNumber})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = summaryText.ifBlank { "-" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyberColors.Teal
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { editingEvent = ev },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "แก้ไข",
                                            tint = CyberColors.Teal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteEvent(ev.id) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "ลบ",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ปิด") }
        }
    )

    editingEvent?.let { target ->
        EditSingleEventDialog(
            event = target,
            onDismiss = { editingEvent = null },
            onSave = { startEpoch, endEpoch, note ->
                onUpdateEvent(target.id, startEpoch, endEpoch, note)
                editingEvent = null
            }
        )
    }
}

@Composable
private fun EditSingleEventDialog(
    event: SurveyEventLogModel,
    onDismiss: () -> Unit,
    onSave: (startEpoch: Long, endEpoch: Long?, note: String?) -> Unit
) {
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val isNoteOnly =
        !event.eventType.isToggle || (event.startEpoch <= 0L && !event.note.isNullOrBlank())

    var noteText by remember(event.id) { mutableStateOf(event.note.orEmpty()) }
    var startTimeText by remember(event.id) {
        mutableStateOf(if (event.startEpoch > 0L) fmt.format(Date(event.startEpoch)) else "")
    }
    var endTimeText by remember(event.id) {
        mutableStateOf(event.endEpoch?.takeIf { it > 0L }?.let { fmt.format(Date(it)) }.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "แก้ไข ${event.eventType.emoji} ${event.eventType.label}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isNoteOnly) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("รายละเอียดเหตุการณ์") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = startTimeText,
                        onValueChange = { startTimeText = it },
                        label = { Text("เวลาเริ่ม (เช่น 06:30)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endTimeText,
                        onValueChange = { endTimeText = it },
                        label = { Text("เวลาจบ (เว้นว่างถ้ายังไม่จบ)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isNoteOnly) {
                        if (noteText.isBlank()) {
                            Toast.makeText(context, "กรุณากรอกรายละเอียด", Toast.LENGTH_SHORT)
                                .show()
                            return@Button
                        }
                        onSave(0L, 0L, noteText.trim())
                    } else {
                        val baseEpoch =
                            event.startEpoch.takeIf { it > 0L } ?: System.currentTimeMillis()
                        val parsedStart = parseClockInputToEpoch(startTimeText, baseEpoch)
                        if (parsedStart == null) {
                            Toast.makeText(
                                context,
                                "รูปแบบเวลาเริ่มไม่ถูกต้อง (ตัวอย่าง 06:30)",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        val parsedEnd = if (endTimeText.isBlank()) {
                            null
                        } else {
                            val rawEnd = parseClockInputToEpoch(endTimeText, parsedStart)
                            if (rawEnd == null) {
                                Toast.makeText(
                                    context,
                                    "รูปแบบเวลาจบไม่ถูกต้อง (ตัวอย่าง 20:30)",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            if (rawEnd < parsedStart) rawEnd + 24 * 3_600_000L else rawEnd
                        }
                        onSave(parsedStart, parsedEnd, null)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal)
            ) {
                Text("บันทึก", fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun parseClockInputToEpoch(input: String, baseEpoch: Long): Long? {
    val m = Regex("""^\s*(\d{1,2})\s*[:.]\s*(\d{2})\s*$""").find(input) ?: return null
    val h = m.groupValues[1].toIntOrNull() ?: return null
    val min = m.groupValues[2].toIntOrNull() ?: return null
    if (h !in 0..23 || min !in 0..59) return null
    return Calendar.getInstance().apply {
        timeInMillis = baseEpoch
        set(Calendar.HOUR_OF_DAY, h)
        set(Calendar.MINUTE, min)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun formatArchiveFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "report.xlsx"
            }
        }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "report.xlsx"
}