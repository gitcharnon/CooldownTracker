package com.charnonproject.cooldowntracker.data.remote

import com.charnonproject.cooldowntracker.core.config.AppRemoteConfig
import com.charnonproject.cooldowntracker.data.remote.model.TelemetryPingRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import timber.log.Timber

class TelemetryClient(
    private val httpClient: HttpClient
) {
    suspend fun sendPing(
        url: String,
        payload: TelemetryPingRequest
    ): Boolean {
        return try {
            val response = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                if (AppRemoteConfig.TELEMETRY_APP_KEY.isNotBlank()) {
                    header("X-App-Key", AppRemoteConfig.TELEMETRY_APP_KEY)
                }
                setBody(payload)
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.d(e, "Skipped telemetry ping (offline or timeout)")
            false
        }
    }
}