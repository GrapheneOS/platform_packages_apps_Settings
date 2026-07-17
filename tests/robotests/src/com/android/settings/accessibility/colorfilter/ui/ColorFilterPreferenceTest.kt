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
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.view.accessibility.Flags
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterPreference]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterPreferenceTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val preference = ColorFilterPreference()

    @Test
    fun key_returnsCorrectKey() {
        assertThat(preference.key).isEqualTo(ColorFilterPreference.KEY)
    }

    @Test
    fun purpose_returnsCorrectPurpose() {
        assertThat(preference.purpose).isEqualTo(R.string.color_filter_preference_purpose)
    }

    @Test
    fun title_returnsCorrectTitle() {
        assertThat(preference.title)
            .isEqualTo(R.string.accessibility_display_color_filter_preference_title)
    }

    @Test
    fun icon_returnsCorrectIcon() {
        assertThat(preference.icon).isEqualTo(R.drawable.ic_color_filter)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun isAvailable_flagEnabled_returnsTrue() {
        assertThat(preference.isAvailable(appContext)).isTrue()
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_COLOR_FILTER)
    fun isAvailable_flagDisabled_returnsFalse() {
        assertThat(preference.isAvailable(appContext)).isFalse()
    }

    @Test
    fun intent_returnsCorrectIntent() {
        val intent = preference.intent(appContext)
        assertThat(intent.action).isEqualTo(Settings.ACTION_ACCESSIBILITY_COLOR_FILTER_SETTINGS)
        assertThat(intent.`package`).isEqualTo(appContext.packageName)
    }
}
