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
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.core.TogglePreferenceController
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyedObserver

class ColorFilterMainSwitchPreferenceController(context: Context, key: String) :
    TogglePreferenceController(context, key), DefaultLifecycleObserver, KeyedObserver<String> {

    private val dataStore = ColorFilterDataStore(context)
    private var preference: Preference? = null
    var isPeeking = false

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
    }

    override fun onStart(owner: LifecycleOwner) {
        dataStore.addObserver(preferenceKey, this, HandlerExecutor.main)
    }

    override fun onStop(owner: LifecycleOwner) {
        dataStore.removeObserver(preferenceKey, this)
    }

    override fun onKeyChanged(key: String, reason: Int) {
        if (key == preferenceKey) {
            updateState(preference)
        }
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_accessibility

    override fun isChecked(): Boolean =
        isPeeking || dataStore.getBoolean(preferenceKey) == true

    override fun setChecked(isChecked: Boolean): Boolean {
        dataStore.setBoolean(preferenceKey, isChecked)
        return true
    }
}
