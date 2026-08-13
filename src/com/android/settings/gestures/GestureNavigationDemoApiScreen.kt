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

import android.content.Intent
import android.view.Display
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

@ProvidePreferenceScreen(GestureNavigationDemoApiScreen.KEY)
class GestureNavigationDemoApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        purpose = R.string.gesture_navigation_tutorial_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }

        precondition(R.string.gesture_navigation_demo_precondition) {
            val intent = Intent(GestureNavigationSettingsFragment.ACTION_GESTURE_SANDBOX)
            if (context.displayId != Display.DEFAULT_DISPLAY) {
                Custom(
                    R.string.gesture_navigation_demo_display_unsupported,
                    stability = PreconditionStability.UNSTABLE,
                )
            } else if (intent.resolveActivity(context.packageManager) == null) {
                DisabledByDeviceConfiguration(R.string.gesture_navigation_demo_activity_unsupported)
            } else {
                Allowed
            }
        }
        intent {
            Intent(GestureNavigationSettingsFragment.ACTION_GESTURE_SANDBOX)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("use_tutorial_menu", true)
        }
    }

    companion object {
        const val KEY = "gesture_navigation_demo"
    }
}
