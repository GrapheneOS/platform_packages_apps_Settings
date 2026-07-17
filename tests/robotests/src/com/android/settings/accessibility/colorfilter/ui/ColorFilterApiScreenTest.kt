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
import android.view.accessibility.Flags
import androidx.test.core.app.ApplicationProvider
import com.android.settings.testutils.SettingsStoreRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterApiScreen]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterApiScreenTest {
    @get:Rule val settingsStoreRule = SettingsStoreRule()
    @get:Rule val setFlagsRule = SetFlagsRule()
    private val appContext: Context = ApplicationProvider.getApplicationContext()
    private val preferenceScreenCreator = ColorFilterApiScreen()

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
}
