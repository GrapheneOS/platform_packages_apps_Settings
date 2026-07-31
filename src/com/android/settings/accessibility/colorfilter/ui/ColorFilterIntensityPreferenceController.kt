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

import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.core.BasePreferenceController

class ColorFilterIntensityPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key), Preference.OnPreferenceChangeListener {

    private val dataStore = ColorFilterDataStore(context)

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        screen.findPreference<Preference>(preferenceKey)?.onPreferenceChangeListener = this
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        (preference as? ColorFilterIntensitySliderPreference)?.let {
            it.value =
                dataStore.getInt(preferenceKey)
                    ?: dataStore.getDefaultValue(preferenceKey, Int::class.javaObjectType)
                    ?: ColorFilterIntensitySliderPreference.INTENSITY_MIN
        }
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        dataStore.setInt(preferenceKey, newValue as Int)
        return true
    }
}
