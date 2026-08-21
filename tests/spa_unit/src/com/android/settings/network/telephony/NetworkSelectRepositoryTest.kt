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

package com.android.settings.network.telephony

import android.content.Context
import android.os.PersistableBundle
import android.telephony.AccessNetworkConstants
import android.telephony.CarrierConfigManager
import android.telephony.CellIdentityLte
import android.telephony.NetworkRegistrationInfo
import android.telephony.ServiceState
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.telephony.satellite.SatelliteManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.runTestWithDispatcher
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever

@RunWith(AndroidJUnit4::class)
class NetworkSelectRepositoryTest {

    private val mockServiceState =
        mock<ServiceState> {
            on {
                getNetworkRegistrationInfoListForTransportType(
                    AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                )
            } doReturn NetworkRegistrationInfos
        }

    private var telephonyCallback: TelephonyCallback? = null

    private val mockTelephonyManager = mock<TelephonyManager>()

    init {
        whenever(mockTelephonyManager.createForSubscriptionId(SUB_ID))
            .thenReturn(mockTelephonyManager)
        whenever(mockTelephonyManager.dataState).thenReturn(TelephonyManager.DATA_CONNECTED)
        whenever(mockTelephonyManager.serviceState).thenReturn(mockServiceState)
        whenever(mockTelephonyManager.registerTelephonyCallback(any(), any())).thenAnswer {
            telephonyCallback = it.arguments[1] as TelephonyCallback
        }
    }

    private val mockSatelliteManager =
        mock<SatelliteManager> { on { getAllSatellitePlmns() } doReturn SatellitePlmns }

    private var mockCarrierConfigManager = mock<CarrierConfigManager>()

    private val context: Context =
        spy(ApplicationProvider.getApplicationContext()) {
            on { getSystemService(TelephonyManager::class.java) } doReturn mockTelephonyManager
            on { getSystemService(SatelliteManager::class.java) } doReturn mockSatelliteManager
            on { getSystemService(CarrierConfigManager::class.java) } doReturn
                mockCarrierConfigManager
        }

    private val repository = NetworkSelectRepository(context, SUB_ID)

    @Test
    fun getNetworkRegistrationInfo_notConnected_returnNull() {
        mockTelephonyManager.stub { on { dataState } doReturn TelephonyManager.DATA_DISCONNECTED }

        val info = repository.getNetworkRegistrationInfo()

        assertThat(info).isNull()
    }

    @Test
    fun getNetworkRegistrationInfo_nullServiceState_returnNull() {
        mockTelephonyManager.stub { on { serviceState } doReturn null }

        val info = repository.getNetworkRegistrationInfo()

        assertThat(info).isNull()
    }

    @Test
    fun getNetworkRegistrationInfo_emptyNetworkList_returnNull() {
        mockServiceState.stub {
            on {
                getNetworkRegistrationInfoListForTransportType(
                    AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                )
            } doReturn emptyList()
        }

        val info = repository.getNetworkRegistrationInfo()

        assertThat(info).isNull()
    }

    @Test
    fun getNetworkRegistrationInfo_hasNetworkList_returnInfo() {
        mockServiceState.stub {
            on {
                getNetworkRegistrationInfoListForTransportType(
                    AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                )
            } doReturn NetworkRegistrationInfos
        }
        mockTelephonyManager.stub { on { forbiddenPlmns } doReturn arrayOf(FORBIDDEN_PLMN) }

        val config = PersistableBundle()
        config.putBoolean(
            CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
            false,
        )
        whenever(
                mockCarrierConfigManager.getConfigForSubId(
                    SUB_ID,
                    CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
                )
            )
            .thenReturn(config)

        val info = repository.getNetworkRegistrationInfo()

        assertThat(info)
            .isEqualTo(
                NetworkSelectRepository.NetworkRegistrationAndForbiddenInfo(
                    networkList = NetworkRegistrationInfos,
                    forbiddenPlmns = listOf(FORBIDDEN_PLMN),
                )
            )
    }

    @Test
    fun getNetworkRegistrationInfo_filterSatellitePlmn() {

        val info1 = createTestNetworkRegistrationInfo("001", "01")
        val info2 = createTestNetworkRegistrationInfo("001", "02")
        val satelliteInfo = createTestNetworkRegistrationInfo(satelliteMcc, satelliteMnc)
        val registrationInfos = listOf(info1, info2, satelliteInfo)
        val filteredRegistrationInfos = listOf(info1, info2)

        mockServiceState.stub {
            on {
                getNetworkRegistrationInfoListForTransportType(
                    AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                )
            } doReturn registrationInfos
        }
        mockTelephonyManager.stub { on { forbiddenPlmns } doReturn arrayOf(FORBIDDEN_PLMN) }

        // disable satellite plmn filter
        var config = PersistableBundle()
        config.putBoolean(
            CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
            false,
        )
        whenever(
                mockCarrierConfigManager.getConfigForSubId(
                    SUB_ID,
                    CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
                )
            )
            .thenReturn(config)

        var infoList = repository.getNetworkRegistrationInfo()

        assertThat(infoList)
            .isEqualTo(
                NetworkSelectRepository.NetworkRegistrationAndForbiddenInfo(
                    networkList = registrationInfos,
                    forbiddenPlmns = listOf(FORBIDDEN_PLMN),
                )
            )

        // enable satellite plmn filter
        config = PersistableBundle()
        config.putBoolean(
            CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
            true,
        )
        whenever(
                mockCarrierConfigManager.getConfigForSubId(
                    SUB_ID,
                    CarrierConfigManager.KEY_REMOVE_SATELLITE_PLMN_IN_MANUAL_NETWORK_SCAN_BOOL,
                )
            )
            .thenReturn(config)

        infoList = repository.getNetworkRegistrationInfo()

        assertThat(infoList)
            .isEqualTo(
                NetworkSelectRepository.NetworkRegistrationAndForbiddenInfo(
                    networkList = filteredRegistrationInfos,
                    forbiddenPlmns = listOf(FORBIDDEN_PLMN),
                )
            )
    }

    @Test
    fun launchWaitForRegistrationChange_alreadyInManual_samePlmn_success() = runTestWithDispatcher {
        var successResult: Boolean? = null
        val job =
            repository.launchWaitForRegistrationChange(testLifecycleOwner, "00101") {
                successResult = it
            }

        advanceUntilIdle()
        var callbackAttempts = 0
        while (telephonyCallback == null && callbackAttempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            callbackAttempts++
        }

        assertThat(telephonyCallback).isNotNull()

        val testNri = createTestNetworkRegistrationInfo("001", "01", isRegistered = true)
        assertThat(testNri.isNetworkRegistered).isTrue()
        assertThat(testNri.cellIdentity?.plmn).isEqualTo("00101")

        val serviceState =
            mock<ServiceState> {
                on { getIsManualSelection() } doReturn true
                on {
                    getNetworkRegistrationInfoListForTransportType(
                        AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                    )
                } doReturn listOf(testNri)
            }
        (telephonyCallback as TelephonyCallback.ServiceStateListener).onServiceStateChanged(
            serviceState
        )
        advanceUntilIdle()
        var attempts = 0
        while (successResult == null && attempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            attempts++
        }

        assertThat(successResult).isTrue()
    }

    @Test
    fun launchWaitForRegistrationChange_autoToManual_samePlmn_success() = runTestWithDispatcher {
        var successResult: Boolean? = null
        val job =
            repository.launchWaitForRegistrationChange(testLifecycleOwner, "00101") {
                successResult = it
            }

        advanceUntilIdle()
        var callbackAttempts = 0
        while (telephonyCallback == null && callbackAttempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            callbackAttempts++
        }

        assertThat(telephonyCallback).isNotNull()

        val testNri = createTestNetworkRegistrationInfo("001", "01", isRegistered = true)

        // Initial callback: device is camped on the PLMN but still in auto selection mode
        val autoServiceState =
            mock<ServiceState> {
                on { getIsManualSelection() } doReturn false
                on {
                    getNetworkRegistrationInfoListForTransportType(
                        AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                    )
                } doReturn listOf(testNri)
            }
        (telephonyCallback as TelephonyCallback.ServiceStateListener).onServiceStateChanged(
            autoServiceState
        )
        advanceUntilIdle()
        // Repository should not report success yet because the mode is not manual
        var attemptsForAuto = 0
        while (successResult == null && attemptsForAuto < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            attemptsForAuto++
        }

        assertThat(successResult).isNull()

        // Subsequent callback: device transitions to manual selection mode on the same PLMN
        val manualServiceState =
            mock<ServiceState> {
                on { getIsManualSelection() } doReturn true
                on {
                    getNetworkRegistrationInfoListForTransportType(
                        AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                    )
                } doReturn listOf(testNri)
            }
        (telephonyCallback as TelephonyCallback.ServiceStateListener).onServiceStateChanged(
            manualServiceState
        )

        advanceUntilIdle()
        var attemptsForManual = 0
        while (successResult == null && attemptsForManual < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            attemptsForManual++
        }

        assertThat(successResult).isTrue()
    }

    @Test
    fun launchWaitForRegistrationChange_carrierConfigOverride_success() = runTestWithDispatcher {
        var successResult: Boolean? = null
        val job =
            repository.launchWaitForRegistrationChange(testLifecycleOwner, "00101") {
                successResult = it
            }

        advanceUntilIdle()
        var callbackAttempts = 0
        while (telephonyCallback == null && callbackAttempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            callbackAttempts++
        }
        assertThat(telephonyCallback).isNotNull()

        val cellInfo =
            CellIdentityLte(
                0,
                0,
                0,
                0,
                IntArray(2) { 0 },
                0,
                "001",
                "01",
                "",
                "",
                emptyList(),
                null,
            )

        val testNri =
            mock<NetworkRegistrationInfo> {
                on { isNetworkRegistered } doReturn true
                on { isRegistered } doReturn false
                on { registeredPlmn } doReturn "00101"
                on { cellIdentity } doReturn cellInfo
            }

        val serviceState =
            mock<ServiceState> {
                on { getIsManualSelection() } doReturn true
                on {
                    getNetworkRegistrationInfoListForTransportType(
                        AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                    )
                } doReturn listOf(testNri)
            }
        (telephonyCallback as TelephonyCallback.ServiceStateListener).onServiceStateChanged(
            serviceState
        )
        var attempts = 0
        while (successResult == null && attempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            attempts++
        }
        assertThat(successResult).isTrue()
    }

    @Test
    fun launchWaitForRegistrationChange_fatalRegistrationFailed() = runTestWithDispatcher {
        var successResult: Boolean? = null
        val job =
            repository.launchWaitForRegistrationChange(testLifecycleOwner, "00101") {
                successResult = it
            }

        advanceUntilIdle()
        var callbackAttempts = 0
        while (telephonyCallback == null && callbackAttempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            callbackAttempts++
        }
        assertThat(telephonyCallback).isNotNull()

        val cellIdentity =
            CellIdentityLte(
                0,
                0,
                0,
                0,
                IntArray(2) { 0 },
                0,
                "001",
                "01",
                "",
                "",
                emptyList(),
                null,
            )
        (telephonyCallback as TelephonyCallback.RegistrationFailedListener).onRegistrationFailed(
            cellIdentity,
            "00101",
            NetworkRegistrationInfo.DOMAIN_CS,
            3, // Illegal UE/MS
            0,
        )
        var attempts = 0
        while (successResult == null && attempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            attempts++
        }
        assertThat(successResult).isFalse()
    }

    @Test
    fun launchWaitForRegistrationChange_recoverableRegistrationFailed() = runTestWithDispatcher {
        var successResult: Boolean? = null
        val job =
            repository.launchWaitForRegistrationChange(testLifecycleOwner, "00101") {
                successResult = it
            }

        advanceUntilIdle()
        var callbackAttempts = 0
        while (telephonyCallback == null && callbackAttempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            callbackAttempts++
        }
        assertThat(telephonyCallback).isNotNull()

        val cellIdentity =
            CellIdentityLte(
                0,
                0,
                0,
                0,
                IntArray(2) { 0 },
                0,
                "001",
                "01",
                "",
                "",
                emptyList(),
                null,
            )
        (telephonyCallback as TelephonyCallback.RegistrationFailedListener).onRegistrationFailed(
            cellIdentity,
            "00101",
            NetworkRegistrationInfo.DOMAIN_CS,
            10, // Implicit Detach
            0,
        )
        var attempts = 0
        while (successResult == null && attempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            attempts++
        }
        assertThat(successResult).isNull()

        // Verify it can still successfully complete if network attaches afterwards
        val testNri =
            mock<NetworkRegistrationInfo> {
                on { isNetworkRegistered } doReturn true
                on { isRegistered } doReturn true
                on { registeredPlmn } doReturn "00101"
                on { getCellIdentity() } doReturn cellIdentity
            }

        val serviceState =
            mock<ServiceState> {
                on { getIsManualSelection() } doReturn true
                on {
                    getNetworkRegistrationInfoListForTransportType(
                        AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                    )
                } doReturn listOf(testNri)
            }
        (telephonyCallback as TelephonyCallback.ServiceStateListener).onServiceStateChanged(
            serviceState
        )
        var successAttempts = 0
        while (successResult == null && successAttempts < 50) {
            Thread.sleep(10)
            advanceUntilIdle()
            successAttempts++
        }
        assertThat(successResult).isTrue()
    }

    private companion object {
        const val SUB_ID = 1
        val NetworkRegistrationInfos = listOf(NetworkRegistrationInfo.Builder().build())
        const val FORBIDDEN_PLMN = "Forbidden PLMN"
        const val satelliteMcc = "310"
        const val satelliteMnc = "810"
        val SatellitePlmns = listOf(satelliteMcc + satelliteMnc)

        fun createTestNetworkRegistrationInfo(
            mcc: String,
            mnc: String,
            isRegistered: Boolean = false,
        ): NetworkRegistrationInfo {
            val cellInfo =
                CellIdentityLte(
                    0,
                    0,
                    0,
                    0,
                    IntArray(2) { 0 },
                    0,
                    mcc,
                    mnc,
                    "",
                    "",
                    emptyList(),
                    null,
                )

            return NetworkRegistrationInfo.Builder()
                .setCellIdentity(cellInfo)
                .setRegisteredPlmn(mcc + mnc)
                .setRegistrationState(
                    if (isRegistered) NetworkRegistrationInfo.REGISTRATION_STATE_HOME
                    else NetworkRegistrationInfo.REGISTRATION_STATE_UNKNOWN
                )
                .build()
        }
    }
}
