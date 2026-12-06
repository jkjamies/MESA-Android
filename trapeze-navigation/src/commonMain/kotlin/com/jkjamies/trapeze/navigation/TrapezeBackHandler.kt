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

/**
 * Intercepts the platform's back gesture while [enabled], invoking [onBack].
 *
 * On Android this is the system back button and back gesture. On platforms with no such
 * concept this is a no-op, and the host application is responsible for driving the backstack.
 */
@Composable
internal expect fun TrapezeBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * Re-anchors the platform back dispatcher inside a modal overlay window (such as an Android
 * `Dialog`) so [TrapezeBackHandler] calls inside the overlay attach to the overlay window's
 * dispatcher rather than the underlying Activity dispatcher.
 */
@Composable
internal expect fun ProvideOverlayBackDispatcher(content: @Composable () -> Unit)
