package com.charnonproject.cooldowntracker.core.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ServiceCompat
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.charnonproject.cooldowntracker.MainActivity
import com.charnonproject.cooldowntracker.core.alarm.AlarmScheduler
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.LaunchPresetUseCase
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.StartTimerUseCase
import com.charnonproject.cooldowntracker.ui.screen.dashboard.formatDuration
import com.charnonproject.cooldowntracker.ui.screen.surveysidebar.SurveySidebarContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private data class SidebarGroupInfo(
    val id: Long,
    val name: String,
    val colorHex: String,
    val presets: List<TimerPresetModel>
)

private data class SidebarTimerItem(
    val timer: CooldownTimerModel,
    val groupId: Long,
    val groupName: String,
    val groupColorHex: String
)

private fun parseSidebarHexColor(hex: String): Color =
    runCatching { Color(hex.toColorInt()) }
        .getOrDefault(Color(0xFF14B8A6))

class OverlaySidebarService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val repository: TimerRepository by inject()
    private val alarmScheduler: AlarmScheduler by inject()
    private val startTimerUseCase: StartTimerUseCase by inject()
    private val pauseTimerUseCase: PauseTimerUseCase by inject()
    private val notificationHelper: NotificationHelper by inject()
    private val launchPresetUseCase: LaunchPresetUseCase by inject()
    private val settingsPreferences: AppSettingsPreferences by inject()
    private val surveyRepository: SurveyRepository by inject()

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null
    private var alertRingtone: Ringtone? = null
    private val surveyAlertTrigger = MutableStateFlow(0L)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle
        field = LifecycleRegistry(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        savedStateRegistryController.performRestore(null)
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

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

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showOverlayWindow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SURVEY_DUE_ALERT) {
            val recordId = intent.getLongExtra(EXTRA_SURVEY_RECORD_ID, -1L)
            val title = intent.getStringExtra(EXTRA_SURVEY_TITLE).orEmpty()
            val subtitle = intent.getStringExtra(EXTRA_SURVEY_SUBTITLE).orEmpty()

            if (!Settings.canDrawOverlays(this)) {
                notificationHelper.showSurveyRecordDueAlert(recordId, title, subtitle)
                stopSelf()
                return START_NOT_STICKY
            }

            serviceScope.launch {
                val appSettings = settingsPreferences.settingsFlow.first()
                if (!appSettings.isSidebarEnabled) {
                    settingsPreferences.setSidebarEnabled(true)
                }
                playSurveyAlertSoundAndVibrate(
                    enableSound = appSettings.isSoundEnabled,
                    enableVibration = appSettings.isVibrationEnabled,
                    soundUri = appSettings.alertSoundUri
                )
                surveyAlertTrigger.value = System.currentTimeMillis()
            }
        }
        return START_STICKY
    }

    private fun playSurveyAlertSoundAndVibrate(
        enableSound: Boolean,
        enableVibration: Boolean,
        soundUri: String?
    ) {
        if (enableSound) {
            runCatching {
                val uri = soundUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                alertRingtone?.stop()
                alertRingtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply { play() }
            }
        }
        if (enableVibration) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                vibrator.vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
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

                    val groupInfos = remember(groups) {
                        groups.map { detail ->
                            SidebarGroupInfo(
                                id = detail.group.id,
                                name = detail.group.name,
                                colorHex = detail.group.colorHex,
                                presets = detail.presets
                            )
                        }
                    }

                    val activeTimers = remember(groups) {
                        groups.flatMap { detail ->
                            detail.timers
                                .filter { it.status == TimerStatus.RUNNING || it.status == TimerStatus.PAUSED }
                                .map { timer ->
                                    SidebarTimerItem(
                                        timer = timer,
                                        groupId = detail.group.id,
                                        groupName = detail.group.name,
                                        groupColorHex = detail.group.colorHex
                                    )
                                }
                        }
                    }

                    val settings by settingsPreferences.settingsFlow.collectAsState(initial = AppSettings())

                    // อัปเดต Gravity ซ้าย/ขวา ทันทีเมื่อเปลี่ยนค่าใน Settings
                    LaunchedEffect(settings.sidebarSide) {
                        val targetView = composeView ?: return@LaunchedEffect
                        layoutParams.gravity = Gravity.TOP or if (settings.sidebarSide == SidebarSide.LEFT) {
                            Gravity.START
                        } else {
                            Gravity.END
                        }
                        windowManager.updateViewLayout(targetView, layoutParams)
                    }

                    if (settings.activeMode == AppMode.TRAFFIC_SURVEY) {
                        val activeSession by surveyRepository.observeActiveSession()
                            .collectAsState(initial = null)
                        val surveyRecords by remember(activeSession?.id) {
                            activeSession?.let { surveyRepository.observeRecordsForSession(it.id) }
                                ?: kotlinx.coroutines.flow.flowOf(emptyList())
                        }.collectAsState(initial = emptyList())
                        val surveyEvents by remember(activeSession?.id) {
                            activeSession?.let { surveyRepository.observeEventsForSession(it.id) }
                                ?: kotlinx.coroutines.flow.flowOf(emptyList())
                        }.collectAsState(initial = emptyList())
                        val alertTrigger by surveyAlertTrigger.collectAsState()

                        SurveySidebarContent(
                            session = activeSession,
                            records = surveyRecords,
                            events = surveyEvents,
                            sidebarSide = settings.sidebarSide,
                            collapsedAlpha = settings.sidebarCollapsedAlpha,
                            alertTrigger = alertTrigger,
                            onDragY = { deltaY ->
                                layoutParams.y = (layoutParams.y + deltaY.roundToInt()).coerceAtLeast(100)
                                windowManager.updateViewLayout(this, layoutParams)
                            },
                            onToggleInputMode = { isInputMode -> setOverlayFocusable(isInputMode) },
                            onSaveHourlyGrid = { recordId, p1, p2, p3, v1, v2, v3, remark ->
                                alertRingtone?.stop()
                                notificationHelper.dismissSurveyAlert()
                                serviceScope.launch {
                                    surveyRepository.recordHourlyGrid(recordId, p1, p2, p3, v1, v2, v3, remark)
                                    val nextTarget = surveyRepository.getNextPendingAlarmTarget()
                                    if (nextTarget != null) {
                                        alarmScheduler.scheduleSurveyRecordAlarm(
                                            recordId = nextTarget.recordId,
                                            title = nextTarget.title,
                                            subtitle = nextTarget.subtitle,
                                            roleCol = nextTarget.roleCol,
                                            triggerAtMillis = nextTarget.scheduledEpoch
                                        )
                                    } else {
                                        alarmScheduler.cancelSurveyAlarm()
                                    }
                                }
                            },
                            onToggleRealtimeEvent = { eventType ->
                                val s = activeSession ?: return@SurveySidebarContent
                                val dayNum = surveyRecords.firstOrNull { !it.isRecorded }?.dayNumber ?: s.dayNumber
                                serviceScope.launch {
                                    surveyRepository.toggleRealtimeEvent(s.id, dayNum, eventType)
                                }
                            },
                            onAddSpecialEvent = { note ->
                                val s = activeSession ?: return@SurveySidebarContent
                                val dayNum = surveyRecords.firstOrNull { !it.isRecorded }?.dayNumber ?: s.dayNumber
                                serviceScope.launch {
                                    surveyRepository.addSpecialEvent(s.id, dayNum, note)
                                }
                            },
                            onOpenApp = {
                                val intent = Intent(this@OverlaySidebarService, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                startActivity(intent)
                            }
                        )
                    } else {
                        SidebarOverlayContent(
                            groups = groupInfos,
                            timers = activeTimers,
                            sidebarSide = settings.sidebarSide,
                            collapsedAlpha = settings.sidebarCollapsedAlpha,
                            onDragY = { deltaY ->
                                layoutParams.y = (layoutParams.y + deltaY.roundToInt()).coerceAtLeast(100)
                                windowManager.updateViewLayout(this, layoutParams)
                            },
                            onToggleInputMode = { isInputMode ->
                                setOverlayFocusable(isInputMode)
                            },
                            onQuickCreateTimer = { groupId, title, durationMillis, saveAsPreset ->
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
                                    if (created?.targetEndTimeEpoch != null) {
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
        }

        composeView = view
        windowManager.addView(view, layoutParams)
    }

    override fun onDestroy() {
        isRunning = false
        alertRingtone?.stop()
        lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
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
        const val ACTION_SURVEY_DUE_ALERT = "com.charnonproject.cooldowntracker.ACTION_SURVEY_DUE_ALERT"
        const val EXTRA_SURVEY_RECORD_ID = "extra_survey_record_id"
        const val EXTRA_SURVEY_TITLE = "extra_survey_title"
        const val EXTRA_SURVEY_SUBTITLE = "extra_survey_subtitle"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!isRunning) {
                context.startForegroundService(Intent(context, OverlaySidebarService::class.java))
            }
        }

        fun alertSurveyDue(
            context: Context,
            recordId: Long,
            title: String,
            subtitle: String,
            onFallbackNotify: () -> Unit = {}
        ) {
            val intent = Intent(context, OverlaySidebarService::class.java).apply {
                action = ACTION_SURVEY_DUE_ALERT
                putExtra(EXTRA_SURVEY_RECORD_ID, recordId)
                putExtra(EXTRA_SURVEY_TITLE, title)
                putExtra(EXTRA_SURVEY_SUBTITLE, subtitle)
            }
            runCatching {
                if (isRunning) {
                    context.startService(intent)
                } else {
                    context.startForegroundService(intent)
                }
            }.onFailure { err ->
                Timber.e(err, "Cannot wake OverlaySidebarService from background, falling back to notification")
                onFallbackNotify()
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlaySidebarService::class.java))
        }
    }
}
@Composable
private fun SidebarOverlayContent(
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
    // null = แสดงทุกกลุ่ม, Long = กรองเฉพาะกลุ่มที่เลือก
    var selectedFilterGroupId by remember { mutableStateOf<Long?>(null) }

    // ถ้ากลุ่มที่กรองอยู่ถูกลบ ให้ดีดกลับเป็น "ทั้งหมด"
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
            shape = panelShape,
            color = Color(0xF50B1120),
            border = BorderStroke(1.dp, Color(0xFF14B8A6).copy(alpha = 0.45f)),
            tonalElevation = 8.dp,
            modifier = Modifier.width(292.dp).heightIn(max = 470.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // Header: [⛶ เปิดแอป]  ชื่อหัวข้อ  [− ย่อเก็บ]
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

                // แถบฟิลเตอร์กลุ่ม (แสดงเมื่อมีมากกว่า 1 กลุ่ม และไม่ได้อยู่ในหน้าสร้าง)
                if (!isAddingMode && groups.size > 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                    ) {
                        item {
                            val isAllSelected = selectedFilterGroupId == null
                            SidebarGroupChip(
                                label = "ทั้งหมด",
                                dotColor = null,
                                selected = isAllSelected,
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
                            color = Color(0xFF94A3B8),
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
                                val liveRemaining = if (isRunning && timer.targetEndTimeEpoch != null) {
                                    max(0L, timer.targetEndTimeEpoch - nowMillis)
                                } else {
                                    timer.remainingMillis
                                }

                                val containerBg = if (isRunning) {
                                    groupColor.copy(alpha = 0.16f)
                                } else {
                                    Color(0xFF451A03).copy(alpha = 0.65f)
                                }
                                val timeColor = if (isRunning) Color(0xFF5EEAD4) else Color(0xFFFCD34D)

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
                                    // แถบสีแนวตั้งประจำกลุ่ม (Cyber Accent Bar)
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
                                            // แสดงป้ายชื่อกลุ่มเมื่อดูโหมด "ทั้งหมด"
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
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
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
private fun SidebarGroupChip(
    label: String,
    dotColor: Color?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val activeBorder = dotColor ?: Color(0xFF5EEAD4)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) activeBorder.copy(alpha = 0.26f) else Color(0xFF1E293B),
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
        focusedBorderColor = Color(0xFF5EEAD4),
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = Color(0xFF5EEAD4),
        unfocusedLabelColor = Color(0xFF94A3B8)
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 1. เลือกกลุ่มปลายทาง
        if (groups.isNotEmpty()) {
            Text(
                text = "เลือกกลุ่ม",
                color = Color(0xFF94A3B8),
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

        // 2. แม่แบบด่วน (Preset) ของกลุ่มที่เลือก — แตะเพื่อเริ่มทันที!
        val groupPresets = selectedGroup?.presets.orEmpty()
        if (groupPresets.isNotEmpty()) {
            Text(
                text = "แม่แบบด่วน (แตะเพื่อเริ่มทันที)",
                color = Color(0xFF5EEAD4),
                style = MaterialTheme.typography.labelSmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(groupPresets, key = { it.id }) { preset ->
                    Surface(
                        onClick = { onLaunchPreset(preset.id) },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF134E4A),
                        border = BorderStroke(1.dp, Color(0xFF5EEAD4).copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "▶ ${preset.title}",
                            color = Color(0xFF5EEAD4),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        }

        // 3. กรอกคูลดาวน์เอง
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
                    val targetGroupId = selectedGroup?.id ?: return@Button
                    val h = hours.toLongOrNull() ?: 0L
                    val m = minutes.toLongOrNull() ?: 0L
                    val s = seconds.toLongOrNull() ?: 0L
                    val total = ((h * 3600) + (m * 60) + s) * 1000L
                    if (title.isNotBlank() && total > 0L) {
                        onSaveAndStart(targetGroupId, title.trim(), total, savePreset)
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