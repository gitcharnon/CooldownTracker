package com.charnonproject.cooldowntracker.ui.screen.dashboard

/**
 * Project: CooldownTracker
 * File: TimerCardItem
 * * Description: [...]
 * * Created by lakec on 11/23/2026 at 4:11 PM
 * * Update Logs:
 */

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt
import android.content.res.Configuration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.tooling.preview.Preview

private val CyberTeal = Color(0xFF14B8A6)
private val CyberNeon = Color(0xFF2DD4BF)
private val CyberCyan = Color(0xFF06B6D4)
private val CyberAmber = Color(0xFFF59E0B)
private val CyberCrimson = Color(0xFFEF4444)

@Composable
fun CyberTimerCard(
    timer: CooldownTimerModel,
    nowMillis: Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // ระยะปัดเผยปุ่ม: ขวา (แก้ไข) และ ซ้าย (ลบ)
    val revealEditPx = with(density) { 76.dp.toPx() }
    val revealDeletePx = with(density) { 86.dp.toPx() }
    val offsetX = remember(timer.id) { Animatable(0f) }

    // สถานะสำหรับเอฟเฟกต์ Cyber Shrink-Out ก่อนลบจริง
    var isVisible by remember(timer.id) { mutableStateOf(true) }
    var pendingDelete by remember(timer.id) { mutableStateOf(false) }

    val isCompleted = timer.status == TimerStatus.COMPLETED

    // ถ้าการ์ดเปลี่ยนเป็นเสร็จสิ้น ให้ดีดกลับตรงกลางอัตโนมัติ
    LaunchedEffect(isCompleted) {
        if (isCompleted && offsetX.value != 0f) {
            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    // เล่นแอนิเมชันหดตัวจบก่อนค่อยสั่งลบออกจาก DB
    LaunchedEffect(pendingDelete) {
        if (pendingDelete) {
            isVisible = false
            delay(230L)
            onDelete()
        }
    }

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

    AnimatedVisibility(
        visible = isVisible,
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.CenterVertically
        ) + scaleOut(
            animationSpec = tween(durationMillis = 200),
            targetScale = 0.90f
        ) + fadeOut(
            animationSpec = tween(durationMillis = 180)
        ),
        modifier = modifier
    ) {
        val cardShape = RoundedCornerShape(16.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
        ) {
            // ===== ชั้นหลัง: ปุ่มที่ซ่อนอยู่ใต้การ์ด (ปัดขวา = แก้ไข · ปัดซ้าย = ลบ) =====
            if (!isCompleted) {
                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // ฝั่งซ้าย (เผยเมื่อปัดการ์ดไปทางขวา): ปุ่มแก้ไข (ไอคอน)
                    FilledTonalIconButton(
                        onClick = {
                            scope.launch { offsetX.animateTo(0f, spring()) }
                            onEdit()
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = CyberCyan.copy(alpha = 0.18f),
                            contentColor = CyberCyan
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "แก้ไข")
                    }

                    // ฝั่งขวา (เผยเมื่อปัดการ์ดไปทางซ้าย): ปุ่มคำว่า "ลบ" ขอบมน (ไม่ใช้รูปถังขยะ)
                    Surface(
                        onClick = { pendingDelete = true },
                        shape = RoundedCornerShape(12.dp),
                        color = CyberCrimson.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, CyberCrimson.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "ลบ",
                            color = CyberCrimson,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            // ===== ชั้นหน้า: ตัวการ์ด Cyber HUD =====
            val accentColor = when (timer.status) {
                TimerStatus.RUNNING -> CyberTeal
                TimerStatus.PAUSED -> CyberAmber
                TimerStatus.COMPLETED -> CyberNeon
                TimerStatus.IDLE -> MaterialTheme.colorScheme.outlineVariant
            }

            val borderColor = when (timer.status) {
                TimerStatus.RUNNING -> CyberTeal.copy(alpha = 0.55f)
                TimerStatus.PAUSED -> CyberAmber.copy(alpha = 0.45f)
                TimerStatus.COMPLETED -> CyberNeon.copy(alpha = 0.85f)
                TimerStatus.IDLE -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }

            Surface(
                shape = cardShape,
                tonalElevation = 2.dp,
                shadowElevation = if (timer.status == TimerStatus.RUNNING || isCompleted) 4.dp else 1.dp,
                border = BorderStroke(
                    width = if (isCompleted) 1.5.dp else 1.dp,
                    color = borderColor
                ),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .then(
                        if (!isCompleted) {
                            Modifier
                                .clickable(enabled = offsetX.value != 0f) {
                                    scope.launch { offsetX.animateTo(0f, spring()) }
                                }
                                .pointerInput(timer.id, isCompleted) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            scope.launch {
                                                val target = when {
                                                    offsetX.value > revealEditPx * 0.45f -> revealEditPx
                                                    offsetX.value < -revealDeletePx * 0.45f -> -revealDeletePx
                                                    else -> 0f
                                                }
                                                offsetX.animateTo(
                                                    targetValue = target,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        },
                                        onDragCancel = {
                                            scope.launch { offsetX.animateTo(0f, spring()) }
                                        },
                                        onHorizontalDrag = { _, dragAmount ->
                                            scope.launch {
                                                val newOffset = (offsetX.value + dragAmount)
                                                    .coerceIn(-revealDeletePx, revealEditPx)
                                                offsetX.snapTo(newOffset)
                                            }
                                        }
                                    )
                                }
                        } else Modifier
                    )
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // เนื้อหาการ์ดหลัก (เบลอเมื่อ COMPLETED เพื่อรองรับ HUD Overlay)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isCompleted) Modifier.blur(6.dp) else Modifier)
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // แถบไฟแนวตั้งบอกสถานะด้านซ้ายสไตล์ Cyber HUD
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(accentColor)
                        )

                        Spacer(Modifier.width(12.dp))

                        // วงกลม Progress
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxSize(),
                                color = accentColor,
                                trackColor = accentColor.copy(alpha = 0.16f),
                                strokeWidth = 5.dp
                            )
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.width(14.dp))

                        // ชื่อ + ตัวเลข Monospace
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = timer.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatDuration(liveRemaining),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = if (timer.status == TimerStatus.PAUSED) {
                                    CyberAmber
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                            if (timer.isAutoRepeat) {
                                Text(
                                    text = "วนซ้ำอัตโนมัติ · รอบที่ ${timer.repeatCount + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // ปุ่มบนการ์ดเหลือแค่ 2 ปุ่ม: Play/Pause กับ Reset
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (timer.status == TimerStatus.RUNNING) {
                                FilledTonalIconButton(
                                    onClick = onPause,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = CyberTeal.copy(alpha = 0.2f),
                                        contentColor = CyberTeal
                                    )
                                ) {
                                    Icon(Icons.Default.Pause, contentDescription = "หยุดชั่วคราว")
                                }
                            } else {
                                FilledIconButton(
                                    onClick = onStart,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = CyberTeal,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "เริ่ม")
                                }
                            }

                            IconButton(onClick = onReset) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "รีเซ็ต",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // ===== Cyber HUD Overlay เมื่อจับเวลาเสร็จสิ้น (COMPLETED) =====
                    if (isCompleted) {
                        CompletedCyberOverlay(
                            title = timer.title,
                            onRestart = onStart,
                            onClose = { pendingDelete = true },
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedCyberOverlay(
    title: String,
    onRestart: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    // เอฟเฟกต์ชีพจรเรืองแสงเบาๆ สไตล์ Cyber HUD
    val infiniteTransition = rememberInfiniteTransition(label = "cyberPulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Box(
        modifier = modifier
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF062825).copy(alpha = 0.86f),
                        Color(0xFF0B1120).copy(alpha = 0.80f)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        CyberNeon.copy(alpha = glowAlpha + 0.45f),
                        CyberCyan.copy(alpha = glowAlpha + 0.35f)
                    )
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                // ป้ายสถานะเรืองแสง
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(CyberNeon)
                    )
                    Text(
                        text = "เสร็จสิ้น",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberNeon,
                        letterSpacing = 0.8.sp
                    )
                }

                Spacer(Modifier.height(2.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(10.dp))

            // ปุ่มรีสตาร์ท (↻) + ปุ่มปิดงาน (✕)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledIconButton(
                    onClick = onRestart,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = CyberNeon,
                        contentColor = Color(0xFF042F2E)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "เริ่มรอบใหม่"
                    )
                }

                OutlinedButton(
                    onClick = onClose,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White.copy(alpha = 0.08f),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "ปิดงาน",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Preview(name = "Cyber HUD - Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Cyber HUD - Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun CyberTimerCardPreview() {
    val now = 1_700_000_000_000L
    val sampleTimers = listOf(
        CooldownTimerModel(
            id = 1L,
            groupId = 1L,
            title = "วิจัยอัปเกรดเกราะ Lv.5",
            status = TimerStatus.COMPLETED,
            totalDurationMillis = 30 * 60 * 1000L,
            remainingMillis = 0L,
            targetEndTimeEpoch = null
        ),
        CooldownTimerModel(
            id = 2L,
            groupId = 1L,
            title = "บอสโลกเกิด (World Boss)",
            status = TimerStatus.RUNNING,
            totalDurationMillis = 60 * 60 * 1000L,
            remainingMillis = 42 * 60 * 1000L,
            targetEndTimeEpoch = now + 42 * 60 * 1000L,
            isAutoRepeat = true
        ),
        CooldownTimerModel(
            id = 3L,
            groupId = 1L,
            title = "คูลดาวน์ดันเจี้ยนรายวัน",
            status = TimerStatus.PAUSED,
            totalDurationMillis = 45 * 60 * 1000L,
            remainingMillis = 15 * 60 * 1000L,
            targetEndTimeEpoch = null
        )
    )

    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (isDark) darkColorScheme() else lightColorScheme()
    ) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                sampleTimers.forEach { timer ->
                    CyberTimerCard(
                        timer = timer,
                        nowMillis = now,
                        onStart = {},
                        onPause = {},
                        onReset = {},
                        onEdit = {},
                        onDelete = {}
                    )
                }
            }
        }
    }
}