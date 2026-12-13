package com.charnonproject.cooldowntracker.domain.usecase

import com.charnonproject.cooldowntracker.BuildConfig
import com.charnonproject.cooldowntracker.data.local.AppGuardPreferences
import com.charnonproject.cooldowntracker.data.local.CachedAppGuardState
import com.charnonproject.cooldowntracker.data.remote.RemoteVersionDataSource
import com.charnonproject.cooldowntracker.domain.model.AppLifecycleState
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class CheckAppVersionUseCase(
    private val guardPreferences: AppGuardPreferences,
    private val remoteDataSource: RemoteVersionDataSource,
    private val surveyRepository: SurveyRepository
) {
    /**
     * อ่านสถานะจาก DataStore ทันที (Offline-First) พร้อมเช็กว่ามีผลัดค้างอยู่หรือไม่
     */
    fun observeLifecycleState(
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Flow<AppLifecycleState> {
        return combine(
            guardPreferences.guardStateFlow,
            surveyRepository.observeActiveSession() // ปรับชื่อเมธอดให้ตรงกับ SurveyRepository ของคุณ
        ) { cached, activeSession ->
            evaluateState(
                cached = cached,
                currentVersionCode = currentVersionCode,
                hasActiveShift = activeSession != null
            )
        }
    }

    /**
     * ยิงเช็ก GitHub version.json ในพื้นหลังแล้วอัปเดตลง DataStore
     */
    suspend fun refreshInBackground() = withContext(Dispatchers.IO) {
        val remote = remoteDataSource.fetchVersionInfo() ?: return@withContext
        val normalizedStatus = if (remote.status.equals("discontinued", ignoreCase = true)) {
            "DISCONTINUED"
        } else {
            "ACTIVE"
        }

        guardPreferences.saveRemoteVersionState(
            appStatus = normalizedStatus,
            minSupportedVersionCode = remote.minSupportedVersionCode,
            latestVersionCode = remote.latestVersionCode,
            latestVersionName = remote.latestVersionName,
            updateUrl = remote.downloadUrl,
            statusMessage = remote.message
        )
    }

    suspend fun skipOptionalUpdate(versionCode: Int) {
        guardPreferences.markVersionSkipped(versionCode)
    }

    companion object {
        fun evaluateState(
            cached: CachedAppGuardState,
            currentVersionCode: Int,
            hasActiveShift: Boolean
        ): AppLifecycleState {
            if (cached.cachedAppStatus == "DISCONTINUED") {
                return AppLifecycleState.Discontinued(
                    message = cached.statusMessage.ifBlank {
                        "แอปพลิเคชันยุติการพัฒนาและการให้บริการแล้ว"
                    },
                    hasActiveShift = hasActiveShift
                )
            }

            if (currentVersionCode < cached.minSupportedVersionCode) {
                return AppLifecycleState.ForceUpdate(
                    downloadUrl = cached.updateUrl,
                    message = cached.statusMessage.ifBlank {
                        "กรุณาอัปเดตเป็นเวอร์ชันล่าสุดเพื่อใช้งานต่อ"
                    },
                    hasActiveShift = hasActiveShift
                )
            }

            if (
                cached.latestVersionCode > currentVersionCode &&
                cached.latestVersionCode != cached.skippedVersionCode &&
                cached.updateUrl.isNotBlank()
            ) {
                return AppLifecycleState.OptionalUpdate(
                    latestVersionCode = cached.latestVersionCode,
                    latestVersionName = cached.latestVersionName,
                    downloadUrl = cached.updateUrl,
                    message = cached.statusMessage
                )
            }

            return AppLifecycleState.Active
        }
    }
}