package com.charnonproject.cooldowntracker.ui.screen.ocr

/**
 * Project: CooldownTracker
 * File: ScreenCaptureBus
 * * Description: [...]
 * * Created by lakec on 11/26/2026 at 10:55 AM
 * * Update Logs:
 */

import com.charnonproject.cooldowntracker.domain.OcrCounterResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object ScreenCaptureBus {
    private val _results = MutableSharedFlow<Result<OcrCounterResult>>(extraBufferCapacity = 1)
    val results = _results.asSharedFlow()

    fun emit(result: Result<OcrCounterResult>) {
        _results.tryEmit(result)
    }
}