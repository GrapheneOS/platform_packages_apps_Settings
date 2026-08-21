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

import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category

@ProvidePreferenceScreen(ZenModeMessagesApiScreen.KEY, parameterized = true)
class ZenModeMessagesApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.PRIORITY_MODES,
        fragment = ZenModeMessagesFragment::class,
        purpose = R.string.zen_mode_messages_screen_purpose,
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
            "In order to edit the set of messages that can interrupt, the mode must be enabled, and not be set up to allow all interruptions"
        ) {
            validateMode(
                setOf(
                    ZenModeApiScreenBase.Validation.IS_ENABLED,
                    ZenModeApiScreenBase.Validation.CAN_EDIT_POLICY,
                    ZenModeApiScreenBase.Validation.HAS_INTERRUPTION_FILTER,
                )
            )
        }
    }

    companion object {
        const val KEY = "zen_mode_messages_screen"
        const val PARAM_MODE_NAME = ZenModeApiScreenBase.PARAM_MODE_NAME
    }
}
