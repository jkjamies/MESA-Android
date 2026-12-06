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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.jkjamies.trapeze.LocalTrapeze
import com.jkjamies.trapeze.Trapeze
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen

/**
 * Identifies a top-level tab hosted by [TrapezeTabHost].
 *
 * Each tab owns an isolated, lazily initialized [TrapezeBackStack].
 */
public interface TrapezeTab {
    /** Unique, stable identifier for this tab used for state restoration and composition keys. */
    public val id: String

    /** Root screen displayed when this tab is first visited or popped to root. */
    public val rootScreen: TrapezeScreen
}

/**
 * Determines how the system back affordance behaves when pressed at the root of a non-initial tab.
 */
public enum class TrapezeTabBackBehavior {
    /** Switches back to the initial tab (default). At the initial tab root, lets the host handle back. */
    SwitchToInitialTab,

    /** Pops back through previously visited tabs in reverse visit order before exiting at root. */
    HistoryOrder,

    /** Does not switch tabs; lets the host handle back immediately at any tab's root. */
    ExitAtTabRoot,
}

/**
 * Holds tab selection, lazy per-tab [TrapezeBackStack] instances, visit history, and cross-tab
 * deep link routing for [TrapezeTabHost].
 *
 * Create and remember via [rememberSaveableTabState].
 */
@Stable
public class TrapezeTabState<T : TrapezeTab> internal constructor(
    /** Ordered tabs managed by this state. */
    public val tabs: List<T>,
    /** Initial (home) tab selected by default. */
    public val initialTab: T,
    /** When `true` (default), re-selecting the active tab pops its stack and active overlay to root. */
    public val popToRootOnReselect: Boolean = true,
    /** Back button policy when pressing back at a tab's root screen. */
    public val backBehavior: TrapezeTabBackBehavior = TrapezeTabBackBehavior.SwitchToInitialTab,
) {
    init {
        require(tabs.isNotEmpty()) { "TrapezeTabState requires at least one tab." }
        require(tabs.mapTo(mutableSetOf()) { it.id }.size == tabs.size) {
            "TrapezeTabState tabs must have unique ids."
        }
        require(initialTab in tabs) { "initialTab must be present in tabs." }
    }

    /** The currently active tab. */
    public var selectedTab: T by mutableStateOf(initialTab)
        private set

    private var visitedTabIds by mutableStateOf(setOf(initialTab.id))
    private var tabHistory by mutableStateOf(listOf(initialTab.id))
    private val stacks: MutableMap<String, TrapezeBackStack> = mutableMapOf(
        initialTab.id to TrapezeBackStack(initialTab.rootScreen),
    )

    /** The [TrapezeBackStack] for the currently selected tab. */
    public val currentBackStack: TrapezeBackStack
        get() = backStackFor(selectedTab)

    /**
     * Selects [tab]. If [tab] is already active and [popToRootOnReselect] is `true`, pops
     * that tab's stack (and any active overlay) back to its root screen.
     */
    public fun selectTab(tab: T) {
        require(tab in tabs) { "Tab '${tab.id}' is not registered in this TrapezeTabState." }
        if (tab == selectedTab) {
            if (popToRootOnReselect) {
                backStackFor(tab).popToRoot()
            }
            return
        }
        stacks.getOrPut(tab.id) { TrapezeBackStack(tab.rootScreen) }
        visitedTabIds = visitedTabIds + tab.id
        tabHistory = tabHistory.filterNot { it == tab.id } + tab.id
        selectedTab = tab
    }

    /** Returns `true` if [tab] has been visited and its stack has been instantiated. */
    public fun hasVisited(tab: T): Boolean = tab.id in visitedTabIds

    /** Returns the isolated [TrapezeBackStack] for [tab], creating it lazily on first access. */
    public fun backStackFor(tab: T): TrapezeBackStack {
        require(tab in tabs) { "Tab '${tab.id}' is not registered in this TrapezeTabState." }
        return stacks.getOrPut(tab.id) { TrapezeBackStack(tab.rootScreen) }
    }

    /**
     * Applies [target] to the appropriate tab (switching tabs for [TrapezeDeepLinkTarget.Tab])
     * and returns `true` when navigation state was updated.
     *
     * Validates the resolved tab and nested target before mutating selection so invalid targets
     * (such as an unrecognized tab or empty [TrapezeDeepLinkTarget.Stack]) leave state unchanged.
     */
    public fun handle(target: TrapezeDeepLinkTarget): Boolean {
        val resolved = resolveTabTarget(target) ?: return false
        val targetTab = resolved.tab ?: selectedTab
        if (resolved.tab != null && targetTab != selectedTab) {
            stacks.getOrPut(targetTab.id) { TrapezeBackStack(targetTab.rootScreen) }
            visitedTabIds = visitedTabIds + targetTab.id
            tabHistory = tabHistory.filterNot { it == targetTab.id } + targetTab.id
            selectedTab = targetTab
        }
        val leaf = resolved.leaf ?: return true
        return applyLeafTargetToBackStack(leaf, backStackFor(targetTab))
    }

    /** Resolves [rawUrl] using [router] and applies the resulting target to this tab state. */
    public fun handle(rawUrl: String, router: TrapezeDeepLinkRouter): Boolean {
        val target = router.resolve(rawUrl) ?: return false
        return handle(target)
    }

    internal fun canSwitchTabOnBack(): Boolean = when (backBehavior) {
        TrapezeTabBackBehavior.SwitchToInitialTab -> selectedTab != initialTab
        TrapezeTabBackBehavior.HistoryOrder -> tabHistory.size > 1
        TrapezeTabBackBehavior.ExitAtTabRoot -> false
    }

    internal fun canHandleBack(): Boolean {
        val backStack = currentBackStack
        val topOverlay = backStack.currentOverlay
        if (topOverlay != null) {
            return topOverlay.style !is TrapezePresentationStyle.Dialog ||
                topOverlay.style.dismissOnBackPress ||
                topOverlay.backStack.size > 1 ||
                topOverlay.backStack.overlays.isNotEmpty()
        }
        if (backStack.size > 1) return true
        return canSwitchTabOnBack()
    }

    internal fun popBack(): Boolean {
        if (currentBackStack.pop()) return true
        return switchTabOnBack()
    }

    internal fun switchTabOnBack(): Boolean = when (backBehavior) {
        TrapezeTabBackBehavior.SwitchToInitialTab -> {
            if (selectedTab != initialTab) {
                tabHistory = listOf(initialTab.id)
                selectedTab = initialTab
                true
            } else {
                false
            }
        }

        TrapezeTabBackBehavior.HistoryOrder -> {
            if (tabHistory.size > 1) {
                val remaining = tabHistory.dropLast(1)
                val previous = tabs.firstOrNull { it.id == remaining.last() } ?: initialTab
                tabHistory = remaining
                selectedTab = previous
                true
            } else {
                false
            }
        }

        TrapezeTabBackBehavior.ExitAtTabRoot -> false
    }

    internal fun visitedIdsSnapshot(): Set<String> = visitedTabIds

    internal fun historySnapshot(): List<String> = tabHistory

    internal fun stacksSnapshot(): Map<String, TrapezeBackStack> = stacks.toMap()

    internal fun restore(
        selectedId: String,
        visitedIds: Set<String>,
        history: List<String>,
        restoredStacks: Map<String, TrapezeBackStack>,
    ) {
        val validIds = tabs.mapTo(mutableSetOf()) { it.id }
        val resolvedSelected = tabs.firstOrNull { it.id == selectedId } ?: initialTab
        selectedTab = resolvedSelected
        visitedTabIds = (visitedIds.filterTo(mutableSetOf()) { it in validIds }) + resolvedSelected.id
        tabHistory = history.filter { it in validIds && it != resolvedSelected.id }.distinct() + resolvedSelected.id
        stacks.clear()
        restoredStacks.forEach { (id, stack) ->
            if (id in validIds) stacks[id] = stack
        }
        stacks.getOrPut(resolvedSelected.id) { TrapezeBackStack(resolvedSelected.rootScreen) }
    }

    private fun resolveTabTarget(target: TrapezeDeepLinkTarget): ResolvedTabTarget<T>? {
        var resolvedTab: T? = null
        var current: TrapezeDeepLinkTarget? = target
        while (current != null) {
            when (current) {
                is TrapezeDeepLinkTarget.Tab -> {
                    val matched = tabs.firstOrNull { it.id == current.tab.id } ?: return null
                    resolvedTab = matched
                    current = current.target
                }

                is TrapezeDeepLinkTarget.Stack -> {
                    if (current.screens.isEmpty()) return null
                    return ResolvedTabTarget(tab = resolvedTab, leaf = current)
                }

                is TrapezeDeepLinkTarget.Overlay -> {
                    return ResolvedTabTarget(tab = resolvedTab, leaf = current)
                }
            }
        }
        return if (resolvedTab != null) ResolvedTabTarget(tab = resolvedTab, leaf = null) else null
    }

    private fun applyLeafTargetToBackStack(target: TrapezeDeepLinkTarget, backStack: TrapezeBackStack): Boolean =
        when (target) {
            is TrapezeDeepLinkTarget.Stack -> {
                if (target.screens.isEmpty()) {
                    false
                } else if (target.append) {
                    backStack.dismissAllOverlays()
                    target.screens.forEach { backStack.push(it) }
                    true
                } else {
                    backStack.resetRoot(target.screens)
                    true
                }
            }

            is TrapezeDeepLinkTarget.Overlay -> {
                backStack.present(
                    screen = target.screen,
                    style = target.style,
                    withNavigationStack = target.withNavigationStack,
                )
                true
            }

            is TrapezeDeepLinkTarget.Tab -> false
        }

    private data class ResolvedTabTarget<T : TrapezeTab>(val tab: T?, val leaf: TrapezeDeepLinkTarget?)

    public companion object
}

/**
 * Creates and remembers a saveable [TrapezeTabState] for the given [tabs].
 *
 * On Android, the selected tab, visit history, and every initialized tab's [TrapezeBackStack]
 * (including active overlays and pending navigation results) are persisted across configuration
 * changes and process death. On other platforms, state is held in-memory.
 */
@Composable
public expect fun <T : TrapezeTab> rememberSaveableTabState(
    tabs: List<T>,
    initialTab: T = tabs.first(),
    popToRootOnReselect: Boolean = true,
    backBehavior: TrapezeTabBackBehavior = TrapezeTabBackBehavior.SwitchToInitialTab,
): TrapezeTabState<T>

/**
 * Renders the active tab from [tabState] inside its own isolated, lazily initialized
 * [NavigableTrapezeContent] and saveable UI state scope.
 *
 * `TrapezeTabHost` renders only the tab content slot (zero Material dependency); pair it with
 * any bottom navigation bar, navigation rail, or custom tab bar that calls
 * [TrapezeTabState.selectTab].
 *
 * @param tabState Tab state created via [rememberSaveableTabState].
 * @param modifier Modifier applied to the active tab's navigation container.
 * @param trapeze The [Trapeze] instance to resolve factories from. Defaults to [LocalTrapeze].
 * @param handleBack Whether to intercept platform back to pop overlays, tab stacks, and switch tabs.
 * @param overlayRenderer Renders modal overlays presented within any tab.
 * @param onRootPop Optional callback invoked when programmatic `navigator.pop()` reaches the root
 *   and tab back behavior does not switch to another tab.
 * @param transition How one screen gives way to the next within a tab.
 */
@Composable
public fun <T : TrapezeTab> TrapezeTabHost(
    tabState: TrapezeTabState<T>,
    modifier: Modifier = Modifier,
    trapeze: Trapeze = LocalTrapeze.current,
    handleBack: Boolean = true,
    overlayRenderer: TrapezeOverlayRenderer = TrapezeOverlayRenderer.Default,
    onRootPop: (() -> Unit)? = null,
    transition: TrapezeTransitionSpec = TrapezeTransitions.SlideHorizontally,
) {
    val saveableStateHolder = rememberSaveableStateHolder()
    val activeTab = tabState.selectedTab
    val activeBackStack = tabState.backStackFor(activeTab)

    TabRootBackHandler(
        tabState = tabState,
        activeBackStack = activeBackStack,
        handleBack = handleBack,
    )

    key(activeTab.id) {
        val navigator = rememberTrapezeNavigator(activeBackStack) {
            if (!tabState.switchTabOnBack()) {
                onRootPop?.invoke()
            }
        }
        saveableStateHolder.SaveableStateProvider(key = activeTab.id) {
            NavigableTrapezeContent(
                navigator = navigator,
                backStack = activeBackStack,
                modifier = modifier,
                trapeze = trapeze,
                handleBack = handleBack,
                overlayRenderer = overlayRenderer,
                transition = transition,
            )
        }
    }
}

/**
 * Isolated composable scope so reading [TrapezeBackStack.size] / [TrapezeBackStack.overlays]
 * for tab-root back handling never recomposes [TrapezeTabHost] when pushing or presenting
 * inside the active tab.
 */
@Composable
private fun <T : TrapezeTab> TabRootBackHandler(
    tabState: TrapezeTabState<T>,
    activeBackStack: TrapezeBackStack,
    handleBack: Boolean,
) {
    val enabled = handleBack &&
        activeBackStack.size == 1 &&
        activeBackStack.overlays.isEmpty() &&
        tabState.canSwitchTabOnBack()
    TrapezeBackHandler(enabled = enabled) {
        tabState.switchTabOnBack()
    }
}
