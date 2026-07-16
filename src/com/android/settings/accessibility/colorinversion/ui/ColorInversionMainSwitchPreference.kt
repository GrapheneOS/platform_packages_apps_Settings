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

package com.android.settings.accessibility.colorinversion.ui

import android.content.Context
import android.provider.Settings
import com.android.internal.accessibility.AccessibilityShortcutController
import com.android.settings.R
import com.android.settings.accessibility.shared.data.ToggleFeatureDataStore
import com.android.settings.utils.withKeyMapping
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.widget.MainSwitchPreferenceBinding

class ColorInversionMainSwitchPreference(context: Context) :
    SwitchPreference(
        key = KEY,
        purpose = R.string.accessibility_display_inversion_enabled_purpose,
        title = R.string.accessibility_display_inversion_switch_title
    ),
    MainSwitchPreferenceBinding {

    private val storage by lazy {
        ToggleFeatureDataStore(
            AccessibilityShortcutController.COLOR_INVERSION_COMPONENT_NAME,
            SettingsSecureStore.get(context).apply { setDefaultValue(STORAGE_KEY, false) },
        ).withKeyMapping(KEY, STORAGE_KEY)
    }

    override val storageKey
        get() = STORAGE_KEY

    override fun storage(context: Context) = storage

    override fun getReadPermissions(context: Context) = SettingsSecureStore.getReadPermissions()

    override fun getWritePermissions(context: Context) = SettingsSecureStore.getWritePermissions()

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW


    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "prf_color_inversion_enabled"
        const val STORAGE_KEY = Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED
    }
}
