/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.surveydashboard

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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.charnonproject.cooldowntracker.data.excel.ParsedSurveyFileInfo
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelReader
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.ShiftPreset
import com.charnonproject.cooldowntracker.domain.model.SurveyRole
import com.charnonproject.cooldowntracker.ui.components.DigitalWheelTimePickerDialog
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

internal enum class SetupStep {
    WELCOME,
    CREATE_NEW_REPORT,
    SCANNING,
    CONFIGURE
}

internal data class InvalidTemplateAlert(
    val fileName: String,
    val reason: String
)

internal data class SetupWizardDraft(
    val currentStep: SetupStep = SetupStep.WELCOME,
    val scanningFileName: String = "",
    val parsedInfo: ParsedSurveyFileInfo? = null,
    val invalidTemplateAlert: InvalidTemplateAlert? = null,
    val workerName: String = "",
    val deviceCode: String = "",
    val dayNumber: Int? = null,
    val defaultRole: SurveyRole = SurveyRole.ROLE_12H,
    val selectedPreset: ShiftPreset? = null,
    val isCustomTimeSelected: Boolean = false,
    val startHour: Int = 6,
    val startMinute: Int = 30,
    val durationHours: Int = 8,
    val lateMinutes: Int = 0,
    val lateRemark: String = "",
    val showTimeWheel: Boolean = false,
    val showConfirmStartDialog: Boolean = false
)

@Composable
internal fun SurveySetupWizard(
    draft: SetupWizardDraft,
    onUpdateDraft: ((SetupWizardDraft) -> SetupWizardDraft) -> Unit,
    modifier: Modifier = Modifier,
    archiveCount: Int = 0,
    onOpenArchive: () -> Unit = {},
    excelReader: SurveyExcelReader = koinInject(),
    excelExporter: SurveyExcelExporter = koinInject(),
    settingsPreferences: AppSettingsPreferences = koinInject(),
    onStartShift: (SurveyDashboardContract.Intent.StartSession) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val workerProfileHistory by settingsPreferences.workerProfileHistory.collectAsState(initial = emptyList())

    var isCreatingReport by remember { mutableStateOf(false) }
    var isWorkerFieldFocused by remember { mutableStateOf(false) }

    val currentStep = draft.currentStep
    val scanningFileName = draft.scanningFileName
    val parsedInfo = draft.parsedInfo
    val workerName = draft.workerName
    val deviceCode = draft.deviceCode
    val dayNumber = draft.dayNumber
    val defaultRole = draft.defaultRole
    val selectedPreset = draft.selectedPreset
    val isCustomTimeSelected = draft.isCustomTimeSelected
    val startHour = draft.startHour
    val startMinute = draft.startMinute
    val durationHours = draft.durationHours
    val lateMinutes = draft.lateMinutes
    val minuteOffset = if (startMinute == 0) 0 else 30
    val lateRemark = draft.lateRemark
    val showTimeWheel = draft.showTimeWheel
    val showConfirmStartDialog = draft.showConfirmStartDialog

    BackHandler(enabled = currentStep != SetupStep.WELCOME && currentStep != SetupStep.SCANNING) {
        onUpdateDraft { it.copy(currentStep = SetupStep.WELCOME) }
    }

    val selectableRoles = remember {
        listOf(SurveyRole.ROLE_12H, SurveyRole.ROLE_8H)
    }

    val suggestedRole: SurveyRole? = remember(parsedInfo, dayNumber) {
        val day = dayNumber ?: return@remember null
        parsedInfo?.let { info ->
            val raw = if (day == 1) info.suggestedDay1Role else info.suggestedDay2Role
            if (raw in selectableRoles) raw else SurveyRole.ROLE_12H
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveSetupFileName(context, uri)
            if (!fileName.endsWith(".xlsx", ignoreCase = true)) {
                val reason = if (fileName.endsWith(".xls", ignoreCase = true)) {
                    "ไม่รองรับไฟล์ .xls รุ่นเก่า กรุณาบันทึกเป็นไฟล์ .xlsx ก่อนนำเข้า"
                } else {
                    "ไฟล์นี้ไม่ใช่ไฟล์ Excel (.xlsx) กรุณาเลือกไฟล์ใบรายงานสำรวจ (.xlsx)"
                }
                onUpdateDraft {
                    it.copy(invalidTemplateAlert = InvalidTemplateAlert(fileName, reason))
                }
                return@rememberLauncherForActivityResult
            }

            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val previousStep = currentStep
            onUpdateDraft {
                it.copy(
                    scanningFileName = fileName,
                    invalidTemplateAlert = null,
                    currentStep = SetupStep.SCANNING
                )
            }

            scope.launch {
                val readResult = excelReader.readTemplateInfo(uri, fileName)
                delay(650L.milliseconds)
                readResult.onSuccess { info ->
                    val suggested =
                        if (info.suggestedDayNumber == 1) info.suggestedDay1Role else info.suggestedDay2Role
                    val resolvedRole =
                        if (suggested in selectableRoles) suggested else SurveyRole.ROLE_12H
                    onUpdateDraft {
                        it.copy(
                            parsedInfo = info,
                            invalidTemplateAlert = null,
                            dayNumber = info.suggestedDayNumber,
                            defaultRole = resolvedRole,
                            selectedPreset = null,
                            isCustomTimeSelected = false,
                            lateMinutes = 0,
                            currentStep = SetupStep.CONFIGURE
                        )
                    }
                }.onFailure { err ->
                    val message = err.message?.takeIf { it.isNotBlank() }
                        ?: "ไฟล์นี้ไม่ตรงกับแบบฟอร์มใบรายงานสำรวจ กรุณาเลือกไฟล์รายงานของงานให้ถูกต้อง"
                    onUpdateDraft {
                        it.copy(
                            currentStep = previousStep,
                            invalidTemplateAlert = InvalidTemplateAlert(fileName, message)
                        )
                    }
                }
            }
        }
    }

    fun launchFilePicker() {
        filePicker.launch(
            arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel"
            )
        )
    }

    draft.invalidTemplateAlert?.let { alert ->
        InvalidTemplateFileDialog(
            alert = alert,
            onPickAnotherFile = {
                onUpdateDraft { it.copy(invalidTemplateAlert = null) }
                launchFilePicker()
            },
            onDismiss = {
                onUpdateDraft { it.copy(invalidTemplateAlert = null) }
            }
        )
    }

    when (currentStep) {
        SetupStep.WELCOME -> {
            WelcomeDropzoneStep(
                archiveCount = archiveCount,
                onOpenArchive = onOpenArchive,
                modifier = modifier,
                onPickFile = ::launchFilePicker,
                onCreateNewReport = {
                    onUpdateDraft { it.copy(currentStep = SetupStep.CREATE_NEW_REPORT) }
                },
                onSkipWithoutFile = {
                    onUpdateDraft {
                        it.copy(
                            parsedInfo = null,
                            dayNumber = null,
                            selectedPreset = null,
                            isCustomTimeSelected = false,
                            lateMinutes = 0,
                            currentStep = SetupStep.CONFIGURE
                        )
                    }
                }
            )
        }

        SetupStep.CREATE_NEW_REPORT -> {
            SurveyCreateReportStep(
                isCreating = isCreatingReport,
                onBack = { onUpdateDraft { it.copy(currentStep = SetupStep.WELCOME) } },
                onCreateReport = { req ->
                    scope.launch {
                        isCreatingReport = true
                        val result = excelExporter.createNewReportFromAsset(req)
                        isCreatingReport = false
                        result.onSuccess { [uri, fileName] ->
                            val createdInfo = ParsedSurveyFileInfo(
                                fileUri = uri.toString(),
                                fileName = fileName,
                                siteCode = req.siteCode.trim().ifEmpty { "-" },
                                siteName = req.siteName.trim().ifEmpty { "-" },
                                targetPoint = req.targetPoint.trim().ifEmpty { "-" },
                                pedestrianType = req.pedestrianType.trim().ifEmpty { "-" },
                                vehicleType = req.vehicleType.trim().ifEmpty { "-" },
                                leaderName = req.leaderName.trim().ifEmpty { "-" },
                                day1Date = req.day1Date.trim().ifEmpty { "-" },
                                day2Date = req.day2Date.trim().ifEmpty { "-" },
                                suggestedDayNumber = 1,
                                suggestedDay1Role = SurveyRole.ROLE_12H,
                                suggestedDay2Role = SurveyRole.ROLE_12H,
                                existingCellMap = emptyMap()
                            )
                            onUpdateDraft {
                                it.copy(
                                    parsedInfo = createdInfo,
                                    dayNumber = 1,
                                    defaultRole = SurveyRole.ROLE_12H,
                                    selectedPreset = null,
                                    isCustomTimeSelected = false,
                                    lateMinutes = 0,
                                    currentStep = SetupStep.CONFIGURE
                                )
                            }
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                "สร้างไฟล์ไม่สำเร็จ: ${err.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                modifier = modifier
            )
        }

        SetupStep.SCANNING -> {
            ScanningFileStep(
                fileName = scanningFileName,
                modifier = modifier
            )
        }

        SetupStep.CONFIGURE -> {
            val hasSelectedShift = selectedPreset != null || isCustomTimeSelected
            val maxLateMinutes = ((durationHours - 1) * 60).coerceAtLeast(0)
            val safeLateMinutes = lateMinutes.coerceIn(0, maxLateMinutes)

            val totalActualStartMinutes = (startHour * 60) + startMinute + safeLateMinutes
            val actualStartHour = (totalActualStartMinutes / 60) % 24
            val actualStartMinute = totalActualStartMinutes % 60
            val endHour = (startHour + durationHours) % 24

            val startStr = String.format(Locale.US, "%02d:%02d", actualStartHour, actualStartMinute)
            val endStr = String.format(Locale.US, "%02d:%02d", endHour, startMinute)
            val excelTimeRangeStr = String.format(
                Locale.US,
                "%02d.%02d-%02d.%02d",
                actualStartHour,
                actualStartMinute,
                endHour,
                startMinute
            )

            val trimmedWorkerQuery = workerName.trim()
            val autocompleteSuggestions = remember(workerProfileHistory, trimmedWorkerQuery) {
                if (trimmedWorkerQuery.isEmpty()) {
                    emptyList()
                } else {
                    workerProfileHistory.filter {
                        it.name.contains(trimmedWorkerQuery, ignoreCase = true) &&
                                !it.name.equals(trimmedWorkerQuery, ignoreCase = true)
                    }
                }
            }

            Column(
                modifier = modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SiteBriefingCard(
                    info = parsedInfo,
                    onChangeFile = ::launchFilePicker
                )

                TacticalWizardCard(
                    title = "ผู้ปฏิบัติงาน & วันที่ลงข้อมูล",
                    tag = "CREW & DAY",
                    accentColor = CyberColors.Teal
                ) {

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = workerName,
                            onValueChange = { value -> onUpdateDraft { it.copy(workerName = value) } },
                            label = { Text("ชื่อ-นามสกุล") },
                            placeholder = {
                                Text(
                                    text = "ระบุชื่อ-นามสกุล",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = 0.55f
                                    )
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.5f)
                                .onFocusChanged { isWorkerFieldFocused = it.isFocused }
                        )
                        OutlinedTextField(
                            value = deviceCode,
                            onValueChange = { value -> onUpdateDraft { it.copy(deviceCode = value) } },
                            label = { Text("เลขเครื่อง") },
                            placeholder = {
                                Text(
                                    text = "เลขเครื่องA",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = 0.55f
                                    )
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (trimmedWorkerQuery.isEmpty() && workerProfileHistory.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(workerProfileHistory.take(4)) { saved ->
                                val chipText = if (saved.deviceCode.isNotBlank()) {
                                    "${saved.name} (${saved.deviceCode})"
                                } else {
                                    saved.name
                                }
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        onUpdateDraft {
                                            it.copy(
                                                workerName = saved.name,
                                                deviceCode = saved.deviceCode.ifBlank { it.deviceCode }
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            chipText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "ลบประวัติชื่อ",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    scope.launch {
                                                        settingsPreferences.removeWorkerProfileFromHistory(
                                                            saved.name
                                                        )
                                                    }
                                                }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (isWorkerFieldFocused && autocompleteSuggestions.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                autocompleteSuggestions.take(5)
                                    .forEachIndexed { idx, suggestion ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onUpdateDraft {
                                                        it.copy(
                                                            workerName = suggestion.name,
                                                            deviceCode = suggestion.deviceCode.ifBlank { it.deviceCode }
                                                        )
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Person,
                                                    contentDescription = null,
                                                    tint = CyberColors.Teal,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = suggestion.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (suggestion.deviceCode.isNotBlank()) {
                                                    Text(
                                                        text = suggestion.deviceCode,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = FontFamily.Monospace
                                                        ),
                                                        color = CyberColors.Teal,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        settingsPreferences.removeWorkerProfileFromHistory(
                                                            suggestion.name
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "ลบชื่อนี้",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (idx < autocompleteSuggestions.take(5).lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                    alpha = 0.4f
                                                )
                                            )
                                        }
                                    }
                            }
                        }
                    }

                    Text(
                        text = if (parsedInfo != null) {
                            "ปฏิบัติงานวันที่ (ไฮไลต์วันที่ยังลงยอดไม่ครบ)"
                        } else {
                            "ปฏิบัติงานวันที่ (กรุณาเลือก)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val d1Label = parsedInfo?.day1Date?.takeIf { it != "-" }
                            ?.let { "วันที่ 1 ($it)" } ?: "วันที่ 1"
                        val d2Label = parsedInfo?.day2Date?.takeIf { it != "-" }
                            ?.let { "วันที่ 2 ($it)" } ?: "วันที่ 2"

                        DaySelectButton(
                            label = d1Label,
                            selected = dayNumber == 1,
                            onClick = {
                                onUpdateDraft { cur ->
                                    val recRole = cur.parsedInfo?.suggestedDay1Role
                                        ?.takeIf { it in selectableRoles }
                                    cur.copy(
                                        dayNumber = 1,
                                        defaultRole = recRole ?: cur.defaultRole
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        DaySelectButton(
                            label = d2Label,
                            selected = dayNumber == 2,
                            onClick = {
                                onUpdateDraft { cur ->
                                    val recRole = cur.parsedInfo?.suggestedDay2Role
                                        ?.takeIf { it in selectableRoles }
                                    cur.copy(
                                        dayNumber = 2,
                                        defaultRole = recRole ?: cur.defaultRole
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "เลือกช่องลงข้อมูล (แนะนำช่องว่างจาก ชม. ล่าสุด)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        selectableRoles.forEach { role ->
                            val isSelected = defaultRole == role
                            val isRecommended = suggestedRole == role
                            Surface(
                                onClick = { onUpdateDraft { it.copy(defaultRole = role) } },
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isSelected -> CyberColors.Teal.copy(alpha = 0.20f)
                                    isRecommended -> CyberColors.Teal.copy(alpha = 0.08f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.8.dp else 1.dp,
                                    color = when {
                                        isSelected -> CyberColors.Teal
                                        isRecommended -> CyberColors.Teal.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        vertical = 10.dp,
                                        horizontal = 6.dp
                                    ),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = role.shortLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) CyberColors.Teal else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isRecommended) "ว่าง · แนะนำ" else role.displayName.substringAfter(
                                            "("
                                        ).removeSuffix(")"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = if (isRecommended) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isRecommended) CyberColors.Teal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                TacticalWizardCard(
                    title = "ผลัดเวลาทำงาน (กรุณาเลือก)",
                    tag = "SHIFT",
                    accentColor = CyberColors.Cyan
                ) {

                    val shiftOptions: List<ShiftPreset?> = remember {
                        ShiftPreset.entries.map<ShiftPreset, ShiftPreset?> { it } + null
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        shiftOptions.chunked(3).forEach { rowOptions ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                rowOptions.forEach { preset ->
                                    val isSelected = if (preset == null) {
                                        isCustomTimeSelected
                                    } else {
                                        selectedPreset == preset
                                    }
                                    val titleText =
                                        preset?.label?.substringBefore("(")?.trim()
                                            ?: "เลือกเวลาเอง"
                                    val subText = if (preset == null) {
                                        "แตะเพื่อตั้งเวลา"
                                    } else {
                                        val pEndHour =
                                            (preset.startHour + preset.durationHours) % 24
                                        String.format(
                                            Locale.US,
                                            "%02d:%02d-%02d:%02d",
                                            preset.startHour,
                                            preset.startMinute,
                                            pEndHour,
                                            preset.startMinute
                                        )
                                    }

                                    Surface(
                                        onClick = {
                                            if (preset == null) {
                                                onUpdateDraft { it.copy(showTimeWheel = true) }
                                            } else {
                                                onUpdateDraft {
                                                    it.copy(
                                                        selectedPreset = preset,
                                                        isCustomTimeSelected = false,
                                                        startHour = preset.startHour,
                                                        startMinute = preset.startMinute,
                                                        durationHours = preset.durationHours,
                                                        lateMinutes = 0
                                                    )
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) {
                                            CyberColors.Teal.copy(alpha = 0.20f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                CyberColors.Teal
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            }
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(
                                                horizontal = 6.dp,
                                                vertical = 6.dp
                                            ),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = titleText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                color = if (isSelected) CyberColors.Teal else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = if (preset == null) FontFamily.Default else FontFamily.Monospace
                                                ),
                                                fontSize = 10.sp,
                                                color = if (isSelected) {
                                                    CyberColors.Teal.copy(alpha = 0.9f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowOptions.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (hasSelectedShift) {
                        LateArrivalStepper(
                            lateMinutes = safeLateMinutes,
                            maxLateMinutes = maxLateMinutes,
                            excelTimePreview = excelTimeRangeStr,
                            onDecrease = {
                                onUpdateDraft {
                                    it.copy(lateMinutes = (safeLateMinutes - 30).coerceAtLeast(0))
                                }
                            },
                            onIncrease = {
                                onUpdateDraft {
                                    it.copy(
                                        lateMinutes = (safeLateMinutes + 30).coerceAtMost(maxLateMinutes)
                                    )
                                }
                            }
                        )
                    }

                    Surface(
                        onClick = { onUpdateDraft { it.copy(showTimeWheel = true) } },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(
                            width = 1.2.dp,
                            color = if (hasSelectedShift) {
                                CyberColors.Teal.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = if (hasSelectedShift) {
                                        "เริ่มผลัด (แตะเพื่อตั้งเวลา/จำนวนชั่วโมง)"
                                    } else {
                                        "กรุณาเลือกผลัดด้านบน หรือแตะเพื่อตั้งเวลาเอง"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasSelectedShift) CyberColors.Teal else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (hasSelectedShift) startStr else "--:--",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasSelectedShift) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.5f
                                            )
                                        }
                                    )
                                    Text(
                                        text = "➔",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (hasSelectedShift) CyberColors.Teal else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (hasSelectedShift) endStr else "--:--",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "ตั้งเวลา",
                                tint = if (hasSelectedShift) CyberColors.Teal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasSelectedShift) {
                                Text(
                                    text = "ระยะเวลา: $durationHours ชม.",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "ลงยอดทุกนาทีที่ :${
                                        minuteOffset.toString().padStart(2, '0')
                                    }",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = CyberColors.Teal
                                )
                            } else {
                                Text(
                                    text = "ยังไม่ได้เลือกผลัดเวลาทำงาน",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = lateRemark,
                        onValueChange = { value -> onUpdateDraft { it.copy(lateRemark = value) } },
                        label = { Text("หมายเหตุเริ่มผลัด (ไม่บังคับ)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onUpdateDraft { it.copy(currentStep = SetupStep.WELCOME) } },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                    ) {
                        Text(
                            text = "กลับ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            if (dayNumber == null) {
                                Toast.makeText(
                                    context,
                                    "กรุณาเลือกวันที่ปฏิบัติงาน",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            if (!hasSelectedShift) {
                                Toast.makeText(
                                    context,
                                    "กรุณาเลือกผลัดเวลาทำงาน",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            onUpdateDraft { it.copy(showConfirmStartDialog = true) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(3f)
                            .height(54.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "เริ่มผลัด",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }

            if (showConfirmStartDialog && dayNumber != null) {
                val selectedDay = dayNumber!!
                val info = parsedInfo
                val shiftLabel = selectedPreset?.label?.substringBefore("(")?.trim() ?: "กำหนดเอง"
                val dayDateStr = if (selectedDay == 1) info?.day1Date else info?.day2Date
                val dayDisplay =
                    dayDateStr?.takeIf { it != "-" }?.let { "วันที่ $selectedDay ($it)" }
                        ?: "วันที่ $selectedDay"

                ConfirmStartShiftDialog(
                    fileName = info?.fileName,
                    workerName = workerName,
                    deviceCode = deviceCode,
                    shiftSummary = "$shiftLabel เริ่ม $excelTimeRangeStr",
                    lateMinutes = safeLateMinutes,
                    dayDisplay = dayDisplay,
                    onBack = { onUpdateDraft { it.copy(showConfirmStartDialog = false) } },
                    onConfirm = {
                        onUpdateDraft { it.copy(showConfirmStartDialog = false) }
                        val autoLateNote = if (safeLateMinutes > 0) {
                            "สาย ${formatLateDuration(safeLateMinutes)}"
                        } else {
                            ""
                        }
                        val combinedRemark = listOf(autoLateNote, lateRemark.trim())
                            .filter { it.isNotEmpty() }
                            .joinToString(" · ")

                        onStartShift(
                            SurveyDashboardContract.Intent.StartSession(
                                siteCode = info?.siteCode?.takeIf { it != "-" } ?: "SITE-01",
                                siteName = info?.siteName?.takeIf { it != "-" } ?: "ไซต์หน้างาน",
                                workerName = workerName,
                                deviceCode = deviceCode,
                                dayNumber = selectedDay,
                                defaultRole = defaultRole,
                                startHour = startHour,
                                startMinute = startMinute,
                                durationHours = durationHours,
                                minuteOffset = minuteOffset,
                                lateRemark = combinedRemark,
                                lateMinutes = safeLateMinutes,
                                templateFileUri = info?.fileUri,
                                templateFileName = info?.fileName,
                                existingCellMap = info?.existingCellMap.orEmpty()
                            )
                        )
                    }
                )
            }
        }
    }

    if (showTimeWheel) {
        DigitalWheelTimePickerDialog(
            title = "ตั้งเวลาผลัดเอง",
            initialHour = startHour,
            initialMinute = startMinute,
            initialDurationHours = durationHours,
            onDismiss = { onUpdateDraft { it.copy(showTimeWheel = false) } },
            onConfirm = { h, m, dur ->
                onUpdateDraft {
                    it.copy(
                        selectedPreset = null,
                        isCustomTimeSelected = true,
                        startHour = h,
                        startMinute = m,
                        durationHours = dur,
                        lateMinutes = 0,
                        showTimeWheel = false
                    )
                }
            }
        )
    }
}

@Composable
private fun TacticalWizardCard(
    title: String,
    tag: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            .height(16.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accentColor)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun LateArrivalStepper(
    lateMinutes: Int,
    maxLateMinutes: Int,
    excelTimePreview: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    val isLate = lateMinutes > 0
    val accent = if (isLate) CyberColors.Amber else CyberColors.Teal

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isLate) {
            CyberColors.Amber.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (isLate) 1.4.dp else 1.dp,
            color = if (isLate) CyberColors.Amber.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "เข้างานสาย (เพิ่มทีละ 30 นาที)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isLate) {
                        "สาย ${formatLateDuration(lateMinutes)} · ลงไฟล์ $excelTimePreview"
                    } else {
                        "ตรงเวลา · ลงไฟล์ $excelTimePreview"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    fontWeight = if (isLate) FontWeight.ExtraBold else FontWeight.Normal,
                    color = if (isLate) CyberColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onDecrease,
                    enabled = lateMinutes > 0,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "ลดเวลามาสาย",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = if (isLate) formatLateDuration(lateMinutes) else "0 นาที",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isLate) CyberColors.Amber else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .widthIn(min = 62.dp)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                FilledTonalIconButton(
                    onClick = onIncrease,
                    enabled = lateMinutes + 30 <= maxLateMinutes,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "เพิ่มเวลามาสาย",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfirmStartShiftDialog(
    fileName: String?,
    workerName: String,
    deviceCode: String,
    shiftSummary: String,
    lateMinutes: Int,
    dayDisplay: String,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onBack,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(CyberColors.Teal)
                )
                Text(
                    text = "ตรวจสอบข้อมูลก่อนเริ่มผลัด",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConfirmDetailRow(
                        label = "ไฟล์รายงาน",
                        value = fileName ?: "ยังไม่เชื่อมไฟล์",
                        valueColor = if (fileName != null) CyberColors.Teal else CyberColors.Amber
                    )
                    ConfirmDetailRow(
                        label = "ผู้ปฏิบัติงาน",
                        value = workerName.trim().ifEmpty { "-" }
                    )
                    ConfirmDetailRow(
                        label = "เลขเครื่อง",
                        value = deviceCode.trim().ifEmpty { "-" }
                    )
                    ConfirmDetailRow(
                        label = "เข้าผลัด",
                        value = shiftSummary,
                        valueColor = CyberColors.Cyan
                    )
                    if (lateMinutes > 0) {
                        ConfirmDetailRow(
                            label = "มาสาย",
                            value = "สาย ${formatLateDuration(lateMinutes)}",
                            valueColor = CyberColors.Amber
                        )
                    }
                    ConfirmDetailRow(
                        label = "วันที่",
                        value = dayDisplay
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("ย้อนกลับ")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("ยืนยันเริ่มผลัด", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ConfirmDetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatLateDuration(minutes: Int): String {
    if (minutes <= 0) return "0 นาที"
    val hrs = minutes / 60
    val mins = minutes % 60
    return when {
        hrs == 0 -> "$mins นาที"
        mins == 0 -> "$hrs ชม."
        else -> "$hrs ชม. $mins นาที"
    }
}

@Composable
private fun WelcomeDropzoneStep(
    archiveCount: Int,
    onOpenArchive: () -> Unit,
    modifier: Modifier = Modifier,
    onPickFile: () -> Unit,
    onCreateNewReport: () -> Unit,
    onSkipWithoutFile: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onOpenArchive,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = CyberColors.Teal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "คลังใบรายงาน",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (archiveCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CyberColors.Teal.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "$archiveCount",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = CyberColors.Teal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CyberColors.Teal.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(CyberColors.Teal)
                    )
                    Text(
                        text = "SURVEY PRO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberColors.Teal
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 4.dp, vertical = 12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "FIELD SURVEY COMMAND",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = CyberColors.Teal,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "พร้อมเริ่มผลัดบันทึกยอดหน้างาน",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "นำเข้าไฟล์รายงาน (.xlsx) จากเครื่องหรือ LINE เพื่อดึงข้อมูลไซต์และแนะนำช่องว่างให้อัตโนมัติ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Surface(
                    onClick = onPickFile,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(
                        width = 1.8.dp,
                        brush = Brush.linearGradient(listOf(CyberColors.Teal, CyberColors.Cyan))
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        CyberColors.Teal.copy(alpha = 0.16f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(CyberColors.Teal.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = null,
                                tint = CyberColors.Teal,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "แตะเพื่อนำเข้าไฟล์งาน (.xlsx)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "รองรับไฟล์รายงานที่รับต่อจากผลัดก่อนทาง LINE",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyberColors.Teal.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "อ่านไซต์อัตโนมัติ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberColors.Teal,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CyberColors.Cyan.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "แนะนำช่องว่าง",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberColors.Cyan,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onCreateNewReport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberColors.Teal.copy(alpha = 0.16f),
                        contentColor = CyberColors.Teal
                    ),
                    border = BorderStroke(1.3.dp, CyberColors.Teal.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "สร้างใบรายงานใหม่ (.xlsx)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                TextButton(onClick = onSkipWithoutFile) {
                    Text(
                        text = "ข้าม · เริ่มผลัดแบบยังไม่ใช้ไฟล์ต้นฉบับ",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanningFileStep(
    fileName: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.2.dp, CyberColors.Teal.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = CyberColors.Teal.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "SCANNING .XLSX",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberColors.Teal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                CircularProgressIndicator(
                    color = CyberColors.Teal,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(54.dp)
                )
                Text(
                    text = "กำลังอ่านข้อมูลจากไฟล์รายงาน...",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = CyberColors.Cyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SiteBriefingCard(
    info: ParsedSurveyFileInfo?,
    onChangeFile: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.2.dp, CyberColors.Teal.copy(alpha = 0.55f)),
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
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = null,
                            tint = CyberColors.Teal,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = info?.fileName ?: "ยังไม่ได้ใส่ไฟล์งาน (.xlsx)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        onClick = onChangeFile,
                        shape = RoundedCornerShape(8.dp),
                        color = CyberColors.Teal.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (info != null) "เปลี่ยนไฟล์" else "ใส่ไฟล์",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyberColors.Teal,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        BriefingRow("รหัสจับตัวเลข", info?.siteCode ?: "-", highlight = true)
                        BriefingRow("ชื่อไซต์", info?.siteName ?: "-")
                        BriefingRow("ชื่อหัวหน้าทีม", info?.leaderName ?: "-")
                        BriefingRow(
                            "วันที่",
                            if (info != null) "วันที่ 1: ${info.day1Date}  ·  วันที่ 2: ${info.day2Date}" else "-"
                        )
                        BriefingRow("รูปแบบจับคน", info?.pedestrianType ?: "-")
                        BriefingRow("รูปแบบจับรถ", info?.vehicleType ?: "-")
                    }
                }
            }
        }
    }
}

@Composable
private fun BriefingRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (highlight) FontFamily.Monospace else FontFamily.Default
            ),
            fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (highlight) CyberColors.Cyan else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DaySelectButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CyberColors.Teal.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) CyberColors.Teal else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                color = if (selected) CyberColors.Teal else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun resolveSetupFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "report.xlsx"
            }
        }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "report.xlsx"
}

@Composable
internal fun InvalidTemplateFileDialog(
    alert: InvalidTemplateAlert,
    onPickAnotherFile: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "ไม่สามารถนำเข้าไฟล์นี้ได้",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = alert.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = alert.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "รองรับเฉพาะไฟล์แบบฟอร์มใบรายงานสำรวจ (.xlsx) ของงานเท่านั้น",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onPickAnotherFile,
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("เลือกไฟล์ใหม่", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ยกเลิก")
            }
        }
    )
}