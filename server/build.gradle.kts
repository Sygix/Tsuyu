/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

plugins { alias(libs.plugins.android.library) }
apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
android {
    buildToolsVersion = "37.0.0"
    namespace = "fr.sygix.tsuyu.server"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig { minSdk = 28 }
    flavorDimensions += "distribution"
    productFlavors {
        create("standalone") { dimension = "distribution" }
        create("store") { dimension = "distribution" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
}
dependencies {
    implementation(project(":ipc"))
    implementation(project(":api"))
    implementation(libs.hidden.compat)
    compileOnly(libs.hidden.stub)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
