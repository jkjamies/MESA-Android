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

import androidx.compose.ui.test.junit4.createComposeRule
import com.jkjamies.trapeze.TrapezeNavigationResult
import com.jkjamies.trapeze.TrapezeNavigator
import com.jkjamies.trapeze.TrapezeScreen
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.parcelize.Parcelize
import org.junit.Rule
import org.junit.Test

@Parcelize
private data object DeepLinkRoot : TrapezeScreen

@Parcelize
private data class DeepLinkDetail(val value: Int) : TrapezeScreen

@Parcelize
private data object DeepLinkAltRoot : TrapezeScreen

@Parcelize
private data class DeepLinkResult(val text: String) : TrapezeNavigationResult

class DeepLinkNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun handleDeepLinkBuildsSyntheticBackStackAndPreservesRootIdentity() {
        lateinit var backStack: TrapezeBackStack
        lateinit var navigator: TrapezeNavigator
        val router = TrapezeDeepLinkRouter {
            allowSchemes("mesa")
            route("detail/{value}") { match ->
                val value = match.intParam("value") ?: return@route null
                TrapezeDeepLinkTarget.stack(DeepLinkRoot, DeepLinkDetail(value))
            }
        }

        composeTestRule.setContent {
            backStack = rememberSaveableBackStack(root = DeepLinkRoot)
            navigator = rememberTrapezeNavigator(backStack)
        }

        val initialRootId = backStack.entries.first().id

        composeTestRule.runOnIdle {
            router.handle("mesa://detail/42", navigator).shouldBeTrue()
        }
        composeTestRule.waitForIdle()

        backStack.size shouldBe 2
        backStack.root shouldBe DeepLinkRoot
        backStack.current shouldBe DeepLinkDetail(42)
        backStack.entries.first().id shouldBe initialRootId

        composeTestRule.runOnIdle {
            navigator.pop()
        }
        composeTestRule.waitForIdle()

        backStack.size shouldBe 1
        backStack.current shouldBe DeepLinkRoot
    }

    @Test
    fun resetRootWithNewRootReplacesStackAndPrunesStaleResults() {
        lateinit var backStack: TrapezeBackStack
        lateinit var navigator: TrapezeNavigator

        composeTestRule.setContent {
            backStack = rememberSaveableBackStack(root = DeepLinkRoot)
            navigator = rememberTrapezeNavigator(backStack)
        }

        val oldRootId = backStack.entries.first().id

        composeTestRule.runOnIdle {
            navigator.navigate(DeepLinkDetail(1))
            navigator.popWithResult("key", DeepLinkResult("stale"))
            navigator.resetRoot(listOf(DeepLinkAltRoot))
        }
        composeTestRule.waitForIdle()

        backStack.size shouldBe 1
        backStack.root shouldBe DeepLinkAltRoot
        backStack.consumeResult(oldRootId, "key").shouldBeNull()
    }
}
