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
        setSecureColorFilter(COLOR_ROSE)

        val isRose = dataStore.getValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)
        assertThat(isRose).isTrue()
    }

    @Test
    fun getValue_modeRose_returnsFalseWhenColorIsNotRose() {
        setSecureColorFilter(COLOR_BLUE)

        val isRose = dataStore.getValue(KEY_MODE_ROSE, Boolean::class.javaObjectType)
        assertThat(isRose).isFalse()
    }

    @Test
    fun getValue_baseColorZero_returnsFalseForModes() {
        setSecureColorFilter(0)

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

    private fun setSecureColorFilter(value: Int) {
        Settings.Secure.putInt(
            appContext.contentResolver,
            ColorFilterDataStore.KEY_COLOR_FILTER,
            value,
        )
    }

    companion object {
        private const val COLOR_ROSE = 0x00ff0080
        private const val COLOR_BLUE = 0x000000ff

        private const val KEY_MODE_ROSE = "color_filter_mode_rose"
        private const val KEY_MODE_BLUE = "color_filter_mode_blue"
        private const val KEY_MODE_INVALID = "invalid_key"
    }
}
