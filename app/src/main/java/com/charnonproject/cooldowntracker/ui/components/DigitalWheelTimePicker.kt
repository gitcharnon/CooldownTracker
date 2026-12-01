/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale

@Composable
fun DigitalWheelTimePickerDialog(
    title: String = "ตั้งเวลาผลัดเอง",
    initialHour: Int,
    initialMinute: Int,
    initialDurationHours: Int = 8,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int, durationHours: Int) -> Unit
) {
    var selectedHour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var selectedMinute by remember { mutableIntStateOf(if (initialMinute >= 15) 30 else 0) }
    var selectedDuration by remember { mutableIntStateOf(initialDurationHours.coerceIn(1, 24)) }

    val endHour = (selectedHour + selectedDuration) % 24
    val startPreview = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute)
    val endPreview = String.format(Locale.US, "%02d:%02d", endHour, selectedMinute)
    val minuteLabel = selectedMinute.toString().padStart(2, '0')

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "$startPreview ➔ $endPreview ($selectedDuration ชม. · ลงยอดนาทีที่ :$minuteLabel)",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = CyberColors.Teal,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // แถวเลือกเวลาเริ่ม: วงล้อชั่วโมง (00-23) + ปุ่มนาที (00 / 30 เท่านั้น)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "ชั่วโมงเริ่ม",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        NumberWheelColumn(
                            range = 0..23,
                            initialValue = selectedHour,
                            onValueChange = { selectedHour = it }
                        )
                    }

                    Text(
                        text = ":",
                        style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberColors.Teal,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "นาที (00 / 30)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.width(86.dp)
                        ) {
                            listOf(0, 30).forEach { minuteOption ->
                                val isSelected = selectedMinute == minuteOption
                                Surface(
                                    onClick = { selectedMinute = minuteOption },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        CyberColors.Teal.copy(alpha = 0.20f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.6.dp else 1.dp,
                                        color = if (isSelected) CyberColors.Teal else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = minuteOption.toString().padStart(2, '0'),
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 22.sp
                                            ),
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = if (isSelected) CyberColors.Teal else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // ส่วนเลือกจำนวนชั่วโมงทำงาน
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "จำนวนชั่วโมงทำงาน",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { selectedDuration = (selectedDuration - 1).coerceAtLeast(1) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "ลดชั่วโมง")
                        }
                        Text(
                            text = "$selectedDuration ชม.",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            fontWeight = FontWeight.ExtraBold
                        )
                        FilledTonalIconButton(
                            onClick = { selectedDuration = (selectedDuration + 1).coerceAtMost(24) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "เพิ่มชั่วโมง")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 8, 12).forEach { quickHours ->
                            FilterChip(
                                selected = selectedDuration == quickHours,
                                onClick = { selectedDuration = quickHours },
                                label = { Text("$quickHours ชม.", fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedHour, selectedMinute, selectedDuration) },
                colors = ButtonDefaults.buttonColors(containerColor = CyberColors.Teal)
            ) {
                Text("ตกลง", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ยกเลิก") }
        }
    )
}

@Composable
private fun NumberWheelColumn(
    range: IntRange,
    initialValue: Int,
    onValueChange: (Int) -> Unit,
    itemHeight: Dp = 44.dp
) {
    val itemsList = remember(range) { range.toList() }
    val initialIndex = (initialValue - range.first).coerceIn(0, itemsList.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .map { idx -> itemsList[idx.coerceIn(0, itemsList.lastIndex)] }
            .distinctUntilChanged()
            .collect { value -> onValueChange(value) }
    }

    Box(
        modifier = Modifier
            .width(86.dp)
            .height(itemHeight * 3),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CyberColors.Teal.copy(alpha = 0.14f),
            border = BorderStroke(1.5.dp, CyberColors.Teal.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
        ) {}

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            items(itemsList.size) { index ->
                val value = itemsList[index]
                val isCentered by remember(index) {
                    derivedStateOf { index == listState.firstVisibleItemIndex }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = value.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCentered) 24.sp else 18.sp
                        ),
                        fontWeight = if (isCentered) FontWeight.ExtraBold else FontWeight.Normal,
                        color = if (isCentered) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        }
                    )
                }
            }
        }
    }
}