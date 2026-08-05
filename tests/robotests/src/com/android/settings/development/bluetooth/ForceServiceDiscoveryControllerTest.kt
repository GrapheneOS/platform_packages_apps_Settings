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

package com.android.settings.development.bluetooth

import android.content.Context
import android.os.SystemProperties
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.development.bluetooth.ForceServiceDiscoveryController.Companion.BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ForceServiceDiscoveryControllerTest {

    @Mock private lateinit var mPreferenceScreen: PreferenceScreen

    private lateinit var mContext: Context
    private lateinit var mPreference: SwitchPreferenceCompat
    private lateinit var mController: ForceServiceDiscoveryController

    @Before
    fun setup() {
        MockitoAnnotations.initMocks(this)
        mContext = RuntimeEnvironment.application
        mPreference = SwitchPreferenceCompat(mContext)
        mController = ForceServiceDiscoveryController(mContext)
        `when`(mPreferenceScreen.findPreference<SwitchPreferenceCompat>(mController.preferenceKey))
            .thenReturn(mPreference)
        mController.displayPreference(mPreferenceScreen)
    }

    @Test
    fun getPreferenceKey_returnsCorrectKey() {
        assertThat(mController.preferenceKey).isEqualTo("bt_force_service_discovery")
    }

    @Test
    fun onPreferenceChange_settingEnabled_shouldTurnOnForceServiceDiscovery() {
        mController.onPreferenceChange(mPreference, true)

        val isEnabled =
            SystemProperties.getBoolean(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, false)
        assertThat(isEnabled).isTrue()
    }

    @Test
    fun onPreferenceChange_settingDisabled_shouldTurnOffForceServiceDiscovery() {
        mController.onPreferenceChange(mPreference, false)

        val isEnabled =
            SystemProperties.getBoolean(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, false)
        assertThat(isEnabled).isFalse()
    }

    @Test
    fun updateState_settingEnabled_preferenceShouldBeChecked() {
        SystemProperties.set(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, "true")

        mController.updateState(mPreference)

        assertThat(mPreference.isChecked).isTrue()
    }

    @Test
    fun updateState_settingDisabled_preferenceShouldNotBeChecked() {
        SystemProperties.set(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, "false")

        mController.updateState(mPreference)

        assertThat(mPreference.isChecked).isFalse()
    }

    @Test
    fun onDeveloperOptionsSwitchDisabled_shouldDisablePreference() {
        mController.onDeveloperOptionsSwitchDisabled()

        val isEnabled =
            SystemProperties.getBoolean(BLUETOOTH_FORCE_SERVICE_DISCOVERY_PROPERTY, false)
        assertThat(isEnabled).isFalse()
        assertThat(mPreference.isChecked).isFalse()
    }
}
