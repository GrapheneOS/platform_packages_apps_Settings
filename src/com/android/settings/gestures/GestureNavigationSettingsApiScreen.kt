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
import android.content.Context
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.IntInRange

// LINT.IfChange
@ProvidePreferenceScreen(GestureNavigationSettingsApiScreen.KEY)
class GestureNavigationSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = GestureNavigationSettingsFragment::class,
        purpose = R.string.gesture_navigation_settings_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        preference(
            key = "prf_swipe_corner_for_assistant_enabled",
            type = AnyBoolean,
            purpose = R.string.use_assistant_gesture_corner_swipe_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { getAssistTouchGestureEnabled(context) } }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { isChecked ->
                    if (isChecked != getAssistTouchGestureEnabled(context)) {
                        Settings.Secure.putInt(
                            context.contentResolver,
                            Settings.Secure.ASSIST_TOUCH_GESTURE_ENABLED,
                            if (isChecked) 1 else 0,
                        )
                    }
                }
            }
        }

        preference(
            key = "prf_gesture_left_back_sensitivity_level",
            type = IntInRange(min = 0, max = 2),
            purpose = R.string.use_gesture_left_back_sensitivity_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    getBackGestureSensitivity(
                        context,
                        Settings.Secure.BACK_GESTURE_INSET_SCALE_LEFT,
                    )
                }
            }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    Settings.Secure.putFloat(
                        context.contentResolver,
                        Settings.Secure.BACK_GESTURE_INSET_SCALE_LEFT,
                        value.toFloat(),
                    )
                }
            }
        }

        preference(
            key = "prf_gesture_right_back_sensitivity_level",
            type = IntInRange(min = 0, max = 2),
            purpose = R.string.use_gesture_right_back_sensitivity_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    getBackGestureSensitivity(
                        context,
                        Settings.Secure.BACK_GESTURE_INSET_SCALE_RIGHT,
                    )
                }
            }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    Settings.Secure.putFloat(
                        context.contentResolver,
                        Settings.Secure.BACK_GESTURE_INSET_SCALE_RIGHT,
                        value.toFloat(),
                    )
                }
            }
        }
    }

    @VisibleForTesting
    internal fun getAssistTouchGestureEnabled(context: Context): Boolean {
        val onByDefault =
            context.resources.getBoolean(
                com.android.internal.R.bool.config_assistTouchGestureEnabledDefault
            )
        return Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ASSIST_TOUCH_GESTURE_ENABLED,
            if (onByDefault) 1 else 0,
        ) == 1
    }

    @VisibleForTesting
    internal fun getBackGestureSensitivity(context: Context, settingName: String): Int {
        val res = context.resources
        val backGestureInsetScales =
            GestureNavigationSettingsFragment.getFloatArray(
                res.obtainTypedArray(com.android.internal.R.array.config_backGestureInsetScales)
            )

        val initScale = Settings.Secure.getFloat(context.contentResolver, settingName, 1.0f)

        return GestureNavigationSettingsFragment.getInsetScale(backGestureInsetScales, initScale)
    }

    companion object {
        const val KEY = "gesture_navigation_settings_page"
    }
}
// LINT.ThenChange(GestureNavigationSettingsFragment.java)
