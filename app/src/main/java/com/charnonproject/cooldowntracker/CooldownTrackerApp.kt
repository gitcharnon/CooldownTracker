/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */

package com.charnonproject.cooldowntracker

import android.app.Application
import com.charnonproject.cooldowntracker.di.appModule
import com.charnonproject.cooldowntracker.di.networkModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import timber.log.Timber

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
            modules(appModule, networkModule)
        }
    }
}