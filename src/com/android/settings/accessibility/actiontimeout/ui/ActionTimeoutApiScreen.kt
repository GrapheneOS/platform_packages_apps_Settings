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

package com.android.settings.accessibility.actiontimeout.ui

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import androidx.annotation.StringRes
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityControlTimeoutPreferenceFragment
import com.android.settings.accessibility.actiontimeout.data.ActionTimeoutOptionDataStore
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes

// LINT.IfChange
@ProvidePreferenceScreen(ActionTimeoutApiScreen.KEY)
class ActionTimeoutApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.ACCESSIBILITY,
        fragment = AccessibilityControlTimeoutPreferenceFragment::class,
        purpose = R.string.a11y_action_timeout_setting_screen_purpose,
        alreadyPartiallyMigrated = ActionTimeoutSettingsScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q4() }

        preference(
            key = PREFERENCE_KEY,
            purpose = R.string.a11y_action_timeout_option_enum_purpose,
            type =
                CustomEnum(
                    ActionTimeoutOption::class,
                    R.string.a11y_action_timeout_option_enum_purpose,
                ),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val store = ActionTimeoutOptionDataStore(context)
                    val value =
                        store.getValue(
                            ActionTimeoutOptionDataStore.INTERACTIVE_UI_TIMEOUT_SETTING_KEY,
                            Int::class.javaObjectType,
                        ) ?: 0
                    ActionTimeoutOption.entries.find { it.asApiValue == value }
                        ?: ActionTimeoutOption.DEFAULT
                }
            }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    val store = ActionTimeoutOptionDataStore(context)
                    store.setValue(
                        ActionTimeoutOptionDataStore.INTERACTIVE_UI_TIMEOUT_SETTING_KEY,
                        Int::class.javaObjectType,
                        value.asApiValue,
                    )
                    store.setValue(
                        ActionTimeoutOptionDataStore.NON_INTERACTIVE_UI_TIMEOUT_SETTING_KEY,
                        Int::class.javaObjectType,
                        value.asApiValue,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "api_accessibility_control_timeout_preference_fragment"
        const val PREFERENCE_KEY = "prf_accessibility_control_timeout"
    }
}

internal enum class ActionTimeoutOption(
    override val asApiValue: Int,
    @StringRes override val purpose: Int,
) : EnumApiWithRes<Int> {
    DEFAULT(0, R.string.accessibility_timeout_default),
    SECONDS_10(10000, R.string.accessibility_timeout_10secs),
    SECONDS_30(30000, R.string.accessibility_timeout_30secs),
    MINUTE_1(60000, R.string.accessibility_timeout_1min),
    MINUTES_2(120000, R.string.accessibility_timeout_2mins),
}

// LINT.ThenChange(../data/ActionTimeoutOptionDataStore.kt)
