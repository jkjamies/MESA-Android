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

/**
 * A discriminated union that encapsulates a successful outcome with a value of type [T]
 * or a failure with a [StrataException].
 *
 * This type is used to enforce strict exception handling boundaries within the Strata architecture.
 */
public sealed interface StrataResult<out T> {
    /**
     * Represents a successful operation containing [data].
     */
    public data class Success<T>(val data: T) : StrataResult<T>

    /**
     * Represents a failed operation containing an [error] of type [StrataException].
     */
    public data class Failure(val error: StrataException) : StrataResult<Nothing>

    /**
     * Performs the given [action] on the encapsulated [StrataException] exception if this instance represents [Failure].
     * Returns the original `StrataResult` unchanged.
     */
    public fun onFailure(action: (StrataException) -> Unit): StrataResult<T> {
        if (this is Failure) action(error)
        return this
    }

    /**
     * Performs the given [action] on the encapsulated value if this instance represents [Success].
     * Returns the original `StrataResult` unchanged.
     */
    public fun onSuccess(action: (T) -> Unit): StrataResult<T> {
        if (this is Success) action(data)
        return this
    }

    /**
     * Returns the encapsulated value if this instance represents [Success] or `null` if it is [Failure].
     */
    public fun getOrNull(): T? = (this as? Success)?.data

    /**
     * Returns a new [StrataResult] with the encapsulated value transformed by [transform]
     * if this instance represents [Success], or the original [Failure] unchanged.
     */
    public fun <R> map(transform: (T) -> R): StrataResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Failure -> this
    }

    /**
     * Returns a new [StrataResult] produced by [transform] if this instance represents [Success],
     * or the original [Failure] unchanged.
     *
     * Use this to chain dependent operations that each return a [StrataResult]:
     * ```
     * val profile = fetchUser(id).flatMap { user -> fetchProfile(user.profileId) }
     * ```
     */
    public fun <R> flatMap(transform: (T) -> StrataResult<R>): StrataResult<R> = when (this) {
        is Success -> transform(data)
        is Failure -> this
    }

    /**
     * Returns the result of [onSuccess] for the encapsulated value if this instance represents
     * [Success] or the result of [onFailure] for the encapsulated error if it is [Failure].
     */
    public fun <R> fold(onSuccess: (T) -> R, onFailure: (StrataException) -> R): R = when (this) {
        is Success -> onSuccess(data)
        is Failure -> onFailure(error)
    }
}

/**
 * Returns the encapsulated value if this instance represents [StrataResult.Success]
 * or [default] if it is [StrataResult.Failure].
 */
public fun <T> StrataResult<T>.getOrDefault(default: T): T = when (this) {
    is StrataResult.Success -> data
    is StrataResult.Failure -> default
}

/**
 * Returns the encapsulated value if this instance represents [StrataResult.Success]
 * or the result of [transform] applied to the [StrataException] if it is [StrataResult.Failure].
 */
public fun <T> StrataResult<T>.getOrElse(transform: (StrataException) -> T): T = when (this) {
    is StrataResult.Success -> data
    is StrataResult.Failure -> transform(error)
}

/**
 * Returns the original [StrataResult] if it represents [StrataResult.Success],
 * or the result of [transform] applied to the [StrataException] if it is [StrataResult.Failure].
 *
 * Use this in a StateHolder to recover from one use case failure with a different use case:
 * ```
 * strataLaunch {
 *     val result = primaryUseCase(params).recover { fallbackUseCase(params) }
 * }
 * ```
 */
public suspend fun <T> StrataResult<T>.recover(
    transform: suspend (StrataException) -> StrataResult<T>,
): StrataResult<T> = when (this) {
    is StrataResult.Success -> this
    is StrataResult.Failure -> transform(error)
}
