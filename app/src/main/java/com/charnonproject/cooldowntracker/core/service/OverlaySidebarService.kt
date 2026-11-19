package com.charnonproject.cooldowntracker.core.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.charnonproject.cooldowntracker.core.alarm.AlarmScheduler
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.LaunchPresetUseCase
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.StartTimerUseCase
import com.charnonproject.cooldowntracker.ui.screen.dashboard.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import com.charnonproject.cooldowntracker.MainActivity
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.SidebarSide

class OverlaySidebarService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val repository: TimerRepository by inject()
    private val alarmScheduler: AlarmScheduler by inject()
    private val startTimerUseCase: StartTimerUseCase by inject()
    private val pauseTimerUseCase: PauseTimerUseCase by inject()
    private val notificationHelper: NotificationHelper by inject()
    private val launchPresetUseCase: LaunchPresetUseCase by inject()
    private val settingsPreferences: AppSettingsPreferences by inject()

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val lifecycleRegistry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val notification = notificationHelper.buildSidebarNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.SIDEBAR_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.SIDEBAR_NOTIFICATION_ID, notification)
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        showOverlayWindow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showOverlayWindow() {
        if (!Settings.canDrawOverlays(this)) {
            Timber.w("Overlay permission not granted, stopping OverlaySidebarService")
            stopSelf()
            return
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 0
            y = 350
        }

        fun setOverlayFocusable(focusable: Boolean) {
            val view = composeView ?: return
            layoutParams.flags = if (focusable) {
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            }
            windowManager.updateViewLayout(view, layoutParams)
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@OverlaySidebarService)
            setViewTreeSavedStateRegistryOwner(this@OverlaySidebarService)

            setContent {
                MaterialTheme {
                    val groups by repository.observeGroupsWithDetails()
                        .collectAsState(initial = emptyList())

                    val activeTimers = remember(groups) {
                        groups.flatMap { it.timers }.filter {
                            it.status == TimerStatus.RUNNING || it.status == TimerStatus.PAUSED
                        }
                    }

                    val allPresets = remember(groups) {
                        groups.flatMap { it.presets }
                    }

                    val defaultGroupId = groups.firstOrNull()?.group?.id
                    val settings by settingsPreferences.settingsFlow.collectAsState(initial = AppSettings())

// อัปเดต Gravity ซ้าย/ขวา ทันทีเมื่อเปลี่ยนค่าใน Settings!
                    LaunchedEffect(settings.sidebarSide) {
                        val view = composeView ?: return@LaunchedEffect
                        layoutParams.gravity = Gravity.TOP or if (settings.sidebarSide == SidebarSide.LEFT) {
                            Gravity.START
                        } else {
                            Gravity.END
                        }
                        windowManager.updateViewLayout(view, layoutParams)
                    }

                    SidebarOverlayContent(
                        timers = activeTimers,
                        presets = allPresets,
                        sidebarSide = settings.sidebarSide,
                        collapsedAlpha = settings.sidebarCollapsedAlpha,
                        onDragY = { deltaY ->
                            layoutParams.y = (layoutParams.y + deltaY.roundToInt()).coerceAtLeast(100)
                            windowManager.updateViewLayout(this, layoutParams)
                        },
                        onToggleInputMode = { isInputMode ->
                            setOverlayFocusable(isInputMode)
                        },
                        onQuickCreateTimer = { title, durationMillis, saveAsPreset ->
                            val groupId = defaultGroupId ?: return@SidebarOverlayContent
                            serviceScope.launch {
                                val now = System.currentTimeMillis()
                                if (saveAsPreset) {
                                    repository.insertPreset(
                                        TimerPresetModel(
                                            groupId = groupId,
                                            title = title,
                                            defaultDurationMillis = durationMillis
                                        )
                                    )
                                }
                                repository.insertTimer(
                                    CooldownTimerModel(
                                        groupId = groupId,
                                        title = title,
                                        status = TimerStatus.RUNNING,
                                        totalDurationMillis = durationMillis,
                                        targetEndTimeEpoch = now + durationMillis,
                                        remainingMillis = durationMillis,
                                        startedAtEpoch = now,
                                        updatedAtEpoch = now
                                    )
                                )
                                val created = repository.observeRunningTimers().first()
                                    .maxByOrNull { it.id }
                                if (created != null && created.targetEndTimeEpoch != null) {
                                    alarmScheduler.scheduleExactAlarm(
                                        created.id, created.title, created.targetEndTimeEpoch
                                    )
                                }
                                TimerForegroundService.startService(this@OverlaySidebarService)
                            }
                        },
                        onStartTimer = { id ->
                            serviceScope.launch {
                                startTimerUseCase(id)
                                TimerForegroundService.startService(this@OverlaySidebarService)
                            }
                        },
                        onPauseTimer = { id ->
                            serviceScope.launch { pauseTimerUseCase(id) }
                        },
                        onLaunchPreset = { presetId ->
                            serviceScope.launch {
                                launchPresetUseCase(presetId)
                                TimerForegroundService.startService(this@OverlaySidebarService)
                            }
                        },
                        onOpenApp = {
                            val intent = Intent(this@OverlaySidebarService, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(intent)
                        }
                    )
                }
            }
        }

        composeView = view
        windowManager.addView(view, layoutParams)
    }

    override fun onDestroy() {
        isRunning = false
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        serviceScope.cancel()
        composeView?.let { windowManager.removeView(it) }
        composeView = null
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val restartIntent = Intent(applicationContext, OverlaySidebarService::class.java)
        val pendingIntent = PendingIntent.getForegroundService(
            applicationContext,
            999,
            restartIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.set(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + 1000L,
            pendingIntent
        )
    }

    companion object {
        const val EXTRA_OPEN_ADD_SHEET = "extra_open_add_sheet"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!isRunning) {
                context.startForegroundService(Intent(context, OverlaySidebarService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlaySidebarService::class.java))
        }
    }
}

@Composable
private fun SidebarOverlayContent(
    timers: List<CooldownTimerModel>,
    presets: List<TimerPresetModel>,
    sidebarSide: SidebarSide,
    collapsedAlpha: Float,
    onDragY: (Float) -> Unit,
    onToggleInputMode: (Boolean) -> Unit,
    onQuickCreateTimer: (title: String, totalMillis: Long, savePreset: Boolean) -> Unit,
    onStartTimer: (Long) -> Unit,
    onPauseTimer: (Long) -> Unit,
    onLaunchPreset: (Long) -> Unit,
    onOpenApp: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }
    var isAddingMode by remember { mutableStateOf(false) }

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

    val runningCount = timers.count { it.status == TimerStatus.RUNNING }

    // มุมโค้งกลับด้านอัตโนมัติตามขอบซ้าย/ขวา
    val panelShape = if (sidebarSide == SidebarSide.LEFT) {
        RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    }

    if (!isExpanded) {
        val baseHandleColor = if (runningCount > 0) Color(0xFF0F766E) else Color(0xFF1A365D)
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
    } else {
        Surface(
            shape = panelShape, // ใช้ panelShape เดียวกันด้วย
            color = Color(0xF50F172A),
            tonalElevation = 8.dp,
            modifier = Modifier.width(280.dp).heightIn(max = 440.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // Header: [⛶ ขยายเต็มจอเข้าแอป]  กำลังทำงาน (N)  [− ย่อเก็บ]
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
                            color = Color(0xFF5EEAD4),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.width(4.dp))

                    Text(
                        text = if (isAddingMode) "เพิ่มคูลดาวน์ด่วน" else "กำลังทำงาน (${timers.size})",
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

                // แถบแม่แบบด่วน (1-Tap Presets)
                if (!isAddingMode && presets.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        items(presets, key = { it.id }) { preset ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF1E293B),
                                modifier = Modifier.clickable { onLaunchPreset(preset.id) }
                            ) {
                                Text(
                                    text = "+ ${preset.title}",
                                    color = Color(0xFF5EEAD4),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                Spacer(Modifier.height(8.dp))

                if (isAddingMode) {
                    QuickAddTimerForm(
                        onCancel = { isAddingMode = false },
                        onSaveAndStart = { title, totalMillis, savePreset ->
                            onQuickCreateTimer(title, totalMillis, savePreset)
                            isAddingMode = false
                        }
                    )
                } else {
                    if (timers.isEmpty()) {
                        Text(
                            text = "ไม่มีงานที่กำลังเดินเวลาหรือพักอยู่",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 14.dp)
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            items(timers, key = { it.id }) { timer ->
                                val isRunning = timer.status == TimerStatus.RUNNING
                                val liveRemaining = if (isRunning && timer.targetEndTimeEpoch != null) {
                                    max(0L, timer.targetEndTimeEpoch - nowMillis)
                                } else {
                                    timer.remainingMillis
                                }

                                val containerBg = if (isRunning) Color(0xFF134E4A) else Color(0xFF451A03)
                                val accentTextColor = if (isRunning) Color(0xFF5EEAD4) else Color(0xFFFCD34D)
                                val statusLabel = if (isRunning) "กำลังนับ" else "พักชั่วคราว"

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(containerBg)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${timer.title} · $statusLabel",
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = formatDuration(liveRemaining),
                                            color = accentTextColor,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    if (isRunning) {
                                        FilledTonalIconButton(
                                            onClick = { onPauseTimer(timer.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Text("II", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        FilledIconButton(
                                            onClick = { onStartTimer(timer.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Start")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // ปุ่มเพิ่มคูลดาวน์ด่วนด้านล่างสุด (เต็มความกว้าง กดง่าย)
                    Button(
                        onClick = { isAddingMode = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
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
}

@Composable
private fun QuickAddTimerForm(
    onCancel: () -> Unit,
    onSaveAndStart: (title: String, totalMillis: Long, savePreset: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("10") }
    var seconds by remember { mutableStateOf("0") }
    var savePreset by remember { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = Color(0xFF5EEAD4),
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = Color(0xFF5EEAD4),
        unfocusedLabelColor = Color(0xFF94A3B8)
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Text("บันทึกเป็นแม่แบบด่วน", color = Color.White, style = MaterialTheme.typography.bodySmall)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("ยกเลิก", color = Color(0xFF94A3B8))
            }
            Button(
                onClick = {
                    val h = hours.toLongOrNull() ?: 0L
                    val m = minutes.toLongOrNull() ?: 0L
                    val s = seconds.toLongOrNull() ?: 0L
                    val total = ((h * 3600) + (m * 60) + s) * 1000L
                    if (title.isNotBlank() && total > 0L) {
                        onSaveAndStart(title.trim(), total, savePreset)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                modifier = Modifier.weight(1f)
            ) {
                Text("เริ่มเลย", color = Color.White)
            }
        }
    }
}