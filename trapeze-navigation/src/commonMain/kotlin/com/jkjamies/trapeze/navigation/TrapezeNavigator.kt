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

package com.jkjamies.trapeze.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import com.jkjamies.trapeze.TrapezeNavigationResult
import com.jkjamies.trapeze.TrapezeNavigator
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen

/**
 * CompositionLocal for accessing the current [TrapezeNavigator].
 */
public val LocalTrapezeNavigator: ProvidableCompositionLocal<TrapezeNavigator> =
    staticCompositionLocalOf<TrapezeNavigator> {
        error("No TrapezeNavigator provided")
    }

/**
 * CompositionLocal for accessing the current [TrapezeBackStack].
 *
 * Used internally by [rememberNavigationResult] to consume results.
 * The backstack's mutation methods are `internal`, so consumers get read-only access.
 */
public val LocalTrapezeBackStack: ProvidableCompositionLocal<TrapezeBackStack> =
    staticCompositionLocalOf<TrapezeBackStack> {
        error("No TrapezeBackStack provided")
    }

/**
 * CompositionLocal for the [TrapezeBackStackEntry] currently being rendered.
 *
 * Screens are values, so the entry — not the screen — is what identifies "this visit". Used by
 * [rememberNavigationResult] to address results to the right position in the stack.
 */
public val LocalTrapezeBackStackEntry: ProvidableCompositionLocal<TrapezeBackStackEntry> =
    staticCompositionLocalOf<TrapezeBackStackEntry> {
        error("No TrapezeBackStackEntry provided. Render screens via NavigableTrapezeContent.")
    }

/**
 * Creates and remembers a [TrapezeNavigator] backed by the given [backStack].
 *
 * @param backStack The backstack to navigate with.
 * @param onRootPop Optional callback when pop is called on the root screen with no active overlay.
 */
@Composable
public fun rememberTrapezeNavigator(backStack: TrapezeBackStack, onRootPop: (() -> Unit)? = null): TrapezeNavigator {
    val currentOnRootPop by rememberUpdatedState(onRootPop)
    return remember(backStack) {
        BackStackTrapezeNavigator(backStack = backStack, onRootPop = { currentOnRootPop?.invoke() })
    }
}

internal interface DeepLinkHostNavigator {
    fun applyDeepLinkStack(screens: List<TrapezeScreen>, append: Boolean)
}

internal class BackStackTrapezeNavigator(internal val backStack: TrapezeBackStack, private val onRootPop: () -> Unit) :
    TrapezeNavigator,
    DeepLinkHostNavigator {
    override fun navigate(screen: TrapezeScreen) {
        backStack.push(screen)
    }

    override fun pop() {
        if (!backStack.pop()) {
            onRootPop()
        }
    }

    override fun <R : TrapezeNavigationResult> popWithResult(key: String, result: R) {
        // `popWithResult` stores the result only when the pop succeeds, so a result
        // delivered at the root is dropped rather than retained forever with no
        // screen left to consume it.
        if (!backStack.popWithResult(key, result)) {
            onRootPop()
        }
    }

    override fun popToRoot() {
        backStack.popToRoot()
    }

    override fun popTo(screen: TrapezeScreen): Boolean = backStack.popTo(screen)

    override fun resetRoot(screens: List<TrapezeScreen>) {
        backStack.resetRoot(screens)
    }

    override fun present(screen: TrapezeScreen, style: TrapezePresentationStyle, withNavigationStack: Boolean) {
        backStack.present(screen, style, withNavigationStack)
    }

    override fun applyDeepLinkStack(screens: List<TrapezeScreen>, append: Boolean) {
        if (append) {
            backStack.dismissAllOverlays()
            screens.forEach { backStack.push(it) }
        } else {
            backStack.resetRoot(screens)
        }
    }
}
