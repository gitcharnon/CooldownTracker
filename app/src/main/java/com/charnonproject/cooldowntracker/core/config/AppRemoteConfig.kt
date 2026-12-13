package com.charnonproject.cooldowntracker.core.config

object AppRemoteConfig {
    // ชี้ไปที่ไฟล์ version.json บน GitHub (Raw URL)
    const val VERSION_CHECK_URL =
        "https://raw.githubusercontent.com/gitcharnon/CooldownTracker/main/version.json"

    // เว้นว่างไว้ก่อน รอเชื่อม Kobweb API ในอนาคต
    const val TELEMETRY_URL = ""
    const val TELEMETRY_APP_KEY = ""
    const val APP_ID = "cooldowntracker"
    const val NETWORK_TIMEOUT_MS = 4_000L
}