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
import android.provider.Settings.System.RING_VIBRATION_INTENSITY
import com.android.settings.R
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel

/** Accessibility settings for ring vibration, using a switch toggle. */
// LINT.IfChange
class RingVibrationIntensitySwitchPreference(
    context: Context,
    key: String,
    purpose: Int,
    mainSwitchPreferenceKey: String,
) :
    VibrationIntensitySwitchPreference(
        context = context,
        key = key,
        bindingKey = "toggle_ring_vibration_intensity",
        purpose = purpose,
        settingsProviderKey = RING_VIBRATION_INTENSITY,
        mainSwitchPreferenceKey = mainSwitchPreferenceKey,
        vibrationUsage = VibrationAttributes.USAGE_RINGTONE,
        title = R.string.accessibility_ring_vibration_title,
    ) {
    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    override fun getWritePermit(
        context: Context,
        value: Boolean?,
        callingPid: Int,
        callingUid: Int,
    ) = ReadWritePermit.ALLOW

    override val supportsWrite = true

    override val keywords: Int
        get() = R.string.keywords_ring_vibration
}
// LINT.ThenChange(RingVibrationTogglePreferenceController.java)
