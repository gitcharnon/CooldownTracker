/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.settings

import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.BuildConfig
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.domain.model.AppThemeMode
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasExactAlarmPermission by remember { mutableStateOf(checkExactAlarmPermission(context)) }
    var isIgnoringBattery by remember { mutableStateOf(checkBatteryOptimization(context)) }
    var showClearArchivesConfirm by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
        hasExactAlarmPermission = checkExactAlarmPermission(context)
        isIgnoringBattery = checkBatteryOptimization(context)
    }

    var previewRingtone by remember { mutableStateOf<Ringtone?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            previewRingtone?.stop()
            previewRingtone = null
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri = result.data?.getParcelableExtra(
                RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                Uri::class.java
            )
            val title = if (pickedUri != null) {
                runCatching {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "เสียงที่เลือก"
            } else {
                "เสียงเริ่มต้นของระบบ"
            }
            previewRingtone?.stop()
            isPreviewPlaying = false
            viewModel.onIntent(
                SettingsContract.Intent.ChangeAlertSound(
                    pickedUri?.toString(),
                    title
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effect.collectLatest { effect ->
            when (effect) {
                SettingsContract.Effect.StartSidebar -> {
                    if (Settings.canDrawOverlays(context)) {
                        OverlaySidebarService.start(context)
                    } else {
                        openOverlaySettings(context)
                    }
                }

                SettingsContract.Effect.StopSidebar -> {
                    OverlaySidebarService.stop(context)
                }

                is SettingsContract.Effect.ShowToast -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ตั้งค่า", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "กลับ")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // หมวด 0: รูปแบบสีและธีม (Appearance)
            SettingsSectionTitle("รูปแบบการแสดงผล (Theme)")
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("โหมดสีของแอป", style = MaterialTheme.typography.titleSmall)
                    val themeOptions = listOf(
                        AppThemeMode.SYSTEM to "ตามระบบ",
                        AppThemeMode.LIGHT to "สว่าง",
                        AppThemeMode.DARK to "มืด"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        themeOptions.forEach { (mode, label) ->
                            FilterChip(
                                selected = state.settings.themeMode == mode,
                                onClick = {
                                    viewModel.onIntent(SettingsContract.Intent.ChangeThemeMode(mode))
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // หมวด 1: การแจ้งเตือนและเสียง
            SettingsSectionTitle("การแจ้งเตือนและเสียง")
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "ระยะเวลาแสดงป๊อปอัปทับหน้าจอ",
                        style = MaterialTheme.typography.titleSmall
                    )
                    val durationOptions =
                        listOf(3 to "3 วิ", 6 to "6 วิ", 10 to "10 วิ", 0 to "ค้างไว้")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        durationOptions.forEach { (sec, label) ->
                            FilterChip(
                                selected = state.settings.popupDurationSeconds == sec,
                                onClick = {
                                    viewModel.onIntent(
                                        SettingsContract.Intent.ChangePopupDuration(
                                            sec
                                        )
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    HorizontalDivider()

                    SettingsSwitchRow(
                        title = "เสียงแจ้งเตือน",
                        subtitle = "เล่นเสียงแจ้งเตือนเมื่อครบเวลาคูลดาวน์หรือรอบลงยอด",
                        checked = state.settings.isSoundEnabled,
                        onCheckedChange = {
                            if (!it) {
                                previewRingtone?.stop()
                                isPreviewPlaying = false
                            }
                            viewModel.onIntent(SettingsContract.Intent.ToggleSound(it))
                        }
                    )

                    if (state.settings.isSoundEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "เสียงที่ใช้ตอนนี้",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    text = state.settings.alertSoundTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        if (isPreviewPlaying) {
                                            previewRingtone?.stop()
                                            isPreviewPlaying = false
                                        } else {
                                            val uri = state.settings.alertSoundUri?.toUri()
                                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                            runCatching {
                                                previewRingtone?.stop()
                                                previewRingtone =
                                                    RingtoneManager.getRingtone(context, uri)
                                                        ?.apply {
                                                            play()
                                                        }
                                                isPreviewPlaying = true
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(
                                        horizontal = 10.dp,
                                        vertical = 4.dp
                                    )
                                ) {
                                    Text(if (isPreviewPlaying) "หยุด" else "ฟัง")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        previewRingtone?.stop()
                                        isPreviewPlaying = false
                                        val existingUri = state.settings.alertSoundUri?.toUri()
                                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                                        val pickerIntent =
                                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                                                    RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM
                                                )
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_TITLE,
                                                    "เลือกเสียงแจ้งเตือน"
                                                )
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,
                                                    true
                                                )
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,
                                                    false
                                                )
                                                putExtra(
                                                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                                    existingUri
                                                )
                                            }
                                        ringtonePickerLauncher.launch(pickerIntent)
                                    },
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                        vertical = 4.dp
                                    )
                                ) {
                                    Text("เลือกเสียง")
                                }
                            }
                        }
                    }

                    SettingsSwitchRow(
                        title = "การสั่นเตือน",
                        subtitle = "สั่นเตือนเมื่อป๊อปอัปหรือแถบลอยแจ้งเตือนเด้งขึ้น",
                        checked = state.settings.isVibrationEnabled,
                        onCheckedChange = {
                            viewModel.onIntent(
                                SettingsContract.Intent.ToggleVibration(
                                    it
                                )
                            )
                        }
                    )
                }
            }

            // หมวด 2: แถบลอยข้างจอ (Floating Sidebar)
            SettingsSectionTitle("แถบลอยข้างจอ (Floating Sidebar)")
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsSwitchRow(
                        title = "เปิดใช้งานแถบข้างจอ",
                        subtitle = "แสดงแท็บคูลดาวน์ทับแอปอื่นขณะเล่นเกม",
                        checked = state.settings.isSidebarEnabled,
                        onCheckedChange = {
                            viewModel.onIntent(
                                SettingsContract.Intent.ToggleSidebar(
                                    it
                                )
                            )
                        }
                    )

                    HorizontalDivider()

                    Text("ตำแหน่งขอบจอ", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.settings.sidebarSide == SidebarSide.LEFT,
                            onClick = {
                                viewModel.onIntent(
                                    SettingsContract.Intent.ChangeSidebarSide(
                                        SidebarSide.LEFT
                                    )
                                )
                            },
                            label = { Text("ขอบซ้าย") }
                        )
                        FilterChip(
                            selected = state.settings.sidebarSide == SidebarSide.RIGHT,
                            onClick = {
                                viewModel.onIntent(
                                    SettingsContract.Intent.ChangeSidebarSide(
                                        SidebarSide.RIGHT
                                    )
                                )
                            },
                            label = { Text("ขอบขวา") }
                        )
                    }

                    Column {
                        val sliderState = rememberSliderState(
                            value = state.settings.sidebarCollapsedAlpha,
                            trackRange = 0.3f..1.0f
                        )

                        // อัปเดตค่าใน sliderState หากค่าจาก ViewModel/State เปลี่ยนแปลงจากภายนอก
                        LaunchedEffect(state.settings.sidebarCollapsedAlpha) {
                            if (sliderState.value != state.settings.sidebarCollapsedAlpha) {
                                sliderState.value = state.settings.sidebarCollapsedAlpha
                            }
                        }

                        val percent = (sliderState.value * 100).roundToInt()
                        Text(
                            text = "ความเข้มแถบตอนย่อเก็บ: $percent%",
                            style = MaterialTheme.typography.titleSmall
                        )

                        Slider(
                            state = sliderState,
                            onValueChange = { sliderState.value = it },
                            onValueChangeFinished = {
                                viewModel.onIntent(
                                    SettingsContract.Intent.ChangeSidebarAlpha(sliderState.value)
                                )
                            }
                        )
                    }
                }
            }

            // หมวด 3: สถานะสิทธิ์ระบบ (System Health)
            SettingsSectionTitle("สถานะสิทธิ์ระบบ (ป้องกันแอปโดนปิด)")
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PermissionStatusRow(
                        title = "แสดงทับแอปอื่น (Overlay)",
                        isGranted = hasOverlayPermission,
                        onOpenSettings = { openOverlaySettings(context) }
                    )
                    HorizontalDivider()
                    PermissionStatusRow(
                        title = "ตั้งปลุกตรงเวลาเป๊ะ (Exact Alarm)",
                        isGranted = hasExactAlarmPermission,
                        onOpenSettings = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    "package:${context.packageName}".toUri()
                                )
                            )
                        }
                    )
                    HorizontalDivider()
                    PermissionStatusRow(
                        title = "ทำงานเบื้องหลังไม่จำกัดแบต",
                        isGranted = isIgnoringBattery,
                        onOpenSettings = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    "package:${context.packageName}".toUri()
                                )
                            )
                        }
                    )
                }
            }

            // หมวด 4: จัดการข้อมูล
            SettingsSectionTitle("จัดการข้อมูล")
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "ล้างรายการที่เสร็จสิ้นแล้ว",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "มีรายการสถานะเสร็จสิ้น ${state.completedCount} รายการ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            enabled = state.completedCount > 0,
                            onClick = { viewModel.onIntent(SettingsContract.Intent.ClearCompletedTimers) }
                        ) {
                            Text("ล้างทั้งหมด")
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "ล้างคลังใบรายงานเก่า (Field Survey)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (state.archiveCount > 0) {
                                    "เก็บไว้ ${state.archiveCount} ไฟล์ (${formatArchiveBytes(state.archiveTotalBytes)})"
                                } else {
                                    "ยังไม่มีไฟล์รายงานในคลัง"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            enabled = state.archiveCount > 0,
                            onClick = { showClearArchivesConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("ล้างคลังไฟล์")
                        }
                    }
                }
            }

            SettingsSectionTitle("เกี่ยวกับแอป")
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "CooldownTracker · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "พัฒนาโดย CharnonProject",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "© 2026 CharnonProject. All rights reserved.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showClearArchivesConfirm) {
        AlertDialog(
            onDismissRequest = { showClearArchivesConfirm = false },
            title = { Text("ยืนยันล้างคลังใบรายงาน?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "ไฟล์รายงานที่จบงานแล้วทั้งหมด ${state.archiveCount} ไฟล์ " +
                            "(${formatArchiveBytes(state.archiveTotalBytes)}) จะถูกลบออกจากเครื่องถาวร"
                )
            },
            dismissButton = {
                TextButton(onClick = { showClearArchivesConfirm = false }) {
                    Text("ยกเลิก")
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        showClearArchivesConfirm = false
                        viewModel.onIntent(SettingsContract.Intent.ClearSurveyArchives)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("ลบทั้งหมด", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

private fun formatArchiveBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    isGranted: Boolean,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = if (isGranted) "✓ พร้อมใช้งาน" else "✕ ยังไม่ได้เปิดสิทธิ์",
                style = MaterialTheme.typography.bodySmall,
                color = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        if (!isGranted) {
            OutlinedButton(onClick = onOpenSettings) {
                Text("เปิดสิทธิ์")
            }
        }
    }
}

private fun openOverlaySettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            "package:${context.packageName}".toUri()
        )
    )
}

private fun checkExactAlarmPermission(context: Context): Boolean {
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return am.canScheduleExactAlarms()
}

private fun checkBatteryOptimization(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}