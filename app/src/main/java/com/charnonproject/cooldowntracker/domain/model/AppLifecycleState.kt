package com.charnonproject.cooldowntracker.domain.model

sealed interface AppLifecycleState {
    data object Active : AppLifecycleState

    data class OptionalUpdate(
        val latestVersionCode: Int,
        val latestVersionName: String,
        val downloadUrl: String,
        val message: String
    ) : AppLifecycleState

    data class ForceUpdate(
        val downloadUrl: String,
        val message: String,
        val hasActiveShift: Boolean
    ) : AppLifecycleState

    data class Discontinued(
        val message: String,
        val hasActiveShift: Boolean
    ) : AppLifecycleState
}