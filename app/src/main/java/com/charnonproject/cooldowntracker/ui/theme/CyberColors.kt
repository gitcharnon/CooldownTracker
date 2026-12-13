/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

object CyberColors {
    // อัปเดตอัตโนมัติจาก CooldownTrackerTheme เพื่อให้ทุกหน้าจอเปลี่ยนเฉดสีตามโหมดมืด/สว่างทันที
    internal var isDarkTheme by mutableStateOf(true)

    val Teal: Color
        get() = if (isDarkTheme) Color(0xFF14B8A6) else Teal600

    val TealDark = Color(0xFF0F766E)
    val Neon = Color(0xFF5EEAD4)

    val Cyan: Color
        get() = if (isDarkTheme) Color(0xFF06B6D4) else AeroCyan600

    val Amber: Color
        get() = if (isDarkTheme) Color(0xFFF59E0B) else SolarAmber600

    val Crimson: Color
        get() = if (isDarkTheme) Color(0xFFEF4444) else PrecisionRed600

    // สีคงที่สำหรับ Floating Overlay HUD (คงความคมชัดแบบมืดเสมอ)
    val HudBg = Color(0xF50B1120)
    val HudSurface = Color(0xFF1E293B)
    val HudMutedText = Color(0xFF94A3B8)
}