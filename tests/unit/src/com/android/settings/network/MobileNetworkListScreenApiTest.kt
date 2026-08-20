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

package com.android.settings.network

import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.telephony.SubscriptionInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.network.telephony.SubscriptionSettingsRepository
import com.android.settings.network.telephony.TelephonyFeatureProvider
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settingslib.metadata.preferencesapi.PreferencesApiScreen.Companion.APP_FUNCTION_MOBILE_DATA
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class MobileNetworkListScreenApiTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var tester: ApiTester
    private lateinit var featureFactory: FakeFeatureFactory
    private lateinit var subRepository: SubscriptionSettingsRepository

    @Before
    fun setUp() = runTest {
        featureFactory = FakeFeatureFactory.setupForTest()
        val telephonyFeatureProvider = mock(TelephonyFeatureProvider::class.java)
        featureFactory.mTelephonyFeatureProvider = telephonyFeatureProvider
        subRepository = mock(SubscriptionSettingsRepository::class.java)
        whenever(telephonyFeatureProvider.subscriptionRepository).thenReturn(subRepository)

        val mobileNetworkListScreenApi = MobileNetworkListScreenApi()
        tester = ApiTester(mobileNetworkListScreenApi)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    fun getScreenTags_containsAppFunctionMobileData() {
        assertThat(tester.getScreenTags()).contains(APP_FUNCTION_MOBILE_DATA)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimCalls_get_returnsSubId() = runTest {
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))
        whenever(subRepository.defaultVoiceSubscriptionId).thenReturn(subId1)

        assertThat(tester.get<Int>(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_CALLS))
            .isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimCalls_setValidSubId_setsDefaultVoiceSubscriptionId() = runTest {
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))
        whenever(subRepository.defaultVoiceSubscriptionId).thenReturn(subId1)

        tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_CALLS, subId1)

        verify(subRepository).setDefaultVoiceSubscriptionId(subId1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimCalls_setInvalidSubId_setsDefaultVoiceSubscriptionId() = runTest {
        val inputSubId = -1
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))
        whenever(subRepository.defaultVoiceSubscriptionId).thenReturn(subId1)

        tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_CALLS, inputSubId)

        verify(subRepository).setDefaultVoiceSubscriptionId(inputSubId)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimCalls_setButPreconditionFails_throwsException() = runTest {
        val subId1 = 1
        val subInfo1 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1))
        whenever(subRepository.visibleActiveSubscriptionInfoList).thenReturn(listOf(subInfo1))
        whenever(subRepository.defaultVoiceSubscriptionId).thenReturn(subId1)

        assertThrows(FailedPreconditionException::class.java) {
            tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_CALLS, subId1)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimTexts_get_returnsSubId() = runTest {
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))
        whenever(subRepository.defaultSmsSubscriptionId).thenReturn(subId1)

        assertThat(tester.get<Int>(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_TEXTS))
            .isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimTexts_setValidSubId_setsDefaultSmsSubscriptionId() = runTest {
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))

        tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_TEXTS, subId1)

        verify(subRepository).setDefaultSmsSubscriptionId(subId1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimTexts_setButPreconditionFails_throwsException() = runTest {
        val subId1 = 1
        val subInfo1 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1))
        whenever(subRepository.visibleActiveSubscriptionInfoList).thenReturn(listOf(subInfo1))

        assertThrows(FailedPreconditionException::class.java) {
            tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_TEXTS, subId1)
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimMobileData_get_returnsSubId() = runTest {
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))
        whenever(subRepository.defaultDataSubscriptionId).thenReturn(subId1)

        assertThat(tester.get<Int>(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_MOBILE_DATA))
            .isEqualTo(1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimMobileData_setValidSubId_setsDefaultDataSubscriptionId() = runTest {
        val subId1 = 1
        val subId2 = 2
        val subInfo1 = mock(SubscriptionInfo::class.java)
        val subInfo2 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subInfo2.subscriptionId).thenReturn(subId2)
        whenever(subInfo2.displayName).thenReturn("test2")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1, subId2))
        whenever(subRepository.visibleActiveSubscriptionInfoList)
            .thenReturn(listOf(subInfo1, subInfo2))

        tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_MOBILE_DATA, subId1)

        verify(subRepository).setDefaultDataSubscriptionId(subId1)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun primarySimMobileData_setButPreconditionFails_throwsException() = runTest {
        val subId1 = 1
        val subInfo1 = mock(SubscriptionInfo::class.java)

        whenever(subInfo1.subscriptionId).thenReturn(subId1)
        whenever(subInfo1.displayName).thenReturn("test1")
        whenever(subRepository.activeSubscriptionIdList).thenReturn(intArrayOf(subId1))
        whenever(subRepository.visibleActiveSubscriptionInfoList).thenReturn(listOf(subInfo1))

        assertThrows(FailedPreconditionException::class.java) {
            tester.set(MobileNetworkListScreenApi.PRF_KEY_PRIMARY_SIM_MOBILE_DATA, subId1)
        }
    }
}
