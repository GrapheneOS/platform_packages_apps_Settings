/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.android.settings.display

import android.app.admin.DevicePolicyManager
import android.app.settings.SettingsEnums.OPEN_BATTERY_PERCENTAGE
import android.content.Context
import android.provider.Settings
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.contract.KEY_BATTERY_PERCENTAGE
import com.android.settings.metrics.PreferenceActionMetricsProvider
import com.android.settings.utils.withKeyMapping
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyValueStoreDelegate
import com.android.settingslib.datastore.SettingsSystemStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

// LINT.IfChange
class BatteryPercentageSwitchPreference :
    SwitchPreference(
        KEY,
        purpose = R.string.status_bar_show_battery_percent_purpose,
        R.string.battery_percentage,
        R.string.battery_percentage_description,
    ),
    PreferenceActionMetricsProvider,
    PreferenceAvailabilityProvider {

    override val storageKey: String
        get() = STORAGE_KEY

    override val preferenceActionMetrics: Int
        get() = OPEN_BATTERY_PERCENTAGE

    override fun tags(context: Context) = arrayOf(KEY_BATTERY_PERCENTAGE)

    override fun storage(context: Context): KeyValueStore =
        BatteryPercentageStorage(context, SettingsSystemStore.get(context))
            .withKeyMapping(KEY, STORAGE_KEY)

    override val availabilityDescription =
        "The device must have a battery present and the device must support making the battery percentage setting available."

    override fun getAvailabilityStability() = PreconditionStability.UNSTABLE

    override fun isAvailable(context: Context): Boolean =
        Utils.isBatteryPresent(context) &&
            context.resources.getBoolean(
                com.android.internal.R.bool.config_battery_percentage_setting_available
            )

    override fun isEnabled(context: Context): Boolean {
        if (!android.app.Flags.statusBarSettings()) {
            return super.isEnabled(context)
        }
        return Utils.checkIfLockTaskFeatureDisabled(
            context,
            DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO,
            context.userId,
        ) == null
    }

    override fun getEnabledDescription(): String? {
        if (!android.app.Flags.statusBarSettings()) {
            return super.getEnabledDescription()
        }
        return "Controlled by admin"
    }

    override fun getReadPermissions(context: Context) = SettingsSystemStore.getReadPermissions()

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermissions(context: Context) = SettingsSystemStore.getWritePermissions()

    override fun getWritePermit(
        context: Context,
        value: Boolean?,
        callingPid: Int,
        callingUid: Int,
    ) = ReadWritePermit.ALLOW

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    @Suppress("UNCHECKED_CAST")
    private class BatteryPercentageStorage(
        private val context: Context,
        private val settingsStore: KeyValueStore,
    ) : KeyValueStoreDelegate {

        override val keyValueStoreDelegate
            get() = settingsStore

        override fun <T : Any> getDefaultValue(key: String, valueType: Class<T>) =
            context.resources.getBoolean(
                com.android.internal.R.bool.config_defaultBatteryPercentageSetting
            ) as T
    }

    companion object {
        const val KEY = "prf_show_battery_percent_enabled"
        const val STORAGE_KEY = Settings.System.SHOW_BATTERY_PERCENT
    }
}
// LINT.ThenChange(BatteryPercentagePreferenceController.java)
