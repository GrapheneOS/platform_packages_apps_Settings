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

package com.android.settings.notification.history

import android.content.Intent
import android.provider.Settings
import android.provider.Settings.Secure.NOTIFICATION_HISTORY_ENABLED
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

@ProvidePreferenceScreen(NotificationHistoryApiScreen.KEY)
class NotificationHistoryApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        purpose = R.string.notification_history_screen_purpose,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        intent { context -> Intent(context, NotificationHistoryActivity::class.java) }

        preference(
            key = PREF_KEY_HISTORY,
            purpose = R.string.notification_history_active_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            get {
                execute {
                    Settings.Secure.getInt(
                        context.getContentResolver(),
                        NOTIFICATION_HISTORY_ENABLED,
                        0,
                    ) == 1
                }
            }

            set {
                execute { value ->
                    Settings.Secure.putInt(
                        context.getContentResolver(),
                        NOTIFICATION_HISTORY_ENABLED,
                        if (value) 1 else 0,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "notification_history_screen"
        const val PREF_KEY_HISTORY = "prf_notification_history_enabled"
    }
}
