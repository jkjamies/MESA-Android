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

import com.jkjamies.trapeze.TrapezeNavigationResult
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen
import com.jkjamies.trapeze.test.FakeTrapezeNavigator
import com.jkjamies.trapeze.test.NavigationEvent
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

class TrapezeOverlayTest :
    BehaviorSpec({
        Given("a TrapezeBackStack with overlays") {
            When("an overlay is presented and popped") {
                val stack = TrapezeBackStack(TestScreen("home"))
                stack.push(TestScreen("list"))
                stack.present(TestScreen("sheet"), TrapezePresentationStyle.Sheet(), withNavigationStack = false)

                Then("pop dismisses the overlay before popping the underlying stack") {
                    stack.overlays shouldHaveSize 1
                    stack.pop() shouldBe true
                    stack.overlays.shouldBeEmpty()
                    stack.size shouldBe 2

                    stack.pop() shouldBe true
                    stack.size shouldBe 1
                }
            }

            When("an overlay pops with result") {
                val stack = TrapezeBackStack(TestScreen("home"))
                val presentingEntryId = stack.currentEntry.id
                stack.present(TestScreen("picker"), TrapezePresentationStyle.Sheet(), withNavigationStack = false)

                val popped = stack.popWithResult("picked", TestResult("blue"))

                Then("the overlay is dismissed and the result is delivered to the presenting entry") {
                    popped shouldBe true
                    stack.overlays.shouldBeEmpty()
                    stack.consumeResult(presentingEntryId, "picked") shouldBe TestResult("blue")
                }
            }

            When("a modal flow pushes a second step inside the overlay") {
                val stack = TrapezeBackStack(TestScreen("home"))
                val rootId = stack.currentEntry.id
                stack.present(TestScreen("step1"), TrapezePresentationStyle.Sheet(), withNavigationStack = true)
                val modalBackStack = stack.overlays.single().backStack
                val step1Id = modalBackStack.currentEntry.id
                modalBackStack.push(TestScreen("step2"))

                Then("popWithResult pops inside the modal first, then delivers to the host entry at modal root") {
                    stack.popWithResult("step2_result", TestResult("inner")) shouldBe true
                    stack.overlays shouldHaveSize 1
                    modalBackStack.size shouldBe 1
                    modalBackStack.consumeResult(step1Id, "step2_result") shouldBe TestResult("inner")
                    stack.consumeResult(rootId, "step2_result") shouldBe null

                    stack.popWithResult("wizard_result", TestResult("done")) shouldBe true
                    stack.overlays.shouldBeEmpty()
                    stack.consumeResult(rootId, "wizard_result") shouldBe TestResult("done")
                }
            }

            When("nested overlays are presented") {
                val stack = TrapezeBackStack(TestScreen("home"))
                stack.present(TestScreen("sheet"), TrapezePresentationStyle.Sheet(), withNavigationStack = false)
                val sheetEntryId = stack.overlays.first().backStack.currentEntry.id
                stack.present(TestScreen("confirm"), TrapezePresentationStyle.Dialog(), withNavigationStack = false)

                Then("popWithResult delivers from the inner dialog to the outer sheet") {
                    stack.overlays shouldHaveSize 2
                    stack.popWithResult("confirmed", TestResult("yes")) shouldBe true
                    stack.overlays shouldHaveSize 1
                    stack.overlays.first().backStack.consumeResult(sheetEntryId, "confirmed") shouldBe TestResult("yes")
                }
            }

            When("the same top overlay screen is presented twice consecutively") {
                val stack = TrapezeBackStack(TestScreen("home"))
                stack.present(TestScreen("sheet"), TrapezePresentationStyle.Sheet(), withNavigationStack = false)
                stack.present(TestScreen("sheet"), TrapezePresentationStyle.Sheet(), withNavigationStack = false)

                Then("the duplicate present is ignored") {
                    stack.overlays shouldHaveSize 1
                }
            }

            When("resetRoot or popToRoot is called while an overlay is open") {
                val stack = TrapezeBackStack(TestScreen("home"))
                stack.present(TestScreen("sheet"), TrapezePresentationStyle.Sheet(), withNavigationStack = false)
                stack.resetRoot(listOf(TestScreen("home"), TestScreen("detail")))

                Then("the active overlay is dismissed") {
                    stack.overlays.shouldBeEmpty()
                    stack.size shouldBe 2
                }
            }

            When("setResult is addressed to an entry not on the stack") {
                val stack = TrapezeBackStack(TestScreen("home"))
                stack.setResult("missing-entry-id", "k", TestResult("orphan"))

                Then("the orphaned result is dropped") {
                    stack.resultsSnapshot() shouldBe emptyMap()
                }
            }

            When("dismissOverlaysAbove is called for a lower overlay") {
                val stack = TrapezeBackStack(TestScreen("home"))
                stack.present(TestScreen("sheet"), TrapezePresentationStyle.Sheet(), withNavigationStack = true)
                val lowerId = stack.overlays.first().id
                stack.present(TestScreen("confirm"), TrapezePresentationStyle.Dialog(), withNavigationStack = false)

                stack.dismissOverlaysAbove(lowerId)

                Then("only overlays stacked above it are dismissed") {
                    stack.overlays shouldHaveSize 1
                    stack.overlays.single().id shouldBe lowerId
                }
            }
        }

        Given("a TrapezeDeepLinkRouter returning an Overlay target") {
            val router = TrapezeDeepLinkRouter {
                allowSchemes("mesa")
                route("help") {
                    TrapezeDeepLinkTarget.overlay(
                        screen = TestScreen("help"),
                        style = TrapezePresentationStyle.Dialog(),
                    )
                }
            }

            When("handle is called with mesa://help") {
                val navigator = FakeTrapezeNavigator()
                val handled = router.handle("mesa://help", navigator)

                Then("navigator.present is invoked with the overlay screen and style") {
                    handled shouldBe true
                    navigator.events.single() shouldBe NavigationEvent.Present(
                        screen = TestScreen("help"),
                        style = TrapezePresentationStyle.Dialog(),
                        withNavigationStack = false,
                    )
                }
            }
        }
    }) {
    companion object {
        data class TestScreen(val name: String) : TrapezeScreen

        data class TestResult(val value: String) : TrapezeNavigationResult
    }
}
