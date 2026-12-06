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

import android.os.Parcelable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.jkjamies.trapeze.Trapeze
import com.jkjamies.trapeze.TrapezeCompositionLocals
import com.jkjamies.trapeze.TrapezeEvent
import com.jkjamies.trapeze.TrapezeNavigator
import com.jkjamies.trapeze.TrapezeScreen
import com.jkjamies.trapeze.TrapezeState
import com.jkjamies.trapeze.TrapezeStateHolder
import com.jkjamies.trapeze.TrapezeUi
import io.kotest.matchers.shouldBe
import kotlinx.parcelize.Parcelize
import org.junit.Rule
import org.junit.Test

class TabNavigationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Parcelize
    data class TabScreen(val label: String) :
        TrapezeScreen,
        Parcelable

    enum class DemoTab(override val id: String, override val rootScreen: TrapezeScreen) : TrapezeTab {
        Home("home", TabScreen("HomeRoot")),
        Settings("settings", TabScreen("SettingsRoot")),
    }

    data class LabelState(val label: String) : TrapezeState

    sealed interface NoOpEvent : TrapezeEvent

    private fun buildTrapeze(): Trapeze = Trapeze.Builder()
        .addStateHolderFactory(
            object : Trapeze.StateHolderFactory {
                override fun create(screen: TrapezeScreen, navigator: TrapezeNavigator?): TrapezeStateHolder<*, *, *>? =
                    if (screen is TabScreen) {
                        object : TrapezeStateHolder<TabScreen, LabelState, NoOpEvent>() {
                            @Composable
                            override fun produceState(): LabelState = LabelState(screen.label)
                        }
                    } else {
                        null
                    }
            },
        )
        .addUiFactory(
            object : Trapeze.UiFactory {
                override fun create(screen: TrapezeScreen): TrapezeUi<*>? =
                    if (screen is TabScreen) ::TabLabelUi else null
            },
        )
        .build()

    @Test
    fun switchingTabsPreservesIndependentStacksAndReselectPopsToRoot() {
        val trapeze = buildTrapeze()
        lateinit var tabState: TrapezeTabState<DemoTab>

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                tabState = rememberSaveableTabState(tabs = DemoTab.entries, initialTab = DemoTab.Home)
                TrapezeTabHost(
                    tabState = tabState,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.onNodeWithText("HomeRoot").assertIsDisplayed()

        composeTestRule.runOnIdle {
            tabState.backStackFor(DemoTab.Home).push(TabScreen("HomeDetail"))
        }
        composeTestRule.onNodeWithText("HomeDetail").assertIsDisplayed()

        composeTestRule.runOnIdle {
            tabState.selectTab(DemoTab.Settings)
        }
        composeTestRule.onNodeWithText("SettingsRoot").assertIsDisplayed()

        composeTestRule.runOnIdle {
            tabState.selectTab(DemoTab.Home)
        }
        composeTestRule.onNodeWithText("HomeDetail").assertIsDisplayed()

        composeTestRule.runOnIdle {
            tabState.selectTab(DemoTab.Home)
        }
        composeTestRule.onNodeWithText("HomeRoot").assertIsDisplayed()
    }

    @Test
    fun saverPersistsAndRestoresSelectedTabHistoryAndPerTabStacks() {
        val original = TrapezeTabState(
            tabs = DemoTab.entries,
            initialTab = DemoTab.Home,
            backBehavior = TrapezeTabBackBehavior.HistoryOrder,
        )
        original.backStackFor(DemoTab.Home).push(TabScreen("HomeChild"))
        original.selectTab(DemoTab.Settings)
        original.backStackFor(DemoTab.Settings).push(TabScreen("SettingsChild"))

        val saver = TrapezeTabState.saver(
            tabs = DemoTab.entries,
            initialTab = DemoTab.Home,
            backBehavior = TrapezeTabBackBehavior.HistoryOrder,
        )

        @Suppress("UNCHECKED_CAST")
        val bundleSaver = saver as androidx.compose.runtime.saveable.Saver<TrapezeTabState<DemoTab>, android.os.Bundle>
        val saved = with(bundleSaver) { SaverScope { true }.save(original) }!!
        val restored = bundleSaver.restore(saved)!!

        restored.selectedTab shouldBe DemoTab.Settings
        restored.hasVisited(DemoTab.Home) shouldBe true
        restored.hasVisited(DemoTab.Settings) shouldBe true
        restored.backStackFor(DemoTab.Home).entries.map { it.screen } shouldBe listOf(
            TabScreen("HomeRoot"),
            TabScreen("HomeChild"),
        )
        restored.backStackFor(DemoTab.Settings).entries.map { it.screen } shouldBe listOf(
            TabScreen("SettingsRoot"),
            TabScreen("SettingsChild"),
        )
    }

    @Test
    fun systemBackInsideTabModalStackPopsStepBeforeDismissingModalAndSwitchingTab() {
        val trapeze = buildTrapeze()
        lateinit var tabState: TrapezeTabState<DemoTab>

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                tabState = rememberSaveableTabState(tabs = DemoTab.entries, initialTab = DemoTab.Home)
                TrapezeTabHost(
                    tabState = tabState,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.runOnIdle {
            tabState.selectTab(DemoTab.Settings)
            tabState.backStackFor(DemoTab.Settings).present(
                screen = TabScreen("ModalStep1"),
                style = com.jkjamies.trapeze.TrapezePresentationStyle.Sheet(),
                withNavigationStack = true,
            )
            tabState.backStackFor(DemoTab.Settings).overlays.single().backStack.push(TabScreen("ModalStep2"))
        }
        composeTestRule.onNodeWithText("ModalStep2").assertIsDisplayed()

        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()

        // First Back pops Step 2 -> Step 1 inside the modal without dismissing the modal.
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ModalStep1").assertIsDisplayed()
        tabState.backStackFor(DemoTab.Settings).overlays.size shouldBe 1

        // Second Back dismisses the modal, revealing SettingsRoot.
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SettingsRoot").assertIsDisplayed()
        tabState.backStackFor(DemoTab.Settings).overlays.size shouldBe 0

        // Third Back at Settings tab root switches back to Home tab.
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("HomeRoot").assertIsDisplayed()
        tabState.selectedTab shouldBe DemoTab.Home
    }
}

@Composable
private fun TabLabelUi(modifier: Modifier, state: TabNavigationTest.LabelState) {
    Column(modifier = modifier) {
        BasicText(state.label)
    }
}
