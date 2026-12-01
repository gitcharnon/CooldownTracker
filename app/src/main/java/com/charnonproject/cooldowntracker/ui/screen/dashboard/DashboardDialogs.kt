/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerGroupModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerContract
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerViewModel
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.flow.collectLatest

private val GROUP_COLOR_PALETTE = listOf(
    "#0D9488", // Teal
    "#2563EB", // Blue
    "#7C3AED", // Purple
    "#EA580C", // Orange
    "#DC2626", // Red
    "#16A34A"  // Green
)

internal data class SheetGroupOption(
    val id: Long,
    val name: String,
    val colorHex: String,
    val presets: List<TimerPresetModel>
)

internal fun parseHexColor(hex: String): Color =
    runCatching { Color(hex.toColorInt()) }
        .getOrDefault(CyberColors.Teal)

@Composable
internal fun GroupEditorDialog(
    initialGroup: TimerGroupModel?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, colorHex: String) -> Unit,
    onDelete: () -> Unit = {}
) {
    val isEditMode = initialGroup != null
    var name by remember { mutableStateOf(initialGroup?.name.orEmpty()) }
    var selectedColor by remember {
        mutableStateOf(initialGroup?.colorHex ?: GROUP_COLOR_PALETTE.first())
    }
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
                    label = { Text("ชื่อกลุ่ม") },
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
                                        Modifier.border(
                                            3.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape
                                        )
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

@Composable
internal fun AddTimerSheetContent(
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
    var selectedGroupId by remember(initialGroupId) { mutableLongStateOf(initialGroupId) }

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
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "เพิ่มคูลดาวน์ใหม่",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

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

@Composable
internal fun EditTimerDialog(
    timer: CooldownTimerModel,
    onDismiss: () -> Unit,
    onSave: (title: String, durationMillis: Long, isAutoRepeat: Boolean) -> Unit
) {
    val totalSec = timer.totalDurationMillis / 1000L
    var title by remember(timer.id) { mutableStateOf(timer.title) }
    var hours by remember(timer.id) { mutableStateOf((totalSec / 3600L).toString()) }
    var minutes by remember(timer.id) { mutableStateOf(((totalSec % 3600L) / 60L).toString()) }
    var seconds by remember(timer.id) { mutableStateOf((totalSec % 60L).toString()) }
    var isAutoRepeat by remember(timer.id) { mutableStateOf(timer.isAutoRepeat) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("แก้ไขคูลดาวน์") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("ชื่อรายการ") },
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isAutoRepeat,
                        onCheckedChange = { isAutoRepeat = it }
                    )
                    Text(
                        "วนซ้ำอัตโนมัติ (Auto-repeat)",
                        style = MaterialTheme.typography.bodyMedium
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
                    val totalMillis = ((h * 3600L) + (m * 60L) + s) * 1000L
                    if (title.isNotBlank() && totalMillis > 0L) {
                        onSave(title.trim(), totalMillis, isAutoRepeat)
                    }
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
                                            selectedIds = if (isSelected) selectedIds - preset.id else selectedIds + preset.id
                                        } else {
                                            onLaunchPreset(preset.id)
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - preset.id else selectedIds + preset.id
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
                    label = { Text("ชื่อแม่แบบ") },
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