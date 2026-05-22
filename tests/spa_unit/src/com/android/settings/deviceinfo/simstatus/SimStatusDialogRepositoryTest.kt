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

package com.android.settings.deviceinfo.simstatus

import android.content.Context
import android.telephony.CarrierConfigManager
import android.telephony.ServiceState
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.deviceinfo.simstatus.SimStatusDialogRepository.SimStatusDialogInfo
import com.android.settings.network.telephony.CarrierConfigRepository
import com.android.settings.network.telephony.SimSlotRepository
import com.android.settings.network.telephony.ims.ImsMmTelRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class SimStatusDialogRepositoryTest {

    private val mockTelephonyManager = mock<TelephonyManager>()
    private val mockTelephonyManagerForSub = mock<TelephonyManager>()

    private val context: Context = mock<Context>()

    private val mockSimSlotRepository = mock<SimSlotRepository>()

    private val mockSignalStrengthRepository = mock<SignalStrengthRepository>()

    private val mockImsMmTelRepository = mock<ImsMmTelRepository>()

    private val mockServiceState = mock<ServiceState>()

    private val mockDisplayInfo = mock<TelephonyDisplayInfo>()

    private lateinit var controller: SimStatusDialogRepository

    @Before
    fun setUp() {
        CarrierConfigRepository.resetForTest()

        whenever(context.getSystemService(TelephonyManager::class.java))
            .thenReturn(mockTelephonyManager)
        whenever(mockTelephonyManager.createForSubscriptionId(SUB_ID))
            .thenReturn(mockTelephonyManagerForSub)
        whenever(mockTelephonyManagerForSub.voiceNetworkType)
            .thenReturn(TelephonyManager.NETWORK_TYPE_LTE)
        whenever(mockTelephonyManagerForSub.dataNetworkType)
            .thenReturn(TelephonyManager.NETWORK_TYPE_LTE)
        whenever(mockTelephonyManagerForSub.simSerialNumber).thenReturn("1234567890")

        whenever(mockSimSlotRepository.subIdInSimSlotFlow(SIM_SLOT_INDEX))
            .thenReturn(flowOf(SUB_ID))
        whenever(mockSignalStrengthRepository.signalStrengthDisplayFlow(SUB_ID))
            .thenReturn(flowOf(Triple(SIGNAL_STRENGTH, DBM, ASU)))
        whenever(mockImsMmTelRepository.imsRegisteredFlow()).thenReturn(flowOf(true))

        controller =
            SimStatusDialogRepository(
                context = context,
                simSlotRepository = mockSimSlotRepository,
                signalStrengthRepository = mockSignalStrengthRepository,
                imsMmTelRepositoryFactory = { subId ->
                    assertThat(subId).isEqualTo(SUB_ID)
                    mockImsMmTelRepository
                },
                serviceStateFlowFactory = { subId ->
                    assertThat(subId).isEqualTo(SUB_ID)
                    flowOf(mockServiceState)
                },
                displayInfoFlowFactory = { subId ->
                    assertThat(subId).isEqualTo(SUB_ID)
                    flowOf(mockDisplayInfo)
                },
            )
    }

    @Test
    fun collectSimStatusDialogInfo() = runBlocking {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL,
            value = true,
        )
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_SIGNAL_STRENGTH_IN_SIM_STATUS_BOOL,
            value = true,
        )
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_ICCID_IN_SIM_STATUS_BOOL,
            value = true,
        )
        var simStatusDialogInfo = SimStatusDialogInfo()

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo.signalStrength).isEqualTo(SIGNAL_STRENGTH)
        assertThat(simStatusDialogInfo.signalStrengthDbm).isEqualTo(DBM)
        assertThat(simStatusDialogInfo.signalStrengthAsu).isEqualTo(ASU)
        assertThat(simStatusDialogInfo.imsRegistered).isTrue()
    }

    @Test
    fun collectSimStatusDialogInfo_doNotShowSignalStrength() = runBlocking {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL,
            value = true,
        )
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_SIGNAL_STRENGTH_IN_SIM_STATUS_BOOL,
            value = false,
        )
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_ICCID_IN_SIM_STATUS_BOOL,
            value = true,
        )
        var simStatusDialogInfo = SimStatusDialogInfo()

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo.signalStrength).isEqualTo("0")
        assertThat(simStatusDialogInfo.signalStrengthDbm).isNull()
        assertThat(simStatusDialogInfo.signalStrengthAsu).isNull()
    }

    @Test
    fun collectSimStatusDialogInfo_doNotShowImsRegistration() = runBlocking {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL,
            value = false,
        )
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_SIGNAL_STRENGTH_IN_SIM_STATUS_BOOL,
            value = true,
        )
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_ICCID_IN_SIM_STATUS_BOOL,
            value = true,
        )
        var simStatusDialogInfo = SimStatusDialogInfo()

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo.imsRegistered).isNull()
    }

    private companion object {
        const val SIM_SLOT_INDEX = 0
        const val SUB_ID = 1

        const val DBM = -82
        const val ASU = 58

        const val SIGNAL_STRENGTH = "-82 dBm 58 asu"
    }
}
