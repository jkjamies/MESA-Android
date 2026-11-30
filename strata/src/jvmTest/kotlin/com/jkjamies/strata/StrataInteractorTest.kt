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

package com.jkjamies.strata

import app.cash.turbine.test
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class StrataInteractorTest :
    BehaviorSpec({

        coroutineTestScope = true

        Given("an interactor that succeeds") {
            val interactor = object : StrataInteractor<String, Int>() {
                override suspend fun doWork(params: String): Int = params.length
            }

            When("invoked with params") {
                Then("it returns Success with the result") {
                    val result = interactor("hello")
                    result.shouldBeInstanceOf<StrataResult.Success<Int>>()
                    result.data shouldBe 5
                }
            }
        }

        Given("an interactor that throws a StrataException") {
            val error = object : StrataException("domain failure") {}
            val interactor = object : StrataInteractor<Unit, Nothing>() {
                override suspend fun doWork(params: Unit): Nothing = throw error
            }

            When("invoked") {
                Then("it returns Failure with the exception") {
                    val result = interactor(Unit)
                    result.shouldBeInstanceOf<StrataResult.Failure>()
                    result.error shouldBe error
                }
            }
        }

        Given("an interactor that throws an unexpected exception") {
            val interactor = object : StrataInteractor<Unit, Nothing>() {
                override suspend fun doWork(params: Unit): Nothing = throw RuntimeException("crash")
            }

            When("invoked") {
                Then("it returns Failure wrapped in StrataExecutionException") {
                    val result = interactor(Unit)
                    result.shouldBeInstanceOf<StrataResult.Failure>()
                    result.error.shouldBeInstanceOf<StrataExecutionException>()
                    result.error.message shouldBe "crash"
                }
            }
        }

        Given("an interactor that exceeds the timeout") {
            val interactor = object : StrataInteractor<Unit, Nothing>() {
                override suspend fun doWork(params: Unit): Nothing {
                    delay(1.seconds)
                    throw AssertionError("unreachable")
                }
            }

            When("invoked with a shorter timeout") {
                Then("it returns Failure with StrataTimeoutException") {
                    val result = interactor(Unit, timeout = 1.milliseconds)
                    result.shouldBeInstanceOf<StrataResult.Failure>()
                    val error = result.error.shouldBeInstanceOf<StrataTimeoutException>()
                    error.duration shouldBe 1.milliseconds
                }
            }
        }

        Given("an interactor with inProgress tracking") {
            When("invoked as user-initiated") {
                Then("inProgress emits true during execution then false after") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override suspend fun doWork(params: Unit) {
                            delay(100.milliseconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false // initial state
                        val job = launch { interactor(Unit, userInitiated = true) }
                        awaitItem() shouldBe true
                        job.join()
                        awaitItem() shouldBe false
                    }
                }
            }
        }

        Given("an interactor whose call is cancelled") {
            When("the coroutine is cancelled during execution") {
                Then("the loader is cleaned up and inProgress returns to false") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override suspend fun doWork(params: Unit) {
                            delay(10.seconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false // initial state
                        val job = launch { interactor(Unit, userInitiated = true) }
                        awaitItem() shouldBe true
                        job.cancelAndJoin()
                        awaitItem() shouldBe false
                    }
                }
            }
        }

        Given("an interactor with ambient (non-user-initiated) loading") {
            When("invoked with userInitiated = false") {
                Then("inProgress is debounced and does not emit true immediately") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override suspend fun doWork(params: Unit) {
                            delay(100.milliseconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false // initial state
                        val job = launch { interactor(Unit, userInitiated = false) }
                        // The 5-second debounce prevents immediate true emission.
                        // The work completes in 100ms, well before the 5s debounce,
                        // so inProgress should never emit true.
                        job.join()
                        expectNoEvents()
                    }
                }
            }
        }

        Given("an interactor already running ambient work") {
            When("a user-initiated call starts while the ambient call is in flight") {
                Then("inProgress turns true immediately instead of waiting out the ambient delay") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override suspend fun doWork(params: Unit) {
                            // Far longer than the 5s ambient delay, so a debounce that keyed off
                            // "any ambient work is running" would hold the indicator back.
                            delay(60.seconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false

                        val ambient = launch { interactor(Unit, userInitiated = false) }
                        // Still inside the ambient delay window — nothing shown yet.
                        delay(100.milliseconds)
                        expectNoEvents()

                        val user = launch { interactor(Unit, userInitiated = true) }
                        // Advance far less than the ambient delay. The indicator must already be
                        // on; a debounce keyed off "any ambient work" would still be waiting.
                        delay(50.milliseconds)
                        expectMostRecentItem() shouldBe true

                        ambient.cancelAndJoin()
                        user.cancelAndJoin()
                        awaitItem() shouldBe false
                    }
                }
            }
        }

        Given("an interactor running overlapping ambient work") {
            When("a second ambient call starts while the first is still pending") {
                Then("the indicator still appears one delay after loading became ambient") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override suspend fun doWork(params: Unit) {
                            delay(30.seconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false

                        val first = launch { interactor(Unit, userInitiated = false) }
                        // Start a second ambient call partway through the 5s window. A design that
                        // debounced on every change to the in-flight count would restart the timer
                        // here and push the indicator out to t=9s.
                        delay(4.seconds)
                        expectNoEvents()
                        val second = launch { interactor(Unit, userInitiated = false) }

                        // t=5s: one full delay after loading became ambient.
                        delay(1.seconds + 100.milliseconds)
                        expectMostRecentItem() shouldBe true

                        first.cancelAndJoin()
                        second.cancelAndJoin()
                        awaitItem() shouldBe false
                    }
                }
            }

            When("ambient calls arrive as a steady trickle") {
                Then("the indicator still surfaces instead of being deferred forever") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override suspend fun doWork(params: Unit) {
                            delay(3.seconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false

                        // Each call outlives the next one's start, so ambient work is continuously
                        // active while the in-flight count keeps changing.
                        val jobs = (0 until 6).map { index ->
                            if (index > 0) delay(2.seconds)
                            launch { interactor(Unit, userInitiated = false) }
                        }

                        expectMostRecentItem() shouldBe true
                        jobs.forEach { it.cancelAndJoin() }
                        awaitItem() shouldBe false
                    }
                }
            }
        }

        Given("an interactor overriding the ambient loading delay") {
            When("ambient work runs for longer than the override") {
                Then("inProgress reports it using the overridden delay") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override val ambientLoadingDelay = 50.milliseconds
                        override suspend fun doWork(params: Unit) {
                            delay(500.milliseconds)
                        }
                    }

                    interactor.inProgress.test {
                        awaitItem() shouldBe false
                        val job = launch { interactor(Unit, userInitiated = false) }
                        awaitItem() shouldBe true
                        job.join()
                        awaitItem() shouldBe false
                    }
                }
            }
        }

        Given("an interactor overriding the default timeout") {
            When("work exceeds the overridden timeout") {
                Then("it fails with StrataTimeoutException without the caller passing a timeout") {
                    val interactor = object : StrataInteractor<Unit, Unit>() {
                        override val defaultTimeout = 50.milliseconds
                        override suspend fun doWork(params: Unit) {
                            delay(10.seconds)
                        }
                    }

                    val result = interactor(Unit)

                    result.shouldBeInstanceOf<StrataResult.Failure>()
                    // Assert the duration, not just the type: under virtual time a five-minute
                    // timeout produces the same exception, so the type alone proves nothing about
                    // whether the override was honoured.
                    val error = result.error.shouldBeInstanceOf<StrataTimeoutException>()
                    error.duration shouldBe 50.milliseconds
                }
            }
        }

        Given("the Unit params extension") {
            val interactor = object : StrataInteractor<Unit, String>() {
                override suspend fun doWork(params: Unit): String = "done"
            }

            When("invoked without params") {
                Then("it delegates to invoke(Unit)") {
                    val result = interactor()
                    result.shouldBeInstanceOf<StrataResult.Success<String>>()
                    result.data shouldBe "done"
                }
            }
        }

        Given("a parameterless interactor overriding defaultTimeout") {
            val interactor = object : StrataInteractor<Unit, Unit>() {
                override val defaultTimeout = 50.milliseconds
                override suspend fun doWork(params: Unit) {
                    delay(10.seconds)
                }
            }

            When("invoked through the no-parameter extension") {
                Then("the subclass timeout applies rather than the library default") {
                    // The extension must not hard-code DefaultTimeout: doing so would silently give
                    // this interactor 5 minutes instead of the 50ms it asked for.
                    val result = interactor()

                    result.shouldBeInstanceOf<StrataResult.Failure>()
                    val error = result.error.shouldBeInstanceOf<StrataTimeoutException>()
                    error.duration shouldBe 50.milliseconds
                }
            }
        }
    })
