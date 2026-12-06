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

internal data class ParsedDeepLinkUri(
    val scheme: String,
    /** Lowercased host for case-insensitive allowlist comparison. */
    val host: String,
    /** Percent-decoded authority preserving original casing for custom-scheme path promotion. */
    val rawAuthoritySegment: String,
    val pathSegments: List<String>,
    val queryParameters: Map<String, List<String>>,
)

internal sealed interface PathSegment {
    val specificityRank: Int

    data class Literal(val value: String) : PathSegment {
        override val specificityRank: Int = 4
    }

    data class Param(val name: String) : PathSegment {
        override val specificityRank: Int = 3
    }

    data object Wildcard : PathSegment {
        override val specificityRank: Int = 2
    }

    data object Rest : PathSegment {
        override val specificityRank: Int = 0
    }
}

internal data class PathMatchResult(val params: Map<String, String>, val remainingPath: List<String>)

/**
 * Pure-Kotlin RFC-3986 URI parser for deep links.
 *
 * Keeps URL parsing platform-agnostic (no `android.net.Uri` or `java.net.URI` dependency)
 * and zero-regex for predictable performance across all KMP targets.
 */
internal fun parseDeepLinkUri(rawUrl: String): ParsedDeepLinkUri? {
    val trimmed = rawUrl.trim()
    val schemeEnd = trimmed.indexOf("://")
    if (schemeEnd <= 0) return null

    val scheme = trimmed.substring(0, schemeEnd).lowercase()
    if (!isValidScheme(scheme)) return null

    val afterScheme = trimmed.substring(schemeEnd + 3)
    val withoutFragment = afterScheme.substringBefore('#')
    val queryIndex = withoutFragment.indexOf('?')
    val authorityAndPath = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
    val rawQuery = if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else ""

    val pathStart = authorityAndPath.indexOf('/')
    val rawAuthority = if (pathStart >= 0) authorityAndPath.substring(0, pathStart) else authorityAndPath
    val rawPath = if (pathStart >= 0) authorityAndPath.substring(pathStart) else ""

    val host = extractHost(rawAuthority) ?: return null
    val rawAuthoritySegment = percentDecode(rawAuthority)
    val segments = splitPathSegments(rawPath)
    val queryParams = parseQueryParameters(rawQuery)

    return ParsedDeepLinkUri(
        scheme = scheme,
        host = host,
        rawAuthoritySegment = rawAuthoritySegment,
        pathSegments = segments,
        queryParameters = queryParams,
    )
}

internal fun compilePathPattern(pattern: String): List<PathSegment> {
    val rawSegments = pattern.trim().trim('/').split('/').filter { it.isNotEmpty() }
    val compiled = mutableListOf<PathSegment>()
    val seenParams = mutableSetOf<String>()

    rawSegments.forEachIndexed { index, raw ->
        val segment = when {
            raw == "**" -> {
                require(index == rawSegments.lastIndex) {
                    "Catch-all segment '**' is only allowed at the end of pattern '$pattern'."
                }
                PathSegment.Rest
            }

            raw == "*" -> PathSegment.Wildcard

            raw.startsWith("{") && raw.endsWith("}") -> {
                val name = raw.substring(1, raw.length - 1)
                require(name.isNotEmpty()) { "Empty parameter name '{}' in pattern '$pattern'." }
                require(seenParams.add(name)) { "Duplicate parameter name '$name' in pattern '$pattern'." }
                PathSegment.Param(name)
            }

            raw.startsWith(":") -> {
                val name = raw.substring(1)
                require(name.isNotEmpty()) { "Empty parameter name ':' in pattern '$pattern'." }
                require(seenParams.add(name)) { "Duplicate parameter name '$name' in pattern '$pattern'." }
                PathSegment.Param(name)
            }

            else -> PathSegment.Literal(raw)
        }
        compiled.add(segment)
    }
    return compiled
}

internal fun matchPathSegments(pattern: List<PathSegment>, actual: List<String>): PathMatchResult? {
    val params = mutableMapOf<String, String>()
    var actualIndex = 0

    for (segment in pattern) {
        if (segment is PathSegment.Rest) {
            val remaining = if (actualIndex < actual.size) actual.subList(actualIndex, actual.size) else emptyList()
            return PathMatchResult(params = params, remainingPath = remaining)
        }
        if (actualIndex >= actual.size) return null

        val candidate = actual[actualIndex]
        val matched = when (segment) {
            is PathSegment.Literal -> candidate == segment.value

            is PathSegment.Param -> {
                if (candidate.isEmpty()) {
                    false
                } else {
                    params[segment.name] = candidate
                    true
                }
            }

            PathSegment.Wildcard -> candidate.isNotEmpty()

            PathSegment.Rest -> true
        }
        if (!matched) return null
        actualIndex++
    }

    return if (actualIndex == actual.size) {
        PathMatchResult(params = params, remainingPath = emptyList())
    } else {
        null
    }
}

/**
 * Compares two compiled patterns by descending specificity using a provably transitive
 * lexicographical tuple over segment ranks (`Literal(4) > Param(3) > Wildcard(2) >
 * EndOfExactPattern(1) > Rest(0)`).
 */
internal fun compareRouteSpecificity(first: List<PathSegment>, second: List<PathSegment>): Int {
    val maxLength = maxOf(first.size, second.size)
    for (i in 0 until maxLength) {
        val diff = specificityRankAt(second, i) - specificityRankAt(first, i)
        if (diff != 0) return diff
    }
    return 0
}

private fun specificityRankAt(segments: List<PathSegment>, index: Int): Int = when {
    index < segments.size -> segments[index].specificityRank
    segments.lastOrNull() is PathSegment.Rest -> 0
    else -> 1
}

private fun isValidScheme(scheme: String): Boolean {
    if (scheme.isEmpty() || !scheme[0].isLetter()) return false
    return scheme.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }
}

private fun extractHost(rawAuthority: String): String? {
    if (rawAuthority.isEmpty()) return ""
    // Reject embedded credentials (`user:pass@host`), backslashes (which browsers/parsers normalize
    // inconsistently), and whitespace/control characters to prevent authority spoofing.
    for (ch in rawAuthority) {
        if (ch == '@' || ch == '\\') return null
        if (ch <= ' ' || ch == '\u007F') return null
    }
    val hostOnly = if (rawAuthority.startsWith("[")) {
        val closeIndex = rawAuthority.indexOf(']')
        if (closeIndex <= 1) return null
        val trailing = rawAuthority.substring(closeIndex + 1)
        if (trailing.isNotEmpty() && !isValidPortSuffix(trailing)) return null
        rawAuthority.substring(0, closeIndex + 1)
    } else {
        val colonIndex = rawAuthority.indexOf(':')
        if (colonIndex >= 0) {
            if (!isValidPortSuffix(rawAuthority.substring(colonIndex))) return null
            rawAuthority.substring(0, colonIndex)
        } else {
            rawAuthority
        }
    }
    return percentDecode(hostOnly).lowercase()
}

private fun isValidPortSuffix(suffix: String): Boolean =
    suffix.length >= 2 && suffix[0] == ':' && suffix.substring(1).all { it in '0'..'9' }

private fun splitPathSegments(rawPath: String): List<String> {
    val trimmed = rawPath.trim('/')
    if (trimmed.isEmpty()) return emptyList()
    return trimmed.split('/').map { percentDecode(it) }
}

private fun parseQueryParameters(rawQuery: String): Map<String, List<String>> {
    if (rawQuery.isEmpty()) return emptyMap()
    val result = mutableMapOf<String, MutableList<String>>()
    for (pair in rawQuery.split('&')) {
        if (pair.isEmpty()) continue
        val eqIndex = pair.indexOf('=')
        val key = if (eqIndex >=
            0
        ) {
            percentDecode(pair.substring(0, eqIndex), plusAsSpace = true)
        } else {
            percentDecode(pair, plusAsSpace = true)
        }
        val value = if (eqIndex >= 0) percentDecode(pair.substring(eqIndex + 1), plusAsSpace = true) else ""
        if (key.isNotEmpty()) {
            result.getOrPut(key) { mutableListOf() }.add(value)
        }
    }
    return result
}

private fun percentDecode(input: String, plusAsSpace: Boolean = false): String {
    if ('%' !in input && (!plusAsSpace || '+' !in input)) return input
    val src = input.encodeToByteArray()
    val out = ByteArray(src.size)
    var outIndex = 0
    var i = 0
    while (i < src.size) {
        val b = src[i]
        if (b == '%'.code.toByte() && i + 2 < src.size) {
            val high = hexDigit(src[i + 1])
            val low = hexDigit(src[i + 2])
            if (high >= 0 && low >= 0) {
                out[outIndex++] = ((high shl 4) or low).toByte()
                i += 3
                continue
            }
        }
        out[outIndex++] = if (plusAsSpace && b == '+'.code.toByte()) ' '.code.toByte() else b
        i++
    }
    return out.decodeToString(0, outIndex)
}

private fun hexDigit(b: Byte): Int = when (b.toInt()) {
    in '0'.code..'9'.code -> b.toInt() - '0'.code
    in 'a'.code..'f'.code -> b.toInt() - 'a'.code + 10
    in 'A'.code..'F'.code -> b.toInt() - 'A'.code + 10
    else -> -1
}
