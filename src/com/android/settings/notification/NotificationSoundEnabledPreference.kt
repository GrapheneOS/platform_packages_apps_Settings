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
package com.android.settings.notification

import android.content.Context
import com.android.settings.R
import com.android.settings.utils.withKeyMapping
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsSystemStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.metadata.preferencesapi.preconditions.PreconditionStability
import com.android.settingslib.preference.PreferenceBindingPlaceholder
import com.android.settingslib.preference.SwitchPreferenceBinding
import com.android.systemui.shared.Flags.notificationSoundEnabledPreference

// LINT.IfChange
class NotificationSoundEnabledPreference :
    SwitchPreference(
        KEY,
        purpose = R.string.notification_sound_enabled_purpose,
        R.string.notification_sound_enabled_title,
    ),
    PreferenceAvailabilityProvider,
    SwitchPreferenceBinding,
    PreferenceBindingPlaceholder {

    override val availabilityDescription: String
        get() = "Enabled by com.android.systemui.shared.notification_sound_enabled_preference"

    override val bindingKey: String
        get() = STORAGE_KEY

    override val storageKey: String
        get() = STORAGE_KEY

    override fun tags(context: Context) = arrayOf(KEY)

    override fun storage(context: Context) = context.dataStore

    override fun isAvailable(context: Context) =
        notificationSoundEnabledPreference() &&
            context.resources.getBoolean(
                com.android.internal.R.bool.config_showNotificationSoundPreference
            )

    override fun getAvailabilityStability(): PreconditionStability =
        PreconditionStability.STABLE_UNTIL_APK_UPDATE

    override fun getReadPermissions(context: Context) = SettingsSystemStore.getReadPermissions()

    override fun getReadPermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override fun getWritePermissions(context: Context) = SettingsSystemStore.getWritePermissions()

    override fun getWritePermit(context: Context, callingPid: Int, callingUid: Int) =
        ReadWritePermit.ALLOW

    override val sensitivityLevel
        get() = SensitivityLevel.NO_SENSITIVITY

    companion object {
        const val KEY = "prf_notification_sound_enabled"
        const val STORAGE_KEY = android.provider.Settings.System.NOTIFICATION_SOUND_ENABLED

        private val Context.dataStore: KeyValueStore
            get() =
                SettingsSystemStore.get(this)
                    .apply { setDefaultValue(STORAGE_KEY, false) }
                    .withKeyMapping(KEY, STORAGE_KEY)
    }
}
// LINT.ThenChange(NotificationSoundEnabledPreferenceController.java)
