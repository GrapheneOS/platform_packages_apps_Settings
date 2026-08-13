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

package com.android.settings.notification

import android.app.Flags
import android.app.StatusBarManager
import android.app.admin.DevicePolicyManager
import android.provider.Settings
import com.android.settings.R
import com.android.settings.Utils
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

/** Screen API for the second entry point of Status Bar Settings from System settings. */
@ProvidePreferenceScreen(StatusBarSettingsSystemApiScreen.KEY)
class StatusBarSettingsSystemApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = StatusBarSettings::class,
        purpose = R.string.status_bar_settings_screen_purpose,
    ) {
    init {
        // Feature flag check
        flag { Flags.statusBarSettings() || Flags.statusBarAgentIcon() }

        // Agent Icon
        preference(
            key = "prf_status_bar_agent_icon_enabled",
            type = AnyBoolean,
            purpose = R.string.status_bar_agent_task_toggle_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.statusBarAgentIcon() }
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)

            precondition(R.string.status_bar_agent_icon_precondition) {
                val statusBarManager = context.getSystemService(StatusBarManager::class.java)
                if (statusBarManager != null && statusBarManager.isAgentTaskFeatureSupported()) {
                    Allowed
                } else {
                    DisabledByDeviceConfiguration(R.string.status_bar_agent_icon_unsupported)
                }
            }

            get {
                execute {
                    val defaultValue =
                        if (
                            context.resources.getBoolean(
                                com.android.internal.R.bool.config_isAgentTaskSettingEnabledDefault
                            )
                        )
                            1
                        else 0
                    Settings.Secure.getInt(
                        context.contentResolver,
                        Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
                        defaultValue,
                    ) == 1
                }
            }
            set {
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        // Mute (Silent) Icon Toggle
        preference(
            key = "prf_mute_icon_enabled",
            type = AnyBoolean,
            purpose = R.string.mute_icon_visibility_toggle_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.statusBarSettings() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            precondition(R.string.enterprise_lock_task_system_info_precondition) {
                val admin =
                    Utils.checkIfLockTaskFeatureDisabled(
                        context,
                        DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO,
                        userId,
                    )
                if (admin != null) {
                    EnterpriseRestriction(R.string.disabled_by_admin_summary_text)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    Settings.Secure.getInt(
                        context.contentResolver,
                        Settings.Secure.STATUS_BAR_SHOW_MUTE_ICON,
                        1, // Default show
                    ) != 0
                }
            }
            set {
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.STATUS_BAR_SHOW_MUTE_ICON,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        // Battery Percentage Toggle
        preference(
            key = "prf_battery_percentage_enabled",
            type = AnyBoolean,
            purpose = R.string.battery_percentage_visibility_toggle_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.statusBarSettings() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            precondition(R.string.enterprise_lock_task_system_info_precondition) {
                val admin =
                    Utils.checkIfLockTaskFeatureDisabled(
                        context,
                        DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO,
                        userId,
                    )
                if (admin != null) {
                    EnterpriseRestriction(R.string.disabled_by_admin_summary_text)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    Settings.System.getInt(
                        context.contentResolver,
                        Settings.System.SHOW_BATTERY_PERCENT,
                        0,
                    ) != 0
                }
            }
            set {
                execute { value ->
                    Settings.System.putInt(
                        context.contentResolver,
                        Settings.System.SHOW_BATTERY_PERCENT,
                        if (value) 1 else 0,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "status_bar_settings_system_screen"
    }
}
