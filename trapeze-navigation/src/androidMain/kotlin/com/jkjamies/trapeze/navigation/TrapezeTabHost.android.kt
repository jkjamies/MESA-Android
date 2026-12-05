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

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

private const val KEY_SELECTED_TAB = "selected_tab"
private const val KEY_VISITED_TABS = "visited_tabs"
private const val KEY_TAB_HISTORY = "tab_history"
private const val KEY_TAB_STACKS = "tab_stacks"

/**
 * Saver for [TrapezeTabState] persisting selected tab, visit history, and every initialized
 * tab's [TrapezeBackStack] (including overlays and results) across configuration changes and
 * process death.
 */
public fun <T : TrapezeTab> TrapezeTabState.Companion.saver(
    tabs: List<T>,
    initialTab: T,
    popToRootOnReselect: Boolean = true,
    backBehavior: TrapezeTabBackBehavior = TrapezeTabBackBehavior.SwitchToInitialTab,
): Saver<TrapezeTabState<T>, Bundle> = Saver(
    save = { state ->
        Bundle().apply {
            putString(KEY_SELECTED_TAB, state.selectedTab.id)
            putStringArrayList(KEY_VISITED_TABS, ArrayList(state.visitedIdsSnapshot()))
            putStringArrayList(KEY_TAB_HISTORY, ArrayList(state.historySnapshot()))
            val stacksBundle = Bundle()
            state.stacksSnapshot().forEach { (tabId, backStack) ->
                stacksBundle.putBundle(tabId, saveBackStack(backStack))
            }
            putBundle(KEY_TAB_STACKS, stacksBundle)
        }
    },
    restore = { bundle ->
        val state = TrapezeTabState(
            tabs = tabs,
            initialTab = initialTab,
            popToRootOnReselect = popToRootOnReselect,
            backBehavior = backBehavior,
        )
        val selectedId = bundle.getString(KEY_SELECTED_TAB) ?: initialTab.id
        val visited = bundle.getStringArrayList(KEY_VISITED_TABS)?.toSet() ?: setOf(selectedId)
        val history = bundle.getStringArrayList(KEY_TAB_HISTORY)?.toList() ?: listOf(selectedId)
        val stacksBundle = bundle.getBundle(KEY_TAB_STACKS)
        val restoredStacks = buildMap {
            stacksBundle?.keySet()?.forEach { tabId ->
                stacksBundle.getBundle(tabId)?.let(::restoreBackStack)?.let { put(tabId, it) }
            }
        }
        state.restore(
            selectedId = selectedId,
            visitedIds = visited,
            history = history,
            restoredStacks = restoredStacks,
        )
        state
    },
)

@Composable
public actual fun <T : TrapezeTab> rememberSaveableTabState(
    tabs: List<T>,
    initialTab: T,
    popToRootOnReselect: Boolean,
    backBehavior: TrapezeTabBackBehavior,
): TrapezeTabState<T> = rememberSaveable(
    tabs,
    initialTab,
    popToRootOnReselect,
    backBehavior,
    saver = TrapezeTabState.saver(
        tabs = tabs,
        initialTab = initialTab,
        popToRootOnReselect = popToRootOnReselect,
        backBehavior = backBehavior,
    ),
) {
    TrapezeTabState(
        tabs = tabs,
        initialTab = initialTab,
        popToRootOnReselect = popToRootOnReselect,
        backBehavior = backBehavior,
    )
}
