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

import android.companion.AssociationInfo
import android.companion.CompanionDeviceManager
import android.content.Context
import android.security.authenticationpolicy.AuthenticationPolicyManager
import androidx.preference.Preference
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE
import com.google.common.truth.Truth.assertThat
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.spy
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@EnableFlags(android.companion.Flags.FLAG_TRUST_PAIRING)
class CrossDeviceScreenAutomationFooterPreferenceControllerTest {
    @get:Rule
    val setFlagsRule = SetFlagsRule()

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
    fun getAvailabilityStatus_managerNotNull_hasScreenAutomation_returnsAvailable() {
        controller.init(createAssociationInfo(intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)))
        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    fun getAvailabilityStatus_managerNotNull_noScreenAutomation_returnsUnsupported() {
        controller.init(createAssociationInfo(intArrayOf(CompanionDeviceManager.TRUST_TYPE_PROACTIVE_ASSISTANCE)))
        assertThat(controller.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    @Test
    fun getAvailabilityStatus_managerNull_returnsUnsupported() {
        doReturn(null).`when`(context).getSystemService(AuthenticationPolicyManager::class.java)
        val testController = CrossDeviceScreenAutomationFooterPreferenceController(context, KEY)
        testController.init(createAssociationInfo(intArrayOf(CompanionDeviceManager.TRUST_TYPE_SCREEN_AUTOMATION)))
        assertThat(testController.availabilityStatus).isEqualTo(UNSUPPORTED_ON_DEVICE)
    }

    private fun createAssociationInfo(requestedTrustTypes: IntArray): AssociationInfo {
        return AssociationInfo.Builder(1, 0, "com.android.settings")
            .setDisplayName("Device")
            .setRequestedTrustTypes(requestedTrustTypes)
            .build()
    }

    @Test
    fun updateState_setsSpannableTitle() {
        val preference = Preference(context)
        controller.updateState(preference)
        assertThat(preference.title).isNotNull()
        assertThat(preference.title.toString()).contains(
            "Cross-device screen automation")
    }
}
