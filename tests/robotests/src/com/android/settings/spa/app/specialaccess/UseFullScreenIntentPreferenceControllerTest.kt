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

package com.android.settings.spa.app.specialaccess

import android.app.Activity
import android.content.Context
import androidx.preference.Preference
import com.android.settings.core.BasePreferenceController
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UseFullScreenIntentPreferenceControllerTest {

    private lateinit var context: Context
    private lateinit var controller: UseFullScreenIntentPreferenceController

    @Before
    fun setUp() {
        context = Robolectric.setupActivity(Activity::class.java)
        controller = UseFullScreenIntentPreferenceController(context, TEST_KEY)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun handlePreferenceTreeClick_correctKey_returnsTrue() {
        val preference = Preference(context).apply { key = TEST_KEY }

        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isTrue()
    }

    @Test
    fun handlePreferenceTreeClick_incorrectKey_returnsFalse() {
        val preference = Preference(context).apply { key = WRONG_KEY }

        val handled = controller.handlePreferenceTreeClick(preference)

        assertThat(handled).isFalse()
    }

    companion object {
        private const val TEST_KEY = "test_key"
        private const val WRONG_KEY = "wrong_key"
    }
}
