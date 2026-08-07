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

package com.android.settings.display

import android.content.Context
import android.provider.Settings
import android.view.Display
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import com.android.internal.display.RefreshRateSettingsUtils.DEFAULT_REFRESH_RATE
import com.android.settings.R
import com.android.settings.testutils.inflateViewHolder
import com.android.settings.testutils.shadow.SettingsShadowResources
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.preference.createAndBindWidget
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SettingsShadowResources::class])
class PeakRefreshRateSwitchPreferenceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var preference: PeakRefreshRateSwitchPreference
    private lateinit var closeable: AutoCloseable

    @Before
    fun setUp() {
        closeable = MockitoAnnotations.openMocks(this)
        preference = PeakRefreshRateSwitchPreference()
    }

    @After
    fun tearDown() {
        closeable.close()
        SettingsShadowResources.reset()
    }

    @Test
    fun isAvailable_configShowSmoothDisplayFalse_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_show_smooth_display, false)
        setupHighestRefreshRate(120f)

        assertThat(preference.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_highestRefreshRateIsDefault_returnsFalse() {
        SettingsShadowResources.overrideResource(R.bool.config_show_smooth_display, true)
        setupHighestRefreshRate(DEFAULT_REFRESH_RATE)

        assertThat(preference.isAvailable(context)).isFalse()
    }

    @Test
    fun isAvailable_highestRefreshRateGreaterThanDefault_returnsTrue() {
        SettingsShadowResources.overrideResource(R.bool.config_show_smooth_display, true)
        setupHighestRefreshRate(120f)

        assertThat(preference.isAvailable(context)).isTrue()
    }

    @Test
    fun getSummary_returnsFormattedSummary() {
        setupHighestRefreshRate(90f)

        val expectedSummary = context.getString(R.string.peak_refresh_rate_summary, 90)
        assertThat(preference.getSummary(context)).isEqualTo(expectedSummary)
    }

    @Test
    fun performClick_switchOn_writesPositiveInfinity() {
        setupHighestRefreshRate(120f)
        getStorage().setBoolean(PeakRefreshRateSwitchPreference.STORAGE_KEY, false)

        val preferenceWidget = createWidget()
        assertThat(preferenceWidget.isChecked).isFalse()

        preferenceWidget.performClick()

        assertThat(preferenceWidget.isChecked).isTrue()
        val value =
            Settings.System.getFloat(
                context.contentResolver,
                PeakRefreshRateSwitchPreference.STORAGE_KEY,
            )
        assertThat(value).isPositiveInfinity()
    }

    @Test
    fun performClick_switchOff_writesDefaultRefreshRate() {
        setupHighestRefreshRate(120f)
        getStorage().setBoolean(PeakRefreshRateSwitchPreference.STORAGE_KEY, true)

        val preferenceWidget = createWidget()
        assertThat(preferenceWidget.isChecked).isTrue()

        preferenceWidget.performClick()

        assertThat(preferenceWidget.isChecked).isFalse()
        val value =
            Settings.System.getFloat(
                context.contentResolver,
                PeakRefreshRateSwitchPreference.STORAGE_KEY,
            )
        assertThat(value).isEqualTo(DEFAULT_REFRESH_RATE)
    }

    @Test
    fun isChecked_storeEmpty_defaultPeakRefreshRateEqual_returnsTrue() {
        setupHighestRefreshRate(120f)
        Settings.System.putString(
            context.contentResolver,
            PeakRefreshRateSwitchPreference.STORAGE_KEY,
            null,
        )

        SettingsShadowResources.overrideResource(
            com.android.internal.R.integer.config_defaultPeakRefreshRate,
            120,
        )

        val preferenceWidget = createWidget()
        assertThat(preferenceWidget.isChecked).isTrue()
    }

    @Test
    fun isChecked_storeEmpty_defaultPeakRefreshRateLower_returnsFalse() {
        setupHighestRefreshRate(120f)
        Settings.System.putString(
            context.contentResolver,
            PeakRefreshRateSwitchPreference.STORAGE_KEY,
            null,
        )

        SettingsShadowResources.overrideResource(
            com.android.internal.R.integer.config_defaultPeakRefreshRate,
            60,
        )

        val preferenceWidget = createWidget()
        assertThat(preferenceWidget.isChecked).isFalse()
    }

    @Test
    fun isChecked_storeEmpty_defaultPeakRefreshRateLarger_returnsTrue() {
        setupHighestRefreshRate(120f)
        Settings.System.putString(
            context.contentResolver,
            PeakRefreshRateSwitchPreference.STORAGE_KEY,
            null,
        )

        SettingsShadowResources.overrideResource(
            com.android.internal.R.integer.config_defaultPeakRefreshRate,
            140,
        )

        val preferenceWidget = createWidget()
        assertThat(preferenceWidget.isChecked).isTrue()
    }

    private fun setupHighestRefreshRate(rate: Float) {
        val mode =
            Display.Mode(
                /* modeId = */ 1,
                /* width = */ 1080,
                /* height = */ 2400,
                /* refreshRate = */ rate,
            )
        ShadowDisplayManager.setSupportedModes(Display.DEFAULT_DISPLAY, mode)
    }

    private fun createWidget(): SwitchPreferenceCompat =
        preference.createAndBindWidget<SwitchPreferenceCompat>(context).apply {
            inflateViewHolder()
        }

    private fun getStorage(): KeyValueStore = preference.storage(context)
}
