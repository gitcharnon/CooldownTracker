/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.charnonproject.cooldowntracker.domain.model.AppMode
import com.charnonproject.cooldowntracker.domain.model.AppSettings
import com.charnonproject.cooldowntracker.domain.model.AppThemeMode
import com.charnonproject.cooldowntracker.domain.model.SidebarSide
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

data class WorkerProfileHistory(
    val name: String,
    val deviceCode: String
)

class AppSettingsPreferences(context: Context) {

    private val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { File(context.filesDir, "datastore/sidebar_prefs.preferences_pb") }
    )

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        val modeName = prefs[KEY_ACTIVE_MODE] ?: AppMode.COOLDOWN.name
        val sideName = prefs[KEY_SIDEBAR_SIDE] ?: SidebarSide.RIGHT.name
        val themeName = prefs[KEY_THEME_MODE] ?: AppThemeMode.SYSTEM.name

        AppSettings(
            activeMode = runCatching { AppMode.valueOf(modeName) }.getOrDefault(AppMode.COOLDOWN),
            themeMode = runCatching { AppThemeMode.valueOf(themeName) }.getOrDefault(AppThemeMode.SYSTEM),
            isSidebarEnabled = prefs[KEY_SIDEBAR_ENABLED] ?: false,
            sidebarSide = runCatching { SidebarSide.valueOf(sideName) }.getOrDefault(SidebarSide.RIGHT),
            sidebarCollapsedAlpha = (prefs[KEY_SIDEBAR_ALPHA] ?: 0.85f).coerceIn(0.3f, 1.0f),
            popupDurationSeconds = prefs[KEY_POPUP_DURATION] ?: 6,
            isSoundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
            isVibrationEnabled = prefs[KEY_VIBRATION_ENABLED] ?: true,
            alertSoundUri = prefs[KEY_ALERT_SOUND_URI],
            alertSoundTitle = prefs[KEY_ALERT_SOUND_TITLE] ?: "เสียงเริ่มต้นของระบบ"
        )
    }

    val isSidebarEnabled: Flow<Boolean> = settingsFlow.map { it.isSidebarEnabled }

    val workerProfileHistory: Flow<List<WorkerProfileHistory>> = dataStore.data.map { prefs ->
        parseWorkerProfiles(prefs[KEY_WORKER_NAME_HISTORY])
    }

    suspend fun addWorkerProfileToHistory(name: String, deviceCode: String) {
        val cleanName = name.trim().replace("\n", " ").replace(PROFILE_DELIMITER, " ")
        val cleanDevice = deviceCode.trim().replace("\n", " ").replace(PROFILE_DELIMITER, " ")
        if (cleanName.isEmpty()) return
        dataStore.edit { prefs ->
            val current = parseWorkerProfiles(prefs[KEY_WORKER_NAME_HISTORY])
            val updated = (
                    listOf(WorkerProfileHistory(cleanName, cleanDevice)) +
                            current.filterNot { it.name.equals(cleanName, ignoreCase = true) }
                    ).take(15)
            prefs[KEY_WORKER_NAME_HISTORY] = serializeWorkerProfiles(updated)
        }
    }

    suspend fun removeWorkerProfileFromHistory(name: String) {
        val target = name.trim()
        dataStore.edit { prefs ->
            val updated = parseWorkerProfiles(prefs[KEY_WORKER_NAME_HISTORY])
                .filterNot { it.name.equals(target, ignoreCase = true) }
            prefs[KEY_WORKER_NAME_HISTORY] = serializeWorkerProfiles(updated)
        }
    }

    private fun parseWorkerProfiles(raw: String?): List<WorkerProfileHistory> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val parts = line.split(PROFILE_DELIMITER, limit = 2)
                WorkerProfileHistory(
                    name = parts[0].trim(),
                    deviceCode = parts.getOrNull(1)?.trim().orEmpty()
                )
            }
            .filter { it.name.isNotEmpty() }
    }

    private fun serializeWorkerProfiles(list: List<WorkerProfileHistory>): String =
        list.joinToString("\n") { "${it.name}$PROFILE_DELIMITER${it.deviceCode}" }

    suspend fun setActiveMode(mode: AppMode) {
        dataStore.edit { it[KEY_ACTIVE_MODE] = mode.name }
    }

    suspend fun setSidebarEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SIDEBAR_ENABLED] = enabled }
    }

    suspend fun setSidebarSide(side: SidebarSide) {
        dataStore.edit { it[KEY_SIDEBAR_SIDE] = side.name }
    }

    suspend fun setSidebarCollapsedAlpha(alpha: Float) {
        dataStore.edit { it[KEY_SIDEBAR_ALPHA] = alpha.coerceIn(0.3f, 1.0f) }
    }

    suspend fun setPopupDurationSeconds(seconds: Int) {
        dataStore.edit { it[KEY_POPUP_DURATION] = seconds }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SOUND_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_VIBRATION_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAlertSound(uri: String?, title: String) {
        dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(KEY_ALERT_SOUND_URI)
            } else {
                prefs[KEY_ALERT_SOUND_URI] = uri
            }
            prefs[KEY_ALERT_SOUND_TITLE] = title.ifBlank { "เสียงเริ่มต้นของระบบ" }
        }
    }

    companion object {
        private const val PROFILE_DELIMITER = "||"
        private val KEY_ACTIVE_MODE = stringPreferencesKey("active_mode")
        private val KEY_SIDEBAR_ENABLED = booleanPreferencesKey("sidebar_enabled")
        private val KEY_SIDEBAR_SIDE = stringPreferencesKey("sidebar_side")
        private val KEY_SIDEBAR_ALPHA = floatPreferencesKey("sidebar_alpha")
        private val KEY_POPUP_DURATION = intPreferencesKey("popup_duration_sec")
        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val KEY_VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_WORKER_NAME_HISTORY = stringPreferencesKey("worker_name_history")
        private val KEY_ALERT_SOUND_URI = stringPreferencesKey("alert_sound_uri")
        private val KEY_ALERT_SOUND_TITLE = stringPreferencesKey("alert_sound_title")
    }
}