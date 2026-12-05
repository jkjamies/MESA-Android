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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jkjamies.trapeze.TrapezePresentationStyle

/**
 * Renders a modal overlay container around screen content according to a [TrapezePresentationStyle].
 *
 * Pass a custom renderer to [NavigableTrapezeContent] to integrate design-system surfaces
 * (such as Material 3 `ModalBottomSheet`) while keeping `trapeze-navigation` free of Material
 * dependencies.
 */
public fun interface TrapezeOverlayRenderer {
    /**
     * Renders a modal container for [style] wrapping [content] and invoking [onDismissRequest]
     * when the user dismisses the overlay interactively.
     */
    @Composable
    public fun Render(style: TrapezePresentationStyle, onDismissRequest: () -> Unit, content: @Composable () -> Unit)

    public companion object {
        /**
         * Lightweight default renderer built purely on Compose Foundation and UI primitives
         * (zero Material dependency).
         */
        public val Default: TrapezeOverlayRenderer = DefaultTrapezeOverlayRenderer
    }
}

private val DefaultScrimColor = Color.Black.copy(alpha = 0.45f)
private val DefaultSurfaceColor = Color.White
private val DefaultSheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
private val DefaultDialogShape = RoundedCornerShape(16.dp)

private object DefaultTrapezeOverlayRenderer : TrapezeOverlayRenderer {
    @Composable
    override fun Render(
        style: TrapezePresentationStyle,
        onDismissRequest: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        when (style) {
            is TrapezePresentationStyle.Sheet -> {
                Dialog(
                    onDismissRequest = onDismissRequest,
                    properties = DialogProperties(
                        dismissOnBackPress = true,
                        dismissOnClickOutside = style.dismissOnScrimClick,
                        usePlatformDefaultWidth = false,
                    ),
                ) {
                    val scrimInteraction = remember { MutableInteractionSource() }
                    val contentInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DefaultScrimColor)
                            .clickable(
                                interactionSource = scrimInteraction,
                                indication = null,
                                enabled = style.dismissOnScrimClick,
                                onClick = onDismissRequest,
                            ),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(DefaultSheetShape)
                                .background(DefaultSurfaceColor)
                                .clickable(
                                    interactionSource = contentInteraction,
                                    indication = null,
                                    onClick = {},
                                ),
                        ) {
                            content()
                        }
                    }
                }
            }

            TrapezePresentationStyle.FullScreenCover -> {
                Dialog(
                    onDismissRequest = onDismissRequest,
                    properties = DialogProperties(
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false,
                        usePlatformDefaultWidth = false,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DefaultSurfaceColor),
                    ) {
                        content()
                    }
                }
            }

            is TrapezePresentationStyle.Dialog -> {
                Dialog(
                    onDismissRequest = onDismissRequest,
                    properties = DialogProperties(
                        dismissOnBackPress = style.dismissOnBackPress,
                        dismissOnClickOutside = style.dismissOnClickOutside,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(DefaultDialogShape)
                            .background(DefaultSurfaceColor)
                            .padding(16.dp),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}
