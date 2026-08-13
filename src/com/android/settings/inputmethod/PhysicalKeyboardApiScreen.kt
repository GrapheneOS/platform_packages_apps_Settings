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

package com.android.settings.inputmethod

import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

// LINT.IfChange
@ProvidePreferenceScreen(PhysicalKeyboardApiScreen.KEY)
class PhysicalKeyboardApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = PhysicalKeyboardFragment::class,
        purpose = R.string.physical_keyboard_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        precondition(R.string.physical_keyboard_precondition) {
            if (PhysicalKeyboardFragment.getHardKeyboards(context).isNotEmpty()) {
                Allowed
            } else {
                Custom(
                    R.string.physical_keyboard_settings_unsupported,
                    PreconditionStability.UNSTABLE,
                )
            }
        }
    }

    companion object {
        const val KEY = "physical_keyboard_settings"
    }
}
// LINT.ThenChange(PhysicalKeyboardFragment.java)
