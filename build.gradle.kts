/*
 * Copyright 2026 Jason Jamieson
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
    alias(libs.plugins.dokka)
}

dokka {
    moduleName.set("MESA")
}

dependencies {
    dokka(project(":trapeze"))
    dokka(project(":trapeze-navigation"))
    dokka(project(":strata"))
    dokka(project(":trapeze-test"))
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**/*.kt", "spotless/**/*.kt")
        ktlint().setEditorConfigPath(rootProject.file(".editorconfig"))
        licenseHeaderFile(rootProject.file("spotless/copyright.kt"), "(package |@file:)")
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**/*.gradle.kts")
        ktlint().setEditorConfigPath(rootProject.file(".editorconfig"))
        licenseHeaderFile(
            rootProject.file("spotless/copyright.kt"),
            "(plugins|pluginManagement|import|rootProject|dependencyResolutionManagement|apply|// )",
        )
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(files(rootProject.file("config/detekt/detekt.yml")))
    source.setFrom(
        fileTree(rootDir) {
            include("**/src/**/kotlin/**/*.kt", "**/src/**/java/**/*.kt")
            exclude("**/build/**", "**/spotless/**")
        },
    )
}

subprojects {
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions {
            freeCompilerArgs.add("-opt-in=kotlin.uuid.ExperimentalUuidApi")
        }
    }
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}
