// Copyright (C) 2026 Emilie Roberts
// SPDX-License-Identifier: GPL-3.0-or-later

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.emilieroberts.iguanodonlauncher"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.emilieroberts.iguanodonlauncher"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Ensure 16 KB ELF page alignment for Pixel 11 / Android 15–17+
    val iguanodonRoot = providers.gradleProperty("iguanodon.dir")
        .orElse(providers.environmentVariable("IGUANODON_DIR"))
        .orElse("../Iguanodon")
        .get()
    val iguanodonJniDir = rootProject.file("$iguanodonRoot/kotlin/iguanodon-compose/src/androidMain/jniLibs")
    if (iguanodonJniDir.isDirectory) {
        sourceSets {
            getByName("main") {
                jniLibs.directories.add(iguanodonJniDir.path)
            }
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Iguanodon Vulkan 1.3 SDF UI Engine & Pure Compose Runtime Frontend (Composite Build)
    implementation("dev.iguanodon:iguanodon-compose:0.0.1-alpha")

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.runtime)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.window)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
