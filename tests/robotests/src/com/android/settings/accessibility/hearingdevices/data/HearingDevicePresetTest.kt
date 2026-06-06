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
import android.bluetooth.BluetoothHapPresetInfo
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.api.SettingsApiContext
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.HapClientProfile
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.metadata.preferencesapi.safe
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowBluetoothUtils::class])
class HearingDevicePresetTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settingsApiContext = SettingsApiContext(context)

    private val hapClientProfile: HapClientProfile = mock()

    private val profileManager: LocalBluetoothProfileManager = mock {
        on { hapClientProfile } doReturn hapClientProfile
    }

    private val localBluetoothManager: LocalBluetoothManager = mock {
        on { profileManager } doReturn profileManager
    }

    @Before
    fun setUp() {
        ShadowBluetoothUtils.sLocalBluetoothManager = localBluetoothManager
    }

    @Test
    fun preset_getOptions_returnsCorrectList() = runTest {
        val bluetoothDevice: BluetoothDevice = mock()
        val preset1 = createMockPresetInfo(1, "Restaurant")
        val preset2 = createMockPresetInfo(2, "Outdoors")
        val preset3 = createMockPresetInfo(3, "Home")
        hapClientProfile.stub {
            on { connectedDevices } doReturn listOf(bluetoothDevice)
            on { getAllPresetInfo(bluetoothDevice) } doReturn listOf(preset1, preset2, preset3)
        }

        val options = HearingDevicePreset.getOptions(context, settingsApiContext)

        assertThat(options).hasSize(3)
        assertThat(options[0]).isEqualTo(Pair("restaurant".safe(), "Restaurant".safe()))
        assertThat(options[1]).isEqualTo(Pair("outdoors".safe(), "Outdoors".safe()))
        assertThat(options[2]).isEqualTo(Pair("home".safe(), "Home".safe()))
    }

    @Test
    fun preset_getOptions_multipleDevices_aggregatesUniqueNames() = runTest {
        val bluetoothDevice: BluetoothDevice = mock()
        val preset1 = createMockPresetInfo(1, "Restaurant")
        val preset2 = createMockPresetInfo(2, "Outdoors")
        val preset3 = createMockPresetInfo(3, "Home")
        val bluetoothDevice2: BluetoothDevice = mock()
        val preset4 = createMockPresetInfo(1, "RESTAURANT")
        val preset5 = createMockPresetInfo(2, "classroom")
        hapClientProfile.stub {
            on { connectedDevices } doReturn listOf(bluetoothDevice, bluetoothDevice2)
            on { getAllPresetInfo(bluetoothDevice) } doReturn listOf(preset1, preset2, preset3)
            on { getAllPresetInfo(bluetoothDevice2) } doReturn listOf(preset4, preset5)
        }

        val options = HearingDevicePreset.getOptions(context, settingsApiContext)

        // Union of {"restaurant", "outdoors", "home"} and {"restaurant", "classroom"}
        assertThat(options).hasSize(4)
        val values = options.map { it.first }
        val labels = options.map { it.second }
        assertThat(values)
            .containsExactly(
                "restaurant".safe(),
                "outdoors".safe(),
                "home".safe(),
                "classroom".safe(),
            )
        assertThat(labels)
            .containsExactly(
                "Restaurant".safe(),
                "Outdoors".safe(),
                "Home".safe(),
                "Classroom".safe(),
            )
    }

    private fun createMockPresetInfo(presetIndex: Int, presetName: String): BluetoothHapPresetInfo {
        return mock<BluetoothHapPresetInfo> {
            on { index } doReturn presetIndex
            on { name } doReturn presetName
            on { isAvailable } doReturn true
        }
    }
}
