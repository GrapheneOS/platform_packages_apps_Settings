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
package com.android.settings.gestures

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes

// LINT.IfChange
@ProvidePreferenceScreen(ButtonNavigationSettingsApiScreen.KEY)
class ButtonNavigationSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = ButtonNavigationSettingsFragment::class,
        purpose = R.string.three_button_nav_settings_screen_purpose,
        alreadyPartiallyMigrated = ButtonNavigationSettingsScreen::class,
    ) {

    enum class ButtonNavigationOrder(override val asApiValue: Int, override val purpose: Int) :
        EnumApiWithRes<Int> {
        BACK_HOME_RECENTS(0, R.string.button_order_option_back_home_recents),
        RECENTS_HOME_BACK(1, R.string.button_order_option_recents_home_back),
    }

    init {
        flag { Flags.catalystMigration26q3() }

        preference(
            key = "prf_navigation_button_order",
            type =
                CustomEnum(ButtonNavigationOrder::class, R.string.button_order_options_description),
            purpose = R.string.button_order_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val button_order =
                        Settings.Secure.getInt(
                            context.contentResolver,
                            Settings.Secure.NAVIGATIONBAR_KEY_ORDER,
                            0,
                        )
                    if (button_order == 0) {
                        ButtonNavigationOrder.BACK_HOME_RECENTS
                    } else {
                        ButtonNavigationOrder.RECENTS_HOME_BACK
                    }
                }
            }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.NAVIGATIONBAR_KEY_ORDER,
                        if (value == ButtonNavigationOrder.BACK_HOME_RECENTS) 0 else 1,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "api_button_navigation_settings_page"
    }
}
// LINT.ThenChange(ButtonNavigationSettingsFragment.java, ButtonNavigationSettingsScreen.kt)
