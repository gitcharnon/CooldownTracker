/*
- Copyright (c) 2026 CharnonProject. All rights reserved.
- Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.AppLifecycleState
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.usecase.CheckAppVersionUseCase
import com.charnonproject.cooldowntracker.domain.usecase.SendTelemetryPingUseCase
import com.charnonproject.cooldowntracker.ui.components.AppBlockedScreen
import com.charnonproject.cooldowntracker.ui.components.OptionalUpdateDialog
import com.charnonproject.cooldowntracker.ui.screen.dashboard.DashboardScreen
import com.charnonproject.cooldowntracker.ui.screen.settings.SettingsScreen
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.SurveyDashboardScreen
import com.charnonproject.cooldowntracker.ui.theme.CooldownTrackerTheme
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val settingsPreferences: AppSettingsPreferences by inject()
    private val checkAppVersionUseCase: CheckAppVersionUseCase by inject()
    private val sendTelemetryPingUseCase: SendTelemetryPingUseCase by inject()
    private var openAddSheetTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyAdaptiveOrientation()
        handleIncomingIntent(intent)

        setContent {
            val settings by settingsPreferences.settingsFlow
                .collectAsState(initial = AppSettings())
            val lifecycleState by checkAppVersionUseCase
                .observeLifecycleState()
                .collectAsState(initial = AppLifecycleState.Active)
            val scope = rememberCoroutineScope()

            CooldownTrackerTheme(themeMode = settings.themeMode) {
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = {}
                )
                LaunchedEffect(Unit) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    launch { checkAppVersionUseCase.refreshInBackground() }
                    launch { sendTelemetryPingUseCase.sendIfDue() }
                }

                var showSettings by remember { mutableStateOf(false) }
                var bypassForEmergencyExport by remember { mutableStateOf(false) }

                val onModeChange: (AppMode) -> Unit = { newMode ->
                    scope.launch { settingsPreferences.setActiveMode(newMode) }
                }

                val onRequestOverlayPermission: () -> Unit = {
                    if (!Settings.canDrawOverlays(this@MainActivity)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            "package:$packageName".toUri()
                        )
                        startActivity(intent)
                    } else {
                        OverlaySidebarService.start(this@MainActivity)
                    }
                }

                val currentState = lifecycleState
                val isBlocked = (currentState is AppLifecycleState.Discontinued ||
                        currentState is AppLifecycleState.ForceUpdate) && !bypassForEmergencyExport

                when {
                    isBlocked && currentState is AppLifecycleState.Discontinued -> {
                        AppBlockedScreen(
                            isDiscontinued = true,
                            message = currentState.message,
                            downloadUrl = null,
                            hasActiveShift = currentState.hasActiveShift,
                            onEmergencyExportShift = { bypassForEmergencyExport = true }
                        )
                    }

                    isBlocked && currentState is AppLifecycleState.ForceUpdate -> {
                        AppBlockedScreen(
                            isDiscontinued = false,
                            message = currentState.message,
                            downloadUrl = currentState.downloadUrl,
                            hasActiveShift = currentState.hasActiveShift,
                            onEmergencyExportShift = { bypassForEmergencyExport = true }
                        )
                    }

                    bypassForEmergencyExport -> {
                        BackHandler { bypassForEmergencyExport = false }
                        SurveyDashboardScreen(
                            onModeChange = { bypassForEmergencyExport = false },
                            onOpenSettings = { bypassForEmergencyExport = false },
                            onRequestOverlayPermission = onRequestOverlayPermission
                        )
                    }

                    showSettings -> {
                        BackHandler { showSettings = false }
                        SettingsScreen(onBack = { showSettings = false })
                    }

                    settings.activeMode == AppMode.COOLDOWN -> {
                        DashboardScreen(
                            openAddSheetOnLaunch = openAddSheetTrigger,
                            onConsumeOpenAddSheet = { openAddSheetTrigger = false },
                            onOpenSettings = { showSettings = true },
                            onModeChange = onModeChange,
                            onRequestOverlayPermission = onRequestOverlayPermission
                        )
                    }

                    settings.activeMode == AppMode.TRAFFIC_SURVEY -> {
                        SurveyDashboardScreen(
                            onModeChange = onModeChange,
                            onOpenSettings = { showSettings = true },
                            onRequestOverlayPermission = onRequestOverlayPermission
                        )
                    }
                }

                if (currentState is AppLifecycleState.OptionalUpdate) {
                    OptionalUpdateDialog(
                        state = currentState,
                        onDismissSkip = { skippedCode ->
                            scope.launch { checkAppVersionUseCase.skipOptionalUpdate(skippedCode) }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    @SuppressLint("SourceLockedOrientationActivity")
    private fun applyAdaptiveOrientation() {
        val isPhone = resources.configuration.smallestScreenWidthDp < 600
        requestedOrientation = if (isPhone) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(OverlaySidebarService.EXTRA_OPEN_ADD_SHEET, false) == true) {
            openAddSheetTrigger = true
            intent.removeExtra(OverlaySidebarService.EXTRA_OPEN_ADD_SHEET)
        }
    }
}