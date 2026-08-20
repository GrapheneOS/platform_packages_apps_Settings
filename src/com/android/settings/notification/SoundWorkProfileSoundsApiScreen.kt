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
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.flags.Flags
import com.android.settingslib.metadata.IntroducedVersion.API_CINNAMON_BUN
import com.android.settingslib.metadata.ProvidePreferenceScreen
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_NOTIFICATIONS
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.preferencesapi.category.Category
import com.android.settingslib.metadata.preferencesapi.preconditions.Allowed
import com.android.settingslib.metadata.preferencesapi.preconditions.Custom
import com.android.settingslib.metadata.preferencesapi.preconditions.HardwareUnsupported
import com.android.settingslib.metadata.preferencesapi.preconditions.reusable.HasWorkProfile
import com.android.settingslib.metadata.preferencesapi.types.AnyBoolean

// TODO(b/526968872): This should be a general screen for all profile types.
@ProvidePreferenceScreen(SoundWorkProfileSoundsApiScreen.KEY)
class SoundWorkProfileSoundsApiScreen :
    PreferencesApiScreen(
        key = KEY,
        topLevelSettingsCategory = Category.SOUND,
        fragment = SoundWorkSettings::class,
        purpose = R.string.sound_work_profile_sounds_screen_purpose,
    ) {
    init {
        flag { Flags.catalystMigration26q3() }
        tags(APP_FUNCTION_NOTIFICATIONS)

        precondition(HasWorkProfile)
        precondition(R.string.sound_work_profiles_use_personal_sounds_precondition) {
            val audioHelper = AudioHelper(context)
            if (!audioHelper.isSingleVolume) {
                Allowed
            } else {
                HardwareUnsupported(
                    reason = R.string.sound_work_profiles_use_personal_sounds_hardware_unsupported
                )
            }
        }

        preference(
            key = "prf_work_use_personal_sounds_enabled",
            purpose = R.string.work_use_personal_sounds_purpose,
            type = AnyBoolean,
            introducedVersion = API_CINNAMON_BUN,
        ) {
            sensitivityLevel(SensitivityLevel.NO_SENSITIVITY)

            get {
                execute {
                    val managedProfileId = getManagedProfileId(context, userId)

                    if (managedProfileId == UserHandle.USER_NULL) {
                        false
                    } else {
                        Settings.Secure.getIntForUser(
                            context.contentResolver,
                            Settings.Secure.SYNC_PARENT_SOUNDS,
                            0,
                            managedProfileId,
                        ) == 1
                    }
                }
            }

            set {
                warning {
                    valuePrecondition(
                        R.string.sound_work_profiles_use_personal_sounds_warning_value_precondition
                    ) { value ->
                        if (value) {
                            Allowed
                        } else {
                            Custom(
                                R.string
                                    .sound_work_profiles_use_personal_sounds_warning_not_showing,
                                Stability.UNSTABLE,
                            )
                        }
                    }

                    warn(R.string.work_sync_dialog_message)
                }

                execute { value ->
                    val managedProfileId = getManagedProfileId(context, userId)

                    if (managedProfileId != UserHandle.USER_NULL) {
                        Settings.Secure.putIntForUser(
                            context.contentResolver,
                            Settings.Secure.SYNC_PARENT_SOUNDS,
                            if (value) 1 else 0,
                            managedProfileId,
                        )
                    }
                }
            }
        }
    }

    private fun getManagedProfileId(context: Context, userId: Int): Int {
        if (UserManager.get(context).isManagedProfile(userId)) {
            return userId
        }

        return Utils.getManagedProfileId(context.getSystemService(UserManager::class.java), userId)
    }

    companion object {
        const val KEY = "sound_work_screen"
    }
}
