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
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settings.accessibility.AccessibilityFooterPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterFooterPreferenceController]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterFooterPreferenceControllerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val key = "color_filter_footer"
    private val controller = ColorFilterFooterPreferenceController(context, key)

    @Test
    fun displayPreference_setsFooterPreferenceSummaryAndContentDescription() {
        val screen = mock<PreferenceScreen>()
        val preference = AccessibilityFooterPreference(context).apply { setKey(key) }
        screen.stub {
            on { findPreference<AccessibilityFooterPreference>(any()) } doReturn preference
        }

        controller.displayPreference(screen)

        assertThat(preference.summary.toString())
            .isEqualTo(
                context.getString(R.string.accessibility_display_color_filter_preference_subtitle)
            )
        assertThat(preference.contentDescription.toString())
            .contains(context.getString(R.string.accessibility_color_filter_about_title))
        assertThat(preference.contentDescription.toString())
            .contains(
                context.getString(R.string.accessibility_display_color_filter_preference_subtitle)
            )
    }
}
