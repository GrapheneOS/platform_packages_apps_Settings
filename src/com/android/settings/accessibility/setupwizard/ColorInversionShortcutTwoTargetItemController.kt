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

package com.android.settings.accessibility.setupwizard

import android.app.settings.SettingsEnums
import android.content.Context
import androidx.fragment.app.FragmentManager
import com.android.internal.accessibility.AccessibilityShortcutController.COLOR_INVERSION_COMPONENT_NAME
import com.android.settings.R
import com.android.settings.accessibility.setupwizard.items.TwoTargetItem
import com.android.settings.accessibility.shared.ui.AccessibilityShortcutPreference
import com.android.settingslib.datastore.KeyValueStore

/**
 * Controller for the Color Inversion shortcut two target item in the Accessibility Setup Wizard.
 */
class ColorInversionShortcutTwoTargetItemController(
    context: Context,
    item: TwoTargetItem,
    metadata: AccessibilityShortcutPreference,
    dataStore: KeyValueStore,
    fragmentManager: FragmentManager,
) : BaseShortcutTwoTargetItemController(context, item, metadata, dataStore, fragmentManager) {

    override val key = KEY

    companion object {
        private const val KEY = "color_inversion_shortcut_key"

        fun create(
            context: Context,
            item: TwoTargetItem,
            fragmentManager: FragmentManager,
        ): ColorInversionShortcutTwoTargetItemController {
            val metadata =
                AccessibilityShortcutPreference(
                    context = context,
                    key = KEY,
                    purpose = R.string.color_inversion_shortcut_key_purpose,
                    title = R.string.accessibility_display_inversion_shortcut_title,
                    componentName = COLOR_INVERSION_COMPONENT_NAME,
                    featureName = R.string.accessibility_display_inversion_preference_title,
                    metricsCategory = SettingsEnums.ACCESSIBILITY_COLOR_INVERSION_SETTINGS,
                )
            return ColorInversionShortcutTwoTargetItemController(
                context,
                item,
                metadata,
                metadata.storage(context),
                fragmentManager,
            )
        }
    }
}
