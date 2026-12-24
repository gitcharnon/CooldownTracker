/*
 * Copyright (c) 2026 CharnonProject. All rights reserved.
 * Project: CooldownTracker
 */


plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.kotlin.serialization)

}

android {
    namespace = "com.charnonproject.cooldowntracker"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.charnonproject.cooldowntracker"
        minSdk = 33
        targetSdk = 37
        versionCode = 11
        versionName = "1.4.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

base {
    archivesName.set("CooldownTracker-v${android.defaultConfig.versionName}")
}

sqldelight {
    databases {
        create("CooldownTrackerDatabase") {
            packageName.set("com.charnonproject.cooldowntracker.data.local")
            dialect("app.cash.sqldelight:sqlite-3-38-dialect:2.3.2")
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // SQLDelight (Bundle)
    implementation(libs.bundles.sqldelight)

    // Koin (Bundle)
    implementation(platform(libs.koin.bom))
    implementation(libs.bundles.koin)

    // DataStore & Timber
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.timber)

    // Glance Widget
    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.appwidget)

    // On-device OCR (Offline Bundled)
    implementation(libs.mlkit.text.recognition)

    //Ktor
    implementation(libs.bundles.ktor)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}