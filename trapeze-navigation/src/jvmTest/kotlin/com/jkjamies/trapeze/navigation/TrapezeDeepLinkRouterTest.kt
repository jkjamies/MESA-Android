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

import com.jkjamies.trapeze.TrapezeScreen
import com.jkjamies.trapeze.test.FakeTrapezeNavigator
import com.jkjamies.trapeze.test.NavigationEvent
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private data class HomeScreen(val tab: String = "home") : TrapezeScreen
private data class DetailScreen(val id: Int, val source: String? = null) : TrapezeScreen
private data object NewItemScreen : TrapezeScreen
private data class DocsScreen(val segments: List<String>) : TrapezeScreen

class TrapezeDeepLinkRouterTest :
    BehaviorSpec({

        Given("a deep link router with custom and web schemes") {
            val router = TrapezeDeepLinkRouter {
                allowSchemes("mesa", "https")
                allowHosts("mesa.app")

                route("items/{id}") { match ->
                    val id = match.intParam("id") ?: return@route null
                    TrapezeDeepLinkTarget.stack(HomeScreen(), DetailScreen(id = id, source = match.query("source")))
                }
                route("items/new") {
                    TrapezeDeepLinkTarget.stack(HomeScreen(), NewItemScreen)
                }
                route("colon/:id") { match ->
                    val id = match.intParam("id") ?: return@route null
                    TrapezeDeepLinkTarget.stack(DetailScreen(id = id))
                }
                route("wildcard/*/view") {
                    TrapezeDeepLinkTarget.stack(HomeScreen(tab = "wildcard"))
                }
                route("docs/**") { match ->
                    TrapezeDeepLinkTarget.stack(DocsScreen(match.remainingPath))
                }
            }

            When("resolving a custom-scheme URL") {
                val target = router.resolve("mesa://items/42?source=widget#section")

                Then("it treats the authority as the first path segment and extracts params and queries") {
                    target shouldBe TrapezeDeepLinkTarget.stack(
                        HomeScreen(),
                        DetailScreen(id = 42, source = "widget"),
                    )
                }
            }

            When("resolving an allowlisted https URL") {
                val target = router.resolve("https://mesa.app/items/7?source=email")

                Then("it matches the same route definition") {
                    target shouldBe TrapezeDeepLinkTarget.stack(
                        HomeScreen(),
                        DetailScreen(id = 7, source = "email"),
                    )
                }
            }

            When("resolving a literal route registered after a parameterized route") {
                val target = router.resolve("mesa://items/new")

                Then("the more specific literal route wins regardless of registration order") {
                    target shouldBe TrapezeDeepLinkTarget.stack(HomeScreen(), NewItemScreen)
                }
            }

            When("resolving a colon-parameterized route") {
                val target = router.resolve("mesa://colon/99")

                Then("it extracts the parameter cleanly") {
                    target shouldBe TrapezeDeepLinkTarget.stack(DetailScreen(id = 99))
                }
            }

            When("resolving single-segment wildcard and trailing catch-all routes") {
                val wildcardTarget = router.resolve("mesa://wildcard/anything/view")
                val docsTarget = router.resolve("mesa://docs/guides/deep%20links/v1")
                val docsRootTarget = router.resolve("mesa://docs")

                Then("both match with percent-decoded segments") {
                    wildcardTarget shouldBe TrapezeDeepLinkTarget.stack(HomeScreen(tab = "wildcard"))
                    docsTarget shouldBe TrapezeDeepLinkTarget.stack(DocsScreen(listOf("guides", "deep links", "v1")))
                    docsRootTarget shouldBe TrapezeDeepLinkTarget.stack(DocsScreen(emptyList()))
                }
            }

            When("a URL uses a disallowed scheme or disallowed web host") {
                Then("it is rejected") {
                    router.resolve("evil://items/42").shouldBeNull()
                    router.resolve("https://evil.example/items/42").shouldBeNull()
                    router.resolve("http://mesa.app/items/42").shouldBeNull()
                }
            }

            When("a route parameter fails validation or the URL is malformed") {
                Then("it returns null without throwing") {
                    router.resolve("mesa://items/not-a-number").shouldBeNull()
                    router.resolve("").shouldBeNull()
                    router.resolve("not-a-url").shouldBeNull()
                }
            }
        }

        Given("a modular TrapezeDeepLinkRoute and a FakeTrapezeNavigator") {
            val summaryRoute = object : TrapezeDeepLinkRoute {
                override val pattern: String = "summary/{value}"
                override fun resolve(match: TrapezeDeepLinkMatch): TrapezeDeepLinkTarget? {
                    val value = match.intParam("value") ?: return null
                    return TrapezeDeepLinkTarget.stack(
                        HomeScreen(),
                        DetailScreen(id = value, source = match.query("tag")),
                        append = match.query("append") == "true",
                    )
                }
            }

            val router = TrapezeDeepLinkRouter {
                allowSchemes("mesa")
                route(summaryRoute)
            }

            When("handling a replace deep link") {
                val navigator = FakeTrapezeNavigator()
                val handled = router.handle("mesa://summary/15?tag=hello+world", navigator)

                Then("it resets the root with the synthetic backstack") {
                    handled.shouldBeTrue()
                    navigator.events shouldBe listOf(
                        NavigationEvent.ResetRoot(
                            listOf(HomeScreen(), DetailScreen(id = 15, source = "hello world")),
                        ),
                    )
                }
            }

            When("handling an append deep link") {
                val navigator = FakeTrapezeNavigator()
                val handled = router.handle("mesa://summary/15?append=true", navigator)

                Then("it pushes each screen onto the existing stack") {
                    handled.shouldBeTrue()
                    navigator.navigatedScreens shouldBe listOf(HomeScreen(), DetailScreen(id = 15))
                }
            }

            When("handling an unmatched URL") {
                val navigator = FakeTrapezeNavigator()
                val handled = router.handle("mesa://unknown/path", navigator)

                Then("it returns false and leaves the navigator untouched") {
                    handled.shouldBeFalse()
                    navigator.events shouldBe emptyList()
                }
            }
        }

        Given("a route template with '**' in a non-terminal position") {
            When("building the router") {
                Then("it fails fast with IllegalArgumentException") {
                    shouldThrow<IllegalArgumentException> {
                        TrapezeDeepLinkRouter {
                            route("docs/**/tail") { TrapezeDeepLinkTarget.stack(HomeScreen()) }
                        }
                    }
                }
            }
        }
    })
