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

package com.android.settings.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.icu.text.MessageFormat
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE
import com.android.settings.flags.Flags
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.BluetoothEventManager
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager
import com.android.settingslib.bluetooth.LocalBluetoothAdapter
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemProperties

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows =
        [ShadowSystemProperties::class, ShadowBluetoothUtils::class, ShadowBluetoothAdapter::class]
)
class TopLevelBluetoothDashboardControllerTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private lateinit var context: Context
    private lateinit var controller: TopLevelBluetoothDashboardController
    private lateinit var preferenceKey: String

    private val mockLocalManager = mock<LocalBluetoothManager>()
    private val mockBluetoothAdapter = mock<LocalBluetoothAdapter>()
    private val mockCachedDeviceManager = mock<CachedBluetoothDeviceManager>()
    private val mockEventManager = mock<BluetoothEventManager>()
    private val mockProfileManager = mock<LocalBluetoothProfileManager>()
    private val screen = mock<PreferenceScreen>(defaultAnswer = Answers.RETURNS_DEEP_STUBS)
    private val preference = mock<Preference>()
    private val mockDevice = mock<CachedBluetoothDevice>()
    private val mockBluetoothDevice = mock<BluetoothDevice>()

    @Before
    fun setUp() {
        context = RuntimeEnvironment.application
        preferenceKey = "top_level_bluetooth"

        ShadowBluetoothUtils.sLocalBluetoothManager = mockLocalManager

        mockLocalManager.stub {
            on { bluetoothAdapter } doReturn mockBluetoothAdapter
            on { cachedDeviceManager } doReturn mockCachedDeviceManager
            on { eventManager } doReturn mockEventManager
            on { profileManager } doReturn mockProfileManager
        }
        screen.stub { on { findPreference<Preference>(preferenceKey) } doReturn preference }

        controller = TopLevelBluetoothDashboardController(context, preferenceKey)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_flagAndSyspropEnabled_returnsAvailable() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        assertThat(controller.availabilityStatus).isEqualTo(AVAILABLE)
    }

    @Test
    @DisableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_flagDisabled_returnsConditionallyUnavailable() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "true")

        assertThat(controller.availabilityStatus).isEqualTo(CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun getAvailabilityStatus_syspropDisabled_returnsConditionallyUnavailable() {
        ShadowSystemProperties.override("settings.bluetooth.top_level_bluetooth.enabled", "false")

        assertThat(controller.availabilityStatus).isEqualTo(CONDITIONALLY_UNAVAILABLE)
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateSummary_bluetoothOff_showsOff() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_OFF }

        controller.displayPreference(screen)

        verify(preference).setSummary(context.getString(R.string.bluetooth_disabled))
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateSummary_bluetoothOn_noConnectedDevices_showsPairToConnect() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }
        mockCachedDeviceManager.stub { on { cachedDevicesCopy } doReturn emptyList() }
        controller.displayPreference(screen)

        verify(preference).setSummary(context.getString(R.string.bluetooth_pair_to_connect))
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateSummary_bluetoothOn_hasConnectedDevice_showsFirstDeviceSummary() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }

        mockDevice.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Real Buds"
        }
        mockCachedDeviceManager.stub { on { cachedDevicesCopy } doReturn listOf(mockDevice) }

        controller.displayPreference(screen)

        verify(preference).setSummary("Real Buds")
    }

    @Test
    @EnableFlags(Flags.FLAG_DESKTOP_SETTINGS_REORG)
    fun updateSummary_bluetoothOn_multipleConnectedDevices_showsPluralSummary() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }

        val mockDevice1 = mock<CachedBluetoothDevice>()
        mockDevice1.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Buds 1"
        }

        val mockDevice2 = mock<CachedBluetoothDevice>()
        mockDevice2.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Buds 2"
        }

        val mockDevice3 = mock<CachedBluetoothDevice>()
        mockDevice3.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Buds 3"
        }

        mockCachedDeviceManager.stub {
            on { cachedDevicesCopy } doReturn listOf(mockDevice1, mockDevice2, mockDevice3)
        }

        controller.displayPreference(screen)

        val pattern = context.getString(R.string.top_level_bluetooth_device_summary_multiple)
        val expectedSummary =
            MessageFormat.format(pattern, mapOf("device_name" to "Buds 1", "count" to 2))
        verify(preference).setSummary(expectedSummary)
    }

    @Test
    fun onStart_registersCallbackAndUpdateSummary() {
        val lifecycleOwner = mock<LifecycleOwner>()
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_OFF }
        controller.displayPreference(screen)

        controller.onStart(lifecycleOwner)

        verify(mockEventManager).registerCallback(controller)
        verify(mockProfileManager).addServiceListener(controller)
        verify(preference, times(2)).setSummary(context.getString(R.string.bluetooth_disabled))
    }

    @Test
    fun onStop_unregistersCallback() {
        val lifecycleOwner = mock<LifecycleOwner>()

        controller.onStop(lifecycleOwner)

        verify(mockEventManager).unregisterCallback(controller)
        verify(mockProfileManager).removeServiceListener(controller)
    }

    @Test
    fun onBluetoothStateChanged_updatesSummary() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_OFF }
        controller.displayPreference(screen)

        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }
        mockCachedDeviceManager.stub { on { cachedDevicesCopy } doReturn emptyList() }
        controller.onBluetoothStateChanged(BluetoothAdapter.STATE_ON)

        verify(preference).setSummary(context.getString(R.string.bluetooth_pair_to_connect))
    }

    @Test
    fun onDeviceBondStateChanged_updatesSummary() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_OFF }
        controller.displayPreference(screen)

        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }
        mockDevice.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Real Buds"
        }
        mockCachedDeviceManager.stub { on { cachedDevicesCopy } doReturn listOf(mockDevice) }

        controller.onDeviceBondStateChanged(mockDevice, BluetoothDevice.BOND_BONDED)

        verify(preference).setSummary("Real Buds")
    }

    @Test
    fun onProfileConnectionStateChanged_updatesSummary() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_OFF }
        controller.displayPreference(screen)

        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }
        mockDevice.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Real Buds"
        }
        mockCachedDeviceManager.stub { on { cachedDevicesCopy } doReturn listOf(mockDevice) }

        controller.onProfileConnectionStateChanged(mockDevice, BluetoothAdapter.STATE_CONNECTED, 1)

        verify(preference).setSummary("Real Buds")
    }

    @Test
    fun onServiceConnected_updatesSummary() {
        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_OFF }
        controller.displayPreference(screen)

        mockBluetoothAdapter.stub { on { state } doReturn BluetoothAdapter.STATE_ON }
        mockDevice.stub {
            on { isConnected } doReturn true
            on { name } doReturn "Real Buds"
        }
        mockCachedDeviceManager.stub { on { cachedDevicesCopy } doReturn listOf(mockDevice) }

        controller.onServiceConnected()

        verify(preference).setSummary("Real Buds")
    }

    @Test
    fun updateSummary_nullLocalManager_showsPlaceholderSummary() {
        ShadowBluetoothUtils.sLocalBluetoothManager = null
        val controllerWithNullManager = TopLevelBluetoothDashboardController(context, preferenceKey)

        controllerWithNullManager.displayPreference(screen)

        verify(preference).setSummary(context.getString(R.string.summary_placeholder))
    }
}
