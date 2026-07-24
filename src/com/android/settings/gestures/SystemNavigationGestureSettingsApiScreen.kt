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

import android.content.om.IOverlayManager
import android.os.ServiceManager
import android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_2BUTTON
import android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_3BUTTON
import android.view.WindowManagerPolicyConstants.NAV_BAR_MODE_GESTURAL
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.types.CustomEnum
import com.android.settingslib.metadata.preferencesapi.types.EnumApiWithRes

enum class NavigationModeOption(override val asApiValue: Int, override val purpose: Int) :
    EnumApiWithRes<Int> {
    THREE_BUTTON(NAV_BAR_MODE_3BUTTON, R.string.navigation_mode_option_3button),
    TWO_BUTTON(NAV_BAR_MODE_2BUTTON, R.string.navigation_mode_option_2button),
    GESTURAL(NAV_BAR_MODE_GESTURAL, R.string.navigation_mode_option_gestural),
}

// LINT.IfChange
@ProvidePreferenceScreen(SystemNavigationGestureSettingsApiScreen.KEY)
class SystemNavigationGestureSettingsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SYSTEM,
        fragment = SystemNavigationGestureSettings::class,
        purpose = R.string.gesture_navigation_mode_screen_purpose,
    ) {
    val mOverlayManager =
        IOverlayManager.Stub.asInterface(
            ServiceManager.getService(android.content.Context.OVERLAY_SERVICE)
        )

    init {
        flag { Flags.catalystMigration26q3() }
        preference(
            key = "prf_system_navigation_mode_selector",
            purpose = R.string.use_navigation_mode_purpose,
            type = CustomEnum(NavigationModeOption::class, R.string.use_navigation_mode_purpose),
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    if (SystemNavigationPreferenceController.isGestureNavigationEnabled(context)) {
                        NavigationModeOption.GESTURAL
                    } else if (
                        SystemNavigationPreferenceController.is2ButtonNavigationEnabled(context)
                    ) {
                        NavigationModeOption.TWO_BUTTON
                    } else {
                        NavigationModeOption.THREE_BUTTON
                    }
                }
            }

            set {
                execute { value ->
                    SystemNavigationGestureSettings.setCurrentSystemNavigationMode(
                        mOverlayManager,
                        getGestureCode(value.asApiValue),
                    )
                }
            }
        }
    }

    private fun getGestureCode(value: Int): String {
        if (value == NAV_BAR_MODE_GESTURAL) {
            return KEY_SYSTEM_NAV_GESTURAL
        } else if (value == NAV_BAR_MODE_2BUTTON) {
            return KEY_SYSTEM_NAV_2BUTTONS
        }
        return KEY_SYSTEM_NAV_3BUTTONS
    }

    companion object {
        const val KEY = "system_navigation_gesture_settings_page"
        const val KEY_SYSTEM_NAV_3BUTTONS: String = "system_nav_3buttons"
        const val KEY_SYSTEM_NAV_2BUTTONS: String = "system_nav_2buttons"
        const val KEY_SYSTEM_NAV_GESTURAL: String = "system_nav_gestural"
    }
}
// LINT.ThenChange(SystemNavigationGestureSettingsApiScreen.java)
