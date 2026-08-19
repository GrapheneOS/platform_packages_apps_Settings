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

package com.android.settings.location

import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.multiusers.ManagementScope.OWN_USER
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom

// LINT.IfChange
@ProvidePreferenceScreen(RecentLocationAccessScreenApi.KEY)
open class RecentLocationAccessScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.LOCATION,
        fragment = RecentLocationAccessSeeAllFragment::class,
        purpose = R.string.device_state_all_recent_location_access_purpose,
        alreadyPartiallyMigrated = RecentLocationAccessScreen::class,
        canManage = OWN_USER,
    ) {
    init {
        flag { Flags.catalystMigration26q4() }

        @Suppress("DEPRECATION")
        precondition("Location must be enabled.") {
            val locationMode =
                Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.LOCATION_MODE,
                    Settings.Secure.LOCATION_MODE_OFF,
                )
            if (LocationEnabler(context, null, null).isEnabled(locationMode)) {
                Allowed
            } else {
                Custom(
                    "Location must be enabled.",
                    stability = Stability.UNSTABLE,
                )
            }
        }
    }

    companion object {
        const val KEY = "api_device_state_all_recent_location_access"
    }
}
// LINT.ThenChange(RecentLocationAccessSeeAllFragment.java, RecentLocationAccessScreen.kt)
