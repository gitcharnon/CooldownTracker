package com.charnonproject.cooldowntracker.data.remote.model

import kotlinx.serialization.Serializable

@Serializable
data class RemoteVersionInfo(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val minSupportedVersionCode: Int = 1,
    val status: String = "active", // "active" | "discontinued"
    val message: String = "",
    val downloadUrl: String = ""
)

@Serializable
data class TelemetryPingRequest(
    val appId: String,
    val installId: String,
    val versionCode: Int,
    val versionName: String,
    val androidSdk: Int,
    val androidRelease: String,
    val manufacturer: String,
    val model: String,
    val sentAtEpoch: Long
)