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

package com.android.settings.accessibility.colorfilter.data

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.testutils.SettingsStoreRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterDataStore]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterDataStoreTest {
    @get:Rule val settingsStoreRule = SettingsStoreRule()
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val dataStore = ColorFilterDataStore(appContext)

    @Test
    fun resourceArrays_haveSameSize() {
        val keys = appContext.resources.getStringArray(R.array.color_filter_mode_keys)
        val values = appContext.resources.getIntArray(R.array.color_filter_type_values)
        assertThat(keys.size).isEqualTo(values.size)
    }

    @Test
    fun getValue_modeRose_returnsTrueWhenColorIsRose() {
        setSecureColorFilter(buildColorFilterValue(COLOR_ROSE, TEST_INTENSITY_LOW))

        val isRose = dataStore.getValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)
        assertThat(isRose).isTrue()
    }

    @Test
    fun getValue_modeRose_returnsFalseWhenColorIsNotRose() {
        setSecureColorFilter(buildColorFilterValue(COLOR_BLUE, TEST_INTENSITY_LOW))

        val isRose = dataStore.getValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)
        assertThat(isRose).isFalse()
    }

    @Test
    fun getValue_baseColorZero_returnsFalseForModes() {
        setSecureColorFilter(buildColorFilterValue(0, TEST_INTENSITY_MID))

        val isBlue = dataStore.getValue(KEY_MODE_BLUE, Boolean::class.javaObjectType)
        assertThat(isBlue).isFalse()

        val isRose = dataStore.getValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)
        assertThat(isRose).isFalse()
    }

    @Test
    fun getColor_validKey_returnsOpaqueColor() {
        val color = dataStore.getColor(KEY_MODE_ROSE)
        assertThat(color).isEqualTo(COLOR_ROSE or ColorFilterDataStore.MASK_OPAQUE_ALPHA)
    }

    @Test
    fun getColor_invalidKey_returnsNull() {
        val color = dataStore.getColor(KEY_MODE_INVALID)
        assertThat(color).isNull()
    }

    @Test
    fun contains_validKey_returnsTrue() {
        assertThat(dataStore.contains(KEY_MODE_ROSE)).isTrue()
    }

    @Test
    fun contains_invalidKey_returnsFalse() {
        assertThat(dataStore.contains(KEY_MODE_INVALID)).isFalse()
    }

    @Test
    fun getDefaultValue_defaultKey_returnsTrue() {
        val isDefault = dataStore.getDefaultValue(KEY_MODE_BLUE, Boolean::class.javaObjectType)
        assertThat(isDefault).isTrue()
    }

    @Test
    fun getDefaultValue_nonDefaultKey_returnsFalse() {
        val isDefault = dataStore.getDefaultValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)
        assertThat(isDefault).isFalse()
    }

    @Test
    fun getDefaultValue_invalidKey_returnsNull() {
        val isDefault = dataStore.getDefaultValue(KEY_MODE_INVALID, Boolean::class.javaObjectType)
        assertThat(isDefault).isNull()
    }

    @Test
    fun getValue_invalidKey_returnsNull() {
        assertThat(dataStore.getValue(KEY_MODE_INVALID, Boolean::class.javaObjectType)).isNull()
    }

    @Test
    fun getValue_currentValueNull_returnsNull() {
        // Not setting any secure color filter value so currentValue is null
        assertThat(dataStore.getValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)).isNull()
    }

    @Test
    fun setValue_invalidKey_doesNotUpdateColorFilter() {
        setSecureColorFilter(COLOR_BLUE)
        dataStore.setValue(KEY_MODE_INVALID, Boolean::class.javaObjectType, true)

        val currentColor =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
            )
        assertThat(currentColor).isEqualTo(COLOR_BLUE)
    }

    @Test
    fun setValue_toFalse_doesNotSetColorFilterTo0IfItWasDifferentColor() {
        setSecureColorFilter(COLOR_ROSE)
        dataStore.setValue(KEY_MODE_BLUE, Boolean::class.javaObjectType, false)

        val currentColor =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
            )
        assertThat(currentColor).isEqualTo(COLOR_ROSE)
    }

    @Test
    fun setValue_withNonBooleanType_doesNotUpdateColorFilter() {
        setSecureColorFilter(0)
        dataStore.setValue(KEY_MODE_ROSE, String::class.javaObjectType, "true")

        val currentColor =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
            )
        assertThat(currentColor).isEqualTo(0)
    }

    @Test
    fun setValue_intensity_updatesColorFilterAlpha() {
        setSecureColorFilter(COLOR_RED)
        dataStore.setValue(
            ColorFilterDataStore.KEY_INTENSITY,
            Int::class.javaObjectType,
            TEST_INTENSITY_MID,
        )

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(getStoredIntensity(storedValue)).isEqualTo(TEST_INTENSITY_MID)
        // Regression Guardrail: Ensure KEY_INTENSITY remains a purely virtual DataStore key
        // backed by the alpha channel of ACCESSIBILITY_COLOR_FILTER, and is never directly
        // written into Settings.Secure as a standalone key.
        assertThat(
                Settings.Secure.getString(
                    appContext.contentResolver,
                    ColorFilterDataStore.KEY_INTENSITY,
                )
            )
            .isNull()
    }

    @Test
    fun setValue_intensityTooHigh_clampsToMax() {
        setSecureColorFilter(COLOR_RED)
        dataStore.setValue(ColorFilterDataStore.KEY_INTENSITY, Int::class.javaObjectType, 150)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(getStoredIntensity(storedValue)).isEqualTo(ColorFilterDataStore.MAX_INTENSITY)
    }

    @Test
    fun setValue_intensityTooLow_clampsToMin() {
        setSecureColorFilter(COLOR_RED)
        dataStore.setValue(ColorFilterDataStore.KEY_INTENSITY, Int::class.javaObjectType, 10)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(getStoredIntensity(storedValue)).isEqualTo(ColorFilterDataStore.MIN_INTENSITY)
    }

    @Test
    fun getValue_intensityTooHighInSettings_clampsToMax() {
        setSecureColorFilter(buildColorFilterValue(COLOR_RED, 150))

        val intensity =
            dataStore.getValue(ColorFilterDataStore.KEY_INTENSITY, Int::class.javaObjectType)
        assertThat(intensity).isEqualTo(ColorFilterDataStore.MAX_INTENSITY)
    }

    @Test
    fun getValue_intensityTooLowInSettings_clampsToMin() {
        setSecureColorFilter(buildColorFilterValue(COLOR_RED, 10))

        val intensity =
            dataStore.getValue(ColorFilterDataStore.KEY_INTENSITY, Int::class.javaObjectType)
        assertThat(intensity).isEqualTo(ColorFilterDataStore.MIN_INTENSITY)
    }

    @Test
    fun setValue_nullIntensity_resetsIntensityToDefaultInFilterValue() {
        setSecureColorFilter(buildColorFilterValue(COLOR_RED, TEST_INTENSITY_MID))

        dataStore.setValue(ColorFilterDataStore.KEY_INTENSITY, Int::class.javaObjectType, null)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                -1,
            )
        assertThat(getStoredIntensity(storedValue))
            .isEqualTo(ColorFilterDataStore.DEFAULT_INTENSITY)
    }

    @Test
    fun setValue_intensityWhenFilterUnset_preservesBaseColorZero() {
        dataStore.setValue(
            ColorFilterDataStore.KEY_INTENSITY,
            Int::class.javaObjectType,
            TEST_INTENSITY_MID,
        )

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                -1,
            )
        assertThat(storedValue and ColorFilterDataStore.MASK_RGB_COLOR).isEqualTo(0)
        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue).isEqualTo(240)
    }

    @Test
    fun setValue_mode_preservesExistingIntensity() {
        val initialIntensity = TEST_INTENSITY_MID
        setSecureColorFilter(buildColorFilterValue(COLOR_BLUE, initialIntensity))

        dataStore.setValue(KEY_MODE_ROSE, Boolean::class.javaObjectType, true)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(storedValue and ColorFilterDataStore.MASK_RGB_COLOR).isEqualTo(COLOR_ROSE)
        assertThat(getStoredIntensity(storedValue)).isEqualTo(initialIntensity)
    }

    @Test
    fun setValue_disableMode_preservesExistingIntensity() {
        val initialIntensity = TEST_INTENSITY_MID
        setSecureColorFilter(buildColorFilterValue(COLOR_ROSE, initialIntensity))

        dataStore.setValue(KEY_MODE_ROSE, Boolean::class.javaObjectType, false)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(storedValue and ColorFilterDataStore.MASK_RGB_COLOR).isEqualTo(0)
        assertThat(getStoredIntensity(storedValue)).isEqualTo(initialIntensity)
    }

    @Test
    fun getValue_hueRoseColor_returns330() {
        setSecureColorFilter(COLOR_ROSE)

        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue).isEqualTo(HUE_ROSE)
    }

    @Test
    fun setValue_hue330_storesRoseColor() {
        dataStore.setValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType, HUE_ROSE)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(getStoredBaseColor(storedValue)).isEqualTo(COLOR_ROSE)
    }

    @Test
    fun setValue_hue360_storesRedAndPreserves360() {
        dataStore.setValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType, HUE_RED_360)

        val storedValue =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                0,
            )
        assertThat(getStoredBaseColor(storedValue)).isEqualTo(COLOR_RED)

        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue).isEqualTo(HUE_RED_360)
    }

    @Test
    fun getValue_hue_whenBaseColorZero_returnsStoredHue() {
        dataStore.setValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType, 180)
        setSecureColorFilter(buildColorFilterValue(0, TEST_INTENSITY_MID))

        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue).isEqualTo(180)
    }

    @Test
    fun getValue_hue_whenBaseColorZeroAndNoStoredHue_returnsDefaultHue() {
        Settings.Secure.putString(appContext.contentResolver, ColorFilterDataStore.KEY_HUE, null)
        setSecureColorFilter(buildColorFilterValue(0, TEST_INTENSITY_MID))

        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue)
            .isEqualTo(
                dataStore.getDefaultValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
            )
    }

    @Test
    fun setValue_nullHue_removesHueKey() {
        dataStore.setValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType, HUE_ROSE)
        assertThat(
                Settings.Secure.getInt(appContext.contentResolver, ColorFilterDataStore.KEY_HUE, -1)
            )
            .isEqualTo(HUE_ROSE)

        dataStore.setValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType, null)
        assertThat(
                Settings.Secure.getInt(appContext.contentResolver, ColorFilterDataStore.KEY_HUE, -1)
            )
            .isEqualTo(-1)
    }

    @Test
    fun getValue_uninitialized_returnsNull() {
        Settings.Secure.putString(
            appContext.contentResolver,
            ColorFilterDataStore.KEY_COLOR_FILTER,
            null,
        )

        val intensity =
            dataStore.getValue(ColorFilterDataStore.KEY_INTENSITY, Int::class.javaObjectType)
        assertThat(intensity).isNull()

        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue).isNull()

        val isBlue = dataStore.getValue(KEY_MODE_BLUE, Boolean::class.javaObjectType)
        assertThat(isBlue).isNull()
    }

    @Test
    fun onKeyChanged_externalColorFilterChange_staleHueIgnored() {
        dataStore.setValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType, HUE_ROSE)

        assertThat(
                Settings.Secure.getInt(appContext.contentResolver, ColorFilterDataStore.KEY_HUE, -1)
            )
            .isEqualTo(HUE_ROSE)

        setSecureColorFilter(COLOR_BLUE)

        val storedHue =
            Settings.Secure.getInt(appContext.contentResolver, ColorFilterDataStore.KEY_HUE, -1)
        assertThat(storedHue).isEqualTo(HUE_ROSE)

        val hue = dataStore.getValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
        assertThat(hue).isEqualTo(240) // Blue hue is 240
    }

    @Test
    fun setValue_nullEnabled_removesKey() {
        dataStore.setValue(ColorFilterDataStore.KEY_ENABLED, Boolean::class.javaObjectType, true)
        assertThat(
                Settings.Secure.getInt(
                    appContext.contentResolver,
                    ColorFilterDataStore.KEY_ENABLED,
                    -1,
                )
            )
            .isEqualTo(1)

        dataStore.setValue(ColorFilterDataStore.KEY_ENABLED, Boolean::class.javaObjectType, null)
        assertThat(
                Settings.Secure.getInt(
                    appContext.contentResolver,
                    ColorFilterDataStore.KEY_ENABLED,
                    -1,
                )
            )
            .isEqualTo(-1)
    }

    @Test
    fun contains_systemKeys_returnsTrue() {
        assertThat(dataStore.contains(ColorFilterDataStore.KEY_ENABLED)).isTrue()
        assertThat(dataStore.contains(ColorFilterDataStore.KEY_INTENSITY)).isTrue()
        assertThat(dataStore.contains(ColorFilterDataStore.KEY_HUE)).isTrue()
    }

    @Test
    fun getDefaultValue_systemKeys_returnsExpectedType() {
        assertThat(
                dataStore.getDefaultValue(
                    ColorFilterDataStore.KEY_ENABLED,
                    Boolean::class.javaObjectType,
                )
            )
            .isNotNull()
        assertThat(
                dataStore.getDefaultValue(
                    ColorFilterDataStore.KEY_INTENSITY,
                    Int::class.javaObjectType,
                )
            )
            .isNotNull()
        assertThat(
                dataStore.getDefaultValue(ColorFilterDataStore.KEY_HUE, Int::class.javaObjectType)
            )
            .isNotNull()
    }

    @Test
    fun getValue_enabledKey_returnsFalseByDefault() {
        assertThat(
                dataStore.getValue(ColorFilterDataStore.KEY_ENABLED, Boolean::class.javaObjectType)
            )
            .isFalse()
    }

    @Test
    fun getValue_enabledKey_returnsTrueWhenEnabled() {
        Settings.Secure.putInt(appContext.contentResolver, ColorFilterDataStore.KEY_ENABLED, 1)
        assertThat(
                dataStore.getValue(ColorFilterDataStore.KEY_ENABLED, Boolean::class.javaObjectType)
            )
            .isTrue()
    }

    @Test
    fun setValue_enabledKey_updatesSetting() {
        dataStore.setValue(ColorFilterDataStore.KEY_ENABLED, Boolean::class.javaObjectType, true)
        val enabled =
            Settings.Secure.getInt(appContext.contentResolver, ColorFilterDataStore.KEY_ENABLED, -1)
        assertThat(enabled).isEqualTo(1)
    }

    @Test
    fun onKeyChanged_keyEnabled_handlesChange() {
        Settings.Secure.putInt(appContext.contentResolver, ColorFilterDataStore.KEY_ENABLED, 1)
        dataStore.onKeyChanged(ColorFilterDataStore.KEY_ENABLED, 0)
    }

    @Test
    fun onKeyChanged_keyColorFilter_handlesChange() {
        setSecureColorFilter(buildColorFilterValue(0, TEST_INTENSITY_MID))
        dataStore.onKeyChanged(ColorFilterDataStore.KEY_COLOR_FILTER, 0)

        setSecureColorFilter(buildColorFilterValue(COLOR_ROSE, TEST_INTENSITY_MID))
        dataStore.onKeyChanged(ColorFilterDataStore.KEY_COLOR_FILTER, 0)

        setSecureColorFilter(buildColorFilterValue(COLOR_BLUE, TEST_INTENSITY_LOW))
        dataStore.onKeyChanged(ColorFilterDataStore.KEY_COLOR_FILTER, 0)
    }

    @Test
    fun setValue_modeToNull_disablesMode() {
        setSecureColorFilter(COLOR_BLUE)
        dataStore.setValue(KEY_MODE_BLUE, Boolean::class.javaObjectType, null)
        val currentColor =
            Settings.Secure.getInt(
                appContext.contentResolver,
                ColorFilterDataStore.KEY_COLOR_FILTER,
                -1,
            )
        assertThat(currentColor and ColorFilterDataStore.MASK_RGB_COLOR).isEqualTo(0)
    }

    private fun setSecureColorFilter(value: Int) {
        Settings.Secure.putInt(
            appContext.contentResolver,
            ColorFilterDataStore.KEY_COLOR_FILTER,
            value,
        )
    }

    private fun buildColorFilterValue(baseColor: Int, intensity: Int = 0): Int =
        ((intensity and ColorFilterDataStore.MASK_ALPHA_CHANNEL) shl
            ColorFilterDataStore.SHIFT_ALPHA) or (baseColor and ColorFilterDataStore.MASK_RGB_COLOR)

    private fun getStoredBaseColor(storedValue: Int): Int =
        storedValue and ColorFilterDataStore.MASK_RGB_COLOR

    private fun getStoredIntensity(storedValue: Int): Int =
        (storedValue ushr ColorFilterDataStore.SHIFT_ALPHA) and
            ColorFilterDataStore.MASK_ALPHA_CHANNEL

    companion object {
        private const val COLOR_ROSE = 0x00ff0080
        private const val COLOR_BLUE = 0x000000ff
        private const val COLOR_RED = 0x00ff0000

        private const val KEY_MODE_ROSE = "color_filter_mode_rose"
        private const val KEY_MODE_BLUE = "color_filter_mode_blue"
        private const val KEY_MODE_INVALID = "invalid_key"

        private const val HUE_ROSE = 330
        private const val HUE_RED_360 = 360

        private const val TEST_INTENSITY_LOW = 20
        private const val TEST_INTENSITY_MID = 50
    }
}
