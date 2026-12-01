/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.widget

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.wrapContentHeight
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.charnonproject.cooldowntracker.MainActivity
import com.charnonproject.cooldowntracker.R
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class CooldownGlanceWidget : GlanceAppWidget(), KoinComponent {

    private val repository: TimerRepository by inject()
    private fun fixedColor(color: Color) = ColorProvider(day = color, night = color)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialTimers = runCatching {
            repository.observeRunningTimers().first()
        }.onFailure { e ->
            Timber.e(e, "Failed to load timers for Glance widget")
        }.getOrDefault(emptyList())

        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

        provideContent {
            // ฟังท่อข้อมูลสดข้างใน provideContent เพื่อให้ Recompose ทันทีเมื่อ DB เปลี่ยน
            val runningTimers by repository.observeRunningTimers()
                .collectAsState(initial = initialTimers)

            GlanceTheme {
                WidgetContent(
                    context = context,
                    runningTimers = runningTimers,
                    timeFormat = timeFormat
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(
        context: Context,
        runningTimers: List<CooldownTimerModel>,
        timeFormat: SimpleDateFormat
    ) {
        val nowMillis = System.currentTimeMillis()

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF1E293B))
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Text(
                text = "⏱ คูลดาวน์ที่กำลังทำงาน (${runningTimers.size})",
                style = TextStyle(
                    color = fixedColor(Color.White),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            )

            Spacer(GlanceModifier.height(8.dp))

            if (runningTimers.isEmpty()) {
                Box(
                    modifier = GlanceModifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ไม่มีคูลดาวน์ที่กำลังเดินเวลา (แตะเพื่อเปิดแอป)",
                        style = TextStyle(
                            color = fixedColor(Color(0xFF94A3B8)),
                            fontSize = 12.sp
                        )
                    )
                }
            } else {
                val containerView =
                    RemoteViews(context.packageName, R.layout.widget_rows_container).apply {
                        removeAllViews(R.id.rows_container)
                    }

                runningTimers.take(4).forEach { timer ->
                    val remaining = timer.targetEndTimeEpoch?.let {
                        max(0L, it - nowMillis)
                    } ?: timer.remainingMillis

                    val endTimeText = timer.targetEndTimeEpoch?.let {
                        "เสร็จเวลา ${timeFormat.format(Date(it))}"
                    } ?: "กำลังนับ..."

                    val elapsedBase = SystemClock.elapsedRealtime() + remaining
                    val rowView =
                        RemoteViews(context.packageName, R.layout.widget_timer_row).apply {
                            setTextViewText(R.id.tv_title, timer.title)
                            setTextViewText(R.id.tv_end_time, endTimeText)
                            setChronometer(R.id.widget_chronometer, elapsedBase, null, true)
                            setChronometerCountDown(R.id.widget_chronometer, true)
                        }

                    containerView.addView(R.id.rows_container, rowView)
                }

                AndroidRemoteViews(
                    remoteViews = containerView,
                    modifier = GlanceModifier.fillMaxWidth().wrapContentHeight()
                )
            }
        }
    }
}

class CooldownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CooldownGlanceWidget()
}