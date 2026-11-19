package com.charnonproject.cooldowntracker

import android.app.Application
import com.charnonproject.cooldowntracker.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import timber.log.Timber

/**
 * Project: CooldownTracker
 * File: CooldownTrackerApp
 * * Description: [...]
 * * Created by lakec on 11/19/2026 at 2:11 AM
 * * Update Logs:
 */
class CooldownTrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // 1. เริ่มต้น Timber เฉพาะโหมด Debug
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // 2. เริ่มต้น Koin Dependency Injection
        startKoin {
            androidLogger()
            androidContext(this@CooldownTrackerApp)
            modules(appModule)
        }
    }
}