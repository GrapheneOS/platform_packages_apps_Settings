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

package com.android.settings.accessibility.colorandmotion.ui

import android.content.Context
import android.provider.Settings
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.SettingsStoreRule
import com.android.settingslib.datastore.SettingsGlobalStore
import com.android.settingslib.metadata.ReadWritePermit
import com.android.settingslib.preference.createAndBindWidget
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BlurSwitchPreferenceTest {

    @get:Rule val settingsStoreRule = SettingsStoreRule()
    private val appContext: Context = ApplicationProvider.getApplicationContext()

    private fun getBlurSwitchPreference(): SwitchPreferenceCompat =
        BlurSwitchPreference().createAndBindWidget(appContext)

    @Test
    fun key_returnsCorrectKey() {
        val preference = BlurSwitchPreference()
        assertThat(preference.key).isEqualTo("prf_reduce_window_blurs_enabled")
    }

    @Test
    fun storageKey_returnsCorrectStorageKey() {
        val preference = BlurSwitchPreference()
        assertThat(preference.storageKey).isEqualTo(Settings.Global.DISABLE_WINDOW_BLURS)
    }

    @Test
    fun getWritePermit_returnsAllow() {
        val preference = BlurSwitchPreference()
        assertThat(preference.getWritePermit(appContext, true, 0, 0))
            .isEqualTo(ReadWritePermit.ALLOW)
    }

    @Test
    fun blursDisabled_switchPreferenceIsChecked() {
        SettingsGlobalStore.get(appContext)
            .setBoolean(Settings.Global.DISABLE_WINDOW_BLURS, true)

        assertThat(getBlurSwitchPreference().isChecked).isTrue()
    }

    @Test
    fun blursEnabled_switchPreferenceIsNotChecked() {
        SettingsGlobalStore.get(appContext)
            .setBoolean(Settings.Global.DISABLE_WINDOW_BLURS, false)

        assertThat(getBlurSwitchPreference().isChecked).isFalse()
    }

    @Test
    fun toggleOnSwitch_disablesWindowBlurs() {
        SettingsGlobalStore.get(appContext)
            .setBoolean(Settings.Global.DISABLE_WINDOW_BLURS, false)

        val switchPreference = getBlurSwitchPreference()
        assertThat(switchPreference.isChecked).isFalse()

        switchPreference.performClick()

        assertThat(switchPreference.isChecked).isTrue()
        assertThat(
            SettingsGlobalStore.get(appContext).getBoolean(Settings.Global.DISABLE_WINDOW_BLURS)
        ).isTrue()
    }

    @Test
    fun toggleOffSwitch_enablesWindowBlurs() {
        SettingsGlobalStore.get(appContext)
            .setBoolean(Settings.Global.DISABLE_WINDOW_BLURS, true)

        val switchPreference = getBlurSwitchPreference()
        assertThat(switchPreference.isChecked).isTrue()

        switchPreference.performClick()

        assertThat(switchPreference.isChecked).isFalse()
        assertThat(
            SettingsGlobalStore.get(appContext).getBoolean(Settings.Global.DISABLE_WINDOW_BLURS)
        ).isFalse()
    }
}
