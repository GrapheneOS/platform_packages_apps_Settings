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

package com.android.settings.notification

import android.app.Application
import android.app.Flags
import android.app.StatusBarManager
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when` as whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class StatusBarDigitalAssistantCategoryPreferenceControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var statusBarManager: StatusBarManager
    private lateinit var controller: StatusBarDigitalAssistantCategoryPreferenceController
    private val KEY = "status_bar_digital_assistant_category"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        statusBarManager = mock(StatusBarManager::class.java)
        // Default to supported
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(true)

        shadowOf(context as Application)
            .setSystemService(Context.STATUS_BAR_SERVICE, statusBarManager)
        controller = StatusBarDigitalAssistantCategoryPreferenceController(context, KEY)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAvailabilityStatus_flagOnSupported_available() {
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(true)
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAvailabilityStatus_flagOnUnsupported_unsupported() {
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(false)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAvailabilityStatus_flagOffSupported_unsupported() {
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(true)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_AGENT_ICON)
    fun getAvailabilityStatus_flagOffUnsupported_unsupported() {
        whenever(statusBarManager.isAgentTaskFeatureSupported()).thenReturn(false)
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }
}
