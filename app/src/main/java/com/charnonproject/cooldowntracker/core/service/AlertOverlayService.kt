/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.core.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.IBinder
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.ui.theme.CyberColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.inject
import kotlin.time.Duration.Companion.milliseconds

class AlertOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val notificationHelper: NotificationHelper by inject()
    private val settingsPreferences: AppSettingsPreferences by inject()

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null
    private var ringtone: Ringtone? = null

    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        field = LifecycleRegistry(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val timerId = intent?.getLongExtra(EXTRA_TIMER_ID, -1L) ?: -1L
        val title = intent?.getStringExtra(EXTRA_TIMER_TITLE).orEmpty()

        if (!Settings.canDrawOverlays(this)) {
            notificationHelper.showTimerExpiredAlert(timerId, title)
            stopSelf()
            return START_NOT_STICKY
        }

        val appSettings = runBlocking { settingsPreferences.settingsFlow.first() }

        removePopupView()
        playAlertSoundAndVibrate(
            enableSound = appSettings.isSoundEnabled,
            enableVibration = appSettings.isVibrationEnabled,
            soundUri = appSettings.alertSoundUri
        )
        showAlertPopup(
            timerId = timerId,
            title = title,
            durationSeconds = appSettings.popupDurationSeconds
        )

        return START_NOT_STICKY
    }

    private fun playAlertSoundAndVibrate(
        enableSound: Boolean,
        enableVibration: Boolean,
        soundUri: String?
    ) {
        if (enableSound) {
            runCatching {
                val uri = soundUri?.takeIf { it.isNotBlank() }?.toUri()
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ringtone?.stop()
                ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply { play() }
            }
        }

        if (enableVibration) {
            runCatching {
                val vibrator =
                    (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        450L,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            }
        }
    }

    private fun showAlertPopup(timerId: Long, title: String, durationSeconds: Int) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AlertOverlayService)
            setViewTreeSavedStateRegistryOwner(this@AlertOverlayService)

            setContent {
                MaterialTheme {
                    val isAutoDismiss = durationSeconds > 0
                    var remainingMillis by remember { mutableLongStateOf(durationSeconds * 1000L) }

                    LaunchedEffect(timerId, durationSeconds) {
                        if (isAutoDismiss) {
                            val step = 50L
                            while (remainingMillis > 0L) {
                                delay(step.milliseconds)
                                remainingMillis = (remainingMillis - step).coerceAtLeast(0L)
                            }
                            notificationHelper.showTimerExpiredAlert(timerId, title)
                            stopSelf()
                        }
                    }

                    val displaySeconds = ((remainingMillis + 999L) / 1000L).toInt()
                    val progress = if (isAutoDismiss) {
                        (remainingMillis.toFloat() / (durationSeconds * 1000f)).coerceIn(0f, 1f)
                    } else 1f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFA0F172A),
                            shadowElevation = 12.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "⏰ ครบเวลาคูลดาวน์แล้ว!",
                                            color = CyberColors.Neon,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = title.ifBlank { "รายการคูลดาวน์" },
                                            color = Color.White,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2
                                        )
                                    }

                                    Spacer(Modifier.width(12.dp))

                                    Button(
                                        onClick = {
                                            ringtone?.stop()
                                            stopSelf()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(
                                                0xFF0D9488
                                            )
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (isAutoDismiss) "รับทราบ ($displaySeconds)" else "รับทราบ",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                if (isAutoDismiss) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = CyberColors.Neon,
                                        trackColor = CyberColors.HudSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composeView = view
        windowManager.addView(view, params)
    }

    private fun removePopupView() {
        composeView?.let { runCatching { windowManager.removeView(it) } }
        composeView = null
    }

    override fun onDestroy() {
        ringtone?.stop()
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        removePopupView()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_TIMER_ID = "extra_timer_id"
        private const val EXTRA_TIMER_TITLE = "extra_timer_title"

        fun show(context: Context, timerId: Long, title: String) {
            val intent = Intent(context, AlertOverlayService::class.java).apply {
                putExtra(EXTRA_TIMER_ID, timerId)
                putExtra(EXTRA_TIMER_TITLE, title)
            }
            context.startService(intent)
        }
    }
}