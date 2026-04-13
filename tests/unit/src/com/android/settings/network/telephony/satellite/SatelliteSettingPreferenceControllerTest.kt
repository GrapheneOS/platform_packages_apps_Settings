/*
 * Copyright (C) 2025 The Android Open Source Project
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
import android.content.Intent
import android.os.Looper
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_HYBRID
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.settings.network.SatelliteRepository
import com.android.settings.network.telephony.TelephonyFeatureProvider
import com.android.settings.overlay.FeatureFactory
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.verify
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SatelliteSettingPreferenceControllerTest {
    private val mockFeatureFactory = mock<FeatureFactory>()
    private val mockTelephonyFeatureProvider = mock<TelephonyFeatureProvider>()
    private val mockSatelliteSettingsRepository = mock<SatelliteSettingsRepository>()
    private val mockSatelliteToggleClient = mock<SatelliteToggleClient>()
    private val mockSatelliteRepository = mock<SatelliteRepository>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preferenceIntent = Intent()
    private val preference =
        SatellitePreference(context).apply {
            key = KEY
            intent = preferenceIntent
        }
    private val preferenceScreen = PreferenceManager(context).createPreferenceScreen(context)

    private lateinit var controller: SatelliteSettingPreferenceController
    private lateinit var lifecycleOwner: TestLifecycleOwner
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        FeatureFactory.setFactory(context, mockFeatureFactory)
        whenever(mockFeatureFactory.telephonyFeatureProvider).thenReturn(mockTelephonyFeatureProvider)
        whenever(mockTelephonyFeatureProvider.satelliteSettingsRepository)
            .thenReturn(mockSatelliteSettingsRepository)

        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt()))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)

        whenever(
                mockSatelliteRepository.isSatelliteAccessConfigurationForCurrentLocationFlow(
                    anyInt()
                )
            )
            .thenReturn(flowOf(true))
        whenever(mockSatelliteRepository.requestIsSupportedFlow()).thenReturn(flowOf(true))
        whenever(mockSatelliteRepository.carrierRoamingNtnAvailableServicesChangedFlow(anyInt()))
            .thenReturn(flowOf(true))

        controller =
            SatelliteSettingPreferenceController(
                context = context,
                key = KEY,
                client = mockSatelliteToggleClient,
                satelliteRepository = mockSatelliteRepository,
            )

        lifecycleOwner = TestLifecycleOwner(Lifecycle.State.STARTED, testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun onViewCreated_inFence_preferenceIsEnabled() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(TEST_SUB_ID))
                .thenReturn(true)

            controller.initialize(TEST_SUB_ID)
            preferenceScreen.addPreference(preference)
            controller.displayPreference(preferenceScreen)

            controller.onViewCreated(lifecycleOwner)
            delay(100)

            assertThat(preference.isEnabled).isTrue()
        }
    }

    @Test
    fun isEnabled_connectionManualTypeAndOutOfFence_disabled() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(TEST_SUB_ID))
                .thenReturn(CARRIER_ROAMING_NTN_CONNECT_MANUAL)

            whenever(
                    mockSatelliteRepository.isSatelliteAccessConfigurationForCurrentLocationFlow(
                        TEST_SUB_ID
                    )
                )
                .thenReturn(flowOf(false))

            preference.key = controller.preferenceKey

            controller.initialize(TEST_SUB_ID)
            preferenceScreen.addPreference(preference)

            controller.displayPreference(preferenceScreen)
            controller.onViewCreated(lifecycleOwner)
            delay(100)

            assertThat(preference.isEnabled).isEqualTo(false)
        }
    }

    @Test
    fun isEnabled_connectionHybridTypeAndOutOfFence_disabled() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(TEST_SUB_ID))
                .thenReturn(CARRIER_ROAMING_NTN_CONNECT_HYBRID)

            whenever(
                    mockSatelliteRepository.isSatelliteAccessConfigurationForCurrentLocationFlow(
                        TEST_SUB_ID
                    )
                )
                .thenReturn(flowOf(false))

            preference.key = controller.preferenceKey

            controller.initialize(TEST_SUB_ID)
            preferenceScreen.addPreference(preference)

            controller.displayPreference(preferenceScreen)
            controller.onViewCreated(lifecycleOwner)
            delay(100)

            assertThat(preference.isEnabled).isEqualTo(false)
        }
    }

    @Test
    fun onViewCreated_satelliteAccessChangesWithManualConnectionType_updatesPreferenceEnabledState() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(TEST_SUB_ID))
                .thenReturn(CARRIER_ROAMING_NTN_CONNECT_MANUAL)

            val isSatelliteAccessAllowedFlow = MutableStateFlow(false)
            whenever(
                    mockSatelliteRepository.isSatelliteAccessConfigurationForCurrentLocationFlow(
                        TEST_SUB_ID
                    )
                )
                .thenReturn(isSatelliteAccessAllowedFlow)

            controller.initialize(TEST_SUB_ID)
            preferenceScreen.addPreference(preference)
            controller.displayPreference(preferenceScreen)

            controller.onViewCreated(lifecycleOwner)
            delay(100)

            assertThat(preference.isEnabled).isFalse()

            isSatelliteAccessAllowedFlow.value = true
            delay(100)

            assertThat(preference.isEnabled).isTrue()

            isSatelliteAccessAllowedFlow.value = false
            delay(100)

            assertThat(preference.isEnabled).isFalse()
        }
    }

    @Test
    fun isVisible_satelliteIsNotSupported_inVisible() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(TEST_SUB_ID))
                .thenReturn(false)
            controller.initialize(TEST_SUB_ID)
            preferenceScreen.addPreference(preference)
            controller.displayPreference(preferenceScreen)

            controller.onViewCreated(lifecycleOwner)
            delay(100)

            assertThat(preference.isVisible).isEqualTo(false)
        }
    }

    @Test
    fun isVisible_autoType_visible() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(TEST_SUB_ID))
                .thenReturn(true)

            controller.initialize(TEST_SUB_ID)
            preferenceScreen.addPreference(preference)
            controller.displayPreference(preferenceScreen)

            controller.onViewCreated(lifecycleOwner)
            delay(100)

            assertThat(preference.isVisible).isEqualTo(true)
        }
    }

    @Test
    fun onPreferenceChange_enable_success() {
        runBlocking {
            whenever(mockSatelliteToggleClient.requestEnabled(eq(true), any())).doReturn(true)

            controller.initialize(TEST_SUB_ID)
            lifecycleOwner.currentState = Lifecycle.State.RESUMED
            controller.onViewCreated(lifecycleOwner)
            delay(100)

            controller.displayPreference(preferenceScreen)

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val handled = controller.onPreferenceChange(preference, true)
                assertThat(handled).isTrue()
            }

            delay(200)
            verify(mockSatelliteToggleClient).requestEnabled(eq(true), any())
        }
    }

    @Test
    fun onPreferenceChange_enable_failure() {
        runBlocking {
            whenever(mockSatelliteToggleClient.requestEnabled(eq(true), any())).doReturn(false)

            controller.initialize(TEST_SUB_ID)
            lifecycleOwner.currentState = Lifecycle.State.RESUMED
            controller.onViewCreated(lifecycleOwner)
            delay(100)

            controller.displayPreference(preferenceScreen)

            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val handled = controller.onPreferenceChange(preference, true)
                assertThat(handled).isTrue()
            }

            delay(200)
            verify(mockSatelliteToggleClient).requestEnabled(eq(true), any())
        }
    }

    companion object {
        private const val KEY = "telephony_satellite_setting_key"
        private const val TEST_SUB_ID = 5
    }
}
