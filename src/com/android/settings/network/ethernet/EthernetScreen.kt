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

package com.android.settings.network.ethernet

import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.connectivity.Flags as ConnectivityFlags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported

// LINT.IfChange
@ProvidePreferenceScreen(EthernetScreen.KEY)
class EthernetScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NETWORK,
        fragment = EthernetInterfaceDetailsFragment::class,
        purpose = R.string.ethernet_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() && ConnectivityFlags.ethernetSettings() }

        preconditions("The device must have an active Ethernet interface.") {
            val ethernetTracker = EthernetTrackerImpl.getInstance(context)
            if (ethernetTracker.availableInterfaces.isEmpty()) {
                HardwareUnsupported("No Ethernet interface detected")
            } else {
                Allowed
            }
        }
    }

    companion object {
        const val KEY = "ethernet_screen"
    }
}
// LINT.ThenChange(EthernetSwitchPreferenceController.kt)