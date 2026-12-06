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

package com.jkjamies.trapeze

import androidx.compose.runtime.Immutable

/**
 * Visual presentation style for modal overlays opened via [TrapezeNavigator.present].
 */
@Immutable
public sealed interface TrapezePresentationStyle {
    /**
     * Presents the screen as a bottom sheet.
     *
     * @param dismissOnScrimClick Whether tapping the dimmed backdrop dismisses the sheet.
     */
    public data class Sheet(public val dismissOnScrimClick: Boolean = true) : TrapezePresentationStyle

    /**
     * Presents the screen as a full-screen modal cover.
     */
    public data object FullScreenCover : TrapezePresentationStyle

    /**
     * Presents the screen centered in a modal dialog over a dimmed scrim.
     *
     * @param dismissOnBackPress Whether pressing the system back button dismisses the dialog.
     * @param dismissOnClickOutside Whether tapping outside the dialog dismisses it.
     */
    public data class Dialog(
        public val dismissOnBackPress: Boolean = true,
        public val dismissOnClickOutside: Boolean = true,
    ) : TrapezePresentationStyle
}
