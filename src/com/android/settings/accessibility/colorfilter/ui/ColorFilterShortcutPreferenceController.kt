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

package com.android.settings.accessibility.colorfilter.ui

import android.app.settings.SettingsEnums
import android.content.Context
import com.android.internal.accessibility.AccessibilityShortcutController.COLOR_FILTER_COMPONENT_NAME
import com.android.settings.R
import com.android.settings.accessibility.ToggleShortcutPreferenceController

class ColorFilterShortcutPreferenceController(context: Context, key: String) :
    ToggleShortcutPreferenceController(context, key) {

    init {
        componentName = COLOR_FILTER_COMPONENT_NAME
        featureName =
            context.getString(R.string.accessibility_display_color_filter_preference_title)
        sourceMetricsCategory = SettingsEnums.ACCESSIBILITY_COLOR_FILTER_SETTINGS
    }
}
