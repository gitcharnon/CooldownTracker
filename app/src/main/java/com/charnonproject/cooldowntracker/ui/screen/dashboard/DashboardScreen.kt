package com.charnonproject.cooldowntracker.ui.screen.dashboard

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.core.service.TimerForegroundService
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerContract
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel
import java.util.Locale
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

private val GROUP_COLOR_PALETTE = listOf(
    "#0D9488", // Teal
    "#2563EB", // Blue
    "#7C3AED", // Purple
    "#EA580C", // Orange
    "#DC2626", // Red
    "#16A34A"  // Green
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
    onOpenSettings: () -> Unit = {}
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
                is DashboardContract.Effect.ShowToast -> {}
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
                title = { Text("Cooldown Tracker", fontWeight = FontWeight.Bold) },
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
        floatingActionButton = {
            if (state.selectedGroup != null) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(true)) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("เพิ่มคูลดาวน์") }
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
                    // 2. แถบปุ่มแม่แบบ 1-Tap
                    PresetRow(
                        presets = currentGroup.presets,
                        onLaunchPreset = { presetId ->
                            viewModel.onIntent(DashboardContract.Intent.LaunchPreset(presetId))
                        },
                        onAddPreset = { title, durationMillis ->
                            viewModel.onIntent(
                                DashboardContract.Intent.CreatePreset(
                                    groupId = currentGroup.group.id,
                                    title = title,
                                    durationMillis = durationMillis
                                )
                            )
                        },
                        onDeletePresets = { selectedIds ->
                            viewModel.onIntent(DashboardContract.Intent.DeletePresets(selectedIds))
                        }
                    )

                    // 3. รายการการ์ดตัวจับเวลา
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(currentGroup.timers, key = { it.id }) { timer ->
                            TimerItemCard(
                                timer = timer,
                                nowMillis = nowMillis,
                                onStart = { viewModel.onIntent(DashboardContract.Intent.StartTimer(timer.id)) },
                                onPause = { viewModel.onIntent(DashboardContract.Intent.PauseTimer(timer.id)) },
                                onReset = { viewModel.onIntent(DashboardContract.Intent.ResetTimer(timer.id)) },
                                onDelete = { viewModel.onIntent(DashboardContract.Intent.DeleteTimer(timer.id)) }
                            )
                        }
                    }
                }
            }
        }

        // BottomSheet สำหรับสร้างคูลดาวน์ใหม่
        val activeGroupId = state.selectedGroup?.group?.id
        if (state.isAddSheetVisible && activeGroupId != null) {
            ModalBottomSheet(
                onDismissRequest = {
                    viewModel.onIntent(DashboardContract.Intent.SetAddSheetVisible(false))
                }
            ) {
                AddTimerSheetContent(
                    groupId = activeGroupId,
                    viewModel = editViewModel,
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

    Column(modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSelectionMode) {
                    "เลือกไว้ ${selectedIds.size} รายการ (แตะเพื่อเลือกเพิ่ม/ยกเลิก)"
                } else {
                    "แม่แบบด่วน (แตะเพื่อเริ่ม · กดค้างเพื่อลบ)"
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
private fun TimerItemCard(
    timer: CooldownTimerModel,
    nowMillis: Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit
) {
    val liveRemaining = remember(timer, nowMillis) {
        if (timer.status == TimerStatus.RUNNING && timer.targetEndTimeEpoch != null) {
            max(0L, timer.targetEndTimeEpoch - nowMillis)
        } else {
            timer.remainingMillis
        }
    }

    val progress = if (timer.totalDurationMillis > 0) {
        (liveRemaining.toFloat() / timer.totalDurationMillis.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = 6.dp
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(timer.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = formatDuration(liveRemaining),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (timer.isAutoRepeat) {
                    Text(
                        text = "วนซ้ำอัตโนมัติ (รอบที่ ${timer.repeatCount + 1})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Row {
                if (timer.status == TimerStatus.RUNNING) {
                    FilledTonalIconButton(onClick = onPause) {
                        Text("II", fontWeight = FontWeight.Bold)
                    }
                } else {
                    FilledIconButton(onClick = onStart) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Start")
                    }
                }
                IconButton(onClick = onReset) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                }
            }
        }
    }
}

@Composable
private fun AddTimerSheetContent(
    groupId: Long,
    viewModel: EditTimerViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.effect.collectLatest { effect ->
            if (effect is EditTimerContract.Effect.DismissSheet) onDismiss()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("สร้างรายการคูลดาวน์ใหม่", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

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
            onClick = { viewModel.onIntent(EditTimerContract.Intent.SubmitSave(groupId)) },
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