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

package com.android.settings.accessibility.hearingdevices.ui

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.accessibility.Flags as A11yFlag
import com.android.settings.flags.Flags as SettingsFlag
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settings.testutils2.ApiTester
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager
import com.android.settingslib.bluetooth.HapClientProfile
import com.android.settingslib.bluetooth.HearingAidProfile
import com.android.settingslib.bluetooth.LocalBluetoothAdapter
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowBluetoothUtils::class])
class HearingDeviceControlApiScreenTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @get:Rule val setFlagsRule = SetFlagsRule()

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

    private lateinit var screen: HearingDeviceControlApiScreen
    private lateinit var tester: ApiTester

    @Before
    fun setUp() = runTest {
        ShadowBluetoothUtils.sLocalBluetoothManager = localBluetoothManager

        screen = HearingDeviceControlApiScreen()

        val possibleParameters = screen.getAllPossibleParameters(context).first()
        if (!possibleParameters.isEmpty) {
            screen.initializeParameters(possibleParameters)
        }

        tester = ApiTester(screen)
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun getScreen_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    private companion object {
        const val TEST_ADDRESS = "00:11:22:33:44:55"
        const val TEST_NAME = "My Hearing Aid"
    }
}
