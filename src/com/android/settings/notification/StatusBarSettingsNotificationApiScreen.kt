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

package com.android.settings.notification

import android.app.Flags
import android.app.admin.DevicePolicyManager
import android.provider.Settings
import com.android.settings.R
import com.android.settings.Utils
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.EnterpriseRestriction
import com.android.settingslib.metadata.preferencesapi.types.AnyInt

@ProvidePreferenceScreen(StatusBarSettingsNotificationApiScreen.KEY)
class StatusBarSettingsNotificationApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        fragment = StatusBarSettings::class,
        purpose = R.string.status_bar_settings_screen_purpose,
    ) {
    init {
        // Feature flag check
        flag { Flags.statusBarSettings() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        // Notification Icons Tri-State
        preference(
            key = "prf_notification_icons_status",
            type = AnyInt,
            purpose = R.string.notification_icons_status_visibility_toggle_purpose,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.statusBarSettings() }
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            precondition(R.string.enterprise_lock_task_precondition) {
                val admin =
                    Utils.checkIfLockTaskFeatureDisabled(
                        context,
                        DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS,
                        userId,
                    )
                if (admin != null) {
                    EnterpriseRestriction(R.string.disabled_by_admin_summary_text)
                } else {
                    Allowed
                }
            }

            get {
                execute {
                    Settings.Secure.getInt(
                        context.contentResolver,
                        Settings.Secure.NOTIFICATION_ICONS_STATUS,
                        Settings.Secure.NOTIFICATION_ICONS_HIDE_SILENT,
                    )
                }
            }
            set {
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.NOTIFICATION_ICONS_STATUS,
                        value,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "status_bar_settings_notification_screen"
    }
}
