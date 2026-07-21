/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.accessibility.shortcuts

import android.content.Context
import android.icu.text.ListFormatter
import android.util.Log
import com.android.internal.accessibility.AccessibilityShortcutController.ACCESSIBILITY_HEARING_AIDS_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.AUTOCLICK_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.COLOR_FILTER_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.COLOR_INVERSION_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.DALTONIZER_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_CONTROLLER_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.MOUSE_KEYS_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.ONE_HANDED_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.REDUCE_BRIGHT_COLORS_COMPONENT_NAME
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.getAccessibilityFeatureName

/** Utility methods for accessibility shortcuts. */
object AccessibilityShortcutUtils {
    private const val TAG = "AccessibilityShortcutUtils"

    internal val FRAMEWORK_FEATURE_SHORTCUT_TITLE_MAP: Map<String, Int> =
        mapOf(
            ACCESSIBILITY_HEARING_AIDS_COMPONENT_NAME.flattenToString() to
                R.string.accessibility_hearing_device_shortcut_title,
            COLOR_INVERSION_COMPONENT_NAME.flattenToString() to
                R.string.accessibility_display_inversion_shortcut_title,
            COLOR_FILTER_COMPONENT_NAME.flattenToString() to
                R.string.accessibility_color_filter_shortcut_title,
            DALTONIZER_COMPONENT_NAME.flattenToString() to
                R.string.accessibility_daltonizer_shortcut_title,
            MAGNIFICATION_CONTROLLER_NAME to
                R.string.accessibility_screen_magnification_shortcut_title,
            ONE_HANDED_COMPONENT_NAME.flattenToString() to R.string.one_handed_mode_shortcut_title,
            REDUCE_BRIGHT_COLORS_COMPONENT_NAME.flattenToString() to
                R.string.reduce_bright_colors_shortcut_title,
            AUTOCLICK_COMPONENT_NAME.flattenToString() to
                R.string.accessibility_autoclick_shortcut_title,
            MOUSE_KEYS_COMPONENT_NAME.flattenToString() to
                R.string.accessibility_mouse_keys_shortcut_title,
        )

    /**
     * Generates a title & subtitle pair describing the features whose shortcuts are being edited.
     *
     * @param context the context.
     * @param shortcutTargets string list of component names corresponding to the relevant shortcut
     *   targets.
     * @return pair of strings to be used as page title and subtitle. If there is only one shortcut
     *   label, It is displayed in the title and the subtitle is null. Otherwise, the title is a
     *   generic prompt and the subtitle lists all shortcut labels.
     */
    @JvmStatic
    fun getTitlesForShortcutTargets(
        context: Context,
        shortcutTargets: Set<String>,
    ): Pair<String, String?> {
        val mappedShortcutTargets = getMappedShortcutTargets(shortcutTargets)
        val resources = context.resources
        return when {
            mappedShortcutTargets.isEmpty() -> {
                Log.e(TAG, "Found no labels for any shortcut targets.")
                Pair(resources.getString(R.string.accessibility_shortcut_edit_screen_title), null)
            }
            mappedShortcutTargets.size == 1 -> {
                val target = mappedShortcutTargets[0]
                val title =
                    FRAMEWORK_FEATURE_SHORTCUT_TITLE_MAP[target]?.let { context.getString(it) }
                        ?: resources.getString(
                            R.string.accessibility_shortcut_title,
                            getFeatureLabel(context, target),
                        )
                Pair(title, null)
            }
            else -> {
                val featureLabels = mappedShortcutTargets.map { getFeatureLabel(context, it) }
                Pair(
                    resources.getString(R.string.accessibility_shortcut_edit_screen_title),
                    resources.getString(
                        R.string.accessibility_shortcut_edit_screen_prompt,
                        ListFormatter.getInstance().format(featureLabels),
                    ),
                )
            }
        }
    }

    private fun getFeatureLabel(context: Context, target: String): String =
        getAccessibilityFeatureName(context, target)?.toString()
            ?: target.also { Log.e(TAG, "Shortcut target does not have a label: $target") }

    /**
     * Maps a list of shortcut target strings, converting MAGNIFICATION_COMPONENT_NAME to
     * MAGNIFICATION_CONTROLLER_NAME if present.
     *
     * @param shortcutTargets list of component names or controller names.
     * @return list of mapped target strings.
     */
    @JvmStatic
    fun getMappedShortcutTargets(shortcutTargets: Iterable<String>): List<String> {
        return shortcutTargets.map {
            if (it == MAGNIFICATION_COMPONENT_NAME.flattenToString()) {
                MAGNIFICATION_CONTROLLER_NAME
            } else {
                it
            }
        }
    }
}
