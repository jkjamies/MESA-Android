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

import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import com.jkjamies.trapeze.TrapezeNavigationResult
import com.jkjamies.trapeze.TrapezePresentationStyle
import com.jkjamies.trapeze.TrapezeScreen

private const val KEY_SCREENS = "screens"
private const val KEY_IDS = "ids"
private const val KEY_RESULTS = "results"
private const val KEY_OVERLAYS = "overlays"
private const val KEY_OVERLAY_ID = "overlay_id"
private const val KEY_OVERLAY_PRESENTING_ID = "overlay_presenting_id"
private const val KEY_OVERLAY_WITH_NAV_STACK = "overlay_with_nav_stack"
private const val KEY_OVERLAY_STYLE_KIND = "overlay_style_kind"
private const val KEY_OVERLAY_DISMISS_SCRIM = "overlay_dismiss_scrim"
private const val KEY_OVERLAY_DISMISS_BACK = "overlay_dismiss_back"
private const val KEY_OVERLAY_BACKSTACK = "overlay_backstack"
private const val STYLE_SHEET = "sheet"
private const val STYLE_COVER = "cover"
private const val STYLE_DIALOG = "dialog"

/**
 * Saver for [TrapezeBackStack] to persist across configuration changes and process death.
 *
 * Screens, entry ids, pending results, and presented overlays (including modal sub-stacks) are
 * stored in the bundle so every visit keeps its identity and state across process death.
 */
public fun TrapezeBackStack.Companion.saver(): Saver<TrapezeBackStack, *> = Saver(
    save = { backStack -> saveBackStack(backStack) },
    restore = { bundle -> restoreBackStack(bundle) },
)

internal fun saveBackStack(backStack: TrapezeBackStack): Bundle {
    val bundle = Bundle()
    val entries = backStack.entries
    bundle.putParcelableArrayList(KEY_SCREENS, ArrayList(entries.map { it.screen }))
    bundle.putStringArrayList(KEY_IDS, ArrayList(entries.map { it.id }))

    val resultsBundle = Bundle()
    backStack.resultsSnapshot().forEach { (entryId, forEntry) ->
        val entryBundle = Bundle()
        forEntry.forEach { (key, value) -> entryBundle.putParcelable(key, value) }
        resultsBundle.putBundle(entryId, entryBundle)
    }
    bundle.putBundle(KEY_RESULTS, resultsBundle)

    val overlays = backStack.overlays
    if (overlays.isNotEmpty()) {
        val overlayBundles = ArrayList<Bundle>(overlays.size)
        overlays.forEach { overlay -> overlayBundles.add(saveOverlay(overlay)) }
        bundle.putParcelableArrayList(KEY_OVERLAYS, overlayBundles)
    }
    return bundle
}

internal fun restoreBackStack(bundle: Bundle): TrapezeBackStack? {
    val entries = restoreEntries(bundle)
    if (entries.isEmpty()) return null

    val backStack = TrapezeBackStack(entries.first().screen)
    backStack.restore(entries)

    bundle.getBundle(KEY_RESULTS)?.let { resultsBundle ->
        backStack.restoreResults(restoreResults(resultsBundle, entries))
    }

    bundle.parcelableArrayList(KEY_OVERLAYS)?.let { rawOverlays ->
        val restored = restoreOverlaysPrefix(rawOverlays, rootEntries = entries)
        if (restored.isNotEmpty()) {
            backStack.restoreOverlays(restored)
        }
    }
    return backStack
}

private fun restoreOverlaysPrefix(
    rawOverlays: List<Parcelable>,
    rootEntries: List<TrapezeBackStackEntry>,
): List<TrapezeOverlayEntry> = buildList {
    var presenterEntries = rootEntries
    for ((index, parcelable) in rawOverlays.withIndex()) {
        val overlayBundle = parcelable as? Bundle
        val overlay = overlayBundle?.let(::restoreOverlay)
        if (overlay == null || presenterEntries.none { it.id == overlay.presentingEntryId }) {
            val dropped = rawOverlays.size - index
            Log.w(
                "TrapezeBackStack",
                "Could not restore overlay at index $index (invalid bundle or missing presenting entry). " +
                    "Truncating restored overlays here; $dropped " +
                    "${if (dropped == 1) "overlay was" else "overlays were"} dropped.",
            )
            return@buildList
        }
        add(overlay)
        presenterEntries = overlay.backStack.entries
    }
}

private fun saveOverlay(overlay: TrapezeOverlayEntry): Bundle = Bundle().apply {
    putString(KEY_OVERLAY_ID, overlay.id)
    putString(KEY_OVERLAY_PRESENTING_ID, overlay.presentingEntryId)
    putBoolean(KEY_OVERLAY_WITH_NAV_STACK, overlay.withNavigationStack)
    when (val style = overlay.style) {
        is TrapezePresentationStyle.Sheet -> {
            putString(KEY_OVERLAY_STYLE_KIND, STYLE_SHEET)
            putBoolean(KEY_OVERLAY_DISMISS_SCRIM, style.dismissOnScrimClick)
        }

        TrapezePresentationStyle.FullScreenCover -> {
            putString(KEY_OVERLAY_STYLE_KIND, STYLE_COVER)
        }

        is TrapezePresentationStyle.Dialog -> {
            putString(KEY_OVERLAY_STYLE_KIND, STYLE_DIALOG)
            putBoolean(KEY_OVERLAY_DISMISS_BACK, style.dismissOnBackPress)
            putBoolean(KEY_OVERLAY_DISMISS_SCRIM, style.dismissOnClickOutside)
        }
    }
    putBundle(KEY_OVERLAY_BACKSTACK, saveBackStack(overlay.backStack))
}

private fun restoreOverlay(bundle: Bundle): TrapezeOverlayEntry? {
    val id = bundle.getString(KEY_OVERLAY_ID) ?: return null
    val presentingId = bundle.getString(KEY_OVERLAY_PRESENTING_ID) ?: return null
    val childBundle = bundle.getBundle(KEY_OVERLAY_BACKSTACK) ?: return null
    val childBackStack = restoreBackStack(childBundle) ?: return null
    val styleKind = bundle.getString(KEY_OVERLAY_STYLE_KIND)
    val style = when (styleKind) {
        STYLE_SHEET -> TrapezePresentationStyle.Sheet(
            dismissOnScrimClick = bundle.getBoolean(KEY_OVERLAY_DISMISS_SCRIM, true),
        )

        STYLE_COVER -> TrapezePresentationStyle.FullScreenCover

        STYLE_DIALOG -> TrapezePresentationStyle.Dialog(
            dismissOnBackPress = bundle.getBoolean(KEY_OVERLAY_DISMISS_BACK, true),
            dismissOnClickOutside = bundle.getBoolean(KEY_OVERLAY_DISMISS_SCRIM, true),
        )

        else -> {
            Log.w("TrapezeBackStack", "Unknown overlay style kind '$styleKind'; defaulting to Sheet.")
            TrapezePresentationStyle.Sheet(
                dismissOnScrimClick = bundle.getBoolean(KEY_OVERLAY_DISMISS_SCRIM, true),
            )
        }
    }
    return TrapezeOverlayEntry(
        id = id,
        style = style,
        withNavigationStack = bundle.getBoolean(KEY_OVERLAY_WITH_NAV_STACK, false),
        presentingEntryId = presentingId,
        backStack = childBackStack,
    )
}

private fun restoreEntries(bundle: Bundle): List<TrapezeBackStackEntry> {
    val screens = bundle.parcelableArrayList(KEY_SCREENS)
    val ids = bundle.getStringArrayList(KEY_IDS)
    if (screens == null || ids == null || screens.size != ids.size) return emptyList()

    // A screen that no longer unparcels — a renamed class, a CREATOR stripped by R8 —
    // must not be silently skipped: dropping an entry from the middle of the stack
    // rewrites the user's history into something they never navigated. Restore the
    // longest valid prefix instead, and say so.
    return buildList {
        for (index in screens.indices) {
            val screen = screens[index] as? TrapezeScreen
            if (screen == null) {
                val dropped = screens.size - index
                Log.w(
                    "TrapezeBackStack",
                    "Could not restore backstack entry at index $index. Truncating the " +
                        "restored backstack here; $dropped " +
                        "${if (dropped == 1) "entry was" else "entries were"} dropped.",
                )
                return@buildList
            }
            add(TrapezeBackStackEntry(screen, ids[index]))
        }
    }
}

private fun restoreResults(
    resultsBundle: Bundle,
    entries: List<TrapezeBackStackEntry>,
): Map<String, Map<String, TrapezeNavigationResult>> {
    val liveIds = entries.mapTo(mutableSetOf()) { it.id }
    val restored = mutableMapOf<String, Map<String, TrapezeNavigationResult>>()
    for (entryId in resultsBundle.keySet()) {
        // Results addressed to an entry that did not survive restore have nowhere to go.
        val entryBundle = if (entryId in liveIds) resultsBundle.getBundle(entryId) else null
        if (entryBundle != null) {
            val forEntry = buildMap {
                for (key in entryBundle.keySet()) {
                    val result = entryBundle.parcelable(key)
                    if (result is TrapezeNavigationResult) put(key, result)
                }
            }
            if (forEntry.isNotEmpty()) restored[entryId] = forEntry
        }
    }
    return restored
}

@Suppress("DEPRECATION")
private fun Bundle.parcelableArrayList(key: String): ArrayList<Parcelable>? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableArrayList(key, Parcelable::class.java)
    } else {
        getParcelableArrayList(key)
    }

@Suppress("DEPRECATION")
private fun Bundle.parcelable(key: String): Parcelable? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    getParcelable(key, Parcelable::class.java)
} else {
    getParcelable(key)
}

@Composable
public actual fun rememberSaveableBackStack(root: TrapezeScreen): TrapezeBackStack =
    rememberSaveable(root, saver = TrapezeBackStack.saver()) {
        TrapezeBackStack(root)
    }
