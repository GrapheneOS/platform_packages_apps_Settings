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

package com.android.settings.safetycenter.ui

import android.app.compat.CompatChanges
import android.hardware.SensorPrivacyManager
import android.provider.Settings
import android.text.ShowSecretsSetting
import com.android.settings.R
import com.android.settings.api.asSettings
import com.android.settings.flags.Flags
import com.android.settings.utils.SensorPrivacyManagerHelper
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.DisabledByDeviceConfiguration
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

/**
 * API definition for the Privacy Controls screen. This class exposes the screen and its preferences
 * to the Settings API framework.
 */
@ProvidePreferenceScreen(PrivacyControlsScreenApi.KEY)
class PrivacyControlsScreenApi :
    SubpageScreenApi(
        key = KEY,
        topLevelSettingsCategory = Category.SAFETY_CENTER,
        fragment = PrivacyControlsFragment::class,
        purpose = R.string.privacy_controls_screen_purpose,
        subpageRegistryKey = SafetyCenterSubpageRegistry.PRIVACY_CONTROLS_SUBPAGE_KEY,
    ) {

    override fun hasCompleteHierarchy() = false

    init {
        // Camera Access toggle
        preference(
            key = "prf_privacy_camera_enabled",
            purpose = R.string.privacy_camera_toggle_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            precondition("The device must support the camera sensor toggle.") {
                val helper = SensorPrivacyManagerHelper.getInstance(context)!!
                if (helper.supportsSensorToggle(SensorPrivacyManager.Sensors.CAMERA)) {
                    Allowed
                } else {
                    HardwareUnsupported(R.string.sensor_toggle_unsupported)
                }
            }
            get {
                execute {
                    val helper = SensorPrivacyManagerHelper.getInstance(context)!!
                    !helper.isSensorBlocked(sensor = SensorPrivacyManager.Sensors.CAMERA)
                }
            }
            set {
                execute { value ->
                    val helper = SensorPrivacyManagerHelper.getInstance(context)!!
                    helper.setSensorBlocked(SensorPrivacyManager.Sensors.CAMERA, !value)
                }
            }
        }

        // Microphone Access toggle
        preference(
            key = "prf_privacy_microphone_enabled",
            purpose = R.string.privacy_mic_toggle_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            precondition("The device must support the microphone sensor toggle.") {
                val helper = SensorPrivacyManagerHelper.getInstance(context)!!
                if (helper.supportsSensorToggle(SensorPrivacyManager.Sensors.MICROPHONE)) {
                    Allowed
                } else {
                    HardwareUnsupported(R.string.sensor_toggle_unsupported)
                }
            }
            get {
                execute {
                    val helper = SensorPrivacyManagerHelper.getInstance(context)!!
                    !helper.isSensorBlocked(sensor = SensorPrivacyManager.Sensors.MICROPHONE)
                }
            }
            set {
                execute { value ->
                    val helper = SensorPrivacyManagerHelper.getInstance(context)!!
                    helper.setSensorBlocked(SensorPrivacyManager.Sensors.MICROPHONE, !value)
                }
            }
        }

        // Show clipboard access notification toggle
        preference(
            key = "prf_show_clipboard_access_notification_enabled",
            purpose = R.string.show_clip_access_notification_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            get {
                execute {
                    Settings.Secure.getInt(
                        context.contentResolver,
                        Settings.Secure.CLIPBOARD_SHOW_ACCESS_NOTIFICATIONS,
                        0,
                    ) != 0
                }
            }
            set {
                execute { value ->
                    Settings.Secure.putInt(
                        context.contentResolver,
                        Settings.Secure.CLIPBOARD_SHOW_ACCESS_NOTIFICATIONS,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        // Show passwords toggle
        preference(
            key = "prf_show_password_enabled",
            purpose = R.string.show_password_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            precondition("The device must not support split show passwords settings.") {
                if (
                    CompatChanges.isChangeEnabled(
                        ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL
                    )
                ) {
                    DisabledByDeviceConfiguration("Split show passwords setting is enabled")
                } else if (
                    !apiContext
                        .asSettings()
                        .context
                        .resources
                        .getBoolean(R.bool.config_show_show_password)
                ) {
                    DisabledByDeviceConfiguration("config_show_show_password is false")
                } else {
                    Allowed
                }
            }
            get {
                execute {
                    Settings.System.getInt(
                        apiContext.asSettings().context.contentResolver,
                        Settings.System.TEXT_SHOW_PASSWORD,
                        1,
                    ) != 0
                }
            }
            set {
                execute { value ->
                    Settings.System.putInt(
                        apiContext.asSettings().context.contentResolver,
                        Settings.System.TEXT_SHOW_PASSWORD,
                        if (value) 1 else 0,
                    )
                }
            }
        }

        // Show secrets (touch) toggle
        preference(
            key = "prf_show_secrets_touch_enabled",
            purpose = R.string.show_secrets_touch_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            precondition("Device must support split show passwords settings.") {
                if (
                    !CompatChanges.isChangeEnabled(
                        ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL
                    )
                ) {
                    DisabledByDeviceConfiguration("Split show passwords setting is disabled")
                } else if (
                    !apiContext
                        .asSettings()
                        .context
                        .resources
                        .getBoolean(R.bool.config_show_show_secrets_touch)
                ) {
                    DisabledByDeviceConfiguration("config_show_show_secrets_touch is false")
                } else {
                    Allowed
                }
            }
            get {
                execute { ShowSecretsSetting.shouldShowTouchInput(apiContext.asSettings().context) }
            }
            set {
                execute { value ->
                    ShowSecretsSetting.setShouldShowTouchInput(
                        apiContext.asSettings().context,
                        value,
                    )
                }
            }
        }

        // Show secrets (physical) toggle
        preference(
            key = "prf_show_secrets_physical_enabled",
            purpose = R.string.show_secrets_physical_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            flag { Flags.catalystMigration26q4() }
            sensitivityLevel(SensitivityLevel.REQUIRES_CONFIRMATION)

            precondition("The device must support split show passwords settings.") {
                if (
                    !CompatChanges.isChangeEnabled(
                        ShowSecretsSetting.SPLIT_SHOW_PASSWORDS_TO_TOUCH_AND_PHYSICAL
                    )
                ) {
                    DisabledByDeviceConfiguration("Split show passwords setting is disabled")
                } else if (
                    !apiContext
                        .asSettings()
                        .context
                        .resources
                        .getBoolean(R.bool.config_show_show_secrets_physical)
                ) {
                    DisabledByDeviceConfiguration("config_show_show_secrets_physical is false")
                } else {
                    Allowed
                }
            }
            get {
                execute {
                    ShowSecretsSetting.shouldShowPhysicalInput(apiContext.asSettings().context)
                }
            }
            set {
                execute { value ->
                    ShowSecretsSetting.setShouldShowPhysicalInput(
                        apiContext.asSettings().context,
                        value,
                    )
                }
            }
        }
    }

    companion object {
        const val KEY = "privacy_controls_screen"
    }
}
