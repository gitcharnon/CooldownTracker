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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.charnonproject.cooldowntracker.BuildConfig
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.domain.model.AppThemeMode
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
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

    val grantedCount = listOf(
        hasOverlayPermission,
        hasExactAlarmPermission,
        isIgnoringBattery
    ).count { it }
    val allPermissionsReady = grantedCount == 3

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("ตั้งค่าระบบ", fontWeight = FontWeight.ExtraBold)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CyberColors.Teal.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.Bold,
                                color = CyberColors.Teal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ====================================================================
            // 1. SYSTEM HEALTH HUD (ยกขึ้นมาบนสุดเพื่อให้เช็กความพร้อมเครื่องทันที)
            // ====================================================================
            TacticalSectionHeader(
                title = "สถานะสิทธิ์ระบบ",
                tag = if (allPermissionsReady) "READY 3/3" else "ACTION $grantedCount/3",
                tagColor = if (allPermissionsReady) CyberColors.Teal else CyberColors.Amber
            )
            TacticalSettingsCard(
                accentColor = if (allPermissionsReady) CyberColors.Teal else CyberColors.Amber
            ) {
                PermissionStatusRow(
                    title = "แสดงทับแอปอื่น (Overlay)",
                    subtitle = "จำเป็นสำหรับแถบลอยและป๊อปอัปลงยอด",
                    isGranted = hasOverlayPermission,
                    onOpenSettings = { openOverlaySettings(context) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                PermissionStatusRow(
                    title = "ตั้งปลุกตรงเวลาเป๊ะ (Exact Alarm)",
                    subtitle = "ป้องกันระบบหน่วงเวลาแจ้งเตือนรายชั่วโมง",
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                PermissionStatusRow(
                    title = "ทำงานเบื้องหลังไม่จำกัดแบต",
                    subtitle = "ป้องกันเครื่องปิดแถบลอยตอนสลับแอป",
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

            // ====================================================================
            // 2. APPEARANCE (Theme)
            // ====================================================================
            TacticalSectionHeader(
                title = "รูปแบบการแสดงผล",
                tag = "THEME",
                tagColor = CyberColors.Teal
            )
            TacticalSettingsCard {
                Text(
                    text = "โหมดสีของแอป",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val themeOptions = listOf(
                    AppThemeMode.SYSTEM to "ตามระบบ",
                    AppThemeMode.LIGHT to "สว่าง",
                    AppThemeMode.DARK to "มืด"
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    themeOptions.forEach { [mode, label] ->
                        TacticalOptionTile(
                            label = label,
                            selected = state.settings.themeMode == mode,
                            accentColor = CyberColors.Teal,
                            onClick = {
                                viewModel.onIntent(SettingsContract.Intent.ChangeThemeMode(mode))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // ====================================================================
            // 3. ALERTS & AUDIO
            // ====================================================================
            TacticalSectionHeader(
                title = "การแจ้งเตือนและเสียง",
                tag = "AUDIO",
                tagColor = CyberColors.Cyan
            )
            TacticalSettingsCard(accentColor = CyberColors.Cyan) {
                Text(
                    text = "ระยะเวลาแสดงป๊อปอัปทับหน้าจอ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val durationOptions = listOf(
                    3 to "3 วิ",
                    6 to "6 วิ",
                    10 to "10 วิ",
                    0 to "ค้างไว้"
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    durationOptions.forEach { [sec, label] ->
                        TacticalOptionTile(
                            label = label,
                            selected = state.settings.popupDurationSeconds == sec,
                            accentColor = CyberColors.Cyan,
                            useMonospace = sec > 0,
                            onClick = {
                                viewModel.onIntent(SettingsContract.Intent.ChangePopupDuration(sec))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            CyberColors.Cyan.copy(alpha = 0.35f)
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "เสียงที่ใช้ตอนนี้",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = state.settings.alertSoundTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyberColors.Cyan,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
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
                                                    RingtoneManager.getRingtone(context, uri)?.apply {
                                                        play()
                                                    }
                                                isPreviewPlaying = true
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPreviewPlaying) CyberColors.Amber else MaterialTheme.colorScheme.outline
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = if (isPreviewPlaying) "หยุด" else "ฟัง",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPreviewPlaying) CyberColors.Amber else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Button(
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
                                    colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("เลือกเสียง", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                SettingsSwitchRow(
                    title = "การสั่นเตือน",
                    subtitle = "สั่นเตือนเมื่อป๊อปอัปหรือแถบลอยแจ้งเตือนเด้งขึ้น",
                    checked = state.settings.isVibrationEnabled,
                    onCheckedChange = {
                        viewModel.onIntent(SettingsContract.Intent.ToggleVibration(it))
                    }
                )
            }

            // ====================================================================
            // 4. FLOATING SIDEBAR HUD
            // ====================================================================
            TacticalSectionHeader(
                title = "แถบลอยข้างจอ",
                tag = "FLOATING HUD",
                tagColor = CyberColors.Teal
            )
            TacticalSettingsCard {
                SettingsSwitchRow(
                    title = "เปิดใช้งานแถบข้างจอ",
                    subtitle = "แสดงแถบลอยคูลดาวน์และลงยอดทับแอปอื่น",
                    checked = state.settings.isSidebarEnabled,
                    onCheckedChange = {
                        viewModel.onIntent(SettingsContract.Intent.ToggleSidebar(it))
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(
                    text = "ตำแหน่งขอบจอ",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TacticalOptionTile(
                        label = "ขอบซ้าย",
                        selected = state.settings.sidebarSide == SidebarSide.LEFT,
                        accentColor = CyberColors.Teal,
                        onClick = {
                            viewModel.onIntent(
                                SettingsContract.Intent.ChangeSidebarSide(SidebarSide.LEFT)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TacticalOptionTile(
                        label = "ขอบขวา",
                        selected = state.settings.sidebarSide == SidebarSide.RIGHT,
                        accentColor = CyberColors.Teal,
                        onClick = {
                            viewModel.onIntent(
                                SettingsContract.Intent.ChangeSidebarSide(SidebarSide.RIGHT)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val persistedAlpha = state.settings.sidebarCollapsedAlpha.coerceIn(0.3f, 1.0f)
                    var sliderAlpha by remember { mutableFloatStateOf(persistedAlpha) }
                    var isDraggingSlider by remember { mutableStateOf(false) }

                    LaunchedEffect(persistedAlpha) {
                        if (!isDraggingSlider) {
                            sliderAlpha = persistedAlpha
                        }
                    }

                    val percent = (sliderAlpha * 100).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ความเข้มแถบตอนย่อเก็บ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CyberColors.Teal.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "$percent%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = CyberColors.Teal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Slider(
                        value = sliderAlpha,
                        onValueChange = { newValue ->
                            isDraggingSlider = true
                            sliderAlpha = newValue
                        },
                        onValueChangeFinished = {
                            isDraggingSlider = false
                            viewModel.onIntent(
                                SettingsContract.Intent.ChangeSidebarAlpha(sliderAlpha)
                            )
                        },
                        valueRange = 0.3f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = CyberColors.Teal,
                            activeTrackColor = CyberColors.Teal,
                            inactiveTrackColor = CyberColors.Teal.copy(alpha = 0.2f)
                        )
                    )
                }
            }

            // ====================================================================
            // 5. DATA MANAGEMENT
            // ====================================================================
            TacticalSectionHeader(
                title = "จัดการข้อมูล",
                tag = "STORAGE",
                tagColor = CyberColors.Amber
            )
            TacticalSettingsCard(accentColor = CyberColors.Amber) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "ล้างรายการที่เสร็จสิ้นแล้ว",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "มีรายการสถานะเสร็จสิ้น ${state.completedCount} รายการ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        enabled = state.completedCount > 0,
                        onClick = { viewModel.onIntent(SettingsContract.Intent.ClearCompletedTimers) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberColors.Crimson,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("ล้างทั้งหมด", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ====================================================================
            // 6. ABOUT
            // ====================================================================
            TacticalSectionHeader(
                title = "เกี่ยวกับแอป",
                tag = "BUILD",
                tagColor = CyberColors.Teal
            )
            TacticalSettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "CooldownTracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "พัฒนาโดย CharnonProject",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyberColors.Teal,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "© 2026 CharnonProject. All rights reserved.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyberColors.Teal.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "VERSION",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = BuildConfig.VERSION_NAME,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = CyberColors.Teal
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TacticalSectionHeader(
    title: String,
    tag: String,
    tagColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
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
                    .background(tagColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = tagColor.copy(alpha = 0.15f)
        ) {
            Text(
                text = tag,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                ),
                fontWeight = FontWeight.Bold,
                color = tagColor,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun TacticalSettingsCard(
    modifier: Modifier = Modifier,
    accentColor: Color = CyberColors.Teal,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun TacticalOptionTile(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useMonospace: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            accentColor.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = if (useMonospace) FontFamily.Monospace else FontFamily.Default
            ),
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp)
        )
    }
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
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CyberColors.Teal
            )
        )
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onOpenSettings: () -> Unit
) {
    val statusColor = if (isGranted) CyberColors.Teal else CyberColors.Amber

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        if (isGranted) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CyberColors.Teal.copy(alpha = 0.15f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = CyberColors.Teal,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "พร้อม",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyberColors.Teal
                    )
                }
            }
        } else {
            Surface(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(8.dp),
                color = CyberColors.Amber.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, CyberColors.Amber.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = CyberColors.Amber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "เปิดสิทธิ์",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberColors.Amber
                    )
                }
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