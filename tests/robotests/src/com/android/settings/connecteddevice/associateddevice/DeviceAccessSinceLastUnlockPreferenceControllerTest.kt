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

package com.android.settings.connecteddevice.associateddevice

import android.content.Context
import android.security.authenticationpolicy.AuthenticationPolicyManager
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import androidx.test.core.app.ApplicationProvider

@RunWith(RobolectricTestRunner::class)
class DeviceAccessSinceLastUnlockPreferenceControllerTest {

    private val KEY = "test_key"
    private lateinit var context: Context

    @Mock
    private lateinit var authenticationPolicyManager: AuthenticationPolicyManager
    private lateinit var controller: DeviceAccessSinceLastUnlockPreferenceController

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        val appContext: Context = ApplicationProvider.getApplicationContext()
        context = spy(appContext)
        doReturn(authenticationPolicyManager).whenever(context).getSystemService(AuthenticationPolicyManager::class.java)
        controller = DeviceAccessSinceLastUnlockPreferenceController(context, KEY)
    }

    @Test
    fun getAvailabilityStatus_managerNotNull_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_managerNull_returnsUnsupported() {
        doReturn(null).whenever(context).getSystemService(AuthenticationPolicyManager::class.java)
        val testController = DeviceAccessSinceLastUnlockPreferenceController(context, KEY)
        assertThat(testController.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getSummary_5minutes_returns5minutesTemplate() {
        whenever(authenticationPolicyManager.getCrossDeviceLastStrongAuthenticationIntervalMinutes(any()))
            .thenReturn(5)
        assertThat(controller.summary)
            .isEqualTo(context.getString(R.string.device_access_since_last_unlock_summary, 5))
    }

    @Test
    fun getSummary_10minutes_returns10minutesTemplate() {
        whenever(authenticationPolicyManager.getCrossDeviceLastStrongAuthenticationIntervalMinutes(any()))
            .thenReturn(10)
        assertThat(controller.summary)
            .isEqualTo(context.getString(R.string.device_access_since_last_unlock_summary, 10))
    }

    @Test
    fun getSummary_defaultValue_returnsDefault10MinutesTemplate() {
        whenever(authenticationPolicyManager.getCrossDeviceLastStrongAuthenticationIntervalMinutes(any()))
            .thenReturn(0)
        assertThat(controller.summary)
            .isEqualTo(context.getString(R.string.device_access_since_last_unlock_summary, 10))
    }
}
