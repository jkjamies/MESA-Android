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

package com.jkjamies.mesa.counter

import android.app.Application
import android.content.Context
import com.jkjamies.mesa.features.counter.presentation.CounterScreen
import com.jkjamies.mesa.features.summary.presentation.SummaryScreen
import com.jkjamies.trapeze.Trapeze
import com.jkjamies.trapeze.navigation.TrapezeDeepLinkRouter
import com.jkjamies.trapeze.navigation.TrapezeDeepLinkTarget
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.android.MetroAppComponentProviders

@DependencyGraph(AppScope::class)
interface AppGraph : MetroAppComponentProviders {

    @Multibinds
    val stateHolderFactories: Set<Trapeze.StateHolderFactory>

    @Multibinds
    val uiFactories: Set<Trapeze.UiFactory>

    // Scoped: without this every injection point rebuilds the registry and re-walks the
    // factory sets.
    val trapeze: Trapeze
        @Provides
        @SingleIn(AppScope::class)
        get() = Trapeze.Builder()
            .apply { stateHolderFactories.forEach { addStateHolderFactory(it) } }
            .apply { uiFactories.forEach { addUiFactory(it) } }
            .build()

    val deepLinkRouter: TrapezeDeepLinkRouter
        @Provides
        @SingleIn(AppScope::class)
        get() = TrapezeDeepLinkRouter {
            allowSchemes("mesa", "https")
            allowHosts("mesa.app")
            route("counter") {
                TrapezeDeepLinkTarget.stack(CounterScreen(initialCount = 0))
            }
            route("counter/{initialCount}") { match ->
                val initial = match.intParam("initialCount") ?: return@route null
                TrapezeDeepLinkTarget.stack(CounterScreen(initialCount = initial))
            }
            route("summary/{value}") { match ->
                val value = match.intParam("value") ?: return@route null
                TrapezeDeepLinkTarget.stack(
                    CounterScreen(initialCount = 0),
                    SummaryScreen(finalCount = value),
                )
            }
        }

    @Provides fun provideApplicationContext(application: Application): Context = application

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides application: Application): AppGraph
    }
}
