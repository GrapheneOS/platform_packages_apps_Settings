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
import android.content.pm.PackageManager
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_UNKNOWN
import android.telephony.SubscriptionManager
import android.telephony.satellite.SatelliteManager
import android.telephony.satellite.SatelliteModemStateCallback
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowPackageManager
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
class SatelliteSettingsRepositoryTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var mockSatelliteManager: SatelliteManager

    private lateinit var context: Context
    private lateinit var repository: SatelliteSettingsRepository
    private lateinit var shadowPackageManager: ShadowPackageManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        shadowPackageManager = Shadow.extract(context.packageManager)

        val shadowContext = Shadow.extract((context as android.app.Application).baseContext) as ShadowContextImpl
        shadowContext.setSystemService(Context.SATELLITE_SERVICE, mockSatelliteManager)

        repository = SatelliteSettingsRepository(context)
    }

    @Test
    fun isSatelliteAttachSupported_returnsManagerResult() {
        `when`(mockSatelliteManager.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        // We need to ensure UiEnabled is true for this check to pass as we added && logic in a previous turn
        // Wait, I reverted the && logic in the repository. So it should just return the manager result.

        assertThat(repository.isSatelliteAttachSupported(SUB_ID)).isTrue()
    }

    @Test
    fun isSatelliteAttachSupported_returnsManagerResult_legacy() {
        shadowPackageManager.setSystemFeature(PackageManager.FEATURE_TELEPHONY_SATELLITE, true)
        `when`(mockSatelliteManager.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)

        assertThat(repository.isSatelliteAttachSupported(SUB_ID)).isTrue()
    }

    @Test
    fun isSatelliteAttachSupported_invalidSubId_returnsFalse() {
        shadowPackageManager.setSystemFeature(PackageManager.FEATURE_TELEPHONY_SATELLITE, true)

        assertThat(repository.isSatelliteAttachSupported(SubscriptionManager.INVALID_SUBSCRIPTION_ID)).isFalse()
    }

    @Test
    fun getSatelliteNtnConnectType_returnsManagerResult() {
        `when`(mockSatelliteManager.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)

        assertThat(repository.getSatelliteNtnConnectType(SUB_ID))
            .isEqualTo(CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
    }

    @Test
    fun getSatelliteNtnConnectType_invalidSubId_returnsUnknown() {
        assertThat(repository.getSatelliteNtnConnectType(SubscriptionManager.INVALID_SUBSCRIPTION_ID))
            .isEqualTo(CARRIER_ROAMING_NTN_CONNECT_UNKNOWN)
    }

    @Test
    fun isSatelliteEntitlementSupported_returnsManagerResult() {
        `when`(mockSatelliteManager.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)

        assertThat(repository.isSatelliteEntitlementSupported(SUB_ID)).isTrue()
    }

    @Test
    fun isSatelliteEntitlementSupported_invalidSubId_returnsFalse() {
        assertThat(repository.isSatelliteEntitlementSupported(SubscriptionManager.INVALID_SUBSCRIPTION_ID)).isFalse()
    }

    @Test
    fun isSatelliteConnectivityUiEnabled_resourcePresentAndTrue_returnsTrue() {
        val mockResources = mock(android.content.res.Resources::class.java)
        val mockContext = mock(Context::class.java)
        `when`(mockContext.resources).thenReturn(mockResources)
        `when`(mockContext.packageName).thenReturn("com.android.settings")
        `when`(mockResources.getIdentifier(anyString(), anyString(), anyString())).thenReturn(123)
        `when`(mockResources.getBoolean(123)).thenReturn(true)

        val localRepository = SatelliteSettingsRepository(mockContext)

        assertThat(localRepository.isSatelliteConnectivityUiEnabled()).isTrue()
    }

    companion object {
        private const val SUB_ID = 1
    }

    @Test
    fun isSatelliteConnectivityUiEnabled_default_returnsFalse() {
        assertThat(repository.isSatelliteConnectivityUiEnabled()).isFalse()
    }

    @Test
    fun isSatelliteEnabledOrBeingEnabled_modemStateOff_returnsFalse() {
        val state = SatelliteManager.SATELLITE_MODEM_STATE_OFF
        assertThat(repository.isSatelliteEnabledOrBeingEnabled(state)).isFalse()
    }

    @Test
    fun isSatelliteEnabledOrBeingEnabled_modemStateUnavailable_returnsFalse() {
        val state = SatelliteManager.SATELLITE_MODEM_STATE_UNAVAILABLE
        assertThat(repository.isSatelliteEnabledOrBeingEnabled(state)).isFalse()
    }

    @Test
    fun isSatelliteEnabledOrBeingEnabled_modemStateUnknown_returnsFalse() {
        val state = SatelliteManager.SATELLITE_MODEM_STATE_UNKNOWN
        assertThat(repository.isSatelliteEnabledOrBeingEnabled(state)).isFalse()
    }

    @Test
    fun isSatelliteEnabledOrBeingEnabled_modemStateConnected_returnsTrue() {
        val state = SatelliteManager.SATELLITE_MODEM_STATE_CONNECTED
        assertThat(repository.isSatelliteEnabledOrBeingEnabled(state)).isTrue()
    }

    @Test
    fun registerForModemStateChanged_callsManager() {
        val mockCallback = mock(SatelliteModemStateCallback::class.java)
        val mockExecutor = mock(Executor::class.java)
        repository.registerForModemStateChanged(mockExecutor, mockCallback)
        verify(mockSatelliteManager).registerForModemStateChanged(mockExecutor, mockCallback)
    }

    @Test
    fun unregisterForModemStateChanged_callsManager() {
        val mockCallback = mock(SatelliteModemStateCallback::class.java)
        repository.unregisterForModemStateChanged(mockCallback)
        verify(mockSatelliteManager).unregisterForModemStateChanged(mockCallback)
    }
}
