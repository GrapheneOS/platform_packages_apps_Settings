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

package com.android.settings.personalcontext

import android.Manifest.permission.PERSONAL_CONTEXT_WRITE_SETTINGS
import android.service.personalcontext.Flags
import com.android.settings.R
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(PersonalContextSettingsApiScreen.KEY)
class PersonalContextSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.PERSONAL_CONTEXT,
        fragment = PersonalContextSettings::class,
        purpose = R.string.personal_context_settings_purpose,
    ) {
    init {
        flag { Flags.enableTopLevelSetting() }

        precondition(R.string.personal_context_settings_preconditions) {
            if (
                context.isPersonalContextAvailable() &&
                    context.resources.getBoolean(R.bool.config_personalContextSystemSettings)
            ) {
                Allowed
            } else {
                HardwareUnsupported(R.string.personal_context_settings_unavailable)
            }
        }

        preference(
            key = MAIN_SWITCH_PREFERENCE_KEY,
            type = AnyBoolean,
            purpose = R.string.personal_context_main_switch_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get {
                execute {
                    val manager = context.getPersonalContextManager()
                    manager?.isEnabled == true
                }
            }
            set {
                permissions(PERSONAL_CONTEXT_WRITE_SETTINGS)
                execute { value ->
                    val manager = context.getPersonalContextManager()
                    manager?.isEnabled = value
                }
            }
        }
    }

    companion object {
        const val KEY = "api_personal_context_settings"
        const val MAIN_SWITCH_PREFERENCE_KEY = "prf_personal_context_enabled"
    }
}
// LINT.ThenChange(PersonalContextSettings.kt)
