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
package com.android.settings.accessibility

import android.content.Context
import android.os.VibrationAttributes
import android.provider.Settings
import com.android.settings.R
import com.android.settingslib.metadata.SensitivityLevel

/** Accessibility settings for notification vibration, using an intensity slider. */
// LINT.IfChange
class NotificationVibrationIntensitySliderPreference(context: Context) :
    VibrationIntensitySliderPreference(
        context = context,
        key = KEY,
        storageKey = STORAGE_KEY,
        purpose = R.string.notification_vibration_intensity_purpose,
        vibrationUsage = VibrationAttributes.USAGE_NOTIFICATION,
        title = R.string.accessibility_notification_vibration_title,
    ) {

    override val keywords: Int
        get() = R.string.keywords_notification_vibration

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    override fun dependencies(context: Context) = arrayOf("prf_vibration_enabled")

    companion object {
        const val KEY = "prf_notification_vibration_intensity"
        const val STORAGE_KEY = Settings.System.NOTIFICATION_VIBRATION_INTENSITY
    }
}
// LINT.ThenChange(NotificationVibrationIntensityPreferenceController.java)
