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
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.testutils.SettingsStoreRule
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.preference.createAndBindWidget
import com.android.settingslib.widget.MainSwitchPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ColorInversionMainSwitchPreferenceTest {
    @get:Rule val settingStoreRule = SettingsStoreRule()

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val preference = ColorInversionMainSwitchPreference(appContext)

    @Test
    fun bindWidget_featureOn_toggleIsChecked() {
        setColorInversionStateInSetting(enable = true)
        val widget = preference.createAndBindWidget<MainSwitchPreference>(appContext)

        assertThat(widget.isChecked).isTrue()
    }

    @Test
    fun bindWidget_featureOff_toggleIsNotChecked() {
        setColorInversionStateInSetting(enable = false)
        val widget = preference.createAndBindWidget<MainSwitchPreference>(appContext)

        assertThat(widget.isChecked).isFalse()
    }

    @Test
    fun turnOnFeature_settingSetToTrue() {
        setColorInversionStateInSetting(enable = false)
        val widget = preference.createAndBindWidget<MainSwitchPreference>(appContext)

        widget.performClick()

        assertThat(getColorInversionStateInSetting()).isTrue()
    }

    @Test
    fun turnOffFeature_settingSetToFalse() {
        setColorInversionStateInSetting(enable = true)
        val widget = preference.createAndBindWidget<MainSwitchPreference>(appContext)

        widget.performClick()

        assertThat(getColorInversionStateInSetting()).isFalse()
    }

    @Test
    fun getReadPermissions_returnsSettingsSecureStoreReadPermissions() {
        assertThat(preference.getReadPermissions(appContext))
            .isEqualTo(SettingsSecureStore.getReadPermissions())
    }

    @Test
    fun getWritePermissions_returnsSettingsSecureStoreWritePermissions() {
        assertThat(preference.getWritePermissions(appContext))
            .isEqualTo(SettingsSecureStore.getWritePermissions())
    }

    @Test
    fun getReadPermit_returnsAllow() {
        assertThat(preference.getReadPermit(appContext, 0, 0)).isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun getWritePermit_returnsAllow() {
        assertThat(preference.getWritePermit(appContext, 0, 0)).isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun getKey_matchesSettingKey() {
        assertThat(preference.key)
            .isEqualTo("prf_color_inversion_enabled")
    }

    @Test
    fun getStorageKey_matchesStorageKey() {
        assertThat(preference.storageKey)
            .isEqualTo(Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED)
    }

    @Test
    fun getTitle_returnCorrectTitle() {
        assertThat(preference.title)
            .isEqualTo(R.string.accessibility_display_inversion_switch_title)
    }

    private fun setColorInversionStateInSetting(enable: Boolean) {
        Settings.Secure.putInt(
            appContext.contentResolver,
            Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED,
            if (enable) 1 else 0,
        )
    }

    private fun getColorInversionStateInSetting(): Boolean =
        Settings.Secure.getInt(
            appContext.contentResolver,
            Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED,
            0,
        ) == 1
}
