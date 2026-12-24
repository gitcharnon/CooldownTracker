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
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.data.ocr.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import com.charnonproject.cooldowntracker.domain.model.SurveyEventLogModel
import com.charnonproject.cooldowntracker.domain.model.SurveyEventType
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.domain.model.SurveySessionModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.repository.SurveyArchiveModel
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown
import com.charnonproject.cooldowntracker.ui.components.ScrollDownCue
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.components.EventMatrixGrid
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.components.HourlyTelemetryCard
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.components.NextRoundCockpitCard
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.components.ShiftCommandHeaderCard
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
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
    val setupDraft by viewModel.setupDraft.collectAsStateWithLifecycle()
    val invalidTemplateAlert by viewModel.invalidTemplateAlert.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ocrProcessor: SurveyOcrProcessor = koinInject()
    val settingsPreferences: AppSettingsPreferences = koinInject()
    val appSettings by settingsPreferences.settingsFlow
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberCoroutineScope()
    var isMinimizingToOverlay by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isMinimizingToOverlay = false
    }

    val isLeftEdge = appSettings.sidebarSide == SidebarSide.LEFT
    val minimizeScale by animateFloatAsState(
        targetValue = if (isMinimizingToOverlay) 0.16f else 1f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "minimizeScale"
    )
    val minimizeAlpha by animateFloatAsState(
        targetValue = if (isMinimizingToOverlay) 0f else 1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "minimizeAlpha"
    )
    val minimizeShiftX by animateFloatAsState(
        targetValue = if (isMinimizingToOverlay) (if (isLeftEdge) -160f else 160f) else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "minimizeShiftX"
    )

    var editingRecord by remember { mutableStateOf<SurveyRecordModel?>(null) }
    var showSpecialEventDialog by remember { mutableStateOf(false) }
    var showManageEventsDialog by remember { mutableStateOf(false) }
    var showEndShiftConfirm by remember { mutableStateOf(false) }
    var pendingConfirmEndUri by remember { mutableStateOf<String?>(null) }
    var showPostShareEndDialog by remember { mutableStateOf(false) }
    var showArchiveScreen by rememberSaveable { mutableStateOf(false) }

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
                val reason = if (fileName.endsWith(".xls", ignoreCase = true)) {
                    "ไม่รองรับไฟล์ .xls รุ่นเก่า กรุณาบันทึกเป็นไฟล์ .xlsx ก่อนนำเข้า"
                } else {
                    "ไฟล์นี้ไม่ใช่ไฟล์ Excel (.xlsx) กรุณาเลือกไฟล์ใบรายงานสำรวจ (.xlsx)"
                }
                viewModel.showInvalidTemplateAlert(fileName, reason)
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
        modifier = Modifier.graphicsLayer {
            scaleX = minimizeScale
            scaleY = minimizeScale
            alpha = minimizeAlpha
            translationX = minimizeShiftX
            transformOrigin = TransformOrigin(
                pivotFractionX = if (isLeftEdge) 0f else 1f,
                pivotFractionY = 0.32f
            )
            if (isMinimizingToOverlay) {
                shape = RoundedCornerShape(28.dp)
                clip = true
            }
        },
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
                        FilledTonalButton(
                            enabled = !isMinimizingToOverlay,
                            onClick = {
                                if (!Settings.canDrawOverlays(context)) {
                                    Toast.makeText(
                                        context,
                                        "กรุณาอนุญาตแสดงทับแอปอื่นก่อนพับจอ",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onRequestOverlayPermission()
                                    return@FilledTonalButton
                                }
                                scope.launch {
                                    if (!state.isSidebarEnabled) {
                                        viewModel.onIntent(
                                            SurveyDashboardContract.Intent.ToggleSidebar(true)
                                        )
                                        delay(140.milliseconds)
                                    }
                                    isMinimizingToOverlay = true
                                    delay(230.milliseconds)
                                    (context as? Activity)?.moveTaskToBack(true)
                                }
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
                draft = setupDraft,
                onUpdateDraft = viewModel::updateSetupDraft,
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
                shiftPeopleTotal = state.shiftPeopleTotal,
                shiftVehicleTotal = state.shiftVehicleTotal,
                anomalyCount = state.anomalyCount,
                rowMetricsByRecordId = state.rowMetricsByRecordId,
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

    invalidTemplateAlert?.let { alert ->
        InvalidTemplateFileDialog(
            alert = alert,
            onPickAnotherFile = {
                viewModel.dismissInvalidTemplateAlert()
                attachTemplateLauncher.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-excel"
                    )
                )
            },
            onDismiss = { viewModel.dismissInvalidTemplateAlert() }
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
    shiftPeopleTotal: Int,
    shiftVehicleTotal: Int,
    anomalyCount: Int,
    rowMetricsByRecordId: Map<Long, HourlyCardMetrics>,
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
    val listState = rememberLazyListState()
    var isCompactCards by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val stampText = remember(session) {
        SurveyCellMapper.buildCheckInStamp(
            session.workerName, session.deviceCode, session.startEpoch, session.endEpoch
        )
    }
    val isFinalShiftOfSurvey = remember(records) {
        records.lastOrNull()?.let {
            it.dayNumber >= 2 && it.shiftType == SurveyShiftType.NIGHT
        } == true
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ZONE 1: การ์ดบัญชาการผลัด + KPI Telemetry Strip
            item(key = "zone_header", contentType = "shift_header") {
                ShiftCommandHeaderCard(
                    session = session,
                    stampText = stampText,
                    recordedCount = recordedCount,
                    totalCount = records.size,
                    shiftPeopleTotal = shiftPeopleTotal,
                    shiftVehicleTotal = shiftVehicleTotal,
                    anomalyCount = anomalyCount,
                    isExporting = isExporting,
                    onPickTemplate = onPickTemplate,
                    onOpenExcel = onOpenExcel,
                    onExportExcel = onExportExcel,
                    onEndShiftClick = onEndShiftClick
                )
            }

            // ZONE 2: การ์ดนับถอยหลังรอบถัดไป (แยกนาฬิกา 1 วิ ไว้ข้างใน ไม่ให้กวน LazyColumn)
            item(key = "zone_cockpit", contentType = "next_round_cockpit") {
                LiveNextRoundCockpitSlot(
                    nextPending = nextPending,
                    recordedCount = recordedCount,
                    totalCount = records.size,
                    timeFmt = timeFmt,
                    isExporting = isExporting,
                    isFinalShiftOfSurvey = isFinalShiftOfSurvey,
                    onRecordClick = onRecordClick,
                    onOvertime = onOvertime,
                    onEndAndExportClick = onEndAndExportClick
                )
            }

            // ZONE 3: แผงเหตุการณ์เรียลไทม์ 3x2 + การ์ดสรุปเหตุการณ์
            item(key = "zone_events", contentType = "event_matrix") {
                EventMatrixGrid(
                    ongoingEvents = ongoingEvents,
                    allEvents = allEvents,
                    timeFmt = timeFmt,
                    onToggleEvent = onToggleEvent,
                    onManageEventsClick = onManageEventsClick
                )
            }

            // ZONE 4 HEADER: หัวข้อตารางยอด + ปุ่มสลับโหมดละเอียด/กระชับ
            item(key = "zone_records_title", contentType = "section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ตารางยอดในผลัดนี้ (แตะเพื่อแก้ไข)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        onClick = { isCompactCards = !isCompactCards },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isCompactCards) {
                            CyberColors.Teal.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isCompactCards) CyberColors.Teal.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Text(
                            text = if (isCompactCards) "โหมดกระชับ" else "โหมดละเอียด",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isCompactCards) CyberColors.Teal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // ZONE 4 ITEMS: การ์ดรายชั่วโมงแบบ Telemetry Matrix
            items(
                items = records,
                key = { it.id },
                contentType = { "hourly_card" }
            ) { record ->
                HourlyTelemetryCard(
                    record = record,
                    metrics = rowMetricsByRecordId[record.id],
                    isNextPending = nextPending?.id == record.id,
                    isCompact = isCompactCards,
                    activeRoleCol = session.defaultRole.columnIndex,
                    timeFmt = timeFmt,
                    onClick = { onRecordClick(record) }
                )
            }
        }

        ScrollDownCue(
            listState = listState,
            label = "เลื่อนดูตารางยอด"
        )
    }
}

/**
 * แยกขอบเขตการ Recompose ของนาฬิกา 1 วินาทีให้อยู่เฉพาะในการ์ดนับถอยหลังเท่านั้น
 * เพื่อไม่ให้ทั้ง ActiveShiftView และ LazyColumn ถูกกระตุ้นให้ Recompose ทุกวินาทีขณะเลื่อนหน้าจอ
 */
@Composable
private fun LiveNextRoundCockpitSlot(
    nextPending: SurveyRecordModel?,
    recordedCount: Int,
    totalCount: Int,
    timeFmt: SimpleDateFormat,
    isExporting: Boolean,
    isFinalShiftOfSurvey: Boolean,
    onRecordClick: (SurveyRecordModel) -> Unit,
    onOvertime: (isHalfHour: Boolean) -> Unit,
    onEndAndExportClick: () -> Unit
) {
    val nowMillis by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = nextPending?.id
    ) {
        if (nextPending == null) {
            value = System.currentTimeMillis()
            return@produceState
        }
        while (true) {
            value = System.currentTimeMillis()
            delay(1.seconds)
        }
    }

    NextRoundCockpitCard(
        nextPending = nextPending,
        recordedCount = recordedCount,
        totalCount = totalCount,
        nowMillis = nowMillis,
        timeFmt = timeFmt,
        isExporting = isExporting,
        isFinalShiftOfSurvey = isFinalShiftOfSurvey,
        onRecordClick = onRecordClick,
        onOvertime = onOvertime,
        onEndAndExportClick = onEndAndExportClick
    )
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
    val totalBytes = remember(archives) { archives.sumOf { it.fileSizeBytes } }

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tactical Vault Header Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Box(
                        modifier = Modifier.size(38.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "กลับ",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "คลังใบรายงานเก่า",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CyberColors.Teal.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "${archives.size} ไฟล์",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = CyberColors.Teal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (archives.isEmpty()) {
                            "ไฟล์ .xlsx ที่จบงานแล้วจะถูกสำรองไว้อัตโนมัติ"
                        } else {
                            "แตะการ์ดเพื่อเปิดดู · พื้นที่ใช้ไป ${formatArchiveFileSize(totalBytes)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (archives.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(CyberColors.Teal.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = CyberColors.Teal,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = "ยังไม่มีใบรายงานที่จบงานแล้ว",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "เมื่อกดจบงาน ระบบจะสำรองไฟล์ .xlsx เก็บไว้ในคลังนี้ให้อัตโนมัติสูงสุด 30 ไฟล์",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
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
                        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.42f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(CyberColors.Teal)
                            )

                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(CyberColors.Teal.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = null,
                                            tint = CyberColors.Teal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = CyberColors.Cyan.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "DAY ${item.dayNumber}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            ),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CyberColors.Cyan,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.siteName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.workerName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberColors.Teal,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "$shiftTime · ${formatArchiveFileSize(item.fileSizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = dateFmt.format(Date(item.createdAtEpoch)),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = { onShareArchive(item) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = CyberColors.Teal.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 6.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = "แชร์",
                                                tint = CyberColors.Teal,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "แชร์",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = CyberColors.Teal
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = { pendingDelete = item },
                                        shape = RoundedCornerShape(8.dp),
                                        color = CyberColors.Crimson.copy(alpha = 0.14f)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(30.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "ลบไฟล์",
                                                tint = CyberColors.Crimson,
                                                modifier = Modifier.size(15.dp)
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

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("ลบใบรายงานนี้?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("ต้องการลบไฟล์ \"${target.fileName}\" ออกจากคลังใช่ไหม?") },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("ยกเลิก") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDeleteArchive(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Crimson),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("ลบไฟล์", fontWeight = FontWeight.Bold)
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