/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.launch

/**
 * แถบแจ้งเตือนด้านล่างว่ายังมีเนื้อหาให้เลื่อนลงต่อได้ (สำหรับ LazyColumn)
 * ใช้ graphicsLayer แทน offset เพื่อไม่ให้กระตุ้น Layout pass ระหว่างสกรอลล์
 */
@Composable
fun BoxScope.ScrollDownCue(
    modifier: Modifier = Modifier,
    listState: LazyListState,
    label: String = "เลื่อนลงเพื่อดูเพิ่ม"
) {
    val scope = rememberCoroutineScope()
    val canScrollDown by remember(listState) {
        derivedStateOf { listState.canScrollForward }
    }

    ScrollDownCueInternal(
        visible = canScrollDown,
        label = label,
        onTap = {
            scope.launch {
                val targetIndex = (listState.firstVisibleItemIndex + 2)
                    .coerceAtMost((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                listState.animateScrollToItem(targetIndex)
            }
        },
        modifier = modifier
    )
}

/**
 * แถบแจ้งเตือนด้านล่างว่ายังมีเนื้อหาให้เลื่อนลงต่อได้ (สำหรับ Column + verticalScroll)
 */
@Composable
fun BoxScope.ScrollDownCue(
    modifier: Modifier = Modifier,
    scrollState: ScrollState,
    label: String = "เลื่อนลงเพื่อดูเพิ่ม"
) {
    val scope = rememberCoroutineScope()
    val canScrollDown by remember(scrollState) {
        derivedStateOf { scrollState.canScrollForward }
    }

    ScrollDownCueInternal(
        visible = canScrollDown,
        label = label,
        onTap = {
            scope.launch {
                val nextPos = (scrollState.value + 520).coerceAtMost(scrollState.maxValue)
                scrollState.animateScrollTo(nextPos)
            }
        },
        modifier = modifier
    )
}

@Composable
private fun BoxScope.ScrollDownCueInternal(
    visible: Boolean,
    label: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
        modifier = modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
    ) {
        val density = LocalDensity.current
        val bounceAmplitudePx = remember(density) { with(density) { 3.5.dp.toPx() } }
        val infiniteTransition = rememberInfiniteTransition(label = "scrollCueBounce")
        val bouncePx by infiniteTransition.animateFloat(
            initialValue = -bounceAmplitudePx,
            targetValue = bounceAmplitudePx,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "chevronBouncePx"
        )

        val bgColor = MaterialTheme.colorScheme.background
        val gradientBrush = remember(bgColor) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    bgColor.copy(alpha = 0.72f),
                    bgColor.copy(alpha = 0.96f)
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(gradientBrush),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                onClick = onTap,
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, CyberColors.Teal.copy(alpha = 0.55f)),
                shadowElevation = 4.dp,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyberColors.Teal
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = CyberColors.Teal,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { translationY = bouncePx }
                    )
                }
            }
        }
    }
}