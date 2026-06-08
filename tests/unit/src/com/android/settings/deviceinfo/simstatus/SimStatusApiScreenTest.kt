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

package com.android.settings.deviceinfo.simstatus

import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.telephony.SubscriptionManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.network.telephony.TelephonyFeatureProvider
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.Parameters
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SimStatusApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = mock<Context>()
    private val mockSimStatusDialogRepository = mock<SimStatusDialogRepository>()
    private val mockSubscriptionManager = mock<SubscriptionManager>()
    private lateinit var featureFactory: FakeFeatureFactory

    private lateinit var tester: ApiTester

    @Before
    fun setUp() {
        val realContext = ApplicationProvider.getApplicationContext<Context>()
        val wrappedContext =
            object : android.content.ContextWrapper(realContext) {
                override fun getSystemService(name: String): Any? {
                    if (Context.TELEPHONY_SUBSCRIPTION_SERVICE == name)
                        return mockSubscriptionManager
                    return super.getSystemService(name)
                }

                override fun getSystemServiceName(serviceClass: Class<*>): String? {
                    if (SubscriptionManager::class.java == serviceClass)
                        return Context.TELEPHONY_SUBSCRIPTION_SERVICE
                    return super.getSystemServiceName(serviceClass)
                }
            }

        val mockSubInfo =
            mock<android.telephony.SubscriptionInfo> {
                on { simSlotIndex } doReturn 0
                on { displayName } doReturn "Test SIM"
            }
        whenever(mockSubscriptionManager.activeSubscriptionInfoList).thenReturn(listOf(mockSubInfo))

        featureFactory = FakeFeatureFactory.setupForTest()
        featureFactory.mTelephonyFeatureProvider =
            mock<TelephonyFeatureProvider> {
                on { simStatusDialogRepository } doReturn mockSimStatusDialogRepository
            }

        tester = ApiTester(SimStatusApiScreen(), wrappedContext)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getLaunchIntent_isNotNull() {
        val intent = tester.getLaunchIntent()
        assertThat(intent).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getServiceState_returnsValue() {
        val info =
            SimStatusDialogRepository.SimStatusDialogInfo(serviceState = SimServiceState.IN_SERVICE)
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<Int>(
                SimStatusApiScreen.KEY_SERVICE_STATE,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(SimServiceState.IN_SERVICE.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getSignalStrengthDbm_returnsValue() {
        val info = SimStatusDialogRepository.SimStatusDialogInfo(signalStrengthDbm = -82)
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<Int>(
                SimStatusApiScreen.KEY_SIGNAL_STRENGTH_DBM,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(-82)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getSignalStrengthAsu_returnsValue() {
        val info = SimStatusDialogRepository.SimStatusDialogInfo(signalStrengthAsu = 58)
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<Int>(
                SimStatusApiScreen.KEY_SIGNAL_STRENGTH_ASU,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(58)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getVoiceNetworkType_returnsValue() {
        val info =
            SimStatusDialogRepository.SimStatusDialogInfo(voiceNetworkType = SimNetworkType.LTE)
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_VOICE_NETWORK_TYPE,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(SimNetworkType.LTE.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getDataNetworkType_returnsValue() {
        val info =
            SimStatusDialogRepository.SimStatusDialogInfo(dataNetworkType = SimNetworkType.NR)
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_DATA_NETWORK_TYPE,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(SimNetworkType.NR.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getRoaming_returnsValue() {
        val info = SimStatusDialogRepository.SimStatusDialogInfo(isRoaming = true)
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<Boolean>(
                SimStatusApiScreen.KEY_ROAMING,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getIccid_returnsValue() {
        val info = SimStatusDialogRepository.SimStatusDialogInfo(iccid = "1234567890")
        whenever(mockSimStatusDialogRepository.simStatusDialogInfoBySlotFlow(any()))
            .thenReturn(flowOf(info))

        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_ICCID,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo("1234567890")
    }

    private companion object {
        private const val SLOT_INDEX = "0"
    }
}
