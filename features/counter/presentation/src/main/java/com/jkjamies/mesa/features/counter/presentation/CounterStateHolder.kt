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

package com.jkjamies.mesa.features.counter.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.jkjamies.mesa.core.presentation.AppInterop
import com.jkjamies.mesa.core.presentation.AppInteropEvent
import com.jkjamies.mesa.features.summary.presentation.SummaryScreen
import com.jkjamies.strata.StrataException
import com.jkjamies.trapeze.TrapezeMessage
import com.jkjamies.trapeze.TrapezeMessageManager
import com.jkjamies.trapeze.TrapezeNavigator
import com.jkjamies.trapeze.TrapezeStateHolder
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject

/**
 * StateHolder for the Counter screen.
 */
@AssistedInject
class CounterStateHolder constructor(
    @Assisted private val initialCount: Int,
    @Assisted private val interop: AppInterop,
    @Assisted private val navigator: TrapezeNavigator,
) : TrapezeStateHolder<CounterScreen, CounterState, CounterEvent>() {

    @AssistedFactory
    fun interface Factory {
        fun create(initialCount: Int, interop: AppInterop, navigator: TrapezeNavigator): CounterStateHolder
    }

    @Composable
    override fun produceState(): CounterState {
        var count by rememberSaveable { mutableIntStateOf(initialCount) }
        val trapezeMessageManager = remember { TrapezeMessageManager() }
        val trapezeMessage by trapezeMessageManager.message.collectAsState(initial = null)

        val eventSink = wrapEventSink<CounterEvent> { event ->
            when (event) {
                CounterEvent.Increment -> count++

                CounterEvent.Decrement -> count--

                CounterEvent.Divide -> count /= 2

                CounterEvent.GoToSummary -> navigator.navigate(SummaryScreen(count))

                CounterEvent.PresentSummarySheet -> navigator.present(
                    screen = SummaryScreen(count),
                    style = com.jkjamies.trapeze.TrapezePresentationStyle.Sheet(),
                )

                CounterEvent.GetHelp -> interop.send(
                    object : AppInteropEvent {
                        override fun toString(): String = "Help Requested!"
                    },
                )

                CounterEvent.ThrowError -> trapezeMessageManager.emitMessage(
                    // The user-facing text is written for the user; the exception rides
                    // along as `cause` for logging and is never rendered.
                    TrapezeMessage(
                        message = "Something went wrong. Please try again.",
                        cause = MockError("Simulated Failure"),
                    ),
                )

                is CounterEvent.ClearError -> trapezeMessageManager.clearMessage(event.id)
            }
        }

        return CounterState(
            count = count,
            trapezeMessage = trapezeMessage,
            eventSink = eventSink,
        )
    }

    private class MockError(message: String) : StrataException(message)
}
