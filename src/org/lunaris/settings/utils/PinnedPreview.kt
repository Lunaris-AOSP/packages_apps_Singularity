/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
@file:JvmName("PinnedPreview")

package org.lunaris.settings.utils

import android.graphics.Rect
import android.view.View
import androidx.annotation.LayoutRes
import androidx.preference.Preference
import com.android.settings.SettingsPreferenceFragment

private const val MIN_WINDOW_HEIGHT_DP = 600
private const val UNCLIPPED = 1 shl 20

/**
 * Shows [layout] above the list in place of the preview preference [key], so it stays put while
 * the list scrolls. Call from onViewCreated before super, which binds the list: hiding the
 * preference any later would show both previews for a frame.
 *
 * Returns null, leaving the preference in the list, when the page has no such preference or the
 * window is too short to fit both a pinned preview and a usable list.
 */
fun SettingsPreferenceFragment.pinPreview(key: String, @LayoutRes layout: Int): View? {
    if (resources.configuration.screenHeightDp < MIN_WINDOW_HEIGHT_DP) return null
    val preference = findPreference<Preference>(key) ?: return null
    preference.isVisible = false
    listView.clipBounds = Rect(-UNCLIPPED, 0, UNCLIPPED, UNCLIPPED)
    return setPinnedHeaderView(layout)
}
