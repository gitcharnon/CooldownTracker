/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.dashboard

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.core.service.TimerForegroundService
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerViewModel
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = koinViewModel(),
    editViewModel: EditTimerViewModel = koinViewModel(),
    openAddSheetOnLaunch: Boolean = false,
    onConsumeOpenAddSheet: () -> Unit = {},
    onRequestOverlayPermission: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onModeChange: (AppMode) -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<TimerGroupModel?>(null) }
    var editingTimer by remember { mutableStateOf<CooldownTimerModel?>(null) }

    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(200L.milliseconds)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effect.collectLatest { effect ->
            when (effect) {
                DashboardContract.Effect.StartForegroundMonitor -> {
                    TimerForegroundService.startService(context)
                }
                DashboardContract.Effect.RequestOverlayPermission -> {
                    onRequestOverlayPermission()
                }
                DashboardContract.Effect.StopSidebar -> {
                    OverlaySidebarService.stop(context)
                }
                is DashboardContract.Effect.ShowToast -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(state.isSidebarEnabled) {
        if (state.isSidebarEnabled && !OverlaySidebarService.isRunning) {
            if (android.provider.Settings.canDrawOverlays(context)) {
                OverlaySidebarService.start(context)
            }
        }
    }

    LaunchedEffect(openAddSheetOnLaunch) {
        if (openAddSheetOnLaunch) {
            viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(true))
            onConsumeOpenAddSheet()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    ModeSwitcherDropdown(
                        activeMode = AppMode.COOLDOWN,
                        onModeSelected = onModeChange
                    )
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text("Sidebar", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = state.isSidebarEnabled,
                            onCheckedChange = {
                                viewModel.onIntent(DashboardContract.Intent.ToggleSidebar(it))
                            }
                        )
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Default.Settings, contentDescription = "ตั้งค่า")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (state.selectedGroup != null) {
                CyberBottomActionBar(
                    onAddClick = {
                        viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(true))
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.groups.isEmpty() && !state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(
                        onClick = {
                            viewModel.onIntent(
                                DashboardContract.Intent.CreateQuickGroup("Game & Work", "#0D9488")
                            )
                        }
                    ) {
                        Text("+ สร้างกลุ่มเริ่มต้น")
                    }
                }
            } else {
                // 1. แถบเลือกกลุ่ม
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            items(state.groups, key = { it.group.id }) { groupDetail ->
                                val isSelected = groupDetail.group.id == state.selectedGroup?.group?.id
                                val groupColor = parseHexColor(groupDetail.group.colorHex)

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(IntrinsicSize.Max)
                                        .combinedClickable(
                                            onClick = {
                                                viewModel.onIntent(
                                                    DashboardContract.Intent.SelectGroup(groupDetail.group.id)
                                                )
                                            },
                                            onLongClick = { editingGroup = groupDetail.group }
                                        )
                                        .padding(top = 10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) groupColor else groupColor.copy(alpha = 0.45f)
                                                )
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = groupDetail.group.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }

                                    Spacer(Modifier.height(4.dp))

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(if (isSelected) groupColor else Color.Transparent)
                                    )
                                }
                            }
                        }

                        IconButton(onClick = { showCreateGroupDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "เพิ่มกลุ่ม",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }

                val currentGroup = state.selectedGroup
                if (currentGroup != null) {
                    val sortedTimers = remember(currentGroup.timers) {
                        currentGroup.timers.sortedBy { timer ->
                            when (timer.status) {
                                TimerStatus.COMPLETED -> 0
                                TimerStatus.RUNNING -> 1
                                TimerStatus.PAUSED -> 2
                                TimerStatus.IDLE -> 3
                            }
                        }
                    }

                    if (sortedTimers.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 4.dp, start = 16.dp, end = 16.dp),
                            horizontalArrangement = Arrangement.Absolute.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ปัดขวาเพื่อแก้ไข ➔",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                letterSpacing = 0.3.sp
                            )
                            Text(
                                text = "   ·   ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                letterSpacing = 0.3.sp
                            )
                            Text(
                                text = "⬅ ปัดซ้ายเพื่อลบ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                letterSpacing = 0.3.sp
                            )
                        }

                        // 2. รายการการ์ดตัวจับเวลา
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 16.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(sortedTimers, key = { it.id }) { timer ->
                                CyberTimerCard(
                                    timer = timer,
                                    nowMillis = nowMillis,
                                    onStart = { viewModel.onIntent(DashboardContract.Intent.StartTimer(timer.id)) },
                                    onPause = { viewModel.onIntent(DashboardContract.Intent.PauseTimer(timer.id)) },
                                    onReset = { viewModel.onIntent(DashboardContract.Intent.ResetTimer(timer.id)) },
                                    onEdit = { editingTimer = timer },
                                    onDelete = { viewModel.onIntent(DashboardContract.Intent.DeleteTimer(timer.id)) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "ยังไม่มีรายการคูลดาวน์ในกลุ่มนี้\nกดปุ่ม \"เพิ่มคูลดาวน์ใหม่\" ด้านล่างเพื่อเริ่ม หรือเลือกจากแม่แบบด่วน",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // BottomSheet สร้างคูลดาวน์ใหม่
        val activeGroupId = state.selectedGroup?.group?.id
        if (state.isAddSheetVisible && activeGroupId != null) {
            val sheetGroups = remember(state.groups) {
                state.groups.map { detail ->
                    SheetGroupOption(
                        id = detail.group.id,
                        name = detail.group.name,
                        colorHex = detail.group.colorHex,
                        presets = detail.presets
                    )
                }
            }

            val addSheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
            )
            ModalBottomSheet(
                onDismissRequest = {
                    viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(false))
                },
                sheetState = addSheetState
            ) {
                AddTimerSheetContent(
                    groups = sheetGroups,
                    initialGroupId = activeGroupId,
                    viewModel = editViewModel,
                    onLaunchPreset = { presetId, targetGroupId ->
                        viewModel.onIntent(DashboardContract.Intent.SelectGroup(targetGroupId))
                        viewModel.onIntent(DashboardContract.Intent.LaunchPreset(presetId))
                        viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(false))
                    },
                    onAddPreset = { groupId, title, durationMillis ->
                        viewModel.onIntent(
                            DashboardContract.Intent.CreatePreset(
                                groupId = groupId,
                                title = title,
                                durationMillis = durationMillis
                            )
                        )
                    },
                    onDeletePresets = { selectedIds ->
                        viewModel.onIntent(DashboardContract.Intent.DeletePresets(selectedIds))
                    },
                    onGroupSelected = { targetGroupId ->
                        viewModel.onIntent(DashboardContract.Intent.SelectGroup(targetGroupId))
                    },
                    onDismiss = {
                        viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(false))
                    }
                )
            }
        }

        if (showCreateGroupDialog) {
            GroupEditorDialog(
                initialGroup = null,
                canDelete = false,
                onDismiss = { showCreateGroupDialog = false },
                onSave = { name, colorHex ->
                    viewModel.onIntent(DashboardContract.Intent.CreateQuickGroup(name, colorHex))
                    showCreateGroupDialog = false
                }
            )
        }

        editingGroup?.let { group ->
            GroupEditorDialog(
                initialGroup = group,
                canDelete = state.groups.size > 1,
                onDismiss = { editingGroup = null },
                onSave = { name, colorHex ->
                    viewModel.onIntent(
                        DashboardContract.Intent.UpdateGroup(
                            group.copy(name = name, colorHex = colorHex)
                        )
                    )
                    editingGroup = null
                },
                onDelete = {
                    viewModel.onIntent(DashboardContract.Intent.DeleteGroup(group.id))
                    editingGroup = null
                }
            )
        }

        editingTimer?.let { timer ->
            EditTimerDialog(
                timer = timer,
                onDismiss = { editingTimer = null },
                onSave = { title, totalMillis, isAutoRepeat ->
                    viewModel.onIntent(
                        DashboardContract.Intent.UpdateTimer(
                            timerId = timer.id,
                            title = title,
                            totalDurationMillis = totalMillis,
                            isAutoRepeat = isAutoRepeat
                        )
                    )
                    editingTimer = null
                }
            )
        }
    }
}

@Composable
private fun CyberBottomActionBar(
    onAddClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                color = CyberColors.Teal.copy(alpha = 0.25f),
                thickness = 1.dp
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 1.2.dp,
                        brush = Brush.horizontalGradient(listOf(CyberColors.Teal, CyberColors.Cyan))
                    ),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    CyberColors.Teal.copy(alpha = 0.22f),
                                    CyberColors.Cyan.copy(alpha = 0.16f)
                                )
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = CyberColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "เพิ่มคูลดาวน์ใหม่",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = 0.4.sp
                        )
                    }
                }
            }
        }
    }
}

fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}