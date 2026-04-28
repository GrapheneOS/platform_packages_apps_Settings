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
import android.content.res.Resources
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings.System.NOTIFICATION_SOUND_ENABLED
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settingslib.datastore.SettingsSystemStore
import com.android.settingslib.preference.createAndBindWidget
import com.android.systemui.shared.Flags.FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

@RunWith(AndroidJUnit4::class)
class NotificationSoundEnabledPreferenceTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preference = NotificationSoundEnabledPreference()

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun isAvailable_flagEnabled_configEnabled_shouldReturnTrue() {
        val mockContext = mock(Context::class.java)
        val mockResources = mock(Resources::class.java)
        `when`(mockContext.resources).thenReturn(mockResources)
        `when`(
                mockResources.getBoolean(
                    com.android.internal.R.bool.config_showNotificationSoundPreference
                )
            )
            .thenReturn(true)

        assertThat(preference.isAvailable(mockContext)).isTrue()
    }

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun isAvailable_flagEnabled_configDisabled_shouldReturnFalse() {
        val mockContext = mock(Context::class.java)
        val mockResources = mock(Resources::class.java)
        `when`(mockContext.resources).thenReturn(mockResources)
        `when`(
                mockResources.getBoolean(
                    com.android.internal.R.bool.config_showNotificationSoundPreference
                )
            )
            .thenReturn(false)

        assertThat(preference.isAvailable(mockContext)).isFalse()
    }

    @Test
    @DisableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun isAvailable_flagDisabled_shouldReturnFalse() {
        assertThat(preference.isAvailable(context)).isFalse()
    }

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun performClick_shouldPreferenceChangeToChecked() {
        enableNotificationSound(false)

        val switchPreference = getSwitchPreference().apply { performClick() }

        assertThat(switchPreference.isChecked).isTrue()
        assertThat(SettingsSystemStore.get(context).getBoolean(NOTIFICATION_SOUND_ENABLED)).isTrue()
    }

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun performClick_shouldPreferenceChangeToUnchecked() {
        enableNotificationSound(true)

        val switchPreference = getSwitchPreference().apply { performClick() }

        assertThat(switchPreference.isChecked).isFalse()
        assertThat(SettingsSystemStore.get(context).getBoolean(NOTIFICATION_SOUND_ENABLED))
            .isFalse()
    }

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun notificationSoundEnabled_shouldCheckedPreference() {
        enableNotificationSound(true)

        assertThat(getSwitchPreference().isChecked).isTrue()
    }

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun notificationSoundDisabled_shouldUncheckedPreference() {
        enableNotificationSound(false)

        assertThat(getSwitchPreference().isChecked).isFalse()
    }

    @Test
    @EnableFlags(FLAG_NOTIFICATION_SOUND_ENABLED_PREFERENCE)
    fun noValueInStorage_shouldUncheckedPreference() {
        enableNotificationSound(null)

        // Default value in NotificationSoundEnabledPreference.kt is false
        assertThat(getSwitchPreference().isChecked).isFalse()
    }

    private fun getSwitchPreference(): SwitchPreferenceCompat =
        preference.createAndBindWidget(context)

    private fun enableNotificationSound(enabled: Boolean?) =
        SettingsSystemStore.get(context).setBoolean(NOTIFICATION_SOUND_ENABLED, enabled)
}
