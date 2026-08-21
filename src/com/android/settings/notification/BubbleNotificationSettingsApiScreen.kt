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
import android.app.ActivityManager
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(BubbleNotificationSettingsApiScreen.KEY)
class BubbleNotificationSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.NOTIFICATIONS,
        fragment = BubbleNotificationSettings::class,
        purpose = R.string.notification_bubbles_purpose,
        alreadyPartiallyMigrated = BubbleNotificationScreen::class,
    ) {

    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_NOTIFICATIONS)
        sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
        preference(
            key = PREFERENCE_KEY,
            purpose = R.string.notification_bubbles_preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            precondition("The device must support Bubbles.") {
                if (BubbleHelper.isSupportedByDevice(context)) {
                    Allowed
                } else {
                    val am = context.getSystemService(ActivityManager::class.java)
                    if (am.isLowRamDevice) {
                        HardwareUnsupported("Low ram devices do not support Bubbles.")
                    } else {
                        HardwareUnsupported("The device does not support Bubbles.")
                    }
                }
            }
            get { execute { BubbleHelper.isEnabledUserWide(context) } }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value -> BubbleHelper.setEnabledUserWide(context, value) }
            }
        }
    }

    companion object {
        const val KEY = "api_bubble_notification_settings_screen"
        const val PREFERENCE_KEY = "prf_notification_bubbles_enabled"
    }
}
// LINT.ThenChange(BubbleNotificationSettings.java, BubbleNotificationScreen.kt,
// BubbleSummaryNotificationPreferenceController.java)
