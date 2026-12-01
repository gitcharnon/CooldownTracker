/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.screen.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

data class SidebarGroupInfo(
    val id: Long,
    val name: String,
    val colorHex: String,
    val presets: List<TimerPresetModel>
)

data class SidebarTimerItem(
    val timer: CooldownTimerModel,
    val groupId: Long,
    val groupName: String,
    val groupColorHex: String
)

private fun parseSidebarHexColor(hex: String): Color =
    runCatching { Color(hex.toColorInt()) }
        .getOrDefault(CyberColors.Teal)

@Composable
fun CooldownSidebarContent(
    groups: List<SidebarGroupInfo>,
    timers: List<SidebarTimerItem>,
    sidebarSide: SidebarSide,
    collapsedAlpha: Float,
    onDragY: (Float) -> Unit,
    onToggleInputMode: (Boolean) -> Unit,
    onQuickCreateTimer: (groupId: Long, title: String, totalMillis: Long, savePreset: Boolean) -> Unit,
    onStartTimer: (Long) -> Unit,
    onPauseTimer: (Long) -> Unit,
    onLaunchPreset: (Long) -> Unit,
    onOpenApp: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    var isAddingMode by remember { mutableStateOf(false) }
    var selectedFilterGroupId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(groups) {
        if (selectedFilterGroupId != null && groups.none { it.id == selectedFilterGroupId }) {
            selectedFilterGroupId = null
        }
    }

    LaunchedEffect(isAddingMode, isExpanded) {
        onToggleInputMode(isExpanded && isAddingMode)
    }

    val nowMillis by produceState(initialValue = System.currentTimeMillis(), key1 = isExpanded) {
        if (isExpanded) {
            while (true) {
                value = System.currentTimeMillis()
                delay(250L.milliseconds)
            }
        }
    }

    val visibleTimers = remember(timers, selectedFilterGroupId) {
        if (selectedFilterGroupId == null) timers
        else timers.filter { it.groupId == selectedFilterGroupId }
    }

    val runningCount = timers.count { it.timer.status == TimerStatus.RUNNING }

    val panelShape = if (sidebarSide == SidebarSide.LEFT) {
        RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    }

    if (!isExpanded) {
        val baseHandleColor = if (runningCount > 0) CyberColors.TealDark else Color(0xFF1A365D)
        Box(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDragY(dragAmount.y)
                    }
                }
                .clip(panelShape)
                .background(baseHandleColor.copy(alpha = collapsedAlpha))
                .clickable { isExpanded = true }
                .padding(horizontal = 10.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (runningCount > 0) "⏱ $runningCount" else "⏱",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    Surface(
        shape = panelShape,
        color = CyberColors.HudBg,
        border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.45f)),
        tonalElevation = 8.dp,
        modifier = Modifier
            .width(292.dp)
            .heightIn(max = 470.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        isAddingMode = false
                        isExpanded = false
                        onOpenApp()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Text(
                        text = "⛶",
                        color = CyberColors.Neon,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.width(4.dp))

                Text(
                    text = if (isAddingMode) "เพิ่มคูลดาวน์ด่วน" else "กำลังทำงาน (${visibleTimers.size})",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        isAddingMode = false
                        isExpanded = false
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Text(
                        text = "−",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!isAddingMode && groups.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                ) {
                    item {
                        SidebarGroupChip(
                            label = "ทั้งหมด",
                            dotColor = null,
                            selected = selectedFilterGroupId == null,
                            onClick = { selectedFilterGroupId = null }
                        )
                    }
                    items(groups, key = { it.id }) { group ->
                        SidebarGroupChip(
                            label = group.name,
                            dotColor = parseSidebarHexColor(group.colorHex),
                            selected = selectedFilterGroupId == group.id,
                            onClick = { selectedFilterGroupId = group.id }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(8.dp))

            if (isAddingMode) {
                QuickAddTimerForm(
                    groups = groups,
                    initialGroupId = selectedFilterGroupId ?: groups.firstOrNull()?.id,
                    onCancel = { isAddingMode = false },
                    onLaunchPreset = { presetId ->
                        onLaunchPreset(presetId)
                        isAddingMode = false
                    },
                    onSaveAndStart = { groupId, title, totalMillis, savePreset ->
                        onQuickCreateTimer(groupId, title, totalMillis, savePreset)
                        isAddingMode = false
                    }
                )
            } else {
                if (visibleTimers.isEmpty()) {
                    Text(
                        text = if (selectedFilterGroupId == null) {
                            "ไม่มีงานที่กำลังเดินเวลาหรือพักอยู่"
                        } else {
                            "ไม่มีงานที่กำลังนับในกลุ่มนี้"
                        },
                        color = CyberColors.HudMutedText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        items(visibleTimers, key = { it.timer.id }) { item ->
                            val timer = item.timer
                            val isRunning = timer.status == TimerStatus.RUNNING
                            val groupColor = parseSidebarHexColor(item.groupColorHex)
                            val liveRemaining =
                                if (isRunning && timer.targetEndTimeEpoch != null) {
                                    max(0L, timer.targetEndTimeEpoch - nowMillis)
                                } else {
                                    timer.remainingMillis
                                }

                            val containerBg = if (isRunning) {
                                groupColor.copy(alpha = 0.16f)
                            } else {
                                Color(0xFF451A03).copy(alpha = 0.65f)
                            }
                            val timeColor =
                                if (isRunning) CyberColors.Neon else Color(0xFFFCD34D)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(containerBg)
                                    .border(
                                        width = 1.dp,
                                        color = groupColor.copy(alpha = if (isRunning) 0.55f else 0.30f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(groupColor)
                                )

                                Spacer(Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = timer.title,
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (selectedFilterGroupId == null) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = groupColor.copy(alpha = 0.25f)
                                            ) {
                                                Text(
                                                    text = item.groupName,
                                                    color = Color.White.copy(alpha = 0.9f),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(
                                                        horizontal = 5.dp,
                                                        vertical = 1.dp
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = formatDuration(liveRemaining),
                                        color = timeColor,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(Modifier.width(6.dp))

                                if (isRunning) {
                                    FilledTonalIconButton(
                                        onClick = { onPauseTimer(timer.id) },
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = groupColor.copy(alpha = 0.28f),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Pause,
                                            contentDescription = "Pause",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    FilledIconButton(
                                        onClick = { onStartTimer(timer.id) },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = groupColor,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Start",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = { isAddingMode = true },
                    enabled = groups.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "เพิ่มคูลดาวน์ด่วน",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarGroupChip(
    label: String,
    dotColor: Color?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val activeBorder = dotColor ?: CyberColors.Neon
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) activeBorder.copy(alpha = 0.26f) else CyberColors.HudSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) activeBorder else Color.White.copy(alpha = 0.12f)
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                color = if (selected) Color.White else Color(0xFFCBD5E1),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickAddTimerForm(
    groups: List<SidebarGroupInfo>,
    initialGroupId: Long?,
    onCancel: () -> Unit,
    onLaunchPreset: (Long) -> Unit,
    onSaveAndStart: (groupId: Long, title: String, totalMillis: Long, savePreset: Boolean) -> Unit
) {
    var selectedGroupId by remember(initialGroupId, groups) {
        mutableStateOf(initialGroupId ?: groups.firstOrNull()?.id)
    }
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("10") }
    var seconds by remember { mutableStateOf("0") }
    var savePreset by remember { mutableStateOf(false) }

    val selectedGroup = remember(groups, selectedGroupId) {
        groups.find { it.id == selectedGroupId } ?: groups.firstOrNull()
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = CyberColors.Neon,
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = CyberColors.Neon,
        unfocusedLabelColor = CyberColors.HudMutedText
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (groups.isNotEmpty()) {
            Text(
                text = "เลือกกลุ่ม",
                color = CyberColors.HudMutedText,
                style = MaterialTheme.typography.labelSmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(groups, key = { it.id }) { group ->
                    SidebarGroupChip(
                        label = group.name,
                        dotColor = parseSidebarHexColor(group.colorHex),
                        selected = group.id == selectedGroup?.id,
                        onClick = { selectedGroupId = group.id }
                    )
                }
            }
        }

        val groupPresets = selectedGroup?.presets.orEmpty()
        if (groupPresets.isNotEmpty()) {
            Text(
                text = "แม่แบบด่วน (แตะเพื่อเริ่มทันที)",
                color = CyberColors.Neon,
                style = MaterialTheme.typography.labelSmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(groupPresets, key = { it.id }) { preset ->
                    Surface(
                        onClick = { onLaunchPreset(preset.id) },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF134E4A),
                        border = BorderStroke(1.dp, CyberColors.Neon.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "▶ ${preset.title}",
                            color = CyberColors.Neon,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("ชื่องาน", style = MaterialTheme.typography.labelSmall) },
            singleLine = true,
            colors = textFieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = hours,
                onValueChange = { hours = it.filter(Char::isDigit).take(2) },
                label = { Text("ชม.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = minutes,
                onValueChange = { minutes = it.filter(Char::isDigit).take(2) },
                label = { Text("นาที") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = seconds,
                onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                label = { Text("วิ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = textFieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { savePreset = !savePreset }
        ) {
            Checkbox(checked = savePreset, onCheckedChange = { savePreset = it })
            Text(
                "บันทึกเป็นแม่แบบด่วน",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("ยกเลิก", color = CyberColors.HudMutedText)
            }
            Button(
                onClick = {
                    val targetGroupId = selectedGroup?.id ?: return@Button
                    val h = hours.toLongOrNull() ?: 0L
                    val m = minutes.toLongOrNull() ?: 0L
                    val s = seconds.toLongOrNull() ?: 0L
                    val total = ((h * 3600) + (m * 60) + s) * 1000L
                    if (title.isNotBlank() && total > 0L) {
                        onSaveAndStart(targetGroupId, title.trim(), total, savePreset)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal),
                modifier = Modifier.weight(1f)
            ) {
                Text("เริ่มเลย", color = Color.White)
            }
        }
    }
}