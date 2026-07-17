/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.spa.network

import android.app.admin.DevicePolicyManager
import android.app.admin.DevicePolicyResourcesManager
import android.app.admin.EnforcingAdmin
import android.app.admin.PolicyEnforcementInfo
import android.app.admin.PolicyIdentifier
import android.app.admin.UnknownAuthority
import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.network.SatelliteRepository
import com.android.settings.network.telephony.AirplaneModeRepository
import com.android.settings.network.telephony.MobileDataRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class MobileDataSwitchPreferenceTest {
    @get:Rule val composeTestRule = createComposeRule()
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = spy(ApplicationProvider.getApplicationContext()) {}
    private val mockDevicePolicyManager = mock<DevicePolicyManager>()

    @Before
    fun setUp() {
        doReturn(mockDevicePolicyManager)
            .whenever(context)
            .getSystemService(DevicePolicyManager::class.java)
        val emptyPolicyState =
            mock<PolicyEnforcementInfo> {
                on { shouldShowEnforcingAdminDetails() } doReturn false
                on { allAdmins } doReturn emptyList()
            }
        whenever(
            mockDevicePolicyManager.getEnforcingAdminsForPolicy(
                any<PolicyIdentifier<*>>(),
                any<Int>(),
                any<Boolean>(),
            )
        ).thenReturn(emptyPolicyState)

        val mockResourcesManager =
            mock<DevicePolicyResourcesManager> {
                on { getString(any(), any()) } doReturn "Disabled by admin"
            }
        whenever(mockDevicePolicyManager.resources).thenReturn(mockResourcesManager)
    }

    private val mockMobileDataRepository =
        mock<MobileDataRepository> { on { isMobileDataEnabledFlow(any()) } doReturn emptyFlow() }

    private val mockSatelliteRepository =
        mock<SatelliteRepository> { on { getIsSessionStartedFlow() } doReturn flowOf(false) }

    private val mockAirplaneModeRepository =
        mock<AirplaneModeRepository> { on { airplaneModeChangedFlow() } doReturn flowOf(false) }

    @Test
    fun title_displayed() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {}
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_title))
            .assertIsDisplayed()
    }

    @Test
    fun summary_displayed() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {}
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_summary))
            .assertIsDisplayed()
    }

    @Test
    fun onClick_whenOff_turnedOn() {
        mockMobileDataRepository.stub {
            on { isMobileDataEnabledFlow(SUB_ID) } doReturn flowOf(false)
        }
        var newCheckedCalled: Boolean? = null
        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {
                    newCheckedCalled = it
                }
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_title))
            .performClick()

        assertThat(newCheckedCalled).isTrue()
    }

    @Test
    fun changeable_satelliteIsStarted_notEnabled() {
        mockMobileDataRepository.stub {
            on { isMobileDataEnabledFlow(SUB_ID) } doReturn flowOf(true)
        }

        mockSatelliteRepository.stub { on { getIsSessionStartedFlow() } doReturn flowOf(true) }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {}
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_title))
            .assertIsNotEnabled()
    }

    @Test
    fun changeable_satelliteIsNotStarted_Changeable_enabled() {
        mockMobileDataRepository.stub {
            on { isMobileDataEnabledFlow(SUB_ID) } doReturn flowOf(true)
        }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {}
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_title))
            .assertIsEnabled()
    }

    @Test
    fun changeable_airplaneModeOn_notEnabled() {
        mockMobileDataRepository.stub {
            on { isMobileDataEnabledFlow(SUB_ID) } doReturn flowOf(true)
        }
        mockAirplaneModeRepository.stub { on { airplaneModeChangedFlow() } doReturn flowOf(true) }

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {}
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_title))
            .assertIsNotEnabled()
    }

    @Test
    @EnableFlags(
        android.app.admin.flags.Flags.FLAG_POLICY_STREAMLINING,
        android.app.admin.flags.Flags.FLAG_POLICY_STREAMLINING_CELLULAR_DATA_USAGE,
    )
    fun changable_cellularDataUsagePolicyRestricted_notEnabled() {
        mockMobileDataRepository.stub {
            on { isMobileDataEnabledFlow(SUB_ID) } doReturn flowOf(false)
        }
        val enforcingAdmin =
            EnforcingAdmin(
                "pkg",
                UnknownAuthority.UNKNOWN_AUTHORITY,
                UserHandle.of(0),
                ComponentName("pkg", "cls"),
            )
        val policyState =
            mock<PolicyEnforcementInfo> {
                on { allAdmins } doReturn listOf(enforcingAdmin)
                on { isOnlyEnforcedBySystem } doReturn false
                on { mostImportantEnforcingAdmin } doReturn enforcingAdmin
                on { shouldShowEnforcingAdminDetails() } doReturn true
            }
        whenever(
            mockDevicePolicyManager.getEnforcingAdminsForPolicy(
                any<PolicyIdentifier<*>>(),
                any<Int>(),
                any<Boolean>(),
            )
        ).thenReturn(policyState)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MobileDataSwitchPreference(
                    SUB_ID,
                    mockMobileDataRepository,
                    mockSatelliteRepository,
                    mockAirplaneModeRepository,
                ) {}
            }
        }

        composeTestRule
            .onNodeWithText(context.getString(R.string.mobile_data_settings_title))
            .assertIsEnabled()

        composeTestRule.onNodeWithText("Disabled by admin").assertIsDisplayed()
    }

    private companion object {
        const val SUB_ID = 12
    }
}
