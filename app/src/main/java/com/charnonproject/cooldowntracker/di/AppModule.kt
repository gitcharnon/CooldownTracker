/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker.di

import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.charnonproject.cooldowntracker.core.alarm.AlarmScheduler
import com.charnonproject.cooldowntracker.core.alarm.AndroidAlarmScheduler
import com.charnonproject.cooldowntracker.core.config.AppRemoteConfig
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelReader
import com.charnonproject.cooldowntracker.data.local.AppGuardPreferences
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.local.CooldownTrackerDatabase
import com.charnonproject.cooldowntracker.data.local.DatabaseAdapters
import com.charnonproject.cooldowntracker.data.ocr.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.data.remote.RemoteVersionDataSource
import com.charnonproject.cooldowntracker.data.remote.TelemetryClient
import com.charnonproject.cooldowntracker.data.repository.SurveyRepositoryImpl
import com.charnonproject.cooldowntracker.data.repository.TimerRepositoryImpl
import com.charnonproject.cooldowntracker.domain.repository.SurveyRepository
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.CalculateSurveyTableUseCase
import com.charnonproject.cooldowntracker.domain.usecase.CheckAppVersionUseCase
import com.charnonproject.cooldowntracker.domain.usecase.HandleTimerExpiredUseCase
import com.charnonproject.cooldowntracker.domain.usecase.LaunchPresetUseCase
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.ResetTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.SendTelemetryPingUseCase
import com.charnonproject.cooldowntracker.domain.usecase.StartTimerUseCase
import com.charnonproject.cooldowntracker.ui.screen.dashboard.DashboardViewModel
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerViewModel
import com.charnonproject.cooldowntracker.ui.screen.settings.SettingsViewModel
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.SurveyDashboardViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {

    // 1. Database & SQLDelight Queries
    single<SqlDriver> {
        AndroidSqliteDriver(
            schema = CooldownTrackerDatabase.Schema,
            context = androidContext(),
            name = "cooldown_tracker.db",
            callback = object : AndroidSqliteDriver.Callback(CooldownTrackerDatabase.Schema) {
                override fun onConfigure(db: SupportSQLiteDatabase) {
                    super.onConfigure(db)
                    db.setForeignKeyConstraintsEnabled(true)
                }
            }
        )
    }

    single<CooldownTrackerDatabase> {
        CooldownTrackerDatabase(
            driver = get(),
            TimerGroupAdapter = DatabaseAdapters.timerGroupTableAdapter,
            TimerPresetAdapter = DatabaseAdapters.timerPresetTableAdapter,
            CooldownTimerAdapter = DatabaseAdapters.cooldownTimerTableAdapter
        )
    }

    single { get<CooldownTrackerDatabase>().timerGroupQueries }
    single { get<CooldownTrackerDatabase>().timerPresetQueries }
    single { get<CooldownTrackerDatabase>().cooldownTimerQueries }
    single { get<CooldownTrackerDatabase>().surveyDatabaseQueries }

    // 2. Repositories & Preferences
    single<TimerRepository> {
        TimerRepositoryImpl(
            groupQueries = get(),
            presetQueries = get(),
            timerQueries = get()
        )
    }
    single<SurveyRepository> { SurveyRepositoryImpl(queries = get()) }
    single { AppSettingsPreferences(androidContext()) }

    // 3. Core Services, Excel & OCR
    single<AlarmScheduler> { AndroidAlarmScheduler(androidContext()) }
    single { NotificationHelper(androidContext()) }
    single { SurveyOcrProcessor(context = androidContext()) }
    single { SurveyExcelReader(context = androidContext()) }
    single { SurveyExcelExporter(context = androidContext()) }

    // 4. Use Cases (Cooldown Mode)
    factory { StartTimerUseCase(repository = get(), alarmScheduler = get()) }
    factory { PauseTimerUseCase(repository = get(), alarmScheduler = get()) }
    factory { ResetTimerUseCase(repository = get(), alarmScheduler = get()) }
    factory { LaunchPresetUseCase(repository = get(), alarmScheduler = get()) }
    factory { HandleTimerExpiredUseCase(repository = get(), alarmScheduler = get()) }
    factory { CalculateSurveyTableUseCase() }

    // 5. MVI ViewModels
    viewModel {
        DashboardViewModel(
            repository = get(),
            settingsPreferences = get(),
            startTimerUseCase = get(),
            pauseTimerUseCase = get(),
            resetTimerUseCase = get(),
            launchPresetUseCase = get()
        )
    }
    viewModel { EditTimerViewModel(repository = get()) }
    viewModel { SettingsViewModel(settingsPreferences = get(), repository = get(), surveyRepository = get(), excelExporter = get()) }
    viewModel {
        SurveyDashboardViewModel(
            repository = get(),
            settingsPreferences = get(),
            excelExporter = get(),
            excelReader = get(),
            alarmScheduler = get(),
            calculateSurveyTableUseCase = get()
        )
    }
}

val networkModule = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    }

    single {
        val jsonConfig = get<Json>()
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(jsonConfig)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = AppRemoteConfig.NETWORK_TIMEOUT_MS
                connectTimeoutMillis = AppRemoteConfig.NETWORK_TIMEOUT_MS
                socketTimeoutMillis = AppRemoteConfig.NETWORK_TIMEOUT_MS
            }
        }
    }

    single { AppGuardPreferences(androidContext()) }
    single { RemoteVersionDataSource(httpClient = get(), json = get()) }
    single { TelemetryClient(httpClient = get()) }
    factory { SendTelemetryPingUseCase(guardPreferences = get(), telemetryClient = get()) }
    factory { CheckAppVersionUseCase(get(), get(), get()) }
}