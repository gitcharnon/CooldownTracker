package com.charnonproject.cooldowntracker

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.ui.components.ModeSwitcherDropdown
import com.charnonproject.cooldowntracker.ui.screen.dashboard.DashboardScreen
import com.charnonproject.cooldowntracker.ui.screen.settings.SettingsScreen
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.SurveyDashboardScreen
import com.charnonproject.cooldowntracker.ui.theme.CooldownTrackerTheme
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val settingsPreferences: AppSettingsPreferences by inject()
    private var openAddSheetTrigger by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isPhone = resources.configuration.smallestScreenWidthDp < 600
        requestedOrientation = if (isPhone) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
        handleIncomingIntent(intent)

        setContent {
            val settings by settingsPreferences.settingsFlow
                .collectAsState(initial = AppSettings())
            val scope = rememberCoroutineScope()

            CooldownTrackerTheme(themeMode = settings.themeMode) {
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = {}
                )
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                var showSettings by remember { mutableStateOf(false) }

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

                when {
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
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(OverlaySidebarService.EXTRA_OPEN_ADD_SHEET, false) == true) {
            openAddSheetTrigger = true
            intent.removeExtra(OverlaySidebarService.EXTRA_OPEN_ADD_SHEET)
        }
    }
}