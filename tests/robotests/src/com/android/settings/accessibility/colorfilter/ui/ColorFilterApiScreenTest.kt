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

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.Context
import android.hardware.display.ColorDisplayManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.view.accessibility.Flags
import androidx.test.core.app.ApplicationProvider
import com.android.settings.accessibility.colorfilter.data.ColorFilterDataStore
import com.android.settings.testutils.SettingsStoreRule
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedFlagCheckException
import com.android.settingslib.datastore.SettingsSecureStore
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Tests for [ColorFilterApiScreen]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterApiScreenTest {
    @get:Rule val settingsStoreRule = SettingsStoreRule()
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val defaultIntensity by lazy {
        ColorDisplayManager.getDefaultColorFilterIntensity(appContext)
    }
    private val shadowApplication = shadowOf(appContext as Application)
    private val preferenceScreenCreator = ColorFilterApiScreen()
    private val tester = ApiTester(preferenceScreenCreator)

    @Before
    fun setUp() {
        shadowApplication.grantPermissions(WRITE_SECURE_SETTINGS)
        SettingsSecureStore.get(appContext).setBoolean(ColorFilterDataStore.KEY_ENABLED, false)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun isFlagEnabled_flagOn_returnsTrue() {
        assertThat(preferenceScreenCreator.isFlagEnabled(appContext)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun isFlagEnabled_flagOff_returnsFalse() {
        assertThat(preferenceScreenCreator.isFlagEnabled(appContext)).isFalse()
    }

    @Test
    fun getFragmentClass_returnCorrectFragmentClass() {
        assertThat(preferenceScreenCreator.fragmentClass())
            .isEqualTo(ColorFilterFragment::class.java)
    }

    @Test
    fun enabledPreference_verifyMetadata() {
        val enabledPref =
            preferenceScreenCreator.preferences.firstOrNull {
                it.key == ColorFilterApiScreen.KEY_COLOR_FILTER_ENABLED
            }

        assertThat(enabledPref).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun setEnabled_flagOn_updatesDataStore() {
        tester.set(ColorFilterApiScreen.KEY_COLOR_FILTER_ENABLED, true)

        val retrievedValue = tester.get<Boolean>(ColorFilterApiScreen.KEY_COLOR_FILTER_ENABLED)

        assertThat(retrievedValue).isTrue()
        assertThat(
                ColorFilterDataStore(appContext).getBoolean(ColorFilterDataStore.PREF_KEY_ENABLED)
            )
            .isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun setEnabled_flagOff_throwsFailedFlagCheckException() {
        assertThrows(FailedFlagCheckException::class.java) {
            tester.set(ColorFilterApiScreen.KEY_COLOR_FILTER_ENABLED, true)
        }
    }

    @Test
    fun huePreference_verifyMetadata() {
        val huePref =
            preferenceScreenCreator.preferences.firstOrNull {
                it.key == ColorFilterApiScreen.KEY_COLOR_FILTER_HUE
            }

        assertThat(huePref).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun setHue_flagOn_updatesDataStore() {
        val testHue = 240
        tester.set(ColorFilterApiScreen.KEY_COLOR_FILTER_HUE, testHue)

        val retrievedHue = tester.get<Int>(ColorFilterApiScreen.KEY_COLOR_FILTER_HUE)

        assertThat(retrievedHue).isEqualTo(testHue)
        assertThat(ColorFilterDataStore(appContext).getInt(ColorFilterDataStore.PREF_KEY_HUE))
            .isEqualTo(testHue)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun setHue_flagOff_throwsFailedFlagCheckException() {
        assertThrows(FailedFlagCheckException::class.java) {
            val testHue = 240
            tester.set(ColorFilterApiScreen.KEY_COLOR_FILTER_HUE, testHue)
        }
    }

    @Test
    fun intensityPreference_verifyMetadata() {
        val intensityPref =
            preferenceScreenCreator.preferences.firstOrNull {
                it.key == ColorFilterApiScreen.KEY_COLOR_FILTER_INTENSITY
            }

        assertThat(intensityPref).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun setIntensity_flagOn_updatesDataStore() {
        val testIntensity = defaultIntensity + 10
        tester.set(ColorFilterApiScreen.KEY_COLOR_FILTER_INTENSITY, testIntensity)

        val retrievedIntensity = tester.get<Int>(ColorFilterApiScreen.KEY_COLOR_FILTER_INTENSITY)

        assertThat(retrievedIntensity).isEqualTo(testIntensity)
        assertThat(ColorFilterDataStore(appContext).getInt(ColorFilterDataStore.PREF_KEY_INTENSITY))
            .isEqualTo(testIntensity)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun setIntensity_flagOff_throwsFailedFlagCheckException() {
        assertThrows(FailedFlagCheckException::class.java) {
            val testIntensity = defaultIntensity + 10
            tester.set(ColorFilterApiScreen.KEY_COLOR_FILTER_INTENSITY, testIntensity)
        }
    }
}
