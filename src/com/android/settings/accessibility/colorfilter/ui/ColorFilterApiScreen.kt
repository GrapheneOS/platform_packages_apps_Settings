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

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.view.accessibility.Flags
import com.android.settings.R
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.api.asSettings
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.IntInRange

// LINT.IfChange
@ProvidePreferenceScreen(ColorFilterApiScreen.KEY)
class ColorFilterApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ACCESSIBILITY,
        fragment = ColorFilterFragment::class,
        purpose = R.string.color_filter_preference_purpose,
    ) {

    init {
        flag { Flags.enableColorFilter() }

        preference(
            key = KEY_COLOR_FILTER_ENABLED,
            purpose = R.string.color_filter_main_switch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            // TODO (b/540619736): Update sensitivity after Security approval during IC review.
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val context = apiContext.asSettings().context
                    ColorFilterDataStore(context).getBoolean(ColorFilterDataStore.PREF_KEY_ENABLED)
                        ?: false
                }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    val context = apiContext.asSettings().context
                    ColorFilterDataStore(context)
                        .setBoolean(ColorFilterDataStore.PREF_KEY_ENABLED, value)
                }
            }
        }

        preference(
            key = KEY_COLOR_FILTER_HUE,
            purpose = R.string.accessibility_display_color_filter_hue_level_purpose,
            type = IntInRange(min = MIN_HUE, max = MAX_HUE),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            // TODO (b/540619736): Update sensitivity after Security approval during IC review.
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val context = apiContext.asSettings().context
                    val dataStore = ColorFilterDataStore(context)
                    dataStore.getInt(ColorFilterDataStore.PREF_KEY_HUE)
                        ?: dataStore.getDefaultValue(
                            ColorFilterDataStore.PREF_KEY_HUE,
                            Int::class.javaObjectType,
                        )
                        ?: 0
                }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    val context = apiContext.asSettings().context
                    ColorFilterDataStore(context).setInt(ColorFilterDataStore.PREF_KEY_HUE, value)
                }
            }
        }

        preference(
            key = KEY_COLOR_FILTER_INTENSITY,
            purpose = R.string.accessibility_display_color_filter_intensity_level_purpose,
            type =
                IntInRange(
                    min = ColorFilterIntensitySliderPreference.INTENSITY_MIN,
                    max = ColorFilterIntensitySliderPreference.INTENSITY_MAX,
                ),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            // TODO (b/540619736): Update sensitivity after Security approval during IC review.
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val context = apiContext.asSettings().context
                    ColorFilterDataStore(context).getInt(ColorFilterDataStore.PREF_KEY_INTENSITY)
                        ?: ColorFilterIntensitySliderPreference.INTENSITY_MIN
                }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    val context = apiContext.asSettings().context
                    ColorFilterDataStore(context)
                        .setInt(ColorFilterDataStore.PREF_KEY_INTENSITY, value)
                }
            }
        }
    }

    companion object {
        internal const val KEY = "api_color_filter_settings"
        internal const val KEY_COLOR_FILTER_ENABLED = ColorFilterDataStore.PREF_KEY_ENABLED
        internal const val KEY_COLOR_FILTER_HUE = ColorFilterDataStore.PREF_KEY_HUE
        internal const val KEY_COLOR_FILTER_INTENSITY = ColorFilterDataStore.PREF_KEY_INTENSITY

        internal const val MIN_HUE = 0
        internal const val MAX_HUE = 359
    }
}
// LINT.ThenChange(ColorFilterFragment.kt)
