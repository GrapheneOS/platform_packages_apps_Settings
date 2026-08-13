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

package com.android.settings.safetycenter.ui.applock

import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledForUser
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability

/**
 * API definition for the App Lock Settings screen. This class exposes the screen to the Settings
 * API framework.
 */
// LINT.IfChange
@ProvidePreferenceScreen(AppLockApiScreen.KEY)
class AppLockApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SAFETY_CENTER,
        fragment = AppLockFragment::class,
        purpose = R.string.app_lock_settings_screen_purpose,
    ) {

    init {
        flag {
            Flags.catalystMigration26q4() &&
                android.security.Flags.appLockApis() &&
                android.security.Flags.appLockCore()
        }

        precondition(R.string.app_lock_settings_screen_precondition) {
            if (AppLockPreferenceController.isAvailable(context)) {
                Allowed
            } else {
                when (AppLockPreferenceController.getAvailabilityStatus(context)) {
                    BasePreferenceController.UNSUPPORTED_ON_DEVICE ->
                        HardwareUnsupported(
                            R.string.app_lock_settings_screen_precondition_unsupported_device
                        )
                    BasePreferenceController.DISABLED_FOR_USER ->
                        DisabledForUser(
                            R.string.app_lock_settings_screen_precondition_unsupported_user
                        )
                    else ->
                        Custom(
                            R.string.app_lock_settings_screen_precondition_unsupported,
                            stability = PreconditionStability.UNSTABLE,
                        )
                }
            }
        }
    }

    companion object {
        const val KEY = "app_lock_settings_screen"
    }
}
// LINT.ThenChange(AppLockFragment.kt)
