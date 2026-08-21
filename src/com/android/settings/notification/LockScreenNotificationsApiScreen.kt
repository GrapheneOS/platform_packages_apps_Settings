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

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.provider.Settings.Secure
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settings.notification.LockScreenNotificationsGlobalPreferenceController.OFF
import com.android.settings.notification.LockScreenNotificationsGlobalPreferenceController.ON
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

@ProvidePreferenceScreen(LockScreenNotificationsApiScreen.KEY)
class LockScreenNotificationsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        fragment = LockScreenNotificationsPreferencePageFragment::class,
        purpose = R.string.lock_screen_notifications_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        preference(
            key = KEY_LOCK_SCREEN_NOTIFICATIONS,
            purpose = R.string.lock_screen_notification_global_pref_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }

            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            get {
                execute {
                    Secure.getInt(
                        context.contentResolver,
                        Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS,
                        OFF,
                    ) == ON
                }
            }

            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    Secure.putInt(
                        context.contentResolver,
                        Secure.LOCK_SCREEN_SHOW_NOTIFICATIONS,
                        if (value) ON else OFF,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "lock_screen_notifications"
        const val KEY_LOCK_SCREEN_NOTIFICATIONS = "prf_lock_screen_notification_global_enabled"
    }
}
