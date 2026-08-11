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

package com.android.settings.accessibility.flashnotifications.ui

import android.content.Context
import android.provider.Settings
import com.android.settings.R
import com.android.settings.accessibility.FlashNotificationsUtil
import com.android.settings.utils.withKeyMapping
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsSystemStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.preference.SwitchPreferenceBinding

class CameraFlashSwitchPreference :
    SwitchPreference(
        KEY,
        R.string.camera_flash_notification_purpose,
        R.string.camera_flash_notification_title,
    ),
    SwitchPreferenceBinding,
    PreferenceAvailabilityProvider {

    override val storageKey: String
        get() = STORAGE_KEY

    override fun storage(context: Context): KeyValueStore =
        SettingsSystemStore.get(context)
            .apply { setDefaultValue(STORAGE_KEY, false) }
            .withKeyMapping(KEY, STORAGE_KEY)

    override val availabilityDescription = "The device must have a back-facing camera with a flash."

    override fun getAvailabilityStability() = PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context) = FlashNotificationsUtil.isTorchAvailable(context)

    override fun getReadPermissions(context: Context) = SettingsSystemStore.getReadPermissions()

    override fun getWritePermissions(context: Context) = SettingsSystemStore.getWritePermissions()

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermit(
        context: Context,
        value: Boolean?,
        callingPid: Int,
        callingUid: Int,
    ) = ReadWritePermit.ALLOW

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "prf_camera_flash_notification_enabled"
        const val STORAGE_KEY = Settings.System.CAMERA_FLASH_NOTIFICATION
    }
}
