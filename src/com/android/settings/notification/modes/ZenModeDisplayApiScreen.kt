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

package com.android.settings.notification.modes

import android.service.notification.ZenDeviceEffects
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.ApiOperationContext
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

@ProvidePreferenceScreen(ZenModeDisplayApiScreen.KEY, parameterized = true)
class ZenModeDisplayApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.PRIORITY_MODES,
        fragment = ZenModeDisplayFragment::class,
        purpose = R.string.zen_mode_display_screen_purpose,
    ),
    ZenModeApiScreenBase {

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        parameters {
            parameter(
                name = PARAM_MODE_NAME,
                purpose = R.string.zen_mode_screen_parameter_purpose,
                required = true,
                type = ZenModes,
            )

            prepareScreenExtras { extras -> modeToExtras(extras) }
        }

        precondition("In order to edit its display settings, the mode must be enabled") {
            validateMode(
                setOf(
                    ZenModeApiScreenBase.Validation.IS_ENABLED,
                    ZenModeApiScreenBase.Validation.CAN_EDIT_POLICY,
                )
            )
        }

        preference(
            key = PREF_KEY_GRAYSCALE,
            purpose = R.string.zen_mode_effect_grayscale_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { requireMode().deviceEffects.shouldDisplayGrayscale() } }
            set { execute { value -> updateEffect { setShouldDisplayGrayscale(value) } } }
        }

        preference(
            key = PREF_KEY_KEEP_SCREEN_DARK,
            purpose = R.string.zen_mode_effect_keep_screen_dark_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { requireMode().deviceEffects.shouldSuppressAmbientDisplay() } }
            set { execute { value -> updateEffect { setShouldSuppressAmbientDisplay(value) } } }
        }

        preference(
            key = PREF_KEY_DIM_WALLPAPER,
            purpose = R.string.zen_mode_effect_dim_wallpaper_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { requireMode().deviceEffects.shouldDimWallpaper() } }
            set { execute { value -> updateEffect { setShouldDimWallpaper(value) } } }
        }

        preference(
            key = PREF_KEY_DARK_THEME,
            purpose = R.string.zen_mode_effect_dark_theme_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { requireMode().deviceEffects.shouldUseNightMode() } }
            set { execute { value -> updateEffect { setShouldUseNightMode(value) } } }
        }
    }

    private fun ApiOperationContext.updateEffect(
        update: ZenDeviceEffects.Builder.() -> ZenDeviceEffects.Builder
    ) {
        updateMode { deviceEffects = ZenDeviceEffects.Builder(deviceEffects).update().build() }
    }

    companion object {
        const val KEY = "zen_mode_display_settings_screen"
        const val PARAM_MODE_NAME = ZenModeApiScreenBase.PARAM_MODE_NAME

        const val PREF_KEY_GRAYSCALE = "prf_modes_effect_grayscale_enabled"
        const val PREF_KEY_KEEP_SCREEN_DARK = "prf_modes_effect_keep_screen_dark_enabled"
        const val PREF_KEY_DIM_WALLPAPER = "prf_modes_effect_dim_wallpaper_enabled"
        const val PREF_KEY_DARK_THEME = "prf_modes_effect_dark_theme_enabled"
    }
}
