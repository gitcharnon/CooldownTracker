/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyOcrProcessorTest {

    @Test
    fun `parseTokens extracts 5-digit people and vehicle counts left to right`() {
        val tokens = listOf(
            OcrTextToken(text = "00081", left = 520, top = 80, height = 40),
            OcrTextToken(text = "00001", left = 120, top = 82, height = 40)
        )

        val result = SurveyOcrProcessor.parseTokens(tokens)
        assertEquals(1, result.peopleCount)
        assertEquals(81, result.vehicleCount)
        assertTrue(result.hasAnyValue)
    }

    @Test
    fun `parseTokens normalizes OCR letter confusions O, o, I, l`() {
        val tokens = listOf(
            OcrTextToken(text = "O0o1l", left = 100, top = 80, height = 40),
            OcrTextToken(text = "00O8I", left = 480, top = 80, height = 40)
        )

        val result = SurveyOcrProcessor.parseTokens(tokens)
        assertEquals(11, result.peopleCount)
        assertEquals(81, result.vehicleCount)
    }

    @Test
    fun `parseTokens ignores timestamps, dates, and site codes`() {
        val tokens = listOf(
            OcrTextToken(text = "23:53", left = 20, top = 10, height = 20),
            OcrTextToken(text = "01/12/26", left = 120, top = 10, height = 20),
            OcrTextToken(text = "ONBG-26-142-0768", left = 300, top = 10, height = 20),
            OcrTextToken(text = "00125", left = 110, top = 90, height = 42),
            OcrTextToken(text = "00430", left = 510, top = 92, height = 42)
        )

        val result = SurveyOcrProcessor.parseTokens(tokens)
        assertEquals(125, result.peopleCount)
        assertEquals(430, result.vehicleCount)
    }

    @Test
    fun `parseTokens falls back to same-row pair when 5-digit counters are absent`() {
        val tokens = listOf(
            OcrTextToken(text = "12", left = 100, top = 100, height = 30),
            OcrTextToken(text = "45", left = 420, top = 108, height = 30),
            OcrTextToken(text = "999", left = 200, top = 300, height = 30)
        )

        val result = SurveyOcrProcessor.parseTokens(tokens)
        assertEquals(12, result.peopleCount)
        assertEquals(45, result.vehicleCount)
    }

    @Test
    fun `parseTokens puts single detected number into peopleCount`() {
        val tokens = listOf(
            OcrTextToken(text = "00037", left = 150, top = 90, height = 40)
        )

        val result = SurveyOcrProcessor.parseTokens(tokens)
        assertEquals(37, result.peopleCount)
        assertNull(result.vehicleCount)
        assertTrue(result.hasAnyValue)
    }

    @Test
    fun `parseTokens returns empty result when only non-numeric noise exists`() {
        val tokens = listOf(
            OcrTextToken(text = "COUNTER", left = 50, top = 20, height = 25),
            OcrTextToken(text = "14:30", left = 300, top = 20, height = 25)
        )

        val result = SurveyOcrProcessor.parseTokens(tokens)
        assertNull(result.peopleCount)
        assertNull(result.vehicleCount)
        assertFalse(result.hasAnyValue)
    }
}