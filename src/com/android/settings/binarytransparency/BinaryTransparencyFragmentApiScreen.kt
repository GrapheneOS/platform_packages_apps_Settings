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

package com.android.settings.binarytransparency

import android.os.SystemProperties
import com.android.settings.R
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported

// LINT.IfChange
@ProvidePreferenceScreen(BinaryTransparencyFragmentApiScreen.KEY)
class BinaryTransparencyFragmentApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SAFETY_CENTER,
        fragment = BinaryTransparencyFragment::class,
        purpose = R.string.binary_transparency_screen_purpose,
    ) {
    init {
        flag { Flags.enableBinaryTransparencyInSafetyCenter() && Flags.catalystMigration26q3() }
        precondition(R.string.android_os_verification_precondition) {
            if (
                SystemProperties.getBoolean("android.transparency.enabled", false) &&
                    !SystemProperties.get("android.transparency.prevalence_url").isNullOrEmpty()
            ) {
                Allowed
            } else {
                HardwareUnsupported(R.string.android_os_verification_unsupported)
            }
        }
    }

    companion object {
        const val KEY = "binary_transparency_screen"
    }
}
// LINT.ThenChange(BinaryTransparencyPreferenceController.java)
