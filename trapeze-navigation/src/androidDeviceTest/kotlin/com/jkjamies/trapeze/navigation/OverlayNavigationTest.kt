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
import android.os.Parcelable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.jkjamies.trapeze.Trapeze
import com.jkjamies.trapeze.TrapezeCompositionLocals
import com.jkjamies.trapeze.TrapezeEvent
import com.jkjamies.trapeze.TrapezeNavigationResult
import com.jkjamies.trapeze.TrapezeNavigator
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen
import com.jkjamies.trapeze.TrapezeState
import com.jkjamies.trapeze.TrapezeStateHolder
import com.jkjamies.trapeze.TrapezeUi
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.parcelize.Parcelize
import org.junit.Rule
import org.junit.Test

class OverlayNavigationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Parcelize
    data class HostScreen(val name: String) :
        TrapezeScreen,
        Parcelable

    @Parcelize
    data class ModalScreen(val step: Int) :
        TrapezeScreen,
        Parcelable

    @Parcelize
    data class PickedResult(val value: String) :
        TrapezeNavigationResult,
        Parcelable

    data class SimpleState(val label: String) : TrapezeState

    sealed interface NoOpEvent : TrapezeEvent

    private fun buildTrapeze(
        onModalNavigator: (TrapezeNavigator?) -> Unit = {},
        onResult: (String) -> Unit = {},
    ): Trapeze = Trapeze.Builder()
        .addStateHolderFactory(
            object : Trapeze.StateHolderFactory {
                override fun create(screen: TrapezeScreen, navigator: TrapezeNavigator?): TrapezeStateHolder<*, *, *>? =
                    when (screen) {
                        is HostScreen -> object : TrapezeStateHolder<HostScreen, SimpleState, NoOpEvent>() {
                            @Composable
                            override fun produceState(): SimpleState {
                                var picked by remember { mutableStateOf("none") }
                                NavigationResultEffect("pick") { result ->
                                    (result as? PickedResult)?.let {
                                        picked = it.value
                                        onResult(it.value)
                                    }
                                }
                                return SimpleState("${screen.name}:$picked")
                            }
                        }

                        is ModalScreen -> {
                            onModalNavigator(navigator)
                            object : TrapezeStateHolder<ModalScreen, SimpleState, NoOpEvent>() {
                                @Composable
                                override fun produceState(): SimpleState = SimpleState("Modal-${screen.step}")
                            }
                        }

                        else -> null
                    }
            },
        )
        .addUiFactory(
            object : Trapeze.UiFactory {
                override fun create(screen: TrapezeScreen): TrapezeUi<*>? = when (screen) {
                    is HostScreen, is ModalScreen -> ::SimpleUi
                    else -> null
                }
            },
        )
        .build()

    @Test
    fun presentingSheetAndPoppingWithResultDeliversToUnderlyingScreen() {
        var delivered: String? = null
        val trapeze = buildTrapeze { delivered = it }
        lateinit var navigator: TrapezeNavigator
        lateinit var backStack: TrapezeBackStack

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                backStack = rememberSaveableBackStack(root = HostScreen("Home"))
                navigator = rememberTrapezeNavigator(backStack)
                NavigableTrapezeContent(
                    navigator = navigator,
                    backStack = backStack,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.onNodeWithText("Home:none").assertIsDisplayed()

        composeTestRule.runOnIdle {
            navigator.present(ModalScreen(1), style = TrapezePresentationStyle.Sheet())
        }
        composeTestRule.onNodeWithText("Modal-1").assertIsDisplayed()

        composeTestRule.runOnIdle {
            navigator.popWithResult("pick", PickedResult("selected"))
        }
        composeTestRule.waitForIdle()

        delivered shouldBe "selected"
        composeTestRule.onNodeWithText("Home:selected").assertIsDisplayed()
        backStack.overlays shouldHaveSize 0
    }

    @Test
    fun saverPersistsAndRestoresOverlayWithNestedModalStack() {
        val original = TrapezeBackStack(HostScreen("Home"))
        original.present(
            screen = ModalScreen(1),
            style = TrapezePresentationStyle.Dialog(dismissOnBackPress = false, dismissOnClickOutside = true),
            withNavigationStack = true,
        )
        original.overlays.single().backStack.push(ModalScreen(2))

        val saver = TrapezeBackStack.saver()

        @Suppress("UNCHECKED_CAST")
        val saved = with(saver as androidx.compose.runtime.saveable.Saver<TrapezeBackStack, Bundle>) {
            SaverScope { true }.save(original)
        }!!

        @Suppress("UNCHECKED_CAST")
        val restored = (saver as androidx.compose.runtime.saveable.Saver<TrapezeBackStack, Bundle>).restore(saved)!!

        restored.root shouldBe HostScreen("Home")
        restored.overlays shouldHaveSize 1
        val restoredOverlay = restored.overlays.single()
        restoredOverlay.style shouldBe TrapezePresentationStyle.Dialog(
            dismissOnBackPress = false,
            dismissOnClickOutside = true,
        )
        restoredOverlay.withNavigationStack shouldBe true
        restoredOverlay.backStack.entries.map { it.screen } shouldBe listOf(ModalScreen(1), ModalScreen(2))
    }

    @Test
    fun restoreDropsOrphanedOverlaysWhenPresentingEntryIsMissing() {
        val original = TrapezeBackStack(HostScreen("Home"))
        original.push(HostScreen("Child"))
        original.present(ModalScreen(1), style = TrapezePresentationStyle.Sheet(), withNavigationStack = false)

        val saved = saveBackStack(original)

        // Simulate truncating the underlying stack back to only root so the overlay's presentingEntryId is orphaned.
        @Suppress("DEPRECATION")
        val screens = saved.getParcelableArrayList<Parcelable>("screens")!!
        val ids = saved.getStringArrayList("ids")!!
        saved.putParcelableArrayList("screens", ArrayList(screens.take(1)))
        saved.putStringArrayList("ids", ArrayList(ids.take(1)))

        val restored = restoreBackStack(saved)!!
        restored.entries shouldHaveSize 1
        restored.overlays shouldHaveSize 0
    }

    @Test
    fun singleScreenOverlayIgnoresStackMutations() {
        lateinit var backStack: TrapezeBackStack
        var modalNavigator: TrapezeNavigator? = null
        val trapeze = buildTrapeze(onModalNavigator = { modalNavigator = it })

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                backStack = rememberSaveableBackStack(root = HostScreen("Home"))
                val navigator = rememberTrapezeNavigator(backStack)
                NavigableTrapezeContent(
                    navigator = navigator,
                    backStack = backStack,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.runOnIdle {
            backStack.present(ModalScreen(1), TrapezePresentationStyle.Sheet(), withNavigationStack = false)
        }
        composeTestRule.onNodeWithText("Modal-1").assertIsDisplayed()

        composeTestRule.runOnIdle {
            modalNavigator!!.navigate(ModalScreen(2))
            modalNavigator!!.resetRoot(listOf(ModalScreen(3)))
            backStack.overlays.single().backStack.size shouldBe 1
            backStack.overlays.single().backStack.current shouldBe ModalScreen(1)
            modalNavigator!!.pop()
        }
        composeTestRule.waitForIdle()
        backStack.overlays shouldHaveSize 0
    }

    @Test
    fun nonDismissibleDialogIgnoresSystemBackPress() {
        val trapeze = buildTrapeze()
        lateinit var backStack: TrapezeBackStack

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                backStack = rememberSaveableBackStack(root = HostScreen("Home"))
                val navigator = rememberTrapezeNavigator(backStack)
                NavigableTrapezeContent(
                    navigator = navigator,
                    backStack = backStack,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.runOnIdle {
            backStack.present(
                screen = ModalScreen(1),
                style = TrapezePresentationStyle.Dialog(dismissOnBackPress = false, dismissOnClickOutside = false),
                withNavigationStack = false,
            )
        }
        composeTestRule.onNodeWithText("Modal-1").assertIsDisplayed()

        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeTestRule.waitForIdle()

        backStack.overlays shouldHaveSize 1
        composeTestRule.onNodeWithText("Modal-1").assertIsDisplayed()
    }

    @Test
    fun defaultSheetTextDoesNotInheritScrimClickAction() {
        val trapeze = buildTrapeze()
        lateinit var backStack: TrapezeBackStack

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                backStack = rememberSaveableBackStack(root = HostScreen("Home"))
                val navigator = rememberTrapezeNavigator(backStack)
                NavigableTrapezeContent(
                    navigator = navigator,
                    backStack = backStack,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.runOnIdle {
            backStack.present(ModalScreen(1), TrapezePresentationStyle.Sheet(), withNavigationStack = false)
        }
        composeTestRule.onNodeWithText("Modal-1")
            .assertIsDisplayed()
            .assertHasNoClickAction()
    }

    @Test
    fun appendDeepLinkThroughOverlayNavigatorDismissesOverlayAndPushesToParent() {
        lateinit var backStack: TrapezeBackStack
        var modalNavigator: TrapezeNavigator? = null
        val trapeze = buildTrapeze(onModalNavigator = { modalNavigator = it })
        val router = TrapezeDeepLinkRouter {
            route("detail/{name}") { match ->
                val name = match.param("name") ?: return@route null
                TrapezeDeepLinkTarget.stack(HostScreen(name), append = true)
            }
        }

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                backStack = rememberSaveableBackStack(root = HostScreen("Home"))
                val navigator = rememberTrapezeNavigator(backStack)
                NavigableTrapezeContent(
                    navigator = navigator,
                    backStack = backStack,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.runOnIdle {
            backStack.present(ModalScreen(1), TrapezePresentationStyle.Sheet(), withNavigationStack = true)
        }
        composeTestRule.onNodeWithText("Modal-1").assertIsDisplayed()

        composeTestRule.runOnIdle {
            router.handle("mesa://detail/Appended", modalNavigator!!) shouldBe true
        }
        composeTestRule.waitForIdle()

        backStack.overlays shouldHaveSize 0
        backStack.current shouldBe HostScreen("Appended")
        composeTestRule.onNodeWithText("Appended:none").assertIsDisplayed()
    }

    @Test
    fun replacementDeepLinkThroughSingleScreenOverlayReplacesParentStack() {
        lateinit var backStack: TrapezeBackStack
        var modalNavigator: TrapezeNavigator? = null
        val trapeze = buildTrapeze(onModalNavigator = { modalNavigator = it })
        val router = TrapezeDeepLinkRouter {
            route("reset/{name}") { match ->
                val name = match.param("name") ?: return@route null
                TrapezeDeepLinkTarget.stack(HostScreen(name))
            }
        }

        composeTestRule.setContent {
            TrapezeCompositionLocals(trapeze) {
                backStack = rememberSaveableBackStack(root = HostScreen("Home"))
                val navigator = rememberTrapezeNavigator(backStack)
                NavigableTrapezeContent(
                    navigator = navigator,
                    backStack = backStack,
                    transition = TrapezeTransitions.None,
                )
            }
        }

        composeTestRule.runOnIdle {
            backStack.present(ModalScreen(1), TrapezePresentationStyle.Sheet(), withNavigationStack = false)
        }
        composeTestRule.onNodeWithText("Modal-1").assertIsDisplayed()

        composeTestRule.runOnIdle {
            router.handle("mesa://reset/Replaced", modalNavigator!!) shouldBe true
        }
        composeTestRule.waitForIdle()

        backStack.overlays shouldHaveSize 0
        backStack.size shouldBe 1
        backStack.current shouldBe HostScreen("Replaced")
        composeTestRule.onNodeWithText("Replaced:none").assertIsDisplayed()
    }
}

@Composable
private fun SimpleUi(modifier: Modifier, state: OverlayNavigationTest.SimpleState) {
    Column(modifier = modifier) {
        BasicText(state.label)
    }
}
