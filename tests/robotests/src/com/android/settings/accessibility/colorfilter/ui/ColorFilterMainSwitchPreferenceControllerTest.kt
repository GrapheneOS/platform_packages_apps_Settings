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

package com.android.settings.accessibility.colorfilter.ui

import android.content.Context
import android.provider.Settings
import androidx.lifecycle.LifecycleOwner
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.testutils.SettingsStoreRule
import com.android.settingslib.widget.MainSwitchPreference
import com.google.common.truth.Truth.assertThat
import com.google.testing.junit.testparameterinjector.TestParameter
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestParameterInjector
import org.robolectric.shadows.ShadowLooper

/** Tests for [ColorFilterMainSwitchPreferenceController]. */
@RunWith(RobolectricTestParameterInjector::class)
class ColorFilterMainSwitchPreferenceControllerTest {
    @get:Rule val settingStoreRule = SettingsStoreRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val key = ColorFilterDataStore.PREF_KEY_ENABLED
    private lateinit var controller: ColorFilterMainSwitchPreferenceController

    @Before
    fun setUp() {
        controller = ColorFilterMainSwitchPreferenceController(context, key)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    @Test
    fun isChecked_featureOn_returnsTrue() {
        setColorFilterStateInSetting(enable = true)

        assertThat(controller.isChecked).isTrue()
    }

    @Test
    fun isChecked_featureOff_returnsFalse() {
        setColorFilterStateInSetting(enable = false)

        assertThat(controller.isChecked).isFalse()
    }

    @Test
    fun setChecked_turnOn_settingSetToTrue() {
        setColorFilterStateInSetting(enable = false)

        controller.setChecked(true)

        assertThat(getColorFilterStateInSetting()).isTrue()
    }

    @Test
    fun setChecked_turnOff_settingSetToFalse() {
        setColorFilterStateInSetting(enable = true)

        controller.setChecked(false)

        assertThat(getColorFilterStateInSetting()).isFalse()
    }

    @Test
    fun updateState_updatesPreference(@TestParameter isEnabled: Boolean) {
        setColorFilterStateInSetting(enable = isEnabled)
        val preference = createAndDisplayPreference()

        controller.updateState(preference)

        assertThat(preference.isChecked).isEqualTo(isEnabled)
    }

    @Test
    fun settingsChanged_updatesPreference(@TestParameter wasEnabled: Boolean) {
        val isEnabled = !wasEnabled
        setColorFilterStateInSetting(enable = wasEnabled)
        val preference = createAndDisplayPreference()
        controller.onStart(mock<LifecycleOwner>())

        setColorFilterStateInSetting(enable = isEnabled)
        ShadowLooper.idleMainLooper()

        assertThat(preference.isChecked).isEqualTo(isEnabled)
        controller.onStop(mock<LifecycleOwner>())
    }

    private fun createAndDisplayPreference(): MainSwitchPreference {
        val preferenceManager = PreferenceManager(context)
        val screen = preferenceManager.createPreferenceScreen(context)
        val preference =
            MainSwitchPreference(context).apply {
                this.key = this@ColorFilterMainSwitchPreferenceControllerTest.key
            }
        screen.addPreference(preference)
        controller.displayPreference(screen)
        return preference
    }

    @Test
    fun isChecked_featureOff_whenPeeking_returnsTrue() {
        setColorFilterStateInSetting(enable = false)
        controller.isPeeking = true

        assertThat(controller.isChecked).isTrue()
    }

    private fun setColorFilterStateInSetting(enable: Boolean) {
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_COLOR_FILTER_ENABLED,
            if (enable) 1 else 0,
        )
    }

    private fun getColorFilterStateInSetting(): Boolean =
        Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_COLOR_FILTER_ENABLED,
            0,
        ) == 1
}
