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

import android.app.settings.SettingsEnums
import android.content.Context
import androidx.fragment.app.FragmentFactory
import androidx.fragment.app.testing.FragmentScenario
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterFragment]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterFragmentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var fragScenario: FragmentScenario<ColorFilterFragment>? = null
    private var fragment: ColorFilterFragment? = null

    @Before
    fun setUp() {
        fragScenario =
            FragmentScenario.launch(
                    ColorFilterFragment::class.java,
                    /* fragArgs= */ null,
                    androidx.appcompat.R.style.Theme_AppCompat,
                    null as FragmentFactory?,
                )
                .moveToState(Lifecycle.State.RESUMED)
        fragScenario!!.onFragment { frag -> fragment = frag }
    }

    @After
    fun tearDown() {
        fragScenario?.close()
    }

    @Test
    fun onViewCreated_setsAccessibilityPaneTitle() {
        val rootView = fragment?.activity?.window?.peekDecorView()
        assertThat(rootView?.accessibilityPaneTitle)
            .isEqualTo(
                context.getString(R.string.accessibility_display_color_filter_preference_title)
            )
    }

    @Test
    fun getMetricsCategory_returnsColorFiltersSettings() {
        assertThat(fragment?.getMetricsCategory())
            .isEqualTo(SettingsEnums.ACCESSIBILITY_COLOR_FILTER_SETTINGS)
    }

    @Test
    fun getPreferenceScreenResId_returnsColorFilterSettingsResId() {
        assertThat(TestFragment().testGetPreferenceScreenResId())
            .isEqualTo(R.xml.color_filter_settings)
    }

    private class TestFragment : ColorFilterFragment() {
        fun testGetPreferenceScreenResId(): Int = getPreferenceScreenResId()
    }
}
