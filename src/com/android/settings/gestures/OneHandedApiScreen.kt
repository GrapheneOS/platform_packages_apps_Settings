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

import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes

@ProvidePreferenceScreen(OneHandedApiScreen.KEY)
class OneHandedApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = OneHandedSettings::class,
        purpose = R.string.one_handed_pref_screen_purpose,
    ) {
    enum class SwipeDownState(override val asApiValue: Int, override val purpose: Int) :
        EnumApiWithRes<Int> {
        PULL_SCREEN_DOWN(0, R.string.one_handed_action_pull_down_screen_title),
        SHOW_NOTIFICATIONS(1, R.string.one_handed_action_show_notification_title),
    }

    init {
        flag { Flags.catalystMigration26q3() }

        precondition(R.string.one_handed_mode_preconditions) {
            if (OneHandedSettingsUtils.isSupportOneHandedMode()) {
                Allowed
            } else {
                HardwareUnsupported(R.string.one_handed_mode_unsupported)
            }
        }

        preference(
            key = "prf_gesture_one_handed_mode_enabled",
            type = AnyBoolean,
            purpose = R.string.one_handed_pref_screen_main_switch_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            get { execute { OneHandedSettingsUtils.isOneHandedModeEnabled(context) } }
            set {
                execute { value -> OneHandedSettingsUtils.setOneHandedModeEnabled(context, value) }
            }
        }

        preference(
            key = "prf_gesture_one_handed_shortcuts_enabled",
            type = AnyBoolean,
            purpose = R.string.one_handed_pref_screen_shortcut_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            precondition(R.string.one_handed_mode_preconditions) {
                if (OneHandedSettingsUtils.isOneHandedModeEnabled(context)) {
                    Allowed
                } else {
                    InvalidPreference(
                        otherPreferenceScreenKey = KEY,
                        otherPreferenceKey = "gesture_one_handed_mode_enabled_main_switch",
                        reason = R.string.one_handed_mode_shortcut_switch_disabled,
                        stability = Stability.STABLE_UNTIL_APK_UPDATE,
                    )
                }
            }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { OneHandedSettingsUtils.getShortcutEnabled(context) } }
            set {
                execute { value ->
                    OneHandedSettingsUtils(context).setShortcutEnabled(context, value)
                }
            }
        }

        preference(
            key = "prf_gesture_one_handed_mode_swipe_down_selector",
            type = CustomEnum(SwipeDownState::class, "Swipe down behavior"),
            purpose = R.string.one_handed_pref_screen_swipe_down_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            precondition(R.string.one_handed_mode_preconditions) {
                if (OneHandedSettingsUtils.canEnableController(context)) {
                    Allowed
                } else {
                    if (OneHandedSettingsUtils.isOneHandedModeEnabled(context)) {
                        // OHM is enabled, but we are in 3 button
                        InvalidPreference(
                            otherPreferenceScreenKey = "gesture_settings_screen",
                            otherPreferenceKey = "gesture_system_navigation_input_summary",
                            reason = R.string.one_handed_mode_swipe_down_disabled_3_button,
                            stability = Stability.STABLE_UNTIL_APK_UPDATE,
                        )
                    } else {
                        InvalidPreference(
                            otherPreferenceScreenKey = KEY,
                            otherPreferenceKey = "gesture_one_handed_mode_enabled_main_switch",
                            reason = R.string.one_handed_mode_shortcut_switch_disabled,
                            stability = Stability.STABLE_UNTIL_APK_UPDATE,
                        )
                    }
                }
            }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    if (OneHandedSettingsUtils.isSwipeDownNotificationEnabled(context)) {
                        SwipeDownState.SHOW_NOTIFICATIONS
                    } else {
                        SwipeDownState.PULL_SCREEN_DOWN
                    }
                }
            }
            set {
                execute { value ->
                    OneHandedSettingsUtils.setSwipeDownNotificationEnabled(
                        context,
                        (value == SwipeDownState.SHOW_NOTIFICATIONS),
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "one_handed_preference_screen"
    }
}
