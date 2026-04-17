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

package com.android.settings.accessibility.hearingdevices.ui

import com.android.settings.R
import com.android.settings.accessibility.Flags as A11yFlag
import com.android.settings.accessibility.hearingdevices.data.ConnectedHearingDeviceAddress
import com.android.settings.bluetooth.BluetoothDeviceDetailsFragment
import com.android.settings.flags.Flags as SettingsFlag
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category

/**
 * The [PreferencesApiScreen] for hearing device control.
 *
 * This screen allows users to manage presets and ambient volume for a specific hearing device.
 */
@ProvidePreferenceScreen(HearingDeviceControlApiScreen.KEY, parameterized = true)
class HearingDeviceControlApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ACCESSIBILITY,
        fragment = BluetoothDeviceDetailsFragment::class,
        purpose = R.string.hearing_device_control_purpose,
    ) {

    init {
        flag { SettingsFlag.catalystMigration26q3() && A11yFlag.hearingDeviceControlApiScreen() }
        parameters {
            parameter(
                name = PARAM_BT_ADDRESS,
                purpose = R.string.hearing_device_bluetooth_address_purpose,
                type = ConnectedHearingDeviceAddress,
            )
            prepareScreenExtras { keyParameters, extras ->
                extras.putString(PARAM_BT_ADDRESS, keyParameters[PARAM_BT_ADDRESS])
            }
        }
    }

    companion object {
        const val KEY = "hearing_device_control"
        const val PARAM_BT_ADDRESS = "device_address"
    }
}
