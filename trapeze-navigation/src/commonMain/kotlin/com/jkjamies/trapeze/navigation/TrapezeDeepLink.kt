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

import androidx.compose.runtime.Immutable
import com.jkjamies.trapeze.TrapezeNavigator
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen

/**
 * Extracted path parameters, query parameters, and trailing catch-all segments from a matched deep link.
 */
public class TrapezeDeepLinkMatch internal constructor(
    private val pathParams: Map<String, String>,
    private val queryParams: Map<String, List<String>>,
    /** Trailing segments captured by a terminal `**` wildcard, or empty when none. */
    public val remainingPath: List<String>,
) {
    /** Returns the captured path parameter for [name], or `null` if absent. */
    public fun param(name: String): String? = pathParams[name]

    /** Returns the captured path parameter for [name] parsed as an [Int], or `null` if absent or invalid. */
    public fun intParam(name: String): Int? = pathParams[name]?.toIntOrNull()

    /** Returns the captured path parameter for [name] parsed as a [Long], or `null` if absent or invalid. */
    public fun longParam(name: String): Long? = pathParams[name]?.toLongOrNull()

    /** Returns the captured path parameter for [name] parsed as a [Boolean], or `null` if absent or invalid. */
    public fun boolParam(name: String): Boolean? = pathParams[name]?.lowercase()?.toBooleanStrictOrNull()

    /** Returns the first query parameter value for [name], or `null` if absent. */
    public fun query(name: String): String? = queryParams[name]?.firstOrNull()

    /** Returns all query parameter values for [name] in order, or an empty list if absent. */
    public fun queryValues(name: String): List<String> = queryParams[name].orEmpty()

    /** Returns the first query parameter value for [name] parsed as an [Int], or `null` if absent or invalid. */
    public fun intQuery(name: String): Int? = query(name)?.toIntOrNull()

    /** Returns the first query parameter value for [name] parsed as a [Long], or `null` if absent or invalid. */
    public fun longQuery(name: String): Long? = query(name)?.toLongOrNull()

    /** Returns the first query parameter value for [name] parsed as a [Boolean], or `null` if absent or invalid. */
    public fun boolQuery(name: String): Boolean? = query(name)?.lowercase()?.toBooleanStrictOrNull()
}

/**
 * The navigation outcome produced when a [TrapezeDeepLinkRouter] matches a URL.
 */
public sealed interface TrapezeDeepLinkTarget {
    /**
     * Navigates to a synthetic backstack of [screens] (root first).
     *
     * When [append] is `false` (default), the active backstack is replaced via
     * [TrapezeNavigator.resetRoot]. When `true`, any active overlays are dismissed and each
     * screen in [screens] is pushed on top of the existing stack.
     */
    public data class Stack(public val screens: List<TrapezeScreen>, public val append: Boolean = false) :
        TrapezeDeepLinkTarget

    /**
     * Presents [screen] as a modal overlay over the current navigation state.
     */
    public data class Overlay(
        public val screen: TrapezeScreen,
        public val style: TrapezePresentationStyle = TrapezePresentationStyle.Sheet(),
        public val withNavigationStack: Boolean = false,
    ) : TrapezeDeepLinkTarget

    /**
     * Switches to [tab] in a [TrapezeTabHost] and optionally applies [target] to that tab's
     * isolated backstack or overlay host.
     *
     * If handled by a single-stack [TrapezeNavigator] without a tab host, any nested [target]
     * is applied directly.
     */
    public data class Tab(public val tab: TrapezeTab, public val target: TrapezeDeepLinkTarget? = null) :
        TrapezeDeepLinkTarget

    public companion object {
        /** Convenience factory for creating a [Stack] target from vararg [screens]. */
        public fun stack(vararg screens: TrapezeScreen, append: Boolean = false): Stack =
            Stack(screens = screens.toList(), append = append)

        /** Convenience factory for creating an [Overlay] target. */
        public fun overlay(
            screen: TrapezeScreen,
            style: TrapezePresentationStyle = TrapezePresentationStyle.Sheet(),
            withNavigationStack: Boolean = false,
        ): Overlay = Overlay(screen = screen, style = style, withNavigationStack = withNavigationStack)

        /** Convenience factory for creating a cross-tab [Tab] target. */
        public fun tab(tab: TrapezeTab, target: TrapezeDeepLinkTarget? = null): Tab = Tab(tab = tab, target = target)
    }
}

/**
 * Declarative route definition suitable for modular feature registration (for example, DI multibindings).
 */
public interface TrapezeDeepLinkRoute {
    /**
     * Path template matched against incoming URLs (for example, `"summary/{value}"`,
     * `"items/:id"`, or a trailing catch-all wildcard).
     */
    public val pattern: String

    /**
     * Converts a matched URL into a [TrapezeDeepLinkTarget], or returns `null` to reject the
     * match (for example, when a parameter fails validation) and fall through to the next route.
     */
    public fun resolve(match: TrapezeDeepLinkMatch): TrapezeDeepLinkTarget?
}

/**
 * Immutable, pre-compiled deep link router that matches URLs by path segments in deterministic
 * specificity order (`literal > {param} > * > **`).
 *
 * Build once at app startup via [TrapezeDeepLinkRouter] or [Builder]:
 * ```kotlin
 * val router = TrapezeDeepLinkRouter {
 *     allowSchemes("mesa", "https")
 *     allowHosts("mesa.app")
 *     route("counter") { TrapezeDeepLinkTarget.stack(CounterScreen(0)) }
 *     route("summary/{value}") { match ->
 *         val value = match.intParam("value") ?: return@route null
 *         TrapezeDeepLinkTarget.stack(CounterScreen(0), SummaryScreen(value))
 *     }
 * }
 * ```
 *
 * For non-`http`/`https` custom schemes (such as `mesa://summary/42`), the URL authority
 * (`summary`) is automatically treated as the first path segment unless it appears in
 * [Builder.allowHosts], so a single route template handles both custom schemes and web App Links.
 *
 * Always pair `http`/`https` in [Builder.allowSchemes] with explicit domains in
 * [Builder.allowHosts] so arbitrary web origins cannot match routes.
 */
@Immutable
public class TrapezeDeepLinkRouter private constructor(
    private val allowedSchemes: Set<String>,
    private val allowedHosts: Set<String>,
    private val routes: List<CompiledRoute>,
) {
    /**
     * Resolves [rawUrl] against registered routes and returns the first matching
     * [TrapezeDeepLinkTarget], or `null` if the URL is malformed, disallowed, or unmatched.
     */
    public fun resolve(rawUrl: String): TrapezeDeepLinkTarget? {
        val parsed = parseDeepLinkUri(rawUrl) ?: return null
        if (!isAllowed(parsed)) return null

        val effectiveSegments = effectivePathSegments(parsed)
        for (route in routes) {
            val pathMatch = matchPathSegments(route.segments, effectiveSegments) ?: continue
            val match = TrapezeDeepLinkMatch(
                pathParams = pathMatch.params,
                queryParams = parsed.queryParameters,
                remainingPath = pathMatch.remainingPath,
            )
            val target = route.resolver(match)
            if (target != null) return target
        }
        return null
    }

    /**
     * Resolves [rawUrl] and applies the resulting target to [navigator].
     *
     * @return `true` when [rawUrl] matched a route and updated [navigator], `false` otherwise.
     */
    public fun handle(rawUrl: String, navigator: TrapezeNavigator): Boolean {
        val target = resolve(rawUrl) ?: return false
        return applyTarget(target, navigator)
    }

    private fun isAllowed(uri: ParsedDeepLinkUri): Boolean {
        if (allowedSchemes.isNotEmpty() && uri.scheme !in allowedSchemes) return false
        val isWebScheme = uri.scheme == "http" || uri.scheme == "https"
        if (isWebScheme && allowedHosts.isNotEmpty() && uri.host !in allowedHosts) return false
        return true
    }

    private fun effectivePathSegments(uri: ParsedDeepLinkUri): List<String> {
        val isWebScheme = uri.scheme == "http" || uri.scheme == "https"
        return if (!isWebScheme && uri.rawHost.isNotEmpty() && uri.host !in allowedHosts) {
            listOf(uri.rawHost) + uri.pathSegments
        } else {
            uri.pathSegments
        }
    }

    private fun applyTarget(target: TrapezeDeepLinkTarget, navigator: TrapezeNavigator): Boolean = when (target) {
        is TrapezeDeepLinkTarget.Stack -> {
            if (target.screens.isEmpty()) {
                false
            } else if (target.append) {
                if (navigator is DeepLinkHostNavigator) {
                    navigator.appendDeepLinkScreens(target.screens)
                } else {
                    target.screens.forEach { navigator.navigate(it) }
                }
                true
            } else {
                navigator.resetRoot(target.screens)
                true
            }
        }

        is TrapezeDeepLinkTarget.Overlay -> {
            navigator.present(
                screen = target.screen,
                style = target.style,
                withNavigationStack = target.withNavigationStack,
            )
            true
        }

        is TrapezeDeepLinkTarget.Tab -> {
            val nested = target.target ?: return false
            applyTarget(nested, navigator)
        }
    }

    private data class CompiledRoute(
        val segments: List<PathSegment>,
        val registrationIndex: Int,
        val resolver: (TrapezeDeepLinkMatch) -> TrapezeDeepLinkTarget?,
    )

    /**
     * Builder for constructing a [TrapezeDeepLinkRouter].
     */
    public class Builder {
        private val allowedSchemes = mutableSetOf<String>()
        private val allowedHosts = mutableSetOf<String>()
        private val routes = mutableListOf<CompiledRoute>()

        /**
         * Restricts matching to URLs with one of the given [schemes] (case-insensitive).
         *
         * Blank entries are ignored. When allowing `http` or `https`, always configure
         * [allowHosts] as well.
         */
        public fun allowSchemes(vararg schemes: String): Builder = apply {
            schemes.forEach { scheme ->
                val normalized = scheme.trim().lowercase()
                if (normalized.isNotEmpty()) allowedSchemes.add(normalized)
            }
        }

        /**
         * Restricts web (`http`/`https`) matching to URLs with one of the given [hosts]
         * (case-insensitive). Blank entries are ignored.
         */
        public fun allowHosts(vararg hosts: String): Builder = apply {
            hosts.forEach { host ->
                val normalized = host.trim().lowercase()
                if (normalized.isNotEmpty()) allowedHosts.add(normalized)
            }
        }

        /**
         * Registers a route for [pattern] backed by [resolver].
         *
         * A trailing catch-all wildcard, if present, must be the final segment and parameter
         * names must be non-empty and unique within [pattern].
         */
        public fun route(pattern: String, resolver: (TrapezeDeepLinkMatch) -> TrapezeDeepLinkTarget?): Builder = apply {
            routes.add(
                CompiledRoute(
                    segments = compilePathPattern(pattern),
                    registrationIndex = routes.size,
                    resolver = resolver,
                ),
            )
        }

        /** Registers a modular [TrapezeDeepLinkRoute]. */
        public fun route(route: TrapezeDeepLinkRoute): Builder = route(route.pattern, route::resolve)

        /** Registers all [routes] in iteration order. */
        public fun routes(routes: Iterable<TrapezeDeepLinkRoute>): Builder = apply {
            routes.forEach { route(it) }
        }

        /** Builds an immutable, specificity-sorted [TrapezeDeepLinkRouter]. */
        public fun build(): TrapezeDeepLinkRouter {
            val sorted = routes.sortedWith(
                Comparator { first, second ->
                    val specificity = compareRouteSpecificity(first.segments, second.segments)
                    if (specificity != 0) specificity else first.registrationIndex - second.registrationIndex
                },
            )
            return TrapezeDeepLinkRouter(
                allowedSchemes = allowedSchemes.toSet(),
                allowedHosts = allowedHosts.toSet(),
                routes = sorted,
            )
        }
    }
}

/**
 * Creates a [TrapezeDeepLinkRouter] using the builder DSL.
 */
public fun TrapezeDeepLinkRouter(configure: TrapezeDeepLinkRouter.Builder.() -> Unit): TrapezeDeepLinkRouter =
    TrapezeDeepLinkRouter.Builder().apply(configure).build()
