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

import android.service.notification.ZenPolicy
import android.service.notification.ZenPolicy.STATE_ALLOW
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithString

@ProvidePreferenceScreen(ZenModeCallsApiScreen.KEY, parameterized = true)
class ZenModeCallsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.PRIORITY_MODES,
        fragment = ZenModeCallsFragment::class,
        purpose = R.string.zen_mode_calls_screen_purpose,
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
            "In order to edit the set of calls that can interrupt, the mode must be enabled, and not be set up to allow all interruptions"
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
            key = PREF_KEY_ALLOWED_CALLS,
            purpose = R.string.zen_mode_allowed_calls_purpose,
            type = CustomEnum(CallerType::class, "Options for calls that can interrupt"),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    CallerType.fromApiValue(requireMode().policy.priorityCallSenders)
                        ?: CallerType.STARRED_CONTACTS
                }
            }
            set { execute { value -> updatePolicy { allowCalls(value.asApiValue) } } }
        }

        preference(
            key = PREF_KEY_REPEAT_CALLERS,
            purpose = R.string.zen_mode_repeat_callers_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    with(requireMode().policy) {
                        priorityCategoryRepeatCallers == STATE_ALLOW ||
                            (priorityCategoryCalls == STATE_ALLOW &&
                                priorityCallSenders == ZenPolicy.PEOPLE_TYPE_ANYONE)
                    }
                }
            }
            set {
                preconditions("Cannot change 'repeat callers' if all calls are allowed") {
                    val policy = requireMode().policy
                    if (
                        policy.priorityCategoryCalls == STATE_ALLOW &&
                            policy.priorityCallSenders == ZenPolicy.PEOPLE_TYPE_ANYONE
                    ) {
                        InvalidPreference(
                            otherPreferenceScreenKey = KEY,
                            otherPreferenceKey = PREF_KEY_ALLOWED_CALLS,
                            otherPreferenceParams = parameters,
                            "Calls from anyone are allowed to interrupt, so it makes no sense to toggle whether repeat callers can get through",
                        )
                    } else {
                        Allowed
                    }
                }

                execute { value -> updatePolicy { allowRepeatCallers(value) } }
            }
        }
    }

    companion object {
        const val KEY = "zen_mode_calls_screen"
        const val PARAM_MODE_NAME = ZenModeApiScreenBase.PARAM_MODE_NAME

        const val PREF_KEY_ALLOWED_CALLS = "prf_zen_mode_allowed_calls_selector"
        const val PREF_KEY_REPEAT_CALLERS = "prf_zen_mode_repeat_callers_enabled"
    }
}

internal enum class CallerType(override val asApiValue: Int, override val purpose: String) :
    EnumApiWithString<Int> {
    STARRED_CONTACTS(ZenPolicy.PEOPLE_TYPE_STARRED, "Calls from starred contacts can interrupt"),
    CONTACTS(ZenPolicy.PEOPLE_TYPE_CONTACTS, "Calls from contacts can interrupt"),
    ANYONE(ZenPolicy.PEOPLE_TYPE_ANYONE, "All calls can interrupt"),
    NONE(ZenPolicy.PEOPLE_TYPE_NONE, "No calls can interrupt");

    companion object {
        fun fromApiValue(value: Int): CallerType? {
            return entries.find { it.asApiValue == value }
        }
    }
}
