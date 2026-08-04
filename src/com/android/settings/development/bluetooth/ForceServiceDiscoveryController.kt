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

package com.android.settings.development.bluetooth

import android.content.Context
import android.os.SystemProperties
import androidx.annotation.VisibleForTesting
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import com.android.settings.core.PreferenceControllerMixin
import com.android.settingslib.development.DeveloperOptionsPreferenceController

/** Controller for the "Force service discovery" developer option. */
class ForceServiceDiscoveryController(context: Context) :
    DeveloperOptionsPreferenceController(context),
    Preference.OnPreferenceChangeListener,
    PreferenceControllerMixin {

    override fun getPreferenceKey(): String {
        return BLUETOOTH_FORCE_SERVICE_DISCOVERY_KEY
    }

    override fun onPreferenceChange(preference: Preference, newValue: Any): Boolean {
        val isEnabled = newValue as Boolean
        SystemProperties.set(
            BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY,
            if (isEnabled) "true" else "false",
        )
        return true
    }

    override fun updateState(preference: Preference) {
        val isEnabled =
            SystemProperties.getBoolean(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, false)
        (preference as TwoStatePreference).isChecked = isEnabled
    }

    public override fun onDeveloperOptionsSwitchDisabled() {
        super.onDeveloperOptionsSwitchDisabled()
        SystemProperties.set(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, "false")
        (mPreference as TwoStatePreference).isChecked = false
    }

    companion object {
        private const val BLUETOOTH_FORCE_SERVICE_DISCOVERY_KEY = "bt_force_service_discovery"

        @VisibleForTesting
        internal const val BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY =
            "bluetooth.ble.debug_force_service_discovery.enabled"
    }
}
