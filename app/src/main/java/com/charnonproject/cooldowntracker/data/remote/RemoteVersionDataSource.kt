package com.charnonproject.cooldowntracker.data.remote

import com.charnonproject.cooldowntracker.core.config.AppRemoteConfig
import com.charnonproject.cooldowntracker.data.remote.model.RemoteVersionInfo
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import timber.log.Timber

class RemoteVersionDataSource(
    private val httpClient: HttpClient,
    private val json: Json
) {
    suspend fun fetchVersionInfo(): RemoteVersionInfo? {
        return try {
            val response = httpClient.get(AppRemoteConfig.VERSION_CHECK_URL)
            if (!response.status.isSuccess()) {
                Timber.w("Version check HTTP ${response.status.value}")
                return null
            }
            val rawBody = response.bodyAsText()
            json.decodeFromString<RemoteVersionInfo>(rawBody)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // ออฟไลน์หรือ Timeout — ข้ามเงียบๆ ตามหลัก Offline-First
            Timber.d(e, "Skipped remote version check (offline or timeout)")
            null
        }
    }
}