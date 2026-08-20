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

import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_ALARMS
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_EVENTS
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_MEDIA
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_REMINDERS
import android.service.notification.ZenPolicy.PRIORITY_CATEGORY_SYSTEM
import android.service.notification.ZenPolicy.PriorityCategory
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

@ProvidePreferenceScreen(ZenModeOtherApiScreen.KEY, parameterized = true)
class ZenModeOtherApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.PRIORITY_MODES,
        fragment = ZenModeOtherFragment::class,
        purpose = R.string.zen_mode_other_screen_purpose,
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

        precondition(
            "In order to edit its allowed interruption categories, the mode must be enabled, and not be set up to allow all interruptions"
        ) {
            validateMode(
                setOf(
                    ZenModeApiScreenBase.Validation.IS_ENABLED,
                    ZenModeApiScreenBase.Validation.CAN_EDIT_POLICY,
                    ZenModeApiScreenBase.Validation.HAS_INTERRUPTION_FILTER,
                )
            )
        }

        preference(
            key = PREF_KEY_ALARMS,
            purpose = R.string.zen_mode_category_alarm_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isCategoryAllowed(PRIORITY_CATEGORY_ALARMS) } }
            set { execute { value -> setCategoryAllowed(PRIORITY_CATEGORY_ALARMS, value) } }
        }

        preference(
            key = PREF_KEY_MEDIA,
            purpose = R.string.zen_mode_category_media_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isCategoryAllowed(PRIORITY_CATEGORY_MEDIA) } }
            set { execute { value -> setCategoryAllowed(PRIORITY_CATEGORY_MEDIA, value) } }
        }

        preference(
            key = PREF_KEY_SYSTEM,
            purpose = R.string.zen_mode_category_system_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isCategoryAllowed(PRIORITY_CATEGORY_SYSTEM) } }
            set { execute { value -> setCategoryAllowed(PRIORITY_CATEGORY_SYSTEM, value) } }
        }

        preference(
            key = PREF_KEY_REMINDERS,
            purpose = R.string.zen_mode_category_reminders_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isCategoryAllowed(PRIORITY_CATEGORY_REMINDERS) } }
            set { execute { value -> setCategoryAllowed(PRIORITY_CATEGORY_REMINDERS, value) } }
        }

        preference(
            key = PREF_KEY_EVENTS,
            purpose = R.string.zen_mode_category_events_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isCategoryAllowed(PRIORITY_CATEGORY_EVENTS) } }
            set { execute { value -> setCategoryAllowed(PRIORITY_CATEGORY_EVENTS, value) } }
        }
    }

    private fun ApiOperationContext.isCategoryAllowed(@PriorityCategory category: Int): Boolean {
        return requireMode().policy.isCategoryAllowed(category, true)
    }

    private fun ApiOperationContext.setCategoryAllowed(
        @PriorityCategory category: Int,
        value: Boolean,
    ) {
        updatePolicy { allowCategory(category, value) }
    }

    companion object {
        const val KEY = "zen_mode_other_interruptions_screen"
        const val PARAM_MODE_NAME = ZenModeApiScreenBase.PARAM_MODE_NAME

        const val PREF_KEY_ALARMS = "prf_zen_mode_alarm_enabled"
        const val PREF_KEY_MEDIA = "prf_zen_mode_media_sounds_enabled"
        const val PREF_KEY_SYSTEM = "prf_zen_mode_system_sounds_enabled"
        const val PREF_KEY_REMINDERS = "prf_zen_mode_reminders_enabled"
        const val PREF_KEY_EVENTS = "prf_zen_mode_calendar_events_enabled"
    }
}
