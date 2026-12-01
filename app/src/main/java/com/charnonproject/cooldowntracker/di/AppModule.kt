package com.charnonproject.cooldowntracker.di

import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.charnonproject.cooldowntracker.core.alarm.AlarmScheduler
import com.charnonproject.cooldowntracker.core.alarm.AndroidAlarmScheduler
import com.charnonproject.cooldowntracker.core.notification.NotificationHelper
import com.charnonproject.cooldowntracker.data.excel.SurveyExcelReader
import com.charnonproject.cooldowntracker.data.local.AppSettingsPreferences
import com.charnonproject.cooldowntracker.data.local.CooldownTrackerDatabase
import com.charnonproject.cooldowntracker.data.local.DatabaseAdapters
import com.charnonproject.cooldowntracker.data.local.SurveyExcelExporter
import com.charnonproject.cooldowntracker.data.remote.SurveySheetSyncClient
import com.charnonproject.cooldowntracker.data.repository.SurveyRepository
import com.charnonproject.cooldowntracker.data.repository.SurveyRepositoryImpl
import com.charnonproject.cooldowntracker.data.repository.TimerRepositoryImpl
import com.charnonproject.cooldowntracker.domain.SurveyOcrProcessor
import com.charnonproject.cooldowntracker.domain.repository.TimerRepository
import com.charnonproject.cooldowntracker.domain.usecase.HandleTimerExpiredUseCase
import com.charnonproject.cooldowntracker.domain.usecase.LaunchPresetUseCase
import com.charnonproject.cooldowntracker.domain.usecase.PauseTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.ResetTimerUseCase
import com.charnonproject.cooldowntracker.domain.usecase.StartTimerUseCase
import com.charnonproject.cooldowntracker.ui.screen.dashboard.DashboardViewModel
import com.charnonproject.cooldowntracker.ui.screen.edit.EditTimerViewModel
import com.charnonproject.cooldowntracker.ui.screen.settings.SettingsViewModel
import com.charnonproject.cooldowntracker.ui.screen.surveydashboard.SurveyDashboardViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Project: CooldownTracker
 * File: appModule
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 2:22 AM
 * * Update Logs:
 */

val appModule = module {

    // 1. สร้าง SqlDriver พร้อมเปิด Foreign Key Cascade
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

    // 2. สร้าง CooldownDatabase และเสียบ Adapters ทั้ง 3 ตาราง
    single<CooldownTrackerDatabase> {
        CooldownTrackerDatabase(
            driver = get(),
            TimerGroupAdapter = DatabaseAdapters.timerGroupTableAdapter,
            TimerPresetAdapter = DatabaseAdapters.timerPresetTableAdapter,
            CooldownTimerAdapter = DatabaseAdapters.cooldownTimerTableAdapter
        )
    }

    single { get<CooldownTrackerDatabase>().surveyDatabaseQueries }

    // 3. แยก Queries ออกมาให้ Repository ฉีดไปใช้งานได้ทันที
    single { get<CooldownTrackerDatabase>().timerGroupQueries }
    single { get<CooldownTrackerDatabase>().timerPresetQueries }
    single { get<CooldownTrackerDatabase>().cooldownTimerQueries }

    // 4. Repository
    single<TimerRepository> {
        TimerRepositoryImpl(
            groupQueries = get(),
            presetQueries = get(),
            timerQueries = get()
        )
    }
    single<SurveyRepository> { SurveyRepositoryImpl(queries = get()) }

    // 5. Core Alarm Scheduler
    single<AlarmScheduler> { AndroidAlarmScheduler(androidContext()) }

    single { SurveyOcrProcessor(context = androidContext()) }

    // 6. Use Cases (สมองกล)
    factory { StartTimerUseCase(repository = get(), alarmScheduler = get()) }
    factory { PauseTimerUseCase(repository = get(), alarmScheduler = get()) }
    factory { ResetTimerUseCase(repository = get(), alarmScheduler = get()) }
    factory { LaunchPresetUseCase(repository = get()) }
    factory { HandleTimerExpiredUseCase(repository = get(), alarmScheduler = get()) }


    // 7. Notification Helper
    single { NotificationHelper(androidContext()) }

    // 8. MVI ViewModels
    single { AppSettingsPreferences(androidContext()) }

    viewModel {
        DashboardViewModel(
            repository = get(),
            settingsPreferences = get(), // เปลี่ยนจาก sidebarPreferences
            startTimerUseCase = get(),
            pauseTimerUseCase = get(),
            resetTimerUseCase = get(),
            launchPresetUseCase = get()
        )
    }
    viewModel { EditTimerViewModel(repository = get()) }
    viewModel { SettingsViewModel(settingsPreferences = get(), repository = get()) }
    single { SurveySheetSyncClient() }
    single { SurveyExcelExporter(context = androidContext(), syncClient = get()) }
    viewModel {
        SurveyDashboardViewModel(
            repository = get(),
            settingsPreferences = get(),
            excelExporter = get(),
            excelReader = get(),
            alarmScheduler = get()
        )
    }

    single { SurveyExcelReader(context = androidContext()) }
}