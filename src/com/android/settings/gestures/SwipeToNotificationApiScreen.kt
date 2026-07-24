/*
 * Copyright (C) 2025 The Android Open Source Project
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
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(SwipeToNotificationApiScreen.KEY)
class SwipeToNotificationApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = SwipeToNotificationSettings::class,
        purpose = R.string.gesture_swipe_down_fingerprint_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }
        precondition(R.string.gesture_swipe_down_fingerprint_screen_preconditions) {
            if (SwipeToNotificationPreferenceController.isAvailable(context)) {
                Allowed
            } else {
                HardwareUnsupported(
                    R.string.gesture_swipe_down_fingerprint_screen_hardware_unsupported
                )
            }
        }
        preference(
            key = PREFERENCE_KEY,
            purpose = R.string.gesture_swipe_down_fingerprint_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            flag { Flags.catalystMigration26q3() }
            get {
                execute { SwipeToNotificationPreferenceController.isSwipeToNotificationOn(context) }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    SwipeToNotificationPreferenceController.setSwipeToNotification(context, value)
                }
            }
        }
    }

    companion object {
        const val KEY = "gesture_swipe_down_fingerprint_screen"
        internal const val PREFERENCE_KEY = "prf_gesture_swipe_down_fingerprint_enabled"
    }
}
// LINT.ThenChange(SwipeToNotificationSettings.java,
//                 SwipeToNotificationPreferenceController.java)
