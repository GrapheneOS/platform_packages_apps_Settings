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
package com.android.settings.system

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.provider.Settings
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(SystemDashboardApiScreen.KEY)
class SystemDashboardApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = SystemDashboardFragment::class,
        purpose = R.string.system_settings_screen_purpose,
        alreadyPartiallyMigrated = SystemDashboardScreen::class,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        preference(
            key = USE_SEARCH_GESTURE_PRESS_HOLD,
            type = AnyBoolean,
            purpose = R.string.search_gesture_press_hold_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val onByDefault: Boolean =
                        context
                            .getResources()
                            .getBoolean(
                                com.android.internal.R.bool
                                    .config_searchAllEntrypointsEnabledDefault
                            )
                    (Settings.Secure.getInt(
                        context.getContentResolver(),
                        Settings.Secure.SEARCH_ALL_ENTRYPOINTS_ENABLED,
                        if (onByDefault) 1 else 0,
                    ) == 1)
                }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    Settings.Secure.putInt(
                        context.getContentResolver(),
                        Settings.Secure.SEARCH_ALL_ENTRYPOINTS_ENABLED,
                        if (value) 1 else 0,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "api_top_level_system"
        const val USE_SEARCH_GESTURE_PRESS_HOLD = "prf_search_gesture_press_hold_enabled"
    }
}
// LINT.ThenChange(SystemDashboardFragment.java)
