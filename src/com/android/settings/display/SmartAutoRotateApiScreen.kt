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
package com.android.settings.display

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.Manifest.permission.WRITE_SETTINGS
import android.hardware.SensorPrivacyManager
import android.os.PowerManager
import android.provider.Settings
import com.android.internal.view.RotationPolicy
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.preconditions.InvalidPreference
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// LINT.IfChange
@ProvidePreferenceScreen(SmartAutoRotateApiScreen.KEY)
class SmartAutoRotateApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.DISPLAY,
        fragment = SmartAutoRotatePreferenceFragment::class,
        purpose = R.string.smart_auto_rotate_pref_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q2() }

        preference(
            key = "prf_auto_rotate_enabled",
            purpose = R.string.auto_rotate_preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            flag { Flags.catalystMigration26q3() }

            get { execute { !RotationPolicy.isRotationLocked(context) } }
            set {
                permissions(WRITE_SETTINGS)
                execute { value ->
                    RotationPolicy.setRotationLock(context, !value, "SmartAutoRotateApiScreen")
                }
            }
        }

        preference(
            key = "prf_face_based_auto_rotate_enabled",
            purpose = R.string.face_based_auto_rotate_preference_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)
            flag { Flags.catalystMigration26q4() }

            precondition(R.string.smart_auto_rotate_precondition_hardware_unsupported) {
                if (SmartAutoRotateController.isRotationResolverServiceAvailable(context)) {
                    Allowed
                } else {
                    HardwareUnsupported(
                        R.string.smart_auto_rotate_precondition_hardware_unsupported
                    )
                }
            }

            precondition(R.string.smart_auto_rotate_precondition_rotation_locked) {
                if (!RotationPolicy.isRotationLocked(context)) {
                    Allowed
                } else {
                    InvalidPreference(
                        otherPreferenceScreenKey = KEY,
                        otherPreferenceKey = "prf_auto_rotate_enabled",
                        reason = R.string.smart_auto_rotate_precondition_rotation_locked,
                    )
                }
            }

            precondition(R.string.smart_auto_rotate_precondition_battery_saver) {
                if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode != true) {
                    Allowed
                } else {
                    DisabledByDeviceConfiguration(
                        R.string.smart_auto_rotate_precondition_battery_saver
                    )
                }
            }

            precondition(R.string.smart_auto_rotate_precondition_camera_locked) {
                if (
                    !SensorPrivacyManager.getInstance(context)
                        .isSensorPrivacyEnabled(SensorPrivacyManager.Sensors.CAMERA)
                ) {
                    Allowed
                } else {
                    DisabledByDeviceConfiguration(
                        R.string.smart_auto_rotate_precondition_camera_locked
                    )
                }
            }

            precondition(R.string.smart_auto_rotate_precondition_no_permission) {
                if (SmartAutoRotateController.hasSufficientPermission(context)) {
                    Allowed
                } else {
                    DisabledByDeviceConfiguration(
                        R.string.smart_auto_rotate_precondition_no_permission
                    )
                }
            }

            get {
                execute {
                    Settings.Secure.getInt(
                        context.contentResolver,
                        Settings.Secure.CAMERA_AUTOROTATE,
                        0,
                    ) == 1
                }
            }
            set {
                permissions(WRITE_SECURE_SETTINGS)
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.CAMERA_AUTOROTATE,
                        if (value) 1 else 0,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "smart_auto_rotate_pref_screen"
    }
}
// LINT.ThenChange(SmartAutoRotatePreferenceFragment.java, SmartAutoRotatePreferenceController.java,
// SmartAutoRotateController.java)
