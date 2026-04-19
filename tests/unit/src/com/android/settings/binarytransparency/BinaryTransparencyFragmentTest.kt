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
import android.os.Looper
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BinaryTransparencyFragmentTest {

    private lateinit var fragment: BinaryTransparencyFragment

    @Before
    fun setUp() {
        if (Looper.myLooper() == null) {
            Looper.prepare()
        }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            fragment = BinaryTransparencyFragment()
        }
    }

    @Test
    fun getMetricsCategory_returnsCorrectCategory() {
        assertThat(fragment.metricsCategory).isEqualTo(SettingsEnums.ANDROID_OS_VERIFICATION)
    }

    @Test
    fun preferenceScreen_checkPreferences() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val preferenceManager = PreferenceManager(context)
        var screen = preferenceManager.createPreferenceScreen(context)
        assertThat(screen.preferenceCount).isEqualTo(0)

        // Inflating the preference screen from the XML resource which contains footer preference
        // will throw an exception when it is inflated for the first time.
        try {
            screen =
                preferenceManager.inflateFromResource(
                    context,
                    R.xml.binary_transparency_screen,
                    null,
                )
        } catch (e: Exception) {
            println("Exception: ${e.message}")
        }

        screen =
            preferenceManager.inflateFromResource(context, R.xml.binary_transparency_screen, null)

        for (i in 0 until screen.preferenceCount) {
            val preference = screen.getPreference(i)
            println("preference: ${preference.key}")
        }

        assertThat(screen.preferenceCount).isGreaterThan(3)

        val expandableCategory =
            screen.findPreference<PreferenceCategory>("abt_expandable_preference_category")
        assertThat(expandableCategory).isNotNull()

        val verifyAnotherDeviceCategory =
            screen.findPreference<PreferenceCategory>(
                "abt_verify_another_device_preference_category"
            )
        assertThat(verifyAnotherDeviceCategory).isNotNull()

        val deviceInfoPref =
            verifyAnotherDeviceCategory?.findPreference<Preference>(
                "abt_device_information_preference"
            )
        assertThat(deviceInfoPref).isNotNull()
        assertThat(deviceInfoPref?.fragment)
            .isEqualTo("com.android.settings.binarytransparency.DeviceIdentifierFragment")
    }
}
