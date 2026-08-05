/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.android.settings.notification

import android.app.settings.SettingsEnums.ACTION_CHARGING_SOUND
import android.content.Context
import android.provider.Settings.Secure.CHARGING_SOUNDS_ENABLED
import com.android.settings.R
import com.android.settings.contract.KEY_CHARGING_SOUNDS
import com.android.settings.metrics.PreferenceActionMetricsProvider
import com.android.settings.utils.withKeyMapping
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

// LINT.IfChange
class ChargingSoundPreference :
    SwitchPreference(
        KEY,
        purpose = R.string.charging_sounds_enabled_purpose,
        R.string.charging_sounds_title
    ),
    PreferenceActionMetricsProvider,
    PreferenceAvailabilityProvider {
    override val preferenceActionMetrics: Int
        get() = ACTION_CHARGING_SOUND

    override val storageKey: String
        get() = STORAGE_KEY

    override val bindingKey: String
        get() = STORAGE_KEY

    override fun tags(context: Context) = arrayOf(KEY_CHARGING_SOUNDS)

    override fun storage(context: Context) = context.dataStore

    override val availabilityDescription = "The device must support configuring charging sounds in Settings."

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context) =
        context.resources.getBoolean(R.bool.config_show_charging_sounds)

    override fun getReadPermissions(context: Context) = SettingsSecureStore.getReadPermissions()

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermissions(context: Context) = SettingsSecureStore.getWritePermissions()

    override fun getWritePermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "prf_charging_sounds_enabled"
        const val STORAGE_KEY = CHARGING_SOUNDS_ENABLED

        private val Context.dataStore: KeyValueStore
            get() =
                SettingsSecureStore.get(this)
                    .apply { setDefaultValue(STORAGE_KEY, true) }
                    .withKeyMapping(KEY, STORAGE_KEY)
    }
}
// LINT.ThenChange(ChargingSoundPreferenceController.java)
