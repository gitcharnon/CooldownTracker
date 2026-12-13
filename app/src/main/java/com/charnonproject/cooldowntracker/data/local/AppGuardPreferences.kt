package com.charnonproject.cooldowntracker.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.appGuardDataStore by preferencesDataStore(name = "app_guard_prefs")

data class CachedAppGuardState(
    val cachedAppStatus: String = "ACTIVE", // "ACTIVE" | "FORCE_UPDATE" | "DISCONTINUED"
    val minSupportedVersionCode: Int = 1,
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val updateUrl: String = "",
    val statusMessage: String = "",
    val skippedVersionCode: Int = 0,
    val lastTelemetryPingDate: String = ""
)

class AppGuardPreferences(private val context: Context) {

    private object Keys {
        val INSTALL_UUID = stringPreferencesKey("install_uuid")
        val CACHED_APP_STATUS = stringPreferencesKey("cached_app_status")
        val CACHED_MIN_SUPPORTED_VER = intPreferencesKey("cached_min_supported_ver")
        val CACHED_LATEST_VER_CODE = intPreferencesKey("cached_latest_ver_code")
        val CACHED_LATEST_VER_NAME = stringPreferencesKey("cached_latest_ver_name")
        val CACHED_UPDATE_URL = stringPreferencesKey("cached_update_url")
        val CACHED_STATUS_MESSAGE = stringPreferencesKey("cached_status_message")
        val SKIPPED_VERSION_CODE = intPreferencesKey("skipped_version_code")
        val LAST_TELEMETRY_PING_DATE = stringPreferencesKey("last_telemetry_ping_date")
    }

    val guardStateFlow: Flow<CachedAppGuardState> = context.appGuardDataStore.data.map { prefs ->
        CachedAppGuardState(
            cachedAppStatus = prefs[Keys.CACHED_APP_STATUS] ?: "ACTIVE",
            minSupportedVersionCode = prefs[Keys.CACHED_MIN_SUPPORTED_VER] ?: 1,
            latestVersionCode = prefs[Keys.CACHED_LATEST_VER_CODE] ?: 0,
            latestVersionName = prefs[Keys.CACHED_LATEST_VER_NAME] ?: "",
            updateUrl = prefs[Keys.CACHED_UPDATE_URL] ?: "",
            statusMessage = prefs[Keys.CACHED_STATUS_MESSAGE] ?: "",
            skippedVersionCode = prefs[Keys.SKIPPED_VERSION_CODE] ?: 0,
            lastTelemetryPingDate = prefs[Keys.LAST_TELEMETRY_PING_DATE] ?: ""
        )
    }

    suspend fun getOrCreateInstallUuid(): String {
        val current = context.appGuardDataStore.data.first()[Keys.INSTALL_UUID]
        if (!current.isNullOrBlank()) return current
        val created = UUID.randomUUID().toString()
        context.appGuardDataStore.edit { it[Keys.INSTALL_UUID] = created }
        return created
    }

    suspend fun saveRemoteVersionState(
        appStatus: String,
        minSupportedVersionCode: Int,
        latestVersionCode: Int,
        latestVersionName: String,
        updateUrl: String,
        statusMessage: String
    ) {
        context.appGuardDataStore.edit { prefs ->
            prefs[Keys.CACHED_APP_STATUS] = appStatus
            prefs[Keys.CACHED_MIN_SUPPORTED_VER] = minSupportedVersionCode
            prefs[Keys.CACHED_LATEST_VER_CODE] = latestVersionCode
            prefs[Keys.CACHED_LATEST_VER_NAME] = latestVersionName
            prefs[Keys.CACHED_UPDATE_URL] = updateUrl
            prefs[Keys.CACHED_STATUS_MESSAGE] = statusMessage
        }
    }

    suspend fun markVersionSkipped(versionCode: Int) {
        context.appGuardDataStore.edit { it[Keys.SKIPPED_VERSION_CODE] = versionCode }
    }

    suspend fun markTelemetrySent(dateString: String) {
        context.appGuardDataStore.edit { it[Keys.LAST_TELEMETRY_PING_DATE] = dateString }
    }
}