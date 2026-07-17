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
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.Flags
import com.android.settings.R
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.PreferenceMetadata
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

class ColorFilterPreference : PreferenceMetadata, PreferenceAvailabilityProvider {

    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.color_filter_preference_purpose

    override val title: Int
        get() = R.string.accessibility_display_color_filter_preference_title

    override val icon: Int
        get() = R.drawable.ic_color_filter

    override val availabilityDescription = UI_ONLY_PREFERENCE

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context): Boolean = Flags.enableColorFilter()

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun intent(context: Context): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_COLOR_FILTER_SETTINGS).setPackage(context.packageName)

    companion object {
        internal const val KEY = "pref_color_filter_preference"
    }
}
