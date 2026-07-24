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

package com.android.settings.accounts

import android.os.UserManager
import android.provider.Settings
import android.provider.Settings.Secure.MANAGED_PROFILE_CONTACT_REMOTE_SEARCH
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.multiusers.ManagementScope
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.metadata.preferencesapi.preconditions.reusable.HasWorkProfile
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(ManagedProfileApiScreen.KEY)
class ManagedProfileApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ACCOUNTS,
        fragment = ManagedProfileSettings::class,
        purpose = R.string.managed_profile_settings_screen_purpose,
        canManage = ManagementScope.OWN_USER,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }
        precondition(HasWorkProfile)
        precondition(R.string.managed_profile_settings_screen_preconditions) {
            if (Utils.isNewTabNeeded(context)) {
                Allowed
            } else {
                Custom(
                    R.string.managed_profile_settings_screen_not_supported,
                    stability = PreconditionStability.UNSTABLE,
                )
            }
        }
        preference(
            "prf_work_mode_enabled",
            purpose = R.string.work_mode_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            get {
                execute {
                    val quietModeEnabler = ManagedProfileQuietModeEnabler(context, null)
                    !quietModeEnabler.isQuietModeEnabled
                }
            }
            set {
                execute { value ->
                    val quietModeEnabler = ManagedProfileQuietModeEnabler(context, null)
                    quietModeEnabler.isQuietModeEnabled = !value
                }
            }
        }

        preference(
            "prf_contacts_search_enabled",
            purpose = R.string.contacts_search_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)
            preconditions(R.string.contacts_search_preference_availability) {
                val quietModeEnabler = ManagedProfileQuietModeEnabler(context, null)
                if (quietModeEnabler.isAvailable) Allowed
                else
                    Custom(
                        "Toggling whether work apps show up in personal apps search is unavailable.",
                        PreconditionStability.UNSTABLE,
                    )
            }
            get {
                execute {
                    val managedUser =
                        Utils.getManagedProfile(context.getSystemService(UserManager::class.java))
                    val quietModeEnabler = ManagedProfileQuietModeEnabler(context, null)
                    if (managedUser == null || quietModeEnabler.isQuietModeEnabled) {
                        return@execute false
                    }
                    return@execute 0 !=
                        Settings.Secure.getIntForUser(
                            context.getContentResolver(),
                            MANAGED_PROFILE_CONTACT_REMOTE_SEARCH,
                            0,
                            managedUser.identifier,
                        )
                }
            }
            set {
                precondition(R.string.contacts_search_set_precondition) {
                    val managedUser =
                        Utils.getManagedProfile(
                            this.context.getSystemService(UserManager::class.java)
                        )
                    val quietModeEnabler = ManagedProfileQuietModeEnabler(this.context, null)
                    if (managedUser == null)
                        EnterpriseRestriction("The device must have a work profile.")
                    else if (quietModeEnabler.isQuietModeEnabled)
                        Custom("Work apps needs to be disabled", PreconditionStability.UNSTABLE)
                    else Allowed
                }
                execute { isChecked ->
                    val managedUser =
                        Utils.getManagedProfile(context.getSystemService(UserManager::class.java))
                    val rawValue = if (isChecked) 1 else 0
                    Settings.Secure.putIntForUser(
                        context.getContentResolver(),
                        MANAGED_PROFILE_CONTACT_REMOTE_SEARCH,
                        rawValue,
                        managedUser.identifier,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "managed_profile_settings_screen"
    }
}
// LINT.ThenChange(ManagedProfileSettings.java,
//                 AccountPreferenceController.java)
