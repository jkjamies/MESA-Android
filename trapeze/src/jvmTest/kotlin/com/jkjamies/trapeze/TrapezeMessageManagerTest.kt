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

package com.jkjamies.trapeze

import app.cash.turbine.test
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class TrapezeMessageManagerTest :
    BehaviorSpec({

        coroutineTestScope = true

        Given("a new TrapezeMessageManager") {
            When("no messages have been emitted") {
                Then("message flow emits null") {
                    val manager = TrapezeMessageManager()
                    manager.message.test {
                        awaitItem() shouldBe null
                    }
                }
            }
        }

        Given("a manager with one emitted message") {
            When("a message is emitted") {
                Then("message flow emits that message") {
                    val manager = TrapezeMessageManager()
                    val msg = TrapezeMessage("error occurred")

                    manager.message.test {
                        awaitItem() shouldBe null

                        manager.emitMessage(msg)
                        awaitItem() shouldBe msg
                    }
                }
            }
        }

        Given("a manager with a message to clear") {
            When("clearMessage is called with the message ID") {
                Then("message flow returns to null") {
                    val manager = TrapezeMessageManager()
                    val msg = TrapezeMessage("error occurred")

                    manager.message.test {
                        awaitItem() shouldBe null

                        manager.emitMessage(msg)
                        awaitItem() shouldBe msg

                        manager.clearMessage(msg.id)
                        awaitItem() shouldBe null
                    }
                }
            }
        }

        Given("a manager with multiple queued messages") {
            When("the first message is cleared") {
                Then("the second message becomes current") {
                    val manager = TrapezeMessageManager()
                    val msg1 = TrapezeMessage("first")
                    val msg2 = TrapezeMessage("second")

                    manager.message.test {
                        awaitItem() shouldBe null

                        manager.emitMessage(msg1)
                        awaitItem() shouldBe msg1

                        manager.emitMessage(msg2)
                        // Still shows first (queue order)
                        expectNoEvents()

                        manager.clearMessage(msg1.id)
                        awaitItem() shouldBe msg2
                    }
                }
            }
        }

        Given("a manager with multiple messages to clearAll") {
            When("clearAll is called") {
                Then("message flow emits null") {
                    val manager = TrapezeMessageManager()
                    val msg1 = TrapezeMessage("first")
                    val msg2 = TrapezeMessage("second")

                    manager.message.test {
                        awaitItem() shouldBe null

                        manager.emitMessage(msg1)
                        awaitItem() shouldBe msg1

                        manager.emitMessage(msg2)

                        manager.clearAll()
                        awaitItem() shouldBe null
                    }
                }
            }

            When("clearAll is called on an empty queue") {
                Then("it is a no-op and message flow stays null") {
                    val manager = TrapezeMessageManager()

                    manager.message.test {
                        awaitItem() shouldBe null

                        manager.clearAll()
                        expectNoEvents()
                    }
                }
            }

            When("a new message is emitted after clearAll") {
                Then("the new message is emitted correctly") {
                    val manager = TrapezeMessageManager()
                    val msg1 = TrapezeMessage("old")
                    val msg2 = TrapezeMessage("new")

                    manager.message.test {
                        awaitItem() shouldBe null

                        manager.emitMessage(msg1)
                        awaitItem() shouldBe msg1

                        manager.clearAll()
                        awaitItem() shouldBe null

                        manager.emitMessage(msg2)
                        awaitItem() shouldBe msg2
                    }
                }
            }
        }

        Given("a TrapezeMessage carrying a cause") {
            When("it is created with a user-facing message and a throwable") {
                Then("the displayed text is the supplied message, not the exception text") {
                    val cause = RuntimeException("SQLSTATE[42000] at https://api.internal/v1/users?token=abc")
                    val msg = TrapezeMessage("Couldn't load your profile.", cause = cause)

                    msg.message shouldBe "Couldn't load your profile."
                    msg.cause shouldBe cause
                }
            }

            When("it is created without a cause") {
                Then("cause is null") {
                    TrapezeMessage("Saved.").cause.shouldBeNull()
                }
            }
        }
    })
