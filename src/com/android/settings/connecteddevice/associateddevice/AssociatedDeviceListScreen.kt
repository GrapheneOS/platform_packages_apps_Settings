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

package com.android.settings.connecteddevice.associateddevice

import android.companion.Flags
import com.android.settings.R
import com.android.settings.api.asSettings
import com.android.settings.flags.Flags as SettingsFlags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

/** Catalyst preference screen metadata for the Associated Devices list fragment. */
@ProvidePreferenceScreen(AssociatedDeviceListScreen.KEY)
open class AssociatedDeviceListScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.CONNECTED_DEVICES,
        fragment = AssociatedDeviceListFragment::class,
        purpose = R.string.associated_device_list_screen_purpose,
    ) {

    init {
        flag { Flags.trustPairing() && SettingsFlags.catalystMigration26q4() }

        precondition(R.string.associated_device_list_screen_preconditions) {
            if (
                AssociatedDevicePreferenceController(apiContext.asSettings().context, KEY)
                    .isAvailable
            ) {
                Allowed
            } else {
                Custom(
                    R.string.associated_device_list_screen_unavailable,
                    PreconditionStability.UNSTABLE,
                )
            }
        }
    }

    companion object {
        const val KEY = "associated_devices"
    }
}
