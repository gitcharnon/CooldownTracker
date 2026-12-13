package com.charnonproject.cooldowntracker.domain.usecase

import com.charnonproject.cooldowntracker.data.local.CachedAppGuardState
import com.charnonproject.cooldowntracker.domain.model.AppLifecycleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckAppVersionUseCaseTest {

    @Test
    fun `discontinued status locks app and preserves active shift flag`() {
        val cached = CachedAppGuardState(
            cachedAppStatus = "DISCONTINUED",
            statusMessage = "ยุติการให้บริการชั่วคราว"
        )

        val result = CheckAppVersionUseCase.evaluateState(
            cached = cached,
            currentVersionCode = 4,
            hasActiveShift = true
        )

        assertTrue(result is AppLifecycleState.Discontinued)
        val state = result as AppLifecycleState.Discontinued
        assertEquals("ยุติการให้บริการชั่วคราว", state.message)
        assertTrue(state.hasActiveShift)
    }

    @Test
    fun `version below minSupportedVersionCode triggers ForceUpdate`() {
        val cached = CachedAppGuardState(
            cachedAppStatus = "ACTIVE",
            minSupportedVersionCode = 5,
            updateUrl = "https://github.com/gitcharnon/CooldownTracker/releases/latest",
            statusMessage = "กรุณาอัปเดต"
        )

        val result = CheckAppVersionUseCase.evaluateState(
            cached = cached,
            currentVersionCode = 4,
            hasActiveShift = false
        )

        assertTrue(result is AppLifecycleState.ForceUpdate)
    }

    @Test
    fun `newer version not skipped triggers OptionalUpdate`() {
        val cached = CachedAppGuardState(
            cachedAppStatus = "ACTIVE",
            minSupportedVersionCode = 3,
            latestVersionCode = 5,
            latestVersionName = "1.3.0",
            updateUrl = "https://github.com/gitcharnon/CooldownTracker/releases/latest",
            skippedVersionCode = 0
        )

        val result = CheckAppVersionUseCase.evaluateState(
            cached = cached,
            currentVersionCode = 4,
            hasActiveShift = false
        )

        assertTrue(result is AppLifecycleState.OptionalUpdate)
        assertEquals("1.3.0", (result as AppLifecycleState.OptionalUpdate).latestVersionName)
    }

    @Test
    fun `skipped optional version returns Active`() {
        val cached = CachedAppGuardState(
            cachedAppStatus = "ACTIVE",
            minSupportedVersionCode = 3,
            latestVersionCode = 5,
            latestVersionName = "1.3.0",
            updateUrl = "https://github.com/gitcharnon/CooldownTracker/releases/latest",
            skippedVersionCode = 5
        )

        val result = CheckAppVersionUseCase.evaluateState(
            cached = cached,
            currentVersionCode = 4,
            hasActiveShift = false
        )

        assertEquals(AppLifecycleState.Active, result)
    }
}