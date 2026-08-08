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

/** Tests for [ColorFilterHuePreferenceController]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterHuePreferenceControllerTest {
    @get:Rule val settingStoreRule = SettingsStoreRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val key = ColorFilterDataStore.PREF_KEY_HUE
    private lateinit var controller: ColorFilterHuePreferenceController

    @Before
    fun setUp() {
        controller = ColorFilterHuePreferenceController(context, key)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    @Test
    fun onPreferenceChange_updatesHueSetting() {
        val testHue = 180

        controller.onPreferenceChange(ColorFilterHueSliderPreference(context), testHue)

        assertThat(ColorFilterDataStore(context).getInt(ColorFilterDataStore.PREF_KEY_HUE))
            .isEqualTo(testHue)
    }

    @Test
    fun updateState_hueSavedInStore_updatesSliderValue() {
        val testHue = 120
        ColorFilterDataStore(context).setInt(ColorFilterDataStore.PREF_KEY_HUE, testHue)
        val preference = ColorFilterHueSliderPreference(context)

        controller.updateState(preference)

        assertThat(preference.value).isEqualTo(testHue)
    }
}
