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

package com.jkjamies.buildlogic

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * A published multiplatform MESA library that also ships an Android artifact and uses Compose.
 *
 * Adds the AGP 9 Kotlin Multiplatform Android library target (`com.android.kotlin.multiplatform.library`)
 * and the Compose plugins on top of [KmpLibraryConventionPlugin]. The applying module still supplies
 * its own `namespace` under `kotlin { android { … } }`, which is the one value that cannot be shared.
 */
class KmpAndroidLibraryConventionPlugin : Plugin<Project> {

    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply(KmpLibraryConventionPlugin::class.java)
        pluginManager.apply("com.android.kotlin.multiplatform.library")
        pluginManager.apply("org.jetbrains.compose")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

        extensions.configure<KotlinMultiplatformExtension> {
            (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                compileSdk = COMPILE_SDK
                // Deliberately lower than the sample app's. A library's floor is a constraint it
                // imposes on every consumer, so it moves only when something requires it to.
                minSdk = MIN_SDK

                withDeviceTestBuilder {
                    sourceSetTreeName = "test"
                }.configure {
                    instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                }

                optimization {
                    consumerKeepRules.publish = true
                    consumerKeepRules.file(project.file("consumer-rules.pro"))
                }
            }
        }
    }

    private companion object {
        const val COMPILE_SDK = 36
        const val MIN_SDK = 27
    }
}
