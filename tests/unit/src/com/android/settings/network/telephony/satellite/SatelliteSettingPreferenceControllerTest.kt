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
import android.content.pm.PackageManager
import android.os.Looper
import android.os.OutcomeReceiver
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_HYBRID
import android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL
import android.telephony.satellite.SatelliteManager
import android.telephony.satellite.SatelliteModemStateCallback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.network.SatelliteRepository
import com.android.settings.network.telephony.TelephonyFeatureProvider
import com.android.settings.overlay.FeatureFactory
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.mockito.Mockito.verify
import java.util.Collections

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SatelliteSettingPreferenceControllerTest {
    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockFeatureFactory = mock<FeatureFactory>()
    private val mockTelephonyFeatureProvider = mock<TelephonyFeatureProvider>()
    private val mockSatelliteSettingsRepository = mock<SatelliteSettingsRepository>()
    private val mockSatelliteToggleClient = mock<SatelliteToggleClient>()
    private val mockSatelliteRepository = mock<SatelliteRepository>()
    private val mockSatelliteManagerWrapper = mock<SatelliteCarrierSettingUtils.SatelliteManagerWrapper>()
    private val mockPm = mock<PackageManager>()

    private lateinit var mockContext: Context
    private val appProviderContext: Context = ApplicationProvider.getApplicationContext()
    private val preferenceIntent = Intent()
    private val preference = SatellitePreference(appProviderContext).apply {
        key = KEY
        intent = preferenceIntent
    }
    private val preferenceScreen = PreferenceManager(appProviderContext).createPreferenceScreen(appProviderContext)

    private lateinit var controller: SatelliteSettingPreferenceController
    private lateinit var lifecycleOwner: TestLifecycleOwner
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        if (Looper.myLooper() == null) {
            Looper.prepare()
        }
        Dispatchers.setMain(testDispatcher)

        mockContext = spy(appProviderContext)
        doReturn(mockPm).whenever(mockContext).packageManager
        doReturn(null).whenever(mockContext).getSystemService(SatelliteManager::class.java)

        FeatureFactory.setFactory(mockContext, mockFeatureFactory)
        whenever(mockFeatureFactory.telephonyFeatureProvider).thenReturn(mockTelephonyFeatureProvider)
        whenever(mockTelephonyFeatureProvider.satelliteSettingsRepository)
            .thenReturn(mockSatelliteSettingsRepository)

        SatelliteCarrierSettingUtils.sSatelliteManagerWrapper = mockSatelliteManagerWrapper
        whenever(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.emptySet())

        // Default to supported
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled())
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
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
                context = mockContext,
                key = KEY,
                client = mockSatelliteToggleClient,
                satelliteRepository = mockSatelliteRepository,
            )

        lifecycleOwner = TestLifecycleOwner(Lifecycle.State.STARTED, testDispatcher)

        preferenceScreen.addPreference(preference)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun updateState_notSupported_returnsUnsupportedStatus() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(false)

        controller.initialize(TEST_SUB_ID)

        assertThat(controller.getAvailabilityStatus(TEST_SUB_ID))
            .isEqualTo(com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_entitlementNotSupported_showsToggleAndSetsSummary() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
            .thenReturn(false)

        whenever(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.emptySet())

        controller.initialize(TEST_SUB_ID)
        controller.updateState(preference)

        assertThat(preference.isVisible).isTrue()
        assertThat(getSwitchVisibility(preference)).isTrue()
        assertThat(preference.summary.toString().lowercase()).contains("contact your")
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_entitlementNotSupported_requestsIsEnabled() {
        runBlocking {
            whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
                .thenReturn(true)
            whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
                .thenReturn(false)

            whenever(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
                .thenReturn(Collections.emptySet())
            whenever(mockSatelliteToggleClient.requestIsEnabled(any())).doReturn(true)

            controller.initialize(TEST_SUB_ID)
            controller.onViewCreated(lifecycleOwner)
            controller.displayPreference(preferenceScreen)

            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { controller.updateState(preference) }


            testDispatcher.scheduler.advanceUntilIdle()

            verify(mockSatelliteToggleClient).requestIsEnabled(any())
            assertThat(preference.checkedState).isTrue()
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_notEligible_hidesToggleAndSetsSummary() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.singleton(SatelliteManager.SATELLITE_COMMUNICATION_RESTRICTION_REASON_ENTITLEMENT))

        controller.initialize(TEST_SUB_ID)
        controller.updateState(preference)

        assertThat(preference.isVisible).isTrue()
        assertThat(getSwitchVisibility(preference)).isFalse()
        assertThat(preference.summary.toString().lowercase()).contains("not included")
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_eligible_showsToggleAndSetsSummary() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.emptySet())

        controller.initialize(TEST_SUB_ID)
        controller.updateState(preference)

        assertThat(preference.isVisible).isTrue()
        assertThat(getSwitchVisibility(preference)).isTrue()
        assertThat(preference.summary.toString().lowercase()).contains("included")
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_hybridModeAndEligible_showsToggle() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt()))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_HYBRID)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.emptySet())

        controller.initialize(TEST_SUB_ID)
        controller.updateState(preference)

        assertThat(getSwitchVisibility(preference)).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_manualMode_hidesToggle() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt()))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_MANUAL)

        controller.initialize(TEST_SUB_ID)
        controller.updateState(preference)

        assertThat(getSwitchVisibility(preference)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun onPreferenceChange_enable_success() {
        runBlocking {
            whenever(mockSatelliteToggleClient.requestEnabled(eq(true), any())).doReturn(true)
            controller.initialize(TEST_SUB_ID)
            controller.onViewCreated(lifecycleOwner)

            var handled = false
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { handled = controller.onPreferenceChange(preference, true) }

            assertThat(handled).isTrue()
            delay(100)
            verify(mockSatelliteToggleClient).requestEnabled(eq(true), any())
        }
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun onPreferenceChange_enable_failure() {
        runBlocking {
            whenever(mockSatelliteToggleClient.requestEnabled(eq(true), any())).doReturn(false)
            controller.initialize(TEST_SUB_ID)
            controller.onViewCreated(lifecycleOwner)

            preference.isChecked = false

            var handled = false
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { handled = controller.onPreferenceChange(preference, true) }

            assertThat(handled).isTrue()
            delay(100)
            verify(mockSatelliteToggleClient).requestEnabled(eq(true), any())

            assertThat(preference.isChecked).isFalse()
        }
    }

    @Test
    fun searchItem_notSupported_returnsNull() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(false)

        val searchItem = SatelliteSettingPreferenceController.Companion.SatelliteConnectivitySearchItem(mockContext)
        val result = searchItem.getSearchResult(TEST_SUB_ID)

        assertThat(result).isNull()
    }

    @Test
    fun searchItem_supportedButHybridAndIneligible_returnsNull() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt()))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_HYBRID)
        whenever(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt()))
            .thenReturn(true)

        val wrapper = mock<SatelliteCarrierSettingUtils.SatelliteManagerWrapper>()
        whenever(wrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.singleton(SatelliteManager.SATELLITE_COMMUNICATION_RESTRICTION_REASON_ENTITLEMENT))
        SatelliteCarrierSettingUtils.sSatelliteManagerWrapper = wrapper

        val searchItem = SatelliteSettingPreferenceController.Companion.SatelliteConnectivitySearchItem(mockContext)
        val result = searchItem.getSearchResult(TEST_SUB_ID)

        assertThat(result).isNull()
    }

    @Test
    fun searchItem_supportedAndEligible_returnsResult() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt()))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)

        val searchItem = SatelliteSettingPreferenceController.Companion.SatelliteConnectivitySearchItem(mockContext)
        val result = searchItem.getSearchResult(TEST_SUB_ID)

        assertThat(result).isNotNull()
        assertThat(result?.key).isEqualTo("telephony_satellite_setting_key")
    }

    @Test
    fun searchItem_supportedButManualMode_returnsNull() {
        whenever(mockSatelliteSettingsRepository.isSatelliteAttachSupported(anyInt()))
            .thenReturn(true)
        whenever(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt()))
            .thenReturn(CARRIER_ROAMING_NTN_CONNECT_MANUAL)

        val searchItem = SatelliteSettingPreferenceController.Companion.SatelliteConnectivitySearchItem(mockContext)
        val result = searchItem.getSearchResult(TEST_SUB_ID)

        assertThat(result).isNull()
    }

    private fun getSwitchVisibility(pref: SatellitePreference): Boolean {
        val field = SatellitePreference::class.java.getDeclaredField("showSwitch")
        field.isAccessible = true
        return field.get(pref) as Boolean
    }

    @Test
    fun getAvailabilityStatus_uiDisabled_returnsAvailable() {
        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled())
            .thenReturn(false)

        controller.initialize(TEST_SUB_ID)
        assertThat(controller.getAvailabilityStatus(TEST_SUB_ID))
            .isEqualTo(com.android.settings.core.BasePreferenceController.AVAILABLE)
    }

    @Test
    fun searchItem_uiDisabled_returnsResult() {
        whenever(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled())
            .thenReturn(false)

        val searchItem = SatelliteSettingPreferenceController.Companion
            .SatelliteConnectivitySearchItem(mockContext)
        val result = searchItem.getSearchResult(TEST_SUB_ID)

        assertThat(result).isNotNull()
    }

    companion object {
        private const val KEY = "telephony_satellite_setting_key"
        private const val TEST_SUB_ID = 5
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun onStart_registersModemStateCallback() {
        controller.initialize(TEST_SUB_ID)
        controller.onStart(lifecycleOwner)

        verify(mockSatelliteSettingsRepository).registerForModemStateChanged(any(), any())
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun onStop_unregistersModemStateCallback() {
        controller.initialize(TEST_SUB_ID)
        controller.onStart(lifecycleOwner)
        controller.onStop(lifecycleOwner)

        verify(mockSatelliteSettingsRepository).unregisterForModemStateChanged(any())
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun modemStateCallback_satelliteActive_disablesPreference() {
        val callbackCaptor = ArgumentCaptor.forClass(SatelliteModemStateCallback::class.java)
        whenever(mockSatelliteSettingsRepository.isSatelliteEnabledOrBeingEnabled(anyInt()))
            .thenReturn(true)

        controller.initialize(TEST_SUB_ID)
        controller.displayPreference(preferenceScreen)
        controller.onStart(lifecycleOwner)

        verify(mockSatelliteSettingsRepository)
            .registerForModemStateChanged(any(), callbackCaptor.capture())

        callbackCaptor.value.onSatelliteModemStateChanged(7)

        assertThat(preference.isSwitchEnabled).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun modemStateCallback_satelliteInactive_enablesPreference() {
        val callbackCaptor = ArgumentCaptor.forClass(SatelliteModemStateCallback::class.java)
        whenever(mockSatelliteSettingsRepository.isSatelliteEnabledOrBeingEnabled(anyInt()))
            .thenReturn(false)

        controller.initialize(TEST_SUB_ID)
        controller.displayPreference(preferenceScreen)
        controller.onStart(lifecycleOwner)

        preference.setSwitchEnabled(false)

        verify(mockSatelliteSettingsRepository)
            .registerForModemStateChanged(any(), callbackCaptor.capture())

        callbackCaptor.value.onSatelliteModemStateChanged(4)

        assertThat(preference.isSwitchEnabled).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun notifyAirplaneModeChanged_airplaneModeOn_disablesPreference() {
        controller.initialize(TEST_SUB_ID)
        controller.displayPreference(preferenceScreen)

        controller.notifyAirplaneModeChanged(true)

        assertThat(preference.isSwitchEnabled).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_ENABLE_SATELLITE_TOGGLE)
    fun notifyAirplaneModeChanged_airplaneModeOff_enablesPreference() {
        controller.initialize(TEST_SUB_ID)
        controller.displayPreference(preferenceScreen)

        // Setup initial disabled state
        controller.notifyAirplaneModeChanged(true)
        assertThat(preference.isSwitchEnabled).isFalse()

        // Turn off airplane mode
        controller.notifyAirplaneModeChanged(false)

        assertThat(preference.isSwitchEnabled).isTrue()
    }
}
