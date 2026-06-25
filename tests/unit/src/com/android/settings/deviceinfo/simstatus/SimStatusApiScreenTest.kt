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
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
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
import org.mockito.kotlin.stub

@RunWith(AndroidJUnit4::class)
class SimStatusApiScreenTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val context: Context = mock<Context>()
    private val mockSimStatusDialogRepository = mock<SimStatusDialogRepository>()
    private val mockSubscriptionManager = mock<SubscriptionManager>()
    private val mockTelephonyManager = mock<TelephonyManager>()
    private val mockTelephonyManagerForSub = mock<TelephonyManager>()
    private val mockSubInfo = mock<SubscriptionInfo>()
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
                    if (Context.TELEPHONY_SERVICE == name) return mockTelephonyManager
                    return super.getSystemService(name)
                }

                override fun getSystemServiceName(serviceClass: Class<*>): String? {
                    if (SubscriptionManager::class.java == serviceClass)
                        return Context.TELEPHONY_SUBSCRIPTION_SERVICE
                    if (TelephonyManager::class.java == serviceClass)
                        return Context.TELEPHONY_SERVICE
                    return super.getSystemServiceName(serviceClass)
                }
            }

        mockSubInfo.stub {
            on { simSlotIndex } doReturn 0
            on { subscriptionId } doReturn 1
            on { displayName } doReturn "Test SIM"
            on { carrierName } doReturn "Test Carrier"
            on { mccString } doReturn "310"
        }

        mockSubscriptionManager.stub {
            on { activeSubscriptionInfoList } doReturn listOf(mockSubInfo)
            on { getActiveSubscriptionInfoForSimSlotIndex(0) } doReturn mockSubInfo
            on { getPhoneNumber(1) } doReturn "1234567890"
        }

        mockTelephonyManager.stub {
            on { createForSubscriptionId(any()) } doReturn mockTelephonyManagerForSub
        }
        mockTelephonyManagerForSub.stub {
            on { dataState } doReturn TelephonyManager.DATA_CONNECTED
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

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
        mockSimStatusDialogRepository.stub {
            on { simStatusDialogInfoBySlotFlow(any()) } doReturn flowOf(info)
        }

        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_ICCID,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo("1234567890")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getNetworkProvider_returnsCarrierName() {
        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_NETWORK_PROVIDER,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo("Test Carrier")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getNetworkProvider_nullSubInfo_returnsDefault() {
        mockSubscriptionManager.stub {
            on { getActiveSubscriptionInfoForSimSlotIndex(0) } doReturn null
        }

        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_NETWORK_PROVIDER,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        val targetContext = ApplicationProvider.getApplicationContext<Context>()

        // Use getIdentifier to avoid resource ID mismatch between the test APK and target APK
        // at runtime (e.g. static R.string IDs can map to different resources in the test context).
        val resId =
            targetContext.resources.getIdentifier(
                "device_info_default",
                "string",
                targetContext.packageName,
            )
        val defaultString = targetContext.getString(resId)
        assertThat(result).isEqualTo(defaultString)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getPhoneNumber_returnsFormattedNumber() {
        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_PHONE_NUMBER,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).contains("123")
        assertThat(result).contains("456")
        assertThat(result).contains("7890")
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q4)
    fun getPhoneNumber_nullSubscriptionInfo_returnsEmptyString() {
        mockSubscriptionManager.stub {
            on { getActiveSubscriptionInfoForSimSlotIndex(0) } doReturn null
        }

        val result =
            tester.get<String>(
                SimStatusApiScreen.KEY_PHONE_NUMBER,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEmpty()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getMobileNetworkState_connected_returnsConnectedValue() {
        mockTelephonyManagerForSub.stub {
            on { dataState } doReturn TelephonyManager.DATA_CONNECTED
        }

        val result =
            tester.get<Int>(
                SimStatusApiScreen.KEY_MOBILE_NETWORK_STATE,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(SimDataState.CONNECTED.asApiValue)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getMobileNetworkState_disconnected_returnsDisconnectedValue() {
        mockTelephonyManagerForSub.stub {
            on { dataState } doReturn TelephonyManager.DATA_DISCONNECTED
        }

        val result =
            tester.get<Int>(
                SimStatusApiScreen.KEY_MOBILE_NETWORK_STATE,
                Parameters(SimStatusApiScreen.PARAM_SLOT_INDEX to SLOT_INDEX),
            )
        assertThat(result).isEqualTo(SimDataState.DISCONNECTED.asApiValue)
    }

    private companion object {
        private const val SLOT_INDEX = "0"
    }
}
