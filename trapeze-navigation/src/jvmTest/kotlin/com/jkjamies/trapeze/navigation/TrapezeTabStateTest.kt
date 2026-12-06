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

import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

class TrapezeTabStateTest :
    BehaviorSpec({
        Given("a TrapezeTabState with three tabs") {
            When("initialized") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                )

                Then("only the initial tab is marked visited") {
                    state.selectedTab shouldBe SampleTab.Home
                    state.hasVisited(SampleTab.Home) shouldBe true
                    state.hasVisited(SampleTab.Search) shouldBe false
                    state.hasVisited(SampleTab.Profile) shouldBe false
                }
            }

            When("pushing inside different tabs") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                )
                state.backStackFor(SampleTab.Home).push(TestScreen("home_detail"))
                state.backStackFor(SampleTab.Home).present(
                    screen = TestScreen("home_sheet"),
                    style = TrapezePresentationStyle.Sheet(),
                    withNavigationStack = false,
                )

                state.selectTab(SampleTab.Search)
                state.backStackFor(SampleTab.Search).push(TestScreen("search_detail"))

                Then("each tab keeps an isolated backstack and overlay state") {
                    state.backStackFor(SampleTab.Home).size shouldBe 2
                    state.backStackFor(SampleTab.Home).overlays shouldHaveSize 1
                    state.backStackFor(SampleTab.Search).size shouldBe 2
                    state.backStackFor(SampleTab.Search).overlays.shouldBeEmpty()
                }
            }

            When("re-selecting the active tab with popToRootOnReselect enabled") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                    popToRootOnReselect = true,
                )
                state.backStackFor(SampleTab.Home).push(TestScreen("detail"))
                state.backStackFor(SampleTab.Home).present(
                    screen = TestScreen("sheet"),
                    style = TrapezePresentationStyle.Sheet(),
                    withNavigationStack = false,
                )

                state.selectTab(SampleTab.Home)

                Then("the tab pops its stack and active overlay to root") {
                    state.backStackFor(SampleTab.Home).size shouldBe 1
                    state.backStackFor(SampleTab.Home).overlays.shouldBeEmpty()
                }
            }

            When("re-selecting the active tab with popToRootOnReselect disabled") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                    popToRootOnReselect = false,
                )
                state.backStackFor(SampleTab.Home).push(TestScreen("detail"))

                state.selectTab(SampleTab.Home)

                Then("the tab preserves its stack") {
                    state.backStackFor(SampleTab.Home).size shouldBe 2
                }
            }

            When("popBack runs with SwitchToInitialTab back behavior") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                    backBehavior = TrapezeTabBackBehavior.SwitchToInitialTab,
                )
                state.selectTab(SampleTab.Search)
                state.backStackFor(SampleTab.Search).push(TestScreen("result"))
                state.backStackFor(SampleTab.Search).present(
                    screen = TestScreen("filter_sheet"),
                    style = TrapezePresentationStyle.Sheet(),
                    withNavigationStack = false,
                )

                Then("back pops overlay, then tab stack, then switches to initialTab, then stops") {
                    state.popBack() shouldBe true
                    state.backStackFor(SampleTab.Search).overlays.shouldBeEmpty()

                    state.popBack() shouldBe true
                    state.backStackFor(SampleTab.Search).size shouldBe 1

                    state.popBack() shouldBe true
                    state.selectedTab shouldBe SampleTab.Home

                    state.canHandleBack() shouldBe false
                    state.popBack() shouldBe false
                }
            }

            When("popBack runs with HistoryOrder back behavior") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                    backBehavior = TrapezeTabBackBehavior.HistoryOrder,
                )
                state.selectTab(SampleTab.Search)
                state.selectTab(SampleTab.Profile)

                Then("back walks tab visit history in reverse order") {
                    state.popBack() shouldBe true
                    state.selectedTab shouldBe SampleTab.Search

                    state.popBack() shouldBe true
                    state.selectedTab shouldBe SampleTab.Home

                    state.canHandleBack() shouldBe false
                    state.popBack() shouldBe false
                }
            }

            When("popBack runs with ExitAtTabRoot back behavior") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                    backBehavior = TrapezeTabBackBehavior.ExitAtTabRoot,
                )
                state.selectTab(SampleTab.Profile)

                Then("canHandleBack is false immediately at any tab root") {
                    state.canHandleBack() shouldBe false
                    state.popBack() shouldBe false
                }
            }

            When("handling cross-tab deep links") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                )
                val router = TrapezeDeepLinkRouter {
                    allowSchemes("mesa")
                    route("profile/{id}") { match ->
                        val id = match.intParam("id") ?: return@route null
                        TrapezeDeepLinkTarget.tab(
                            tab = SampleTab.Profile,
                            target = TrapezeDeepLinkTarget.stack(
                                SampleTab.Profile.rootScreen,
                                TestScreen("profile_$id"),
                            ),
                        )
                    }
                    route("search/filters") {
                        TrapezeDeepLinkTarget.tab(
                            tab = SampleTab.Search,
                            target = TrapezeDeepLinkTarget.overlay(TestScreen("filters")),
                        )
                    }
                }

                Then("a tab+stack deep link switches tab and builds the synthetic backstack") {
                    state.handle("mesa://profile/42", router) shouldBe true
                    state.selectedTab shouldBe SampleTab.Profile
                    state.hasVisited(SampleTab.Profile) shouldBe true
                    state.backStackFor(SampleTab.Profile).entries.map { it.screen } shouldBe listOf(
                        SampleTab.Profile.rootScreen,
                        TestScreen("profile_42"),
                    )
                }

                Then("a tab+overlay deep link switches tab and presents the overlay") {
                    state.handle("mesa://search/filters", router) shouldBe true
                    state.selectedTab shouldBe SampleTab.Search
                    state.backStackFor(SampleTab.Search).overlays shouldHaveSize 1
                    state.backStackFor(SampleTab.Search).overlays.single().backStack.current shouldBe
                        TestScreen("filters")
                }
            }

            When("handling invalid or nested tab deep link targets") {
                val state = TrapezeTabState(
                    tabs = SampleTab.entries,
                    initialTab = SampleTab.Home,
                )

                Then("an empty nested stack returns false without mutating tab selection or visited state") {
                    val handled = state.handle(
                        TrapezeDeepLinkTarget.tab(
                            tab = SampleTab.Profile,
                            target = TrapezeDeepLinkTarget.Stack(emptyList()),
                        ),
                    )
                    handled shouldBe false
                    state.selectedTab shouldBe SampleTab.Home
                    state.hasVisited(SampleTab.Profile) shouldBe false
                }

                Then("a nested Tab target unwraps to the innermost tab without visiting intermediate tabs") {
                    val handled = state.handle(
                        TrapezeDeepLinkTarget.tab(
                            tab = SampleTab.Search,
                            target = TrapezeDeepLinkTarget.tab(
                                tab = SampleTab.Profile,
                                target = TrapezeDeepLinkTarget.stack(
                                    SampleTab.Profile.rootScreen,
                                    TestScreen("nested"),
                                ),
                            ),
                        ),
                    )
                    handled shouldBe true
                    state.selectedTab shouldBe SampleTab.Profile
                    state.hasVisited(SampleTab.Search) shouldBe false
                    state.hasVisited(SampleTab.Profile) shouldBe true
                    state.backStackFor(SampleTab.Profile).size shouldBe 2
                }
            }

            When("restoring state after a previously selected tab was removed") {
                val state = TrapezeTabState(
                    tabs = listOf(SampleTab.Home, SampleTab.Search),
                    initialTab = SampleTab.Home,
                    backBehavior = TrapezeTabBackBehavior.HistoryOrder,
                )
                state.restore(
                    selectedId = "removed_tab",
                    visitedIds = setOf("home", "search", "removed_tab"),
                    history = listOf("home", "search", "removed_tab"),
                    restoredStacks = emptyMap(),
                )

                Then("tabHistory is normalized so its tail always matches selectedTab") {
                    state.selectedTab shouldBe SampleTab.Home
                    state.historySnapshot() shouldBe listOf("search", "home")
                    state.popBack() shouldBe true
                    state.selectedTab shouldBe SampleTab.Search
                }
            }

            When("constructing with duplicate tab IDs or accessing an unregistered tab") {
                Then("it fails fast with IllegalArgumentException") {
                    val dupA = object : TrapezeTab {
                        override val id: String = "dup"
                        override val rootScreen: TrapezeScreen = TestScreen("a")
                    }
                    val dupB = object : TrapezeTab {
                        override val id: String = "dup"
                        override val rootScreen: TrapezeScreen = TestScreen("b")
                    }
                    shouldThrow<IllegalArgumentException> {
                        TrapezeTabState(tabs = listOf(dupA, dupB), initialTab = dupA)
                    }

                    val subset = TrapezeTabState(
                        tabs = listOf(SampleTab.Home, SampleTab.Search),
                        initialTab = SampleTab.Home,
                    )
                    shouldThrow<IllegalArgumentException> {
                        subset.backStackFor(SampleTab.Profile)
                    }
                }
            }
        }
    }) {
    companion object {
        data class TestScreen(val name: String) : TrapezeScreen

        enum class SampleTab(override val id: String, override val rootScreen: TrapezeScreen) : TrapezeTab {
            Home("home", TestScreen("home_root")),
            Search("search", TestScreen("search_root")),
            Profile("profile", TestScreen("profile_root")),
        }
    }
}
