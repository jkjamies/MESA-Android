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

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.jkjamies.mesa.counter.theme.TrapezeTheme
import com.jkjamies.mesa.features.counter.presentation.CounterScreen
import com.jkjamies.trapeze.Trapeze
import com.jkjamies.trapeze.TrapezeCompositionLocals
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.navigation.NavigableTrapezeContent
import com.jkjamies.trapeze.navigation.TrapezeDeepLinkRouter
import com.jkjamies.trapeze.navigation.TrapezeOverlayRenderer
import com.jkjamies.trapeze.navigation.rememberSaveableBackStack
import com.jkjamies.trapeze.navigation.rememberTrapezeNavigator
import com.jkjamies.trapeze.navigation.toDeepLinkUrl
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.android.ActivityKey
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalMaterial3Api::class)
private val Material3OverlayRenderer = TrapezeOverlayRenderer { style, onDismissRequest, content ->
    when (style) {
        is TrapezePresentationStyle.Sheet -> {
            ModalBottomSheet(onDismissRequest = onDismissRequest) {
                content()
            }
        }

        TrapezePresentationStyle.FullScreenCover,
        is TrapezePresentationStyle.Dialog,
        -> TrapezeOverlayRenderer.Default.Render(style, onDismissRequest, content)
    }
}

@ContributesIntoMap(AppScope::class, binding<Activity>())
@ActivityKey(MainActivity::class)
class MainActivity(private val trapeze: Trapeze, private val deepLinkRouter: TrapezeDeepLinkRouter) :
    ComponentActivity() {

    private val pendingDeepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingDeepLink.value = intent?.toDeepLinkUrl()
        }
        setContent {
            TrapezeTheme {
                TrapezeCompositionLocals(trapeze) {
                    val backStack = rememberSaveableBackStack(root = CounterScreen(initialCount = 0))
                    val navigator = rememberTrapezeNavigator(backStack)

                    LaunchedEffect(navigator) {
                        pendingDeepLink.collect { url ->
                            if (url != null) {
                                deepLinkRouter.handle(url, navigator)
                                pendingDeepLink.value = null
                            }
                        }
                    }

                    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                        NavigableTrapezeContent(
                            navigator = navigator,
                            backStack = backStack,
                            modifier = Modifier.padding(innerPadding),
                            overlayRenderer = Material3OverlayRenderer,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink.value = intent.toDeepLinkUrl()
    }
}
