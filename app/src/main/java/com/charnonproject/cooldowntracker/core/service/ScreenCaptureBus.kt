/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.core.service

import com.charnonproject.cooldowntracker.data.ocr.OcrCounterResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object ScreenCaptureBus {
    private val _results = MutableSharedFlow<Result<OcrCounterResult>>(extraBufferCapacity = 1)
    val results = _results.asSharedFlow()

    fun emit(result: Result<OcrCounterResult>) {
        _results.tryEmit(result)
    }
}