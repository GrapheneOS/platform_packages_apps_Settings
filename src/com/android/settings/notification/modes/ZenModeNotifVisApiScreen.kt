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

import android.service.notification.ZenPolicy.VISUAL_EFFECT_AMBIENT
import android.service.notification.ZenPolicy.VISUAL_EFFECT_FULL_SCREEN_INTENT
import android.service.notification.ZenPolicy.VISUAL_EFFECT_NOTIFICATION_LIST
import android.service.notification.ZenPolicy.VISUAL_EFFECT_PEEK
import android.service.notification.ZenPolicy.VisualEffect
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

@ProvidePreferenceScreen(ZenModeNotifVisApiScreen.KEY, parameterized = true)
class ZenModeNotifVisApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.PRIORITY_MODES,
        fragment = ZenModeNotifVisFragment::class,
        purpose = R.string.zen_mode_notif_vis_screen_purpose,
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
            "In order to configure the behavior for filtered notifications the mode must be enabled, and not be set up to allow all interruptions"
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
            key = PREF_KEY_TURN_ON_SCREEN,
            purpose = R.string.zen_mode_visual_effect_do_not_turn_on_screen,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isEffectSuppressed(VISUAL_EFFECT_FULL_SCREEN_INTENT) } }
            set {
                execute { value -> setEffectSuppressed(VISUAL_EFFECT_FULL_SCREEN_INTENT, value) }
            }
        }

        preference(
            key = PREF_KEY_WAKE_FOR_NOTIFICATIONS,
            purpose = R.string.zen_mode_visual_effect_do_not_wake,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isEffectSuppressed(VISUAL_EFFECT_AMBIENT) } }
            set { execute { value -> setEffectSuppressed(VISUAL_EFFECT_AMBIENT, value) } }
        }

        preference(
            key = PREF_KEY_SHOW_IN_LIST,
            purpose = R.string.zen_mode_visual_effect_hide_in_list,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isEffectSuppressed(VISUAL_EFFECT_NOTIFICATION_LIST) } }
            set { execute { value -> setEffectSuppressed(VISUAL_EFFECT_NOTIFICATION_LIST, value) } }
        }

        preference(
            key = PREF_KEY_POP_UP_NOTIFICATIONS,
            purpose = R.string.zen_mode_visual_effect_do_not_pop_up,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get { execute { isEffectSuppressed(VISUAL_EFFECT_PEEK) } }
            set { execute { value -> setEffectSuppressed(VISUAL_EFFECT_PEEK, value) } }
        }
    }

    private fun ApiOperationContext.isEffectSuppressed(@VisualEffect effect: Int): Boolean {
        return !requireMode().policy.isVisualEffectAllowed(effect, true)
    }

    private fun ApiOperationContext.setEffectSuppressed(@VisualEffect effect: Int, value: Boolean) {
        updatePolicy { showVisualEffect(effect, !value) }
    }

    companion object {
        const val KEY = "zen_mode_notification_visibility_screen"
        const val PARAM_MODE_NAME = ZenModeApiScreenBase.PARAM_MODE_NAME

        const val PREF_KEY_TURN_ON_SCREEN = "prf_zen_mode_turn_on_screen_enabled"
        const val PREF_KEY_WAKE_FOR_NOTIFICATIONS = "prf_zen_mode_wake_for_notifications_enabled"
        const val PREF_KEY_SHOW_IN_LIST = "prf_zen_mode_show_in_list_enabled"
        const val PREF_KEY_POP_UP_NOTIFICATIONS = "prf_zen_mode_pop_up_notifications_enabled"
    }
}
