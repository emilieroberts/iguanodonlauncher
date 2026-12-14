// Copyright (C) 2026 Emilie Roberts
// SPDX-License-Identifier: GPL-3.0-or-later

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    }
    resolutionStrategy {
        eachPlugin {
            when (requested.id.id) {
                "com.android.application",
                "com.android.library",
                "com.android.kotlin.multiplatform.library" -> {
                    useModule("com.android.tools.build:gradle:${requested.version}")
                }
            }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        google()
        mavenCentral()
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    }
}

rootProject.name = "IguanodonLauncher"

val iguanodonRootDir = providers.gradleProperty("iguanodon.dir")
    .orElse(providers.environmentVariable("IGUANODON_DIR"))
    .orElse("../Iguanodon")
    .get()
val iguanodonKotlinDir = file("$iguanodonRootDir/kotlin")

if (iguanodonKotlinDir.isDirectory) {
    includeBuild(iguanodonKotlinDir) {
        dependencySubstitution {
            substitute(module("dev.iguanodon:iguanodon-compose")).using(project(":iguanodon-compose"))
        }
    }
}

include(":app")
