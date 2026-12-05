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

package com.jkjamies.trapeze.test

import com.jkjamies.trapeze.TrapezeNavigationResult
import com.jkjamies.trapeze.TrapezeScreen
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class FakeTrapezeNavigatorTest :
    BehaviorSpec({

        Given("a FakeTrapezeNavigator") {
            val navigator = FakeTrapezeNavigator()

            When("navigate is called") {
                navigator.navigate(TestScreen("home"))

                Then("the screen is recorded in navigatedScreens") {
                    navigator.navigatedScreens shouldBe listOf(TestScreen("home"))
                }

                Then("the events list contains a Navigate event") {
                    navigator.events.size shouldBe 1
                    navigator.events.first().shouldBeInstanceOf<NavigationEvent.Navigate>()
                    (navigator.events.first() as NavigationEvent.Navigate).screen shouldBe TestScreen("home")
                }
            }

            When("pop is called") {
                navigator.pop()

                Then("popCount increases") {
                    navigator.popCount shouldBe 1
                }

                Then("the events list contains a Pop event") {
                    navigator.events.last().shouldBeInstanceOf<NavigationEvent.Pop>()
                }
            }

            When("popWithResult is called") {
                val result = TestResult("saved")
                navigator.popWithResult("edit_result", result)

                Then("the result is recorded in results map") {
                    navigator.results["edit_result"] shouldBe result
                }

                Then("popCount increases") {
                    navigator.popCount shouldBe 2
                }

                Then("the events list contains a PopWithResult event") {
                    navigator.events.last().shouldBeInstanceOf<NavigationEvent.PopWithResult>()
                }
            }

            When("popToRoot is called") {
                navigator.popToRoot()

                Then("the events list contains a PopToRoot event") {
                    navigator.events.last().shouldBeInstanceOf<NavigationEvent.PopToRoot>()
                }

                Then("popCount increases") {
                    navigator.popCount shouldBe 3
                }
            }

            When("popTo is called") {
                val result = navigator.popTo(TestScreen("home"))

                Then("it returns true by default") {
                    result shouldBe true
                }

                Then("the events list contains a PopTo event with the correct screen") {
                    navigator.events.last().shouldBeInstanceOf<NavigationEvent.PopTo>()
                    (navigator.events.last() as NavigationEvent.PopTo).screen shouldBe TestScreen("home")
                }

                Then("popCount increases") {
                    navigator.popCount shouldBe 4
                }
            }

            When("resetRoot is called") {
                val stack = listOf(TestScreen("home"), TestScreen("detail"))
                navigator.resetRoot(stack)

                Then("the events list contains a ResetRoot event with the stack") {
                    val event = navigator.events.last().shouldBeInstanceOf<NavigationEvent.ResetRoot>()
                    event.screens shouldBe stack
                }
            }

            When("present is called") {
                navigator.present(
                    screen = TestScreen("sheet"),
                    style = com.jkjamies.trapeze.TrapezePresentationStyle.Sheet(),
                    withNavigationStack = true,
                )

                Then("the screen is recorded in presentedScreens and events") {
                    navigator.presentedScreens shouldBe listOf(TestScreen("sheet"))
                    val event = navigator.events.last().shouldBeInstanceOf<NavigationEvent.Present>()
                    event.screen shouldBe TestScreen("sheet")
                    event.withNavigationStack shouldBe true
                }
            }

            When("events are recorded in sequence") {
                Then("events list preserves order") {
                    navigator.events.size shouldBe 7
                    navigator.events[0].shouldBeInstanceOf<NavigationEvent.Navigate>()
                    navigator.events[1].shouldBeInstanceOf<NavigationEvent.Pop>()
                    navigator.events[2].shouldBeInstanceOf<NavigationEvent.PopWithResult>()
                    navigator.events[3].shouldBeInstanceOf<NavigationEvent.PopToRoot>()
                    navigator.events[4].shouldBeInstanceOf<NavigationEvent.PopTo>()
                    navigator.events[5].shouldBeInstanceOf<NavigationEvent.ResetRoot>()
                    navigator.events[6].shouldBeInstanceOf<NavigationEvent.Present>()
                }
            }
        }

        Given("a fresh FakeTrapezeNavigator for async assertions") {
            val navigator = FakeTrapezeNavigator()

            When("navigate is called") {
                Then("awaitNavigate returns the screen") {
                    navigator.navigate(TestScreen("async"))
                    navigator.awaitNavigate() shouldBe TestScreen("async")
                }
            }

            When("pop is called") {
                Then("awaitPop completes without error") {
                    navigator.pop()
                    navigator.awaitPop()
                }
            }

            When("popWithResult is called") {
                Then("awaitPopWithResult returns the key-result pair") {
                    val result = TestResult("data")
                    navigator.popWithResult("key", result)
                    navigator.awaitPopWithResult() shouldBe ("key" to result)
                }
            }

            When("popToRoot is called") {
                Then("awaitPopToRoot completes without error") {
                    navigator.popToRoot()
                    navigator.awaitPopToRoot()
                }
            }

            When("popTo is called") {
                Then("awaitPopTo returns the target screen") {
                    navigator.popTo(TestScreen("target"))
                    navigator.awaitPopTo() shouldBe TestScreen("target")
                }
            }

            When("resetRoot is called") {
                Then("awaitResetRoot returns the new stack") {
                    val stack = listOf(TestScreen("root"), TestScreen("child"))
                    navigator.resetRoot(stack)
                    navigator.awaitResetRoot() shouldBe stack
                }
            }

            When("present is called") {
                Then("awaitPresent returns the Present event") {
                    navigator.present(
                        screen = TestScreen("modal"),
                        style = com.jkjamies.trapeze.TrapezePresentationStyle.Dialog(),
                    )
                    val event = navigator.awaitPresent()
                    event.screen shouldBe TestScreen("modal")
                    event.style shouldBe com.jkjamies.trapeze.TrapezePresentationStyle.Dialog()
                }
            }

            When("awaitEvent is called") {
                Then("it returns the next event regardless of type") {
                    navigator.navigate(TestScreen("any"))
                    navigator.awaitEvent().shouldBeInstanceOf<NavigationEvent.Navigate>()
                }
            }
        }
        Given("a FakeTrapezeNavigator with popToReturns set to false") {
            val navigator = FakeTrapezeNavigator(popToReturns = false)

            When("popTo is called") {
                val result = navigator.popTo(TestScreen("missing"))

                Then("it returns false") {
                    result shouldBe false
                }

                Then("the event is still recorded") {
                    navigator.events.last().shouldBeInstanceOf<NavigationEvent.PopTo>()
                    (navigator.events.last() as NavigationEvent.PopTo).screen shouldBe TestScreen("missing")
                }
            }
        }
    }) {
    companion object {
        data class TestScreen(val name: String) : TrapezeScreen

        data class TestResult(val value: String) : TrapezeNavigationResult
    }
}
