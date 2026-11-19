package com.charnonproject.cooldowntracker

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import com.charnonproject.cooldowntracker.core.service.OverlaySidebarService
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.ui.screen.dashboard.DashboardScreen
import com.charnonproject.cooldowntracker.ui.screen.settings.SettingsScreen
import com.charnonproject.cooldowntracker.ui.theme.CooldownTrackerTheme
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val settingsPreferences: AppSettingsPreferences by inject()
    private var openAddSheetTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        setContent {
            val settings by settingsPreferences.settingsFlow
                .collectAsState(initial = AppSettings())
            CooldownTrackerTheme(themeMode = settings.themeMode) {
                // ขอสิทธิ์แจ้งเตือนอัตโนมัติสำหรับ Android 13-16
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

                if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(onBack = { showSettings = false })
                } else {
                    DashboardScreen(
                        openAddSheetOnLaunch = openAddSheetTrigger,
                        onConsumeOpenAddSheet = { openAddSheetTrigger = false },
                        onOpenSettings = { showSettings = true },
                        onRequestOverlayPermission = {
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
                    )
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