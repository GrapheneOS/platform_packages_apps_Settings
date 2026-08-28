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

package com.android.settings.personalcontext

import android.content.Context
import android.content.res.Resources
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.service.personalcontext.Flags
import android.service.personalcontext.PersonalContextManager
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TopLevelPersonalContextPreferenceControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context = mock<Context>()
    private val manager = mock<PersonalContextManager>()
    private val res = mock<Resources>()
    private lateinit var controller: TopLevelPersonalContextPreferenceController

    @Before
    fun setUp() {
        context.stub {
            on { getSystemService(PersonalContextManager::class.java) } doReturn manager
            on { resources } doReturn res
        }
        res.stub {
            on {
                getBoolean(com.android.internal.R.bool.config_enablePersonalContextManagerService)
            } doReturn true
            on {
                getBoolean(com.android.settings.R.bool.config_personalContextSystemSettings)
            } doReturn true
        }
        controller = TopLevelPersonalContextPreferenceController(context, "test_key")
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getAvailabilityStatus_flagEnabled_returnsAvailable() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE)
    }

    @Test
    @DisableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getAvailabilityStatus_flagDisabled_returnsUnsupportedOnDevice() {
        assertThat(controller.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getAvailabilityStatus_flagEnabledButServiceUnavailable_returnsUnsupportedOnDevice() {
        res.stub {
            on {
                getBoolean(com.android.internal.R.bool.config_enablePersonalContextManagerService)
            } doReturn false
        }
        assertThat(controller.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_TOP_LEVEL_SETTING)
    fun getAvailabilityStatus_systemSettingsDisabled_returnsUnsupportedOnDevice() {
        res.stub {
            on {
                getBoolean(com.android.settings.R.bool.config_personalContextSystemSettings)
            } doReturn false
        }
        assertThat(controller.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }
}
