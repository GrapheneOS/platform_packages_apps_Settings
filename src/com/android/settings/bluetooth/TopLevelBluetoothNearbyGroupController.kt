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

package com.android.settings.bluetooth

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.slice.Slice
import com.android.settings.slices.SlicePreferenceController

// LINT.IfChange
/**
 * Controller to manage the visibility of the Nearby Slice category and preference on the top-level
 * Bluetooth settings page.
 */
class TopLevelBluetoothNearbyGroupController(context: Context, preferenceKey: String) :
    SlicePreferenceController(context, preferenceKey) {

    @VisibleForTesting var preferenceCategory: PreferenceCategory? = null

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preferenceCategory = screen.findPreference(KEY_NEARBY_CATEGORY)
        preferenceCategory?.isVisible = false
    }

    override fun onChanged(slice: Slice?) {
        super.onChanged(slice)
        val hasSlice = slice != null && !slice.items.isNullOrEmpty()
        preferenceCategory?.isVisible = hasSlice
    }

    companion object {
        const val KEY_NEARBY_CATEGORY = "bluetooth_top_level_bt_nearby_slice_category"
    }
}
// LINT.ThenChange(top_level_bluetooth_screen.xml)
