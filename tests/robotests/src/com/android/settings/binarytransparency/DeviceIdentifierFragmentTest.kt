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

import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.binarytransparency.DeviceIdentifierFragment.DeviceIdentifier
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeviceIdentifierFragmentTest {

    private lateinit var fragment: DeviceIdentifierFragment
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var preferenceManager: PreferenceManager

    @Before
    fun setUp() {
        preferenceManager = PreferenceManager(context)
        fragment = DeviceIdentifierFragment()
    }

    @Test
    fun getMetricsCategory_returnsCorrectCategory() {
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.ANDROID_OS_VERIFICATION)
    }

    @Test
    fun enumValues_checkRepresentationAndTitleResId() {
        assertThat(DeviceIdentifier.MODEL.representation).isEqualTo("model")
        assertThat(context.getString(DeviceIdentifier.MODEL.titleResId))
            .isEqualTo(context.getString(R.string.model_info))

        assertThat(DeviceIdentifier.BUILD_NUMBER.representation).isEqualTo("build_number")
        assertThat(context.getString(DeviceIdentifier.BUILD_NUMBER.titleResId))
            .isEqualTo(context.getString(R.string.build_number))

        assertThat(DeviceIdentifier.BOOT_HASH.representation).isEqualTo("verified_boot_hash")
        assertThat(context.getString(DeviceIdentifier.BOOT_HASH.titleResId))
            .isEqualTo(context.getString(R.string.abt_device_information_verified_boot_hash))

        assertThat(DeviceIdentifier.IMEI.representation).isEqualTo("imei")
        assertThat(context.getString(DeviceIdentifier.IMEI.titleResId))
            .isEqualTo(context.getString(R.string.status_imei))
    }

    @Test
    fun preferenceScreen_population_addsExpectedPreferences() {
        val bundle =
            Bundle().apply {
                putString(DeviceIdentifier.MODEL.representation, "Pixel 9")
                putString(DeviceIdentifier.BUILD_NUMBER.representation, "AP123")
                putString(DeviceIdentifier.BOOT_HASH.representation, "abcdef")
                putString(DeviceIdentifier.IMEI.representation, "0123456")
            }

        val screen = preferenceManager.createPreferenceScreen(context)
        val inflatedScreen =
            preferenceManager.inflateFromResource(
                context,
                R.xml.binary_transparency_device_identifier,
                screen,
            )

        val category =
            inflatedScreen.findPreference<PreferenceCategory>(
                "abt_device_information_preference_category"
            )
        assertThat(category).isNotNull()

        val controller =
            DeviceIdentifierPreferenceController(
                context,
                "abt_device_information_preference_category",
            )
        controller.setDeviceIdentifiersBundle(bundle)
        controller.updateState(category!!)

        assertThat(category.preferenceCount)
            .isEqualTo(DeviceIdentifierFragment.DeviceIdentifier.values().size)

        val modelPref = category.findPreference<Preference>("model")
        assertThat(modelPref).isNotNull()
        assertThat(modelPref?.summary).isEqualTo("Pixel 9")

        val buildPref = category.findPreference<Preference>("build_number")
        assertThat(buildPref).isNotNull()
        assertThat(buildPref?.summary).isEqualTo("AP123")

        val hashPref = category.findPreference<Preference>("verified_boot_hash")
        assertThat(hashPref).isNotNull()
        assertThat(hashPref?.summary).isEqualTo("Abcdef")

        val imeiPref = category.findPreference<Preference>("imei")
        assertThat(imeiPref).isNotNull()
        assertThat(imeiPref?.summary).isEqualTo("0123456")
    }
}
