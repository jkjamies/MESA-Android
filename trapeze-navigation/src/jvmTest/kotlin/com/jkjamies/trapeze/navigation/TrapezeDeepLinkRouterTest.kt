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

        Given("routes with overlapping exact, wildcard, and catch-all patterns") {
            val permutations = listOf(
                listOf("docs", "docs/*", "docs/api/**"),
                listOf("docs", "docs/api/**", "docs/*"),
                listOf("docs/*", "docs", "docs/api/**"),
                listOf("docs/*", "docs/api/**", "docs"),
                listOf("docs/api/**", "docs", "docs/*"),
                listOf("docs/api/**", "docs/*", "docs"),
            )

            When("registered in every possible permutation") {
                Then("specificity sorting is strictly transitive and picks the same winner every time") {
                    val apiRest = compilePathPattern("docs/api/**")
                    val wildcard = compilePathPattern("docs/*")
                    val exact = compilePathPattern("docs")

                    compareRouteSpecificity(apiRest, apiRest) shouldBe 0
                    compareRouteSpecificity(wildcard, wildcard) shouldBe 0
                    compareRouteSpecificity(exact, exact) shouldBe 0
                    (compareRouteSpecificity(apiRest, wildcard) < 0).shouldBeTrue()
                    (compareRouteSpecificity(wildcard, exact) < 0).shouldBeTrue()
                    (compareRouteSpecificity(apiRest, exact) < 0).shouldBeTrue()
                    (compareRouteSpecificity(wildcard, apiRest) > 0).shouldBeTrue()
                    (compareRouteSpecificity(exact, wildcard) > 0).shouldBeTrue()
                    (compareRouteSpecificity(exact, apiRest) > 0).shouldBeTrue()

                    permutations.forEach { order ->
                        val router = TrapezeDeepLinkRouter {
                            order.forEach { pattern ->
                                route(pattern) { TrapezeDeepLinkTarget.stack(DocsScreen(listOf(pattern))) }
                            }
                        }
                        router.resolve("mesa://docs") shouldBe
                            TrapezeDeepLinkTarget.stack(DocsScreen(listOf("docs")))
                        router.resolve("mesa://docs/guide") shouldBe
                            TrapezeDeepLinkTarget.stack(DocsScreen(listOf("docs/*")))
                        router.resolve("mesa://docs/api/v1/users") shouldBe
                            TrapezeDeepLinkTarget.stack(DocsScreen(listOf("docs/api/**")))
                    }
                }
            }
        }

        Given("a router with strict authority and segment validation") {
            var capturedHandle: String? = null
            var capturedLong: Long? = null
            var capturedBool: Boolean? = null

            val router = TrapezeDeepLinkRouter {
                allowSchemes("mesa", "https")
                allowHosts("mesa.app", "[::1]")
                route("MyProfile/{id}") { match ->
                    val id = match.intParam("id") ?: return@route null
                    capturedLong = match.longQuery("ts")
                    capturedBool = match.boolQuery("active")
                    TrapezeDeepLinkTarget.stack(DetailScreen(id = id))
                }
                route("{handle}") { match ->
                    capturedHandle = match.param("handle")
                    TrapezeDeepLinkTarget.stack(HomeScreen(tab = "handle"))
                }
            }

            When("receiving spoofing authorities or interior empty segments") {
                Then("they are rejected") {
                    router.resolve("https://evil.com@mesa.app/MyProfile/1").shouldBeNull()
                    router.resolve("https://evil.com\\@mesa.app/MyProfile/1").shouldBeNull()
                    router.resolve("https://mesa.app/MyProfile//1").shouldBeNull()
                    router.resolve("https://mesa.app:badport/MyProfile/1").shouldBeNull()
                }
            }

            When("receiving custom-scheme URLs with mixed-case host or IPv6 web URLs") {
                Then("original casing is preserved and IPv6 hosts match") {
                    router.resolve("mesa://MyProfile/7?ts=123456789012&active=TRUE") shouldBe
                        TrapezeDeepLinkTarget.stack(DetailScreen(id = 7))
                    capturedLong shouldBe 123456789012L
                    capturedBool shouldBe true

                    router.resolve("mesa://MyProfile:8080/11") shouldBe
                        TrapezeDeepLinkTarget.stack(DetailScreen(id = 11))

                    router.resolve("mesa://Alice_42") shouldBe
                        TrapezeDeepLinkTarget.stack(HomeScreen(tab = "handle"))
                    capturedHandle shouldBe "Alice_42"

                    router.resolve("https://[::1]:8080/MyProfile/9") shouldBe
                        TrapezeDeepLinkTarget.stack(DetailScreen(id = 9))
                }
            }

            When("building routes with empty or duplicate parameter names") {
                Then("it fails fast with IllegalArgumentException") {
                    shouldThrow<IllegalArgumentException> {
                        TrapezeDeepLinkRouter { route("items/{}") { TrapezeDeepLinkTarget.stack(HomeScreen()) } }
                    }
                    shouldThrow<IllegalArgumentException> {
                        TrapezeDeepLinkRouter { route("items/:") { TrapezeDeepLinkTarget.stack(HomeScreen()) } }
                    }
                    shouldThrow<IllegalArgumentException> {
                        TrapezeDeepLinkRouter {
                            route("items/{id}/sub/{id}") { TrapezeDeepLinkTarget.stack(HomeScreen()) }
                        }
                    }
                }
            }

            When("handling an append target on a BackStackTrapezeNavigator with an active overlay") {
                val backStack = TrapezeBackStack(HomeScreen())
                backStack.present(
                    screen = NewItemScreen,
                    style = com.jkjamies.trapeze.TrapezePresentationStyle.Sheet(),
                    withNavigationStack = false,
                )
                val nav = BackStackTrapezeNavigator(backStack = backStack, onRootPop = {})
                val appendRouter = TrapezeDeepLinkRouter {
                    route("detail/{id}") { match ->
                        val id = match.intParam("id") ?: return@route null
                        TrapezeDeepLinkTarget.stack(DetailScreen(id = id), append = true)
                    }
                }

                Then("active overlays are dismissed before appending") {
                    appendRouter.handle("mesa://detail/5", nav).shouldBeTrue()
                    backStack.overlays shouldBe emptyList()
                    backStack.current shouldBe DetailScreen(id = 5)
                }
            }
        }
    })
