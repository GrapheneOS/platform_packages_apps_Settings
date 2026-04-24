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
import com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_COMPONENT_NAME
import com.android.internal.accessibility.AccessibilityShortcutController.MAGNIFICATION_CONTROLLER_NAME
import com.android.settings.R
import com.android.settings.accessibility.shared.utils.getAccessibilityFeatureName

/** Utility methods for accessibility shortcuts. */
object AccessibilityShortcutUtils {
    private const val TAG = "AccessibilityShortcutUtils"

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

        val featureLabels =
            mappedShortcutTargets.map { target ->
                getAccessibilityFeatureName(context, target)?.toString()
                    ?: run {
                        Log.e(TAG, "Shortcut target does not have a label: $target")
                        target
                    }
            }

        val resources = context.resources
        return when {
            featureLabels.isEmpty() -> {
                Log.e(TAG, "Found no labels for any shortcut targets.")
                Pair(resources.getString(R.string.accessibility_shortcut_edit_screen_title), null)
            }
            featureLabels.size == 1 -> {
                Pair(
                    resources.getString(R.string.accessibility_shortcut_title, featureLabels[0]),
                    null,
                )
            }
            else -> {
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
