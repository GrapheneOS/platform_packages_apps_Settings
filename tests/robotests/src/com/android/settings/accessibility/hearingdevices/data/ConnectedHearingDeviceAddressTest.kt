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

package com.android.settings.accessibility.hearingdevices.data

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settings.api.SettingsApiContext
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager
import com.android.settingslib.bluetooth.HapClientProfile
import com.android.settingslib.bluetooth.HearingAidProfile
import com.android.settingslib.bluetooth.LocalBluetoothAdapter
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.unsafe
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowBluetoothUtils::class])
class ConnectedHearingDeviceAddressTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsApiContext = SettingsApiContext(context)

    private val bluetoothDevice: BluetoothDevice = mock()

    private val localBluetoothAdapter: LocalBluetoothAdapter = mock {
        on { getRemoteDevice(TEST_ADDRESS) } doReturn bluetoothDevice
    }

    private val hapClientProfile: HapClientProfile = mock {
        on { connectedDevices } doReturn listOf(bluetoothDevice)
        on { getConnectionStatus(bluetoothDevice) } doReturn BluetoothProfile.STATE_CONNECTED
    }
    private val hearingAidProfile: HearingAidProfile = mock {
        on { connectedDevices } doReturn emptyList()
    }

    private val profileManager: LocalBluetoothProfileManager = mock {
        on { hapClientProfile } doReturn hapClientProfile
        on { hearingAidProfile } doReturn hearingAidProfile
    }

    private val cachedDevice: CachedBluetoothDevice = mock {
        on { device } doReturn bluetoothDevice
        on { address } doReturn TEST_ADDRESS
        on { name } doReturn TEST_NAME
    }

    private val cachedDeviceManager: CachedBluetoothDeviceManager = mock {
        on { findDevice(any()) } doReturn cachedDevice
    }

    private val localBluetoothManager: LocalBluetoothManager = mock {
        on { profileManager } doReturn profileManager
        on { cachedDeviceManager } doReturn cachedDeviceManager
        on { bluetoothAdapter } doReturn localBluetoothAdapter
    }

    @Before
    fun setUp() = runTest { ShadowBluetoothUtils.sLocalBluetoothManager = localBluetoothManager }

    @Test
    fun getOptions_hapDeviceConnected_returnsCorrectList() = runTest {
        hapClientProfile.stub { on { connectedDevices } doReturn listOf(bluetoothDevice) }
        hearingAidProfile.stub { on { connectedDevices } doReturn emptyList() }

        val options = ConnectedHearingDeviceAddress.getOptions(context, settingsApiContext)

        assertThat(options).hasSize(1)

        val mappedAddress = options[0].first
        val mappedName = options[0].second

        assertThat(mappedAddress).isEqualTo(TEST_ADDRESS.safe())
        assertThat(mappedName).isEqualTo(TEST_NAME.unsafe())
    }

    @Test
    fun getOptions_ashaDeviceConnected_returnsCorrectList() = runTest {
        hapClientProfile.stub { on { connectedDevices } doReturn emptyList() }
        hearingAidProfile.stub { on { connectedDevices } doReturn listOf(bluetoothDevice) }

        val options = ConnectedHearingDeviceAddress.getOptions(context, settingsApiContext)

        assertThat(options).hasSize(1)

        val mappedAddress = options[0].first
        val mappedName = options[0].second

        assertThat(mappedAddress).isEqualTo(TEST_ADDRESS.safe())
        assertThat(mappedName).isEqualTo(TEST_NAME.unsafe())
    }

    @Test
    fun getOptions_noDevicesConnected_returnsEmptyList() = runTest {
        hapClientProfile.stub { on { connectedDevices } doReturn emptyList() }
        hearingAidProfile.stub { on { connectedDevices } doReturn emptyList() }

        val options = ConnectedHearingDeviceAddress.getOptions(context, settingsApiContext)

        assertThat(options).isEmpty()
    }

    @Test
    fun getOptions_deviceConnectedInBothProfiles_returnsUniqueDevice() = runTest {
        hapClientProfile.stub { on { connectedDevices } doReturn listOf(bluetoothDevice) }
        hearingAidProfile.stub { on { connectedDevices } doReturn listOf(bluetoothDevice) }

        val options = ConnectedHearingDeviceAddress.getOptions(context, settingsApiContext)

        // Options should be deduplicated (hasSize 1 instead of 2)
        assertThat(options).hasSize(1)

        val mappedAddress = options[0].first
        assertThat(mappedAddress).isEqualTo(TEST_ADDRESS.safe())
    }

    @Test
    fun getOptions_nameNotAvailable_returnsFallbackAddress() = runTest {
        cachedDevice.stub { on { name } doReturn null }

        val options = ConnectedHearingDeviceAddress.getOptions(context, settingsApiContext)
        val mappedName = options[0].second

        assertThat(mappedName).isEqualTo(TEST_ADDRESS.safe())
    }

    private companion object {
        const val TEST_ADDRESS = "00:11:22:33:44:55"
        const val TEST_NAME = "My Hearing Aid"
    }
}
