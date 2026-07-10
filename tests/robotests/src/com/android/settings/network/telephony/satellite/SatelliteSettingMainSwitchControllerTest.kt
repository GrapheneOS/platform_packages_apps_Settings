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
import android.os.SystemUpdateManager
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.telephony.CarrierConfigManager
import android.telephony.satellite.SatelliteManager
import android.telephony.satellite.SatelliteModemStateCallback
import androidx.lifecycle.testing.TestLifecycleOwner
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.core.BasePreferenceController
import com.android.settings.flags.Flags.FLAG_ENABLE_SATELLITE_TOGGLE
import com.android.settings.testutils.FakeFeatureFactory
import com.android.settingslib.widget.MainSwitchPreference
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.anyBoolean
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.eq
import org.mockito.Mockito.spy
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import java.util.concurrent.Executor
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
class SatelliteSettingMainSwitchControllerTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()
    @get:Rule val setFlagsRule: SetFlagsRule = SetFlagsRule()

    @Mock private lateinit var mockSatelliteToggleClient: SatelliteToggleClient
    @Mock private lateinit var mockSatelliteSettingsRepository: SatelliteSettingsRepository
    @Mock private lateinit var mockSatelliteManagerWrapper: SatelliteCarrierSettingUtils.SatelliteManagerWrapper

    private lateinit var fakeFeatureFactory: FakeFeatureFactory
    private lateinit var switchPreference: MainSwitchPreference
    private lateinit var preferenceScreen: PreferenceScreen
    private lateinit var context: Context
    private lateinit var controller: SatelliteSettingMainSwitchController
    private val testLifecycleOwner = TestLifecycleOwner()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fakeFeatureFactory = FakeFeatureFactory.setupForTest()
        `when`(fakeFeatureFactory.telephonyFeatureProvider.satelliteSettingsRepository)
            .thenReturn(mockSatelliteSettingsRepository)
        `when`(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled()).thenReturn(true)

        SatelliteCarrierSettingUtils.sSatelliteManagerWrapper = mockSatelliteManagerWrapper
        `when`(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.emptySet())

        preferenceScreen = PreferenceManager(context).createPreferenceScreen(context)

        val shadowContext =
            Shadow.extract((context as android.app.Application).baseContext) as ShadowContextImpl
        val mockSystemUpdateManager = org.mockito.Mockito.mock(SystemUpdateManager::class.java)
        shadowContext.setSystemService(Context.SYSTEM_UPDATE_SERVICE, mockSystemUpdateManager)

        controller =
            SatelliteSettingMainSwitchController(
                context,
                "satellite_setting_main_switch",
                mockSatelliteToggleClient,
            )

        switchPreference = spy(MainSwitchPreference(context))
        switchPreference.key = controller.preferenceKey
        preferenceScreen.addPreference(switchPreference)
    }

    @Test
    @DisableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_flagOff_isUnavailable() {
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_manual_isUnavailable() {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_attachNotSupported_isUnavailable() {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(false)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_entitlementNotSupported_isAvailable() {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(false)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_notEligible_isUnavailable() {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteManagerWrapper.getAttachRestrictionReasonsForCarrier(anyInt()))
            .thenReturn(Collections.singleton(SatelliteManager.SATELLITE_COMMUNICATION_RESTRICTION_REASON_ENTITLEMENT))
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_automatic_isAvailable() {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_hybrid_isAvailable() {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_HYBRID)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun updateState_requestsIsEnabled() = runTest {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        doReturn(true).`when`(mockSatelliteToggleClient).requestIsEnabled(anyInt())

        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)
        controller.updateState(switchPreference)

        verify(mockSatelliteToggleClient)
            .requestIsEnabled(eq(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC))
        assertThat(controller.isChecked).isTrue()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun requestIsEnabled_onResult_updatesStateAndPreference() = runTest {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        doReturn(true).`when`(mockSatelliteToggleClient).requestIsEnabled(anyInt())

        controller.displayPreference(preferenceScreen)
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)
        controller.updateState(switchPreference)

        verify(switchPreference).isChecked = true
        verify(switchPreference).isEnabled = true
        assertThat(controller.isChecked).isTrue()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun setChecked_true_success_updatesStateAndCallsClient() = runTest {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        doReturn(true).`when`(mockSatelliteToggleClient).requestEnabled(anyBoolean(), anyInt())
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)
        controller.displayPreference(preferenceScreen)

        val result = controller.setChecked(true)

        assertThat(result).isTrue()
        assertThat(controller.isChecked).isTrue() // Optimistic update
        verify(mockSatelliteToggleClient)
            .requestEnabled(
                eq(true),
                eq(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC),
            )
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun setChecked_true_failure_revertsState() = runTest {
        `when`(mockSatelliteSettingsRepository.isSatelliteAttachSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.isSatelliteEntitlementSupported(SUB_ID)).thenReturn(true)
        `when`(mockSatelliteSettingsRepository.getSatelliteNtnConnectType(SUB_ID))
            .thenReturn(CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC)
        // Initial state: Disabled
        doReturn(false).`when`(mockSatelliteToggleClient).requestIsEnabled(anyInt())
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)
        controller.displayPreference(preferenceScreen)
        controller.updateState(switchPreference)
        assertThat(controller.isChecked).isFalse()
        // Set up failure for setChecked
        doReturn(false).`when`(mockSatelliteToggleClient).requestEnabled(anyBoolean(), anyInt())

        controller.setChecked(true)

        // It should eventually revert to false
        assertThat(controller.isChecked).isFalse()
        verify(switchPreference, times(2)).isChecked = false // once init, once revert
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun getAvailabilityStatus_uiDisabled_isUnsupported() {
        `when`(mockSatelliteSettingsRepository.isSatelliteConnectivityUiEnabled()).thenReturn(false)
        controller.init(SUB_ID, null)

        assertThat(controller.getAvailabilityStatus(SUB_ID))
            .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE)
    }

    companion object {
        private const val SUB_ID = 1
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun onStart_registersModemStateCallback() {
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)

        verify(mockSatelliteSettingsRepository).registerForModemStateChanged(any(), any())
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun onStop_unregistersModemStateCallback() {
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)
        controller.onStop(testLifecycleOwner)

        verify(mockSatelliteSettingsRepository).unregisterForModemStateChanged(any())
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun modemStateCallback_satelliteActive_disablesSwitch() {
        val callbackCaptor = ArgumentCaptor.forClass(SatelliteModemStateCallback::class.java)
        `when`(mockSatelliteSettingsRepository.isSatelliteEnabledOrBeingEnabled(anyInt()))
            .thenReturn(true)

        controller.displayPreference(preferenceScreen)
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)

        verify(mockSatelliteSettingsRepository)
            .registerForModemStateChanged(any(), callbackCaptor.capture())

        callbackCaptor.value.onSatelliteModemStateChanged(7)

        assertThat(switchPreference.isEnabled).isFalse()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun modemStateCallback_satelliteInactive_enablesSwitch() {
        val callbackCaptor = ArgumentCaptor.forClass(SatelliteModemStateCallback::class.java)
        `when`(mockSatelliteSettingsRepository.isSatelliteEnabledOrBeingEnabled(anyInt()))
            .thenReturn(false)

        controller.displayPreference(preferenceScreen)
        controller.init(SUB_ID, null)
        controller.onStart(testLifecycleOwner)

        switchPreference.isEnabled = false

        verify(mockSatelliteSettingsRepository)
            .registerForModemStateChanged(any(), callbackCaptor.capture())

        callbackCaptor.value.onSatelliteModemStateChanged(4)

        assertThat(switchPreference.isEnabled).isTrue()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun notifyAirplaneModeChanged_airplaneModeOn_disablesSwitch() {
        controller.displayPreference(preferenceScreen)
        controller.init(SUB_ID, null)

        controller.notifyAirplaneModeChanged(true)

        assertThat(switchPreference.isEnabled).isFalse()
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SATELLITE_TOGGLE)
    fun notifyAirplaneModeChanged_airplaneModeOff_enablesSwitch() {
        controller.displayPreference(preferenceScreen)
        controller.init(SUB_ID, null)

        controller.notifyAirplaneModeChanged(true)
        assertThat(switchPreference.isEnabled).isFalse()

        controller.notifyAirplaneModeChanged(false)

        assertThat(switchPreference.isEnabled).isTrue()
    }
}
