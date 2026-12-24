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
import android.provider.Settings.Secure
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(DoubleTapScreenToSleepApiScreen.KEY)
class DoubleTapScreenToSleepApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = DoubleTapScreenToSleepSettings::class,
        purpose = R.string.gesture_double_tap_screen_to_sleep_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q4() && com.android.systemui.Flags.doubleTapToSleep() }

        precondition(R.string.double_tap_screen_to_sleep_preconditions) {
            if (
                context.resources.getBoolean(
                    com.android.internal.R.bool.config_supportDoubleTapSleep
                )
            ) {
                Allowed
            } else {
                HardwareUnsupported(R.string.double_tap_screen_to_sleep_hardware_unsupported)
            }
        }

        preference(
            key = MAIN_SWITCH_KEY,
            purpose = R.string.gesture_double_tap_screen_to_sleep_switch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val resolver = context.contentResolver
                    DoubleTapScreenToSleepPreferenceController.isCombinedEnabled(
                        resolver,
                        Secure.getInt(resolver, Secure.DOUBLE_TAP_TO_SLEEP, OFF) == ON,
                    )
                }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    DoubleTapScreenToSleepPreferenceController.setCombined(context, value)
                }
            }
        }
    }

    companion object {
        const val KEY = "scr_gesture_double_tap_screen_to_sleep"
        internal const val MAIN_SWITCH_KEY = "prf_gesture_double_tap_screen_to_sleep_enabled"
        internal const val ON = 1
        internal const val OFF = 0
    }
}
// LINT.ThenChange(DoubleTapScreenToSleepSettings.java,
// DoubleTapScreenToSleepPreferenceController.java)
