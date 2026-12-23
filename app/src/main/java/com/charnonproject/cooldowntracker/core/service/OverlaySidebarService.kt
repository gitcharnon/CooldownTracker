/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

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
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.ServiceCompat
import androidx.core.net.toUri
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
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelReader
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.mapper.SurveyCellMapper
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.CooldownTimerModel
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import com.charnonproject.cooldowntracker.domain.model.SurveyRecordModel
import com.charnonproject.cooldowntracker.domain.model.SurveyShiftType
import com.charnonproject.cooldowntracker.domain.model.TimerPresetModel
import com.charnonproject.cooldowntracker.domain.model.TimerStatus
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.CalculateSurveyTableUseCase
import com.charnonproject.cooldowntracker.domain.usecase.LaunchPresetUseCase
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.StartTimerUseCase
import com.charnonproject.cooldowntracker.ui.screen.dashboard.CooldownSidebarContent
import com.charnonproject.cooldowntracker.ui.screen.dashboard.SidebarGroupInfo
import com.charnonproject.cooldowntracker.ui.screen.dashboard.SidebarTimerItem
import com.charnonproject.cooldowntracker.ui.screen.surveysidebar.SurveyDataViewerOverlay
import com.charnonproject.cooldowntracker.ui.screen.surveysidebar.SurveySidebarContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import timber.log.Timber
import kotlin.math.roundToInt

class OverlaySidebarService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val repository: TimerRepository by inject()
    private val alarmScheduler: AlarmScheduler by inject()
    private val startTimerUseCase: StartTimerUseCase by inject()
    private val pauseTimerUseCase: PauseTimerUseCase by inject()
    private val notificationHelper: NotificationHelper by inject()
    private val launchPresetUseCase: LaunchPresetUseCase by inject()
    private val settingsPreferences: AppSettingsPreferences by inject()
    private val surveyRepository: SurveyRepository by inject()
    private val excelExporter: SurveyExcelExporter by inject()
    private val excelReader: SurveyExcelReader by inject()
    private val calculateSurveyTableUseCase: CalculateSurveyTableUseCase by inject()
    private val isExportingExcel = MutableStateFlow(false)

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
                val uri = soundUri?.takeIf { it.isNotBlank() }?.toUri()
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                alertRingtone?.stop()
                alertRingtone =
                    RingtoneManager.getRingtone(applicationContext, uri)?.apply { play() }
            }
        }
        if (enableVibration) {
            runCatching {
                val vibrator =
                    (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                vibrator.vibrate(
                    VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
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

        var savedSidebarY = layoutParams.y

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

        fun setDataViewerWindowMode(open: Boolean, side: SidebarSide) {
            val view = composeView ?: return
            if (open) {
                savedSidebarY = layoutParams.y
                val dm = resources.displayMetrics
                layoutParams.width = (dm.widthPixels * 0.94f).roundToInt()
                layoutParams.height = (dm.heightPixels * 0.80f).roundToInt()
                layoutParams.gravity = Gravity.CENTER
                layoutParams.x = 0
                layoutParams.y = 0
                layoutParams.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            } else {
                layoutParams.width = WindowManager.LayoutParams.WRAP_CONTENT
                layoutParams.height = WindowManager.LayoutParams.WRAP_CONTENT
                layoutParams.gravity = Gravity.TOP or if (side == SidebarSide.LEFT) {
                    Gravity.START
                } else {
                    Gravity.END
                }
                layoutParams.x = 0
                layoutParams.y = savedSidebarY
                layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            }
            windowManager.updateViewLayout(view, layoutParams)
        }

        fun openMainApp() {
            val intent = Intent(this@OverlaySidebarService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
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

                    LaunchedEffect(settings.sidebarSide, settings.activeMode) {
                        if (settings.activeMode == AppMode.TRAFFIC_SURVEY) return@LaunchedEffect
                        val targetView = composeView ?: return@LaunchedEffect
                        layoutParams.width = WindowManager.LayoutParams.WRAP_CONTENT
                        layoutParams.height = WindowManager.LayoutParams.WRAP_CONTENT
                        layoutParams.gravity =
                            Gravity.TOP or if (settings.sidebarSide == SidebarSide.LEFT) {
                                Gravity.START
                            } else {
                                Gravity.END
                            }
                        layoutParams.y = savedSidebarY
                        windowManager.updateViewLayout(targetView, layoutParams)
                    }

                    if (settings.activeMode == AppMode.TRAFFIC_SURVEY) {
                        val activeSession by surveyRepository.observeActiveSession()
                            .collectAsState(initial = null)
                        val surveyRecords by remember(activeSession?.id) {
                            activeSession?.let { surveyRepository.observeRecordsForSession(it.id) }
                                ?: flowOf(emptyList())
                        }.collectAsState(initial = emptyList())
                        val surveyEvents by remember(activeSession?.id) {
                            activeSession?.let { surveyRepository.observeEventsForSession(it.id) }
                                ?: flowOf(emptyList())
                        }.collectAsState(initial = emptyList())
                        val alertTrigger by surveyAlertTrigger.collectAsState()
                        val exporting by isExportingExcel.collectAsState()
                        var isDataViewerOpen by remember { mutableStateOf(false) }

                        LaunchedEffect(isDataViewerOpen, settings.sidebarSide) {
                            setDataViewerWindowMode(isDataViewerOpen, settings.sidebarSide)
                        }

                        val saveHourlyGridAction: (
                            Long, Int?, Int?, Int?, Int?, Int?, Int?, String?
                        ) -> Unit = { recordId, p1, p2, p3, v1, v2, v3, remark ->
                            alertRingtone?.stop()
                            surveyAlertTrigger.value = 0L
                            notificationHelper.dismissSurveyAlert()
                            serviceScope.launch {
                                surveyRepository.recordHourlyGrid(
                                    recordId, p1, p2, p3, v1, v2, v3, remark
                                )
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
                                    val s = activeSession
                                    val lastRec = surveyRecords.maxByOrNull { it.slotIndex }
                                    val isFinalNight = lastRec != null &&
                                            lastRec.dayNumber >= 2 &&
                                            lastRec.shiftType == SurveyShiftType.NIGHT
                                    if (s != null && !isFinalNight) {
                                        notificationHelper.showShiftHandoverAlert(
                                            siteName = s.siteName,
                                            shiftLabel = lastRec?.shiftType?.displayName ?: "ผลัด"
                                        )
                                    }
                                }
                            }
                        }

                        if (isDataViewerOpen) {
                            var templateCellMap by remember(activeSession?.templateFileUri) {
                                mutableStateOf(emptyMap<String, String>())
                            }

                            LaunchedEffect(activeSession?.templateFileUri) {
                                val uriStr = activeSession?.templateFileUri ?: return@LaunchedEffect
                                val fileName = activeSession?.templateFileName ?: "template.xlsx"
                                val result = withContext(Dispatchers.IO) {
                                    excelReader.readTemplateInfo(uriStr.toUri(), fileName)
                                }
                                result.onSuccess { parsed ->
                                    templateCellMap = parsed.existingCellMap
                                }
                            }

                            val mergedRecords = remember(surveyRecords, templateCellMap) {
                                mergeRecordsWithTemplateSheet(surveyRecords, templateCellMap)
                            }

                            val currentTarget = surveyRecords.firstOrNull { !it.isRecorded }
                                ?: surveyRecords.maxByOrNull { it.slotIndex }
                            SurveyDataViewerOverlay(
                                initialDay = currentTarget?.dayNumber ?: activeSession?.dayNumber
                                ?: 1,
                                initialShift = currentTarget?.shiftType ?: SurveyShiftType.MORNING,
                                records = mergedRecords,
                                events = surveyEvents,
                                calculateTableUseCase = calculateSurveyTableUseCase,
                                onSaveHourlyGrid = saveHourlyGridAction,
                                onUpdateEventLog = { eventId, startEpoch, endEpoch, note ->
                                    serviceScope.launch {
                                        surveyRepository.updateEventLog(
                                            eventId,
                                            startEpoch,
                                            endEpoch,
                                            note
                                        )
                                    }
                                },
                                onDeleteEventLog = { eventId ->
                                    serviceScope.launch {
                                        surveyRepository.deleteEventLog(eventId)
                                    }
                                },
                                onClose = { isDataViewerOpen = false }
                            )
                        } else {
                            SurveySidebarContent(
                                session = activeSession,
                                records = surveyRecords,
                                events = surveyEvents,
                                sidebarSide = settings.sidebarSide,
                                collapsedAlpha = settings.sidebarCollapsedAlpha,
                                alertTrigger = alertTrigger,
                                onConsumeAlertTrigger = { surveyAlertTrigger.value = 0L },
                                isExporting = exporting,
                                onDragY = { deltaY ->
                                    layoutParams.y =
                                        (layoutParams.y + deltaY.roundToInt()).coerceAtLeast(100)
                                    savedSidebarY = layoutParams.y
                                    windowManager.updateViewLayout(this, layoutParams)
                                },
                                onToggleInputMode = { isInputMode -> setOverlayFocusable(isInputMode) },
                                onSaveHourlyGrid = saveHourlyGridAction,
                                onToggleRealtimeEvent = { eventType ->
                                    val s = activeSession ?: return@SurveySidebarContent
                                    val dayNum =
                                        surveyRecords.firstOrNull { !it.isRecorded }?.dayNumber
                                            ?: s.dayNumber
                                    serviceScope.launch {
                                        surveyRepository.toggleRealtimeEvent(
                                            s.id,
                                            dayNum,
                                            eventType
                                        )
                                    }
                                },
                                onAddSpecialEvent = { note ->
                                    val s = activeSession ?: return@SurveySidebarContent
                                    val dayNum =
                                        surveyRecords.firstOrNull { !it.isRecorded }?.dayNumber
                                            ?: s.dayNumber
                                    serviceScope.launch {
                                        surveyRepository.addSpecialEvent(s.id, dayNum, note)
                                    }
                                },
                                onOpenApp = ::openMainApp,
                                onOpenDataViewer = {
                                    surveyAlertTrigger.value = 0L
                                    isDataViewerOpen = true
                                },
                                onOpenExcelFile = {
                                    val s = activeSession ?: return@SurveySidebarContent
                                    serviceScope.launch {
                                        isExportingExcel.value = true
                                        val res = excelExporter.exportPatchedExcel(
                                            s,
                                            surveyRecords,
                                            surveyEvents
                                        )
                                        isExportingExcel.value = false
                                        res.onSuccess { uri ->
                                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(
                                                    uri,
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                                )
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            runCatching { startActivity(viewIntent) }.onFailure {
                                                Toast.makeText(
                                                    this@OverlaySidebarService,
                                                    "ไม่พบแอปเปิดไฟล์ Excel",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                this@OverlaySidebarService,
                                                "เปิดไฟล์ไม่สำเร็จ: ${err.message}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onExportAndShareForEnd = {
                                    val s = activeSession ?: return@SurveySidebarContent
                                    serviceScope.launch {
                                        isExportingExcel.value = true
                                        val finalizedEvents =
                                            surveyRepository.finalizeOngoingEventsForShiftEnd(s.id)
                                        val res = excelExporter.exportPatchedExcel(
                                            s,
                                            surveyRecords,
                                            finalizedEvents
                                        )
                                        isExportingExcel.value = false

                                        res.onSuccess { uri ->
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type =
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            val chooser =
                                                Intent.createChooser(sendIntent, "ส่งต่อไฟล์ Excel")
                                                    .apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                            runCatching { startActivity(chooser) }.onFailure {
                                                Toast.makeText(
                                                    this@OverlaySidebarService,
                                                    "ไม่พบแอปสำหรับส่งต่อไฟล์",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                this@OverlaySidebarService,
                                                "ส่งออกไฟล์ไม่สำเร็จ: ${err.message}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onConfirmEndSession = {
                                    val s = activeSession ?: return@SurveySidebarContent
                                    serviceScope.launch {
                                        val finalizedEvents =
                                            surveyRepository.finalizeOngoingEventsForShiftEnd(s.id)
                                        excelExporter.saveSessionToArchive(
                                            s,
                                            surveyRecords,
                                            finalizedEvents
                                        )
                                            .onSuccess { archive ->
                                                val prunedPaths =
                                                    surveyRepository.saveArchiveRecord(
                                                        archive,
                                                        maxKeepCount = 30
                                                    )
                                                excelExporter.deleteArchiveFiles(prunedPaths)
                                            }
                                        surveyRepository.endActiveSession()
                                        surveyRepository.pruneOldInactiveSessions(keepLastCount = 15)
                                        alarmScheduler.cancelSurveyAlarm()
                                        notificationHelper.dismissShiftHandoverAlert()
                                        Toast.makeText(
                                            this@OverlaySidebarService,
                                            "จบงานและสำรองไฟล์เข้าคลังเรียบร้อย",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onAppendOvertime = { isHalfHour ->
                                    val s = activeSession ?: return@SurveySidebarContent
                                    serviceScope.launch {
                                        surveyRepository.appendOvertimeSlot(s.id, isHalfHour)
                                        notificationHelper.dismissShiftHandoverAlert()
                                        val nextTarget =
                                            surveyRepository.getNextPendingAlarmTarget()
                                        if (nextTarget != null) {
                                            alarmScheduler.scheduleSurveyRecordAlarm(
                                                recordId = nextTarget.recordId,
                                                title = nextTarget.title,
                                                subtitle = nextTarget.subtitle,
                                                roleCol = nextTarget.roleCol,
                                                triggerAtMillis = nextTarget.scheduledEpoch
                                            )
                                        }
                                        val label = if (isHalfHour) "+30 นาที" else "+1 ชม."
                                        Toast.makeText(
                                            this@OverlaySidebarService,
                                            "เพิ่มรอบต่อเวลา $label แล้ว",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    } else {
                        CooldownSidebarContent(
                            groups = groupInfos,
                            timers = activeTimers,
                            sidebarSide = settings.sidebarSide,
                            collapsedAlpha = settings.sidebarCollapsedAlpha,
                            onDragY = { deltaY ->
                                layoutParams.y =
                                    (layoutParams.y + deltaY.roundToInt()).coerceAtLeast(100)
                                savedSidebarY = layoutParams.y
                                windowManager.updateViewLayout(this, layoutParams)
                            },
                            onToggleInputMode = { isInputMode -> setOverlayFocusable(isInputMode) },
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
                                    val targetEnd = now + durationMillis
                                    val newId = repository.insertTimerAndReturnId(
                                        CooldownTimerModel(
                                            groupId = groupId,
                                            title = title,
                                            status = TimerStatus.RUNNING,
                                            totalDurationMillis = durationMillis,
                                            targetEndTimeEpoch = targetEnd,
                                            remainingMillis = durationMillis,
                                            startedAtEpoch = now,
                                            updatedAtEpoch = now
                                        )
                                    )
                                    if (newId > 0L) {
                                        alarmScheduler.scheduleExactAlarm(newId, title, targetEnd)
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
                            onOpenApp = ::openMainApp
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
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
        alarmManager.set(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + 1000L,
            pendingIntent
        )
    }

    companion object {
        const val EXTRA_OPEN_ADD_SHEET = "extra_open_add_sheet"
        const val ACTION_SURVEY_DUE_ALERT =
            "com.charnonproject.cooldowntracker.ACTION_SURVEY_DUE_ALERT"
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
                Timber.e(
                    err,
                    "Cannot wake OverlaySidebarService from background, falling back to notification"
                )
                onFallbackNotify()
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlaySidebarService::class.java))
        }
    }
}

private fun mergeRecordsWithTemplateSheet(
    activeRecords: List<SurveyRecordModel>,
    cellMap: Map<String, String>
): List<SurveyRecordModel> {
    if (cellMap.isEmpty()) return activeRecords

    val activeByKey = activeRecords
        .filter { !it.isExtraHalfHour }
        .associateBy { Triple(it.dayNumber, it.shiftType, it.hourIndex) }

    val merged = activeRecords.toMutableList()

    for (day in 1..2) {
        for (shift in SurveyShiftType.entries) {
            for (hour in 1..8) {
                val key = Triple(day, shift, hour)
                if (activeByKey.containsKey(key)) continue

                val cells = SurveyCellMapper.mapHourlyRowCells(day, shift, hour)
                val p1 = cellMap[cells.peopleCol1Cell]?.toDoubleOrNull()?.toInt()
                val p2 = cellMap[cells.peopleCol2Cell]?.toDoubleOrNull()?.toInt()
                val p3 = cellMap[cells.peopleCol3Cell]?.toDoubleOrNull()?.toInt()
                val v1 = cellMap[cells.vehicleCol1Cell]?.toDoubleOrNull()?.toInt()
                val v2 = cellMap[cells.vehicleCol2Cell]?.toDoubleOrNull()?.toInt()
                val v3 = cellMap[cells.vehicleCol3Cell]?.toDoubleOrNull()?.toInt()
                val remark = cellMap[cells.remarkCell]?.trim()?.takeIf { it.isNotEmpty() }

                if (p1 != null || p2 != null || p3 != null || v1 != null || v2 != null || v3 != null || remark != null) {
                    merged.add(
                        SurveyRecordModel(
                            id = -1L,
                            sessionId = 0L,
                            slotIndex = -1,
                            dayNumber = day,
                            shiftType = shift,
                            hourIndex = hour,
                            scheduledEpoch = 0L,
                            peopleCol1 = p1,
                            peopleCol2 = p2,
                            peopleCol3 = p3,
                            vehicleCol1 = v1,
                            vehicleCol2 = v2,
                            vehicleCol3 = v3,
                            remark = remark,
                            isRecorded = true
                        )
                    )
                }
            }
        }
    }
    return merged
}