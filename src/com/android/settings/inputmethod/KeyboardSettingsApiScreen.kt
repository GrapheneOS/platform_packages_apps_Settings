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

import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

/** API screen for the keyboard settings screen. */
@ProvidePreferenceScreen(KeyboardSettingsApiScreen.KEY)
class KeyboardSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = KeyboardSettings::class,
        purpose = R.string.keyboard_settings_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        preference(
            key = "prf_ime_switcher_button_in_navbar_enabled",
            purpose = R.string.ime_switcher_button_in_navbar_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            // System > Keyboard > Show keyboard switch
            flag { android.view.inputmethod.Flags.imeSwitcherButtonInNavbarSetting() }
            get {
                execute {
                    Settings.Secure.getInt(
                        context.contentResolver,
                        Settings.Secure.IME_SWITCHER_BUTTON_IN_NAVBAR_ENABLED,
                        1,
                    ) == 1
                }
            }
            set {
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.IME_SWITCHER_BUTTON_IN_NAVBAR_ENABLED,
                        if (value) 1 else 0,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "keyboard_settings_screen"
    }
}
