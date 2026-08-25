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
import android.telephony.CellSignalStrength
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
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
    private val mockSubscriptionManager = mock<SubscriptionManager>()
    private val mockSubscriptionInfo = mock<SubscriptionInfo>()
    private val mockSignalStrength = mock<SignalStrength>()
    private val mockCellSignalStrength = mock<CellSignalStrength>()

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
        whenever(context.getSystemService(SubscriptionManager::class.java))
            .thenReturn(mockSubscriptionManager)
        whenever(mockSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(SIM_SLOT_INDEX))
            .thenReturn(mockSubscriptionInfo)
        whenever(mockSubscriptionInfo.subscriptionId).thenReturn(SUB_ID)

        whenever(mockTelephonyManager.createForSubscriptionId(SUB_ID))
            .thenReturn(mockTelephonyManagerForSub)
        whenever(mockTelephonyManagerForSub.voiceNetworkType)
            .thenReturn(TelephonyManager.NETWORK_TYPE_LTE)
        whenever(mockTelephonyManagerForSub.dataNetworkType)
            .thenReturn(TelephonyManager.NETWORK_TYPE_LTE)
        whenever(mockTelephonyManagerForSub.simSerialNumber).thenReturn("1234567890")
        whenever(mockTelephonyManagerForSub.serviceState).thenReturn(mockServiceState)
        whenever(mockTelephonyManagerForSub.signalStrength).thenReturn(mockSignalStrength)
        whenever(mockTelephonyManagerForSub.isImsRegistered(SUB_ID)).thenReturn(true)

        whenever(mockCellSignalStrength.dbm).thenReturn(DBM)
        whenever(mockCellSignalStrength.asuLevel).thenReturn(ASU)
        whenever(mockSignalStrength.cellSignalStrengths).thenReturn(listOf(mockCellSignalStrength))

        whenever(mockServiceState.roaming).thenReturn(false)
        whenever(mockServiceState.state).thenReturn(ServiceState.STATE_IN_SERVICE)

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
    fun getSimStatusDialogInfo_validSubId_returnsPopulatedInfo() {
        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.signalStrength).isEqualTo("$DBM dBm")
        assertThat(info.signalStrengthDbm).isEqualTo(DBM)
        assertThat(info.signalStrengthAsu).isEqualTo(ASU)
        assertThat(info.imsRegistered).isTrue()
        assertThat(info.isRoaming).isFalse()
        assertThat(info.dataNetworkType).isEqualTo(SimNetworkType.LTE)
        assertThat(info.voiceNetworkType).isEqualTo(SimNetworkType.LTE)
        assertThat(info.iccid).isEqualTo("1234567890")
    }

    @Test
    fun getSimStatusDialogInfo_invalidSubId_returnsDefaultInfo() {
        whenever(mockSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(SIM_SLOT_INDEX))
            .thenReturn(null)

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info).isEqualTo(SimStatusDialogInfo())
    }

    @Test
    fun getSimStatusDialogInfo_nullSubscriptionManager_returnsDefaultInfo() {
        whenever(context.getSystemService(SubscriptionManager::class.java)).thenReturn(null)

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info).isEqualTo(SimStatusDialogInfo())
    }

    @Test
    fun getSimStatusDialogInfo_nullSignalStrength_returnsNullSignalProperties() {
        whenever(mockTelephonyManagerForSub.signalStrength).thenReturn(null)

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.signalStrength).isNull()
        assertThat(info.signalStrengthDbm).isNull()
        assertThat(info.signalStrengthAsu).isNull()
    }

    @Test
    fun getSimStatusDialogInfo_emptyCellSignalStrengths_usesDirectDbmAndAsu() {
        whenever(mockSignalStrength.cellSignalStrengths).thenReturn(emptyList())
        whenever(mockSignalStrength.dbm).thenReturn(DBM)
        whenever(mockSignalStrength.asuLevel).thenReturn(ASU)

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.signalStrength).isEqualTo("$DBM dBm")
        assertThat(info.signalStrengthDbm).isEqualTo(DBM)
        assertThat(info.signalStrengthAsu).isEqualTo(ASU)
    }

    @Test
    fun getSimStatusDialogInfo_roamingTrue_returnsRoamingTrue() {
        whenever(mockServiceState.roaming).thenReturn(true)

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.isRoaming).isTrue()
    }

    @Test
    fun getSimStatusDialogInfo_show4gForLte_returnsLte4g() {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL,
            value = true,
        )

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.dataNetworkType).isEqualTo(SimNetworkType.LTE_4G)
        assertThat(info.voiceNetworkType).isEqualTo(SimNetworkType.LTE_4G)
    }

    @Test
    fun getSimStatusDialogInfo_doNotShowSignalStrength_returnsZeroSignalStrengthAndNullDbmAsu() {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_SIGNAL_STRENGTH_IN_SIM_STATUS_BOOL,
            value = false,
        )

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.signalStrength).isEqualTo("0")
        assertThat(info.signalStrengthDbm).isNull()
        assertThat(info.signalStrengthAsu).isNull()
    }

    @Test
    fun getSimStatusDialogInfo_doNotShowImsRegistration_returnsNullImsRegistration() {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_IMS_REGISTRATION_STATUS_BOOL,
            value = false,
        )

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.imsRegistered).isNull()
    }

    @Test
    fun getSimStatusDialogInfo_doNotShowIccid_returnsNullIccid() {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_ICCID_IN_SIM_STATUS_BOOL,
            value = false,
        )

        val info = controller.getSimStatusDialogInfo(SIM_SLOT_INDEX)

        assertThat(info.iccid).isNull()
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

    @Test
    fun collectSimStatusDialogInfo_invalidSubId_emitsDefaultInfo() = runBlocking {
        whenever(mockSimSlotRepository.subIdInSimSlotFlow(SIM_SLOT_INDEX))
            .thenReturn(flowOf(SubscriptionManager.INVALID_SUBSCRIPTION_ID))
        var simStatusDialogInfo: SimStatusDialogInfo? = null

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo).isEqualTo(SimStatusDialogInfo())
    }

    @Test
    fun collectSimStatusDialogInfo_doNotShowIccid_returnsNullIccid() = runBlocking {
        CarrierConfigRepository.setBooleanForTest(
            subId = SUB_ID,
            key = CarrierConfigManager.KEY_SHOW_ICCID_IN_SIM_STATUS_BOOL,
            value = false,
        )
        var simStatusDialogInfo = SimStatusDialogInfo()

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo.iccid).isNull()
    }

    @Test
    fun collectSimStatusDialogInfo_overrideNetworkTypeNrAdvanced_returnsNrNsa() = runBlocking {
        whenever(mockDisplayInfo.overrideNetworkType)
            .thenReturn(TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED)
        var simStatusDialogInfo = SimStatusDialogInfo()

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo.dataNetworkType).isEqualTo(SimNetworkType.NR_NSA)
    }

    @Test
    fun collectSimStatusDialogInfo_overrideNetworkTypeNrNsa_returnsNrNsa() = runBlocking {
        whenever(mockDisplayInfo.overrideNetworkType)
            .thenReturn(TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA)
        var simStatusDialogInfo = SimStatusDialogInfo()

        val lifecycleOwner = TestLifecycleOwner(initialState = Lifecycle.State.STARTED)
        controller.collectSimStatusDialogInfo(lifecycleOwner, SIM_SLOT_INDEX) {
            simStatusDialogInfo = it
        }
        delay(200)

        assertThat(simStatusDialogInfo.dataNetworkType).isEqualTo(SimNetworkType.NR_NSA)
    }

    private companion object {
        const val SIM_SLOT_INDEX = 0
        const val SUB_ID = 1

        const val DBM = -82
        const val ASU = 58

        const val SIGNAL_STRENGTH = "-82 dBm 58 asu"
    }
}
