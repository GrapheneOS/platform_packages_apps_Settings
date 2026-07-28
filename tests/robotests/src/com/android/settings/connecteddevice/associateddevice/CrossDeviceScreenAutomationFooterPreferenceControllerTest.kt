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
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.spy
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrossDeviceScreenAutomationFooterPreferenceControllerTest {
    private val KEY = "test_key"
    private lateinit var context: Context

    @Mock
    private lateinit var authenticationPolicyManager: AuthenticationPolicyManager
    private lateinit var controller: CrossDeviceScreenAutomationFooterPreferenceController

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        val appContext: Context = ApplicationProvider.getApplicationContext()
        context = spy(appContext)
        doReturn(authenticationPolicyManager).`when`(context).getSystemService(
            AuthenticationPolicyManager::class.java)
        controller = CrossDeviceScreenAutomationFooterPreferenceController(
            context, KEY)
    }

    @Test
    fun getAvailabilityStatus_managerNotNull_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_managerNull_returnsUnsupported() {
        doReturn(null).`when`(context).getSystemService(AuthenticationPolicyManager::class.java)
        val testController = CrossDeviceScreenAutomationFooterPreferenceController(context, KEY)
        assertThat(testController.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun updateState_setsSpannableTitle() {
        val preference = Preference(context)
        controller.updateState(preference)
        assertThat(preference.order).isEqualTo(2)
        assertThat(preference.title).isNotNull()
        assertThat(preference.title.toString()).contains(
            "Cross-device screen automation")
    }
}
