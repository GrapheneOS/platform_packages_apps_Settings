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

import android.content.Context
import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceIdentifierPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: DeviceIdentifierPreferenceController
    private lateinit var preferenceScreen: PreferenceScreen
    private lateinit var preferenceCategory: PreferenceCategory

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        controller = DeviceIdentifierPreferenceController(context, "test_key")

        val preferenceManager = PreferenceManager(context)
        preferenceScreen = preferenceManager.createPreferenceScreen(context)
        preferenceCategory = PreferenceCategory(context)
        preferenceCategory.key = "test_key"
        preferenceScreen.addPreference(preferenceCategory)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun updateState_nullBundle_addsPreferencesWithDefaultSummary() {
        controller.setDeviceIdentifiersBundle(null)
        controller.updateState(preferenceCategory)

        assertThat(preferenceCategory.preferenceCount)
            .isEqualTo(DeviceIdentifierFragment.DeviceIdentifier.values().size)

        for (deviceIdentifier in DeviceIdentifierFragment.DeviceIdentifier.values()) {
            val pref =
                preferenceCategory.findPreference<Preference>(deviceIdentifier.representation)
            assertThat(pref).isNotNull()
            assertThat(pref?.summary)
                .isEqualTo(context.getString(R.string.abt_device_no_information_available))
        }
    }

    @Test
    fun updateState_withBundle_addsPreferencesWithCorrectSummary() {
        val bundle =
            Bundle().apply {
                putString(
                    DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation,
                    "Pixel Test",
                )
                putString(
                    DeviceIdentifierFragment.DeviceIdentifier.BUILD_NUMBER.representation,
                    "Build 123",
                )
            }
        controller.setDeviceIdentifiersBundle(bundle)
        controller.updateState(preferenceCategory)

        assertThat(preferenceCategory.preferenceCount)
            .isEqualTo(DeviceIdentifierFragment.DeviceIdentifier.values().size)

        val modelPref =
            preferenceCategory.findPreference<Preference>(
                DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation
            )
        assertThat(modelPref).isNotNull()
        assertThat(modelPref?.summary).isEqualTo("Pixel Test")

        val buildPref =
            preferenceCategory.findPreference<Preference>(
                DeviceIdentifierFragment.DeviceIdentifier.BUILD_NUMBER.representation
            )
        assertThat(buildPref).isNotNull()
        assertThat(buildPref?.summary).isEqualTo("Build 123")

        val bootHashPref =
            preferenceCategory.findPreference<Preference>(
                DeviceIdentifierFragment.DeviceIdentifier.BOOT_HASH.representation
            )
        assertThat(bootHashPref).isNotNull()
        assertThat(bootHashPref?.summary)
            .isEqualTo(context.getString(R.string.abt_device_no_information_available))
    }

    @Test
    fun updateState_twiceWithUpdatedBundle_updatesSummariesCorrectly() {
        val bundle1 =
            Bundle().apply {
                putString(
                    DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation,
                    "Pixel Old",
                )
            }
        controller.setDeviceIdentifiersBundle(bundle1)
        controller.updateState(preferenceCategory)

        val modelPref1 =
            preferenceCategory.findPreference<Preference>(
                DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation
            )
        assertThat(modelPref1?.summary).isEqualTo("Pixel Old")

        val bundle2 =
            Bundle().apply {
                putString(
                    DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation,
                    "Pixel New",
                )
            }
        controller.setDeviceIdentifiersBundle(bundle2)
        controller.updateState(preferenceCategory)

        val modelPref2 =
            preferenceCategory.findPreference<Preference>(
                DeviceIdentifierFragment.DeviceIdentifier.MODEL.representation
            )
        assertThat(modelPref2?.summary).isEqualTo("Pixel New")
    }
}
