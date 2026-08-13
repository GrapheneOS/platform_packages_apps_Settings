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

package com.android.settings.security

import com.android.internal.widget.LockPatternUtils
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(ScreenPinningScreenApi.KEY)
class ScreenPinningScreenApi :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SAFETY_CENTER,
        fragment = ScreenPinningSettings::class,
        purpose = R.string.screen_pinning_settings_screen_purpose,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }

        precondition(R.string.screen_pinning_screen_preconditions) {
            val resources = context.resources
            if (resources.getBoolean(R.bool.config_show_screen_pinning_settings)) {
                Allowed
            } else {
                DisabledByDeviceConfiguration(R.string.screen_pinning_unsupported)
            }
        }

        // Preference: Use app pinning (Toggle)
        preference(
            key = KEY_USE_APP_PINNING,
            purpose = R.string.screen_pinning_use_app_pinning_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DEEP_LINK_ONLY)

            get { execute { ScreenPinningSettings.isLockToAppEnabled(context) } }
        }

        // Preference: Ask for unlock pattern before unpinning (Toggle)
        preference(
            key = KEY_USE_SCREEN_LOCK,
            purpose = R.string.screen_pinning_use_screen_lock_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.DO_NOT_EXPOSE)

            precondition(R.string.screen_pinning_use_screen_lock_preconditions) {
                if (!ScreenPinningSettings.isLockToAppEnabled(context)) {
                    InvalidPreference(
                        otherPreferenceScreenKey = KEY,
                        otherPreferenceKey = KEY_USE_APP_PINNING,
                        reason = R.string.screen_pinning_required_for_lock_exit,
                    )
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    val lockPatternUtils = LockPatternUtils(context)
                    ScreenPinningSettings.isScreenLockUsed(context, lockPatternUtils)
                }
            }
        }
    }

    companion object {
        const val KEY = "screen_pinning_settings"
        const val KEY_USE_APP_PINNING = "prf_use_app_pinning_enabled"
        const val KEY_USE_SCREEN_LOCK = "prf_use_screen_lock_enabled"
    }
}
// LINT.ThenChange(ScreenPinningSettings.java)
