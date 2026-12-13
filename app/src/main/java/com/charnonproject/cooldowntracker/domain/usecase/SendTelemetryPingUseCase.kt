package com.charnonproject.cooldowntracker.domain.usecase

import android.os.Build
import com.charnonproject.cooldowntracker.BuildConfig
import com.charnonproject.cooldowntracker.core.config.AppRemoteConfig
import com.charnonproject.cooldowntracker.data.local.AppGuardPreferences
import com.charnonproject.cooldowntracker.data.remote.TelemetryClient
import com.charnonproject.cooldowntracker.data.remote.model.TelemetryPingRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

class SendTelemetryPingUseCase(
    private val guardPreferences: AppGuardPreferences,
    private val telemetryClient: TelemetryClient,
    private val todayProvider: () -> String = { LocalDate.now().toString() },
    private val endpointUrlProvider: () -> String = { AppRemoteConfig.TELEMETRY_URL }
) {
    suspend fun sendIfDue() = withContext(Dispatchers.IO) {
        val url = endpointUrlProvider()
        if (url.isBlank()) return@withContext // รอเสียบ URL ของ Kobweb

        val today = todayProvider()
        val lastPingDate = guardPreferences.guardStateFlow.first().lastTelemetryPingDate
        if (lastPingDate == today) return@withContext // วันนี้ส่งไปแล้ว ไม่ยิงซ้ำ

        val installUuid = guardPreferences.getOrCreateInstallUuid()
        val payload = TelemetryPingRequest(
            appId = AppRemoteConfig.APP_ID,
            installId = installUuid,
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            androidSdk = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "",
            manufacturer = Build.MANUFACTURER ?: "",
            model = Build.MODEL ?: "",
            sentAtEpoch = System.currentTimeMillis()
        )

        val isSuccess = telemetryClient.sendPing(url = url, payload = payload)
        if (isSuccess) {
            guardPreferences.markTelemetrySent(today)
        }
    }
}