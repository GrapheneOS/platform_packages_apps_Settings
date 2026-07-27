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
import android.hardware.display.ColorDisplayManager
import androidx.test.core.app.ApplicationProvider
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.testutils.SettingsStoreRule
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterIntensityPreferenceController]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterIntensityPreferenceControllerTest {
    @get:Rule val settingsStoreRule = SettingsStoreRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val key = ColorFilterDataStore.PREF_KEY_INTENSITY
    private val defaultIntensity by lazy {
        ColorDisplayManager.getDefaultColorFilterIntensity(context)
    }
    private lateinit var controller: ColorFilterIntensityPreferenceController

    @Before
    fun setUp() {
        controller = ColorFilterIntensityPreferenceController(context, key)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    @Test
    fun onPreferenceChange_updatesIntensitySetting() {
        val testIntensity = defaultIntensity + 10

        controller.onPreferenceChange(ColorFilterIntensitySliderPreference(context), testIntensity)

        assertThat(ColorFilterDataStore(context).getInt(ColorFilterDataStore.PREF_KEY_INTENSITY))
            .isEqualTo(testIntensity)
    }

    @Test
    fun updateState_intensitySavedInStore_updatesSliderValue() {
        val testIntensity = defaultIntensity + 20
        ColorFilterDataStore(context).setInt(ColorFilterDataStore.PREF_KEY_INTENSITY, testIntensity)
        val preference = ColorFilterIntensitySliderPreference(context)

        controller.updateState(preference)

        assertThat(preference.value).isEqualTo(testIntensity)
    }
}
