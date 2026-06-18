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

package com.android.settings.network.telephony.satellite

import android.content.Context
import android.os.OutcomeReceiver
import android.telephony.CarrierConfigManager
import android.telephony.satellite.EnableRequestAttributes
import android.telephony.satellite.EnableResponse
import android.telephony.satellite.SatelliteManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.util.function.Consumer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.eq
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SatelliteToggleClientTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mockSatelliteManager: SatelliteManager
    @Mock private lateinit var mockEnableResponse: EnableResponse

    private lateinit var context: Context
    private lateinit var client: SatelliteToggleClient

    @Before
    fun setUp() {
        context = spy(ApplicationProvider.getApplicationContext() as Context)
        `when`(context.applicationContext).thenReturn(context)
        `when`(context.getSystemService(SatelliteManager::class.java))
            .thenReturn(mockSatelliteManager)

        client = SatelliteToggleClientImpl(context, SUB_ID)
    }

    @Test
    fun requestIsEnabled_success_returnsTrue() = runTest {
        val captor =
            ArgumentCaptor.forClass(OutcomeReceiver::class.java)
                as
                ArgumentCaptor<OutcomeReceiver<EnableResponse, SatelliteManager.SatelliteException>>
        `when`(mockEnableResponse.isEnabled).thenReturn(true)

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val resultDeferred = async { client.requestIsEnabled(connectType) }
        runCurrent()

        verify(mockSatelliteManager)
            .requestIsEnabled(eq(SUB_ID), eq(connectType), any(), captor.capture())
        captor.value.onResult(mockEnableResponse)

        assertThat(resultDeferred.await()).isTrue()
    }

    @Test
    fun requestIsEnabled_success_returnsFalse() = runTest {
        val captor =
            ArgumentCaptor.forClass(OutcomeReceiver::class.java)
                as
                ArgumentCaptor<OutcomeReceiver<EnableResponse, SatelliteManager.SatelliteException>>
        `when`(mockEnableResponse.isEnabled).thenReturn(false)

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val resultDeferred = async { client.requestIsEnabled(connectType) }
        runCurrent()

        verify(mockSatelliteManager)
            .requestIsEnabled(eq(SUB_ID), eq(connectType), any(), captor.capture())
        captor.value.onResult(mockEnableResponse)

        assertThat(resultDeferred.await()).isFalse()
    }

    @Test
    fun requestIsEnabled_error_returnsNull() = runTest {
        val captor =
            ArgumentCaptor.forClass(OutcomeReceiver::class.java)
                as
                ArgumentCaptor<OutcomeReceiver<EnableResponse, SatelliteManager.SatelliteException>>

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val resultDeferred = async { client.requestIsEnabled(connectType) }
        runCurrent()

        verify(mockSatelliteManager)
            .requestIsEnabled(eq(SUB_ID), eq(connectType), any(), captor.capture())
        captor.value.onError(
            SatelliteManager.SatelliteException(SatelliteManager.SATELLITE_RESULT_ERROR)
        )

        assertThat(resultDeferred.await()).isNull()
    }

    @Test
    fun requestIsEnabled_nullSatelliteManager_returnsNull() = runTest {
        `when`(context.getSystemService(SatelliteManager::class.java)).thenReturn(null)
        val clientNullManager = SatelliteToggleClientImpl(context, SUB_ID)

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val result = clientNullManager.requestIsEnabled(connectType)

        assertThat(result).isNull()
    }

    @Test
    fun requestEnabled_success_returnsTrue() = runTest {
        val captor = ArgumentCaptor.forClass(Consumer::class.java) as ArgumentCaptor<Consumer<Int>>

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val resultDeferred = async { client.requestEnabled(true, connectType) }
        runCurrent()

        verify(mockSatelliteManager)
            .requestEnabled(
                eq(SUB_ID),
                any(EnableRequestAttributes::class.java),
                any(),
                captor.capture(),
            )
        captor.value.accept(SatelliteManager.SATELLITE_RESULT_SUCCESS)

        assertThat(resultDeferred.await()).isTrue()
    }

    @Test
    fun requestEnabled_failure_returnsFalse() = runTest {
        val captor = ArgumentCaptor.forClass(Consumer::class.java) as ArgumentCaptor<Consumer<Int>>

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val resultDeferred = async { client.requestEnabled(true, connectType) }
        runCurrent()

        verify(mockSatelliteManager)
            .requestEnabled(
                eq(SUB_ID),
                any(EnableRequestAttributes::class.java),
                any(),
                captor.capture(),
            )
        captor.value.accept(SatelliteManager.SATELLITE_RESULT_ERROR)

        assertThat(resultDeferred.await()).isFalse()
    }

    @Test
    fun requestEnabled_nullSatelliteManager_returnsFalse() = runTest {
        `when`(context.getSystemService(SatelliteManager::class.java)).thenReturn(null)
        val clientNullManager = SatelliteToggleClientImpl(context, SUB_ID)

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val result = clientNullManager.requestEnabled(true, connectType)

        assertThat(result).isFalse()
    }

    @Test
    fun requestEnabled_usesCorrectConnectType() = runTest {
        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL

        val resultDeferred = async { client.requestEnabled(true, connectType) }
        runCurrent()

        val captor = ArgumentCaptor.forClass(EnableRequestAttributes::class.java)
        val callbackCaptor =
            ArgumentCaptor.forClass(Consumer::class.java) as ArgumentCaptor<Consumer<Int>>
        verify(mockSatelliteManager)
            .requestEnabled(eq(SUB_ID), captor.capture(), any(), callbackCaptor.capture())

        assertThat(captor.value.connectType).isEqualTo(connectType)
        callbackCaptor.value.accept(SatelliteManager.SATELLITE_RESULT_SUCCESS)
        resultDeferred.await()
    }

    @Test
    fun requestEnabled_builderThrowsException_returnsFalse() = runTest {
        val spyClient = spy(client as SatelliteToggleClientImpl)
        `when`(
            spyClient.createEnableRequestAttributes(org.mockito.Mockito.anyBoolean(), anyInt())
        ).thenThrow(IllegalArgumentException("Mocked exception"))

        val invalidConnectType = -1

        val resultDeferred = async { spyClient.requestEnabled(true, invalidConnectType) }
        runCurrent()

        assertThat(resultDeferred.await()).isFalse()
    }

    @Test
    fun requestEnabled_builderThrowsIllegalStateException_returnsFalse() = runTest {
        val spyClient = spy(client as SatelliteToggleClientImpl)
        `when`(
            spyClient.createEnableRequestAttributes(org.mockito.Mockito.anyBoolean(), anyInt())
        ).thenThrow(IllegalStateException("Mocked exception"))

        val connectType = CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
        val resultDeferred = async { spyClient.requestEnabled(true, connectType) }
        runCurrent()

        assertThat(resultDeferred.await()).isFalse()
    }

    companion object {
        private const val SUB_ID = 1
    }
}
