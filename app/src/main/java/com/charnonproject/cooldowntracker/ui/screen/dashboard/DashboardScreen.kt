package com.charnonproject.cooldowntracker.ui.screen.dashboard

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.core.service.TimerForegroundService
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerContract
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown

private val GROUP_COLOR_PALETTE = listOf(
    "#0D9488", // Teal
    "#2563EB", // Blue
    "#7C3AED", // Purple
    "#EA580C", // Orange
    "#DC2626", // Red
    "#16A34A"  // Green
)

private data class SheetGroupOption(
    val id: Long,
    val name: String,
    val colorHex: String,
    val presets: List<TimerPresetModel>
)

private fun parseHexColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }
        .getOrDefault(Color(0xFF0D9488))

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
                // 1. แถบเลือกกลุ่ม (Classic Underline Tab · แตะเพื่อสลับ · กดค้างเพื่อแก้ไข/ลบ)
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
                                            onLongClick = {
                                                editingGroup = groupDetail.group
                                            }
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
                    // เรียงการ์ดที่เสร็จสิ้น (COMPLETED) ขึ้นบนสุดอัตโนมัติ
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

                    // แถบคำใบ้การปัด 1 บรรทัด (แสดงเฉพาะเมื่อมีรายการ)
                    if (sortedTimers.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 4.dp, start = 16.dp, end = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ปัดขวาเพื่อแก้ไข ➔   ·   ⬅ ปัดซ้ายเพื่อลบ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                letterSpacing = 0.3.sp
                            )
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

                    // 2. รายการการ์ดตัวจับเวลา (Cyber HUD)
                    if (sortedTimers.isNotEmpty()) {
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
                                    onEdit = {
                                        Toast.makeText(
                                            context,
                                            "แก้ไข \"${timer.title}\" (กำลังพัฒนา)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onDelete = { viewModel.onIntent(DashboardContract.Intent.DeleteTimer(timer.id)) },
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }

        // BottomSheet สำหรับสร้างคูลดาวน์ใหม่ (รวมเลือกกลุ่ม + แม่แบบด่วน Preset)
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

            ModalBottomSheet(
                onDismissRequest = {
                    viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(false))
                }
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

        // Dialog สร้างกลุ่มใหม่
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

        // Dialog แก้ไข / ลบกลุ่มเดิม (เมื่อกดค้างที่กลุ่ม)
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
    }
}

@Composable
private fun CyberBottomActionBar(
    onAddClick: () -> Unit
) {
    val cyberTeal = Color(0xFF14B8A6)
    val cyberCyan = Color(0xFF06B6D4)

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                color = cyberTeal.copy(alpha = 0.25f),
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
                        brush = Brush.horizontalGradient(listOf(cyberTeal, cyberCyan))
                    ),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    cyberTeal.copy(alpha = 0.22f),
                                    cyberCyan.copy(alpha = 0.16f)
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
                            tint = cyberTeal,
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

@Composable
private fun GroupEditorDialog(
    initialGroup: TimerGroupModel?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, colorHex: String) -> Unit,
    onDelete: () -> Unit = {}
) {
    val isEditMode = initialGroup != null
    var name by remember { mutableStateOf(initialGroup?.name.orEmpty()) }
    var selectedColor by remember { mutableStateOf(initialGroup?.colorHex ?: GROUP_COLOR_PALETTE.first()) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("ยืนยันการลบกลุ่ม") },
            text = {
                Text("ต้องการลบกลุ่ม \"${initialGroup?.name}\" ใช่ไหม? รายการคูลดาวน์และแม่แบบทั้งหมดในกลุ่มนี้จะถูกลบไปด้วย")
            },
            confirmButton = {
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("ลบกลุ่ม")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("ยกเลิก") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditMode) "แก้ไขกลุ่ม" else "สร้างกลุ่มใหม่") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("ชื่อกลุ่ม (เช่น ชื่อเกม หรืองาน)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("สีประจำกลุ่ม", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GROUP_COLOR_PALETTE.forEach { hex ->
                        val isSelected = hex.equals(selectedColor, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else Modifier
                                )
                                .clickable { selectedColor = hex }
                        )
                    }
                }

                if (isEditMode && canDelete) {
                    HorizontalDivider()
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ลบกลุ่มนี้")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) onSave(name.trim(), selectedColor)
                }
            ) {
                Text("บันทึก")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetRow(
    presets: List<TimerPresetModel>,
    onLaunchPreset: (Long) -> Unit,
    onAddPreset: (title: String, durationMillis: Long) -> Unit,
    onDeletePresets: (Set<Long>) -> Unit
) {
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showAddPresetDialog by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty()

    LaunchedEffect(presets) {
        val validIds = presets.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSelectionMode) {
                    "เลือกไว้ ${selectedIds.size} รายการ (แตะเพื่อเลือกเพิ่ม/ยกเลิก)"
                } else {
                    "แม่แบบด่วน (แตะเพื่อเริ่มทันที · กดค้างเพื่อลบ)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelectionMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isSelectionMode) {
                TextButton(
                    onClick = { selectedIds = emptySet() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("ยกเลิก", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (presets.isEmpty()) {
                    item {
                        Text(
                            text = "ยังไม่มีแม่แบบ กด + ด้านขวาเพื่อเพิ่ม",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(presets, key = { it.id }) { preset ->
                        val isSelected = preset.id in selectedIds
                        val bgColor = if (isSelected) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                        val contentColor = if (isSelected) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }

                        Surface(
                            color = bgColor,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (isSelected) {
                                                selectedIds - preset.id
                                            } else {
                                                selectedIds + preset.id
                                            }
                                        } else {
                                            onLaunchPreset(preset.id)
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) {
                                            selectedIds - preset.id
                                        } else {
                                            selectedIds + preset.id
                                        }
                                    }
                                )
                        ) {
                            Text(
                                text = "${if (isSelected) "✓ " else ""}${preset.title} (${formatDuration(preset.defaultDurationMillis)})",
                                color = contentColor,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            if (isSelectionMode) {
                FilledIconButton(
                    onClick = {
                        onDeletePresets(selectedIds)
                        selectedIds = emptySet()
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "ลบแม่แบบที่เลือก")
                }
            } else {
                FilledTonalIconButton(
                    onClick = { showAddPresetDialog = true },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "เพิ่มแม่แบบด่วน")
                }
            }
        }
    }

    if (showAddPresetDialog) {
        AddPresetDialog(
            onDismiss = { showAddPresetDialog = false },
            onConfirm = { title, totalMillis ->
                onAddPreset(title, totalMillis)
                showAddPresetDialog = false
            }
        )
    }
}

@Composable
private fun AddPresetDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, durationMillis: Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("30") }
    var seconds by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("เพิ่มแม่แบบด่วน") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("ชื่อแม่แบบ (เช่น วิจัยสกิล)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = hours,
                        onValueChange = { hours = it.filter(Char::isDigit).take(2) },
                        label = { Text("ชม.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { minutes = it.filter(Char::isDigit).take(2) },
                        label = { Text("นาที") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                        label = { Text("วิ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = hours.toLongOrNull() ?: 0L
                    val m = minutes.toLongOrNull() ?: 0L
                    val s = seconds.toLongOrNull() ?: 0L
                    val totalMillis = ((h * 3600) + (m * 60) + s) * 1000L
                    if (title.isNotBlank() && totalMillis > 0L) {
                        onConfirm(title.trim(), totalMillis)
                    }
                }
            ) {
                Text("เพิ่ม")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        }
    )
}

@Composable
private fun AddTimerSheetContent(
    groups: List<SheetGroupOption>,
    initialGroupId: Long,
    viewModel: EditTimerViewModel,
    onLaunchPreset: (presetId: Long, targetGroupId: Long) -> Unit,
    onAddPreset: (groupId: Long, title: String, durationMillis: Long) -> Unit,
    onDeletePresets: (Set<Long>) -> Unit,
    onGroupSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selectedGroupId by remember(initialGroupId) { mutableStateOf(initialGroupId) }

    val selectedGroup = remember(groups, selectedGroupId) {
        groups.find { it.id == selectedGroupId } ?: groups.firstOrNull()
    }

    LaunchedEffect(Unit) {
        viewModel.effect.collectLatest { effect ->
            if (effect is EditTimerContract.Effect.DismissSheet) onDismiss()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("เพิ่มคูลดาวน์ใหม่", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // 1. เลือกกลุ่มปลายทาง
        if (groups.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "เลือกกลุ่ม",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(groups, key = { it.id }) { group ->
                        val isSelected = group.id == selectedGroup?.id
                        val groupColor = parseHexColor(group.colorHex)
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedGroupId = group.id },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(groupColor)
                                )
                            },
                            label = { Text(group.name) }
                        )
                    }
                }
            }
        }

        // 2. แม่แบบด่วน (Preset) ของกลุ่มที่เลือก
        if (selectedGroup != null) {
            PresetRow(
                presets = selectedGroup.presets,
                onLaunchPreset = { presetId -> onLaunchPreset(presetId, selectedGroup.id) },
                onAddPreset = { title, durationMillis ->
                    onAddPreset(selectedGroup.id, title, durationMillis)
                },
                onDeletePresets = onDeletePresets
            )
            HorizontalDivider()
        }

        // 3. ฟอร์มกรอกคูลดาวน์เอง
        OutlinedTextField(
            value = state.title,
            onValueChange = { viewModel.onIntent(EditTimerContract.Intent.ChangeTitle(it)) },
            label = { Text("ชื่องานวิจัย / กิจกรรม") },
            isError = state.titleError != null,
            supportingText = state.titleError?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.hours,
                onValueChange = { viewModel.onIntent(EditTimerContract.Intent.ChangeHours(it)) },
                label = { Text("ชั่วโมง") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.minutes,
                onValueChange = { viewModel.onIntent(EditTimerContract.Intent.ChangeMinutes(it)) },
                label = { Text("นาที") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.seconds,
                onValueChange = { viewModel.onIntent(EditTimerContract.Intent.ChangeSeconds(it)) },
                label = { Text("วินาที") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.isAutoRepeat,
                onCheckedChange = { viewModel.onIntent(EditTimerContract.Intent.ToggleAutoRepeat) }
            )
            Text("เริ่มนับรอบถัดไปอัตโนมัติเมื่อหมดเวลา (Auto-repeat)")
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.saveAsPreset,
                onCheckedChange = { viewModel.onIntent(EditTimerContract.Intent.ToggleSaveAsPreset) }
            )
            Text("บันทึกเป็นแม่แบบด่วน (1-Tap Preset)")
        }

        Button(
            onClick = {
                val targetId = selectedGroup?.id ?: initialGroupId
                onGroupSelected(targetId)
                viewModel.onIntent(EditTimerContract.Intent.SubmitSave(targetId))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("บันทึก")
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}