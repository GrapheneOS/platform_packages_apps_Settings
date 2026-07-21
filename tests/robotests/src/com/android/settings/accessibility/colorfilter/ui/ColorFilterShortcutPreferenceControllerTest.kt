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
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests for [ColorFilterShortcutPreferenceController]. */
@RunWith(RobolectricTestRunner::class)
class ColorFilterShortcutPreferenceControllerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var controller: ColorFilterShortcutPreferenceController

    @Before
    fun setUp() {
        controller = ColorFilterShortcutPreferenceController(context, KEY)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    companion object {
        private const val KEY = "color_filter_shortcut_key"
    }
}
