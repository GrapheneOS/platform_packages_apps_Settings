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

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_PRIVILEGED
import android.app.Application
import android.bluetooth.AudioInputControl
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHapPresetInfo
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.accessibility.Flags as A11yFlag
import com.android.settings.accessibility.hearingdevices.ui.HearingDeviceControlApiScreen.Companion.KEY_AMBIENT_VOLUME
import com.android.settings.accessibility.hearingdevices.ui.HearingDeviceControlApiScreen.Companion.KEY_PRESET
import com.android.settings.api.SettingsApiContext
import com.android.settings.flags.Flags as SettingsFlag
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.MissingPermissionException
import com.android.settings.testutils2.Parameters
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager
import com.android.settingslib.bluetooth.HapClientProfile
import com.android.settingslib.bluetooth.HearingAidProfile
import com.android.settingslib.bluetooth.LocalBluetoothAdapter
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.bluetooth.VolumeControlProfile
import com.google.common.truth.Truth.assertThat
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.verify
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowBluetoothUtils::class])
class HearingDeviceControlApiScreenTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shadowApplication = shadowOf(context as Application)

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
    private val volumeControlProfile: VolumeControlProfile = mock {
        on { getConnectionStatus(bluetoothDevice) } doReturn BluetoothProfile.STATE_CONNECTED
    }

    private val profileManager: LocalBluetoothProfileManager = mock {
        on { hapClientProfile } doReturn hapClientProfile
        on { hearingAidProfile } doReturn hearingAidProfile
        on { volumeControlProfile } doReturn volumeControlProfile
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

    private val parameters =
        Parameters(HearingDeviceControlApiScreen.PARAM_BT_ADDRESS to TEST_ADDRESS)

    @Before
    fun setUp() = runTest {
        shadowApplication.grantPermissions(BLUETOOTH_CONNECT, BLUETOOTH_PRIVILEGED)
        ShadowBluetoothUtils.sLocalBluetoothManager = localBluetoothManager

        val preset1 = createMockPresetInfo(1, "Restaurant")
        val preset2 = createMockPresetInfo(2, "Outdoors")
        val preset3 = createMockPresetInfo(3, "Home")
        hapClientProfile.stub {
            on { getAllPresetInfo(bluetoothDevice) } doReturn listOf(preset1, preset2, preset3)
        }

        screen = HearingDeviceControlApiScreen()

        val possibleParameters =
            screen.getAllPossibleParameters(context, SettingsApiContext(context)).first()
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

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun preset_noPermission_throwsException() = runTest {
        shadowApplication.denyPermissions(BLUETOOTH_CONNECT)

        assertFailsWith<MissingPermissionException> { tester.get<Int>(KEY_PRESET, parameters) }
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun preset_preconditions_notAvailable_throwsException() = runTest {
        hapClientProfile.stub {
            on { getConnectionStatus(bluetoothDevice) } doReturn BluetoothProfile.STATE_DISCONNECTED
        }

        assertFailsWith<FailedPreconditionException> { tester.get<Int>(KEY_PRESET, parameters) }
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun preset_get_returnsActiveName() = runTest {
        hapClientProfile.stub { on { getActivePresetIndex(bluetoothDevice) } doReturn 2 }

        val result = tester.get<String>(KEY_PRESET, parameters)

        assertThat(result).isEqualTo("outdoors")
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun preset_get_activeIndexNotFound_throwsException() = runTest {
        hapClientProfile.stub { on { getActivePresetIndex(bluetoothDevice) } doReturn 99 }

        val exception =
            assertFailsWith<IllegalStateException> { tester.get<String>(KEY_PRESET, parameters) }
        assertThat(exception.message)
            .isEqualTo(context.getString(R.string.hearing_device_control_preset_not_found))
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun preset_set_callsSelectPreset() = runTest {
        bluetoothDevice.stub { on { isConnected } doReturn true }

        tester.set(KEY_PRESET, "home", parameters)

        verify(hapClientProfile).selectPreset(bluetoothDevice, 3)
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun preset_set_invalidName_throwsException() = runTest {
        bluetoothDevice.stub { on { isConnected } doReturn true }

        val exception =
            assertFailsWith<FailedPreconditionException> {
                tester.set(KEY_PRESET, "invalid", parameters)
            }
        assertThat(exception.message)
            .isEqualTo(context.getString(R.string.hearing_device_control_preset_not_found))
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun ambientVolume_noPermission_throwsException() = runTest {
        shadowApplication.denyPermissions(BLUETOOTH_CONNECT)

        assertFailsWith<MissingPermissionException> {
            tester.get<Int>(KEY_AMBIENT_VOLUME, parameters)
        }
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun ambientVolume_preconditions_notAvailable_throwsException() = runTest {
        volumeControlProfile.stub {
            on { getAudioInputControlServices(bluetoothDevice) } doReturn emptyList()
        }

        assertFailsWith<FailedPreconditionException> {
            tester.get<Int>(KEY_AMBIENT_VOLUME, parameters)
        }
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun ambientVolume_get_invalidRange_throwsException() = runTest {
        val mockAudioInputControl = createMockAudioInput(-1, -1, -1)
        volumeControlProfile.stub {
            on { getAudioInputControlServices(bluetoothDevice) } doReturn
                listOf(mockAudioInputControl)
        }

        assertFailsWith<IllegalStateException> { tester.get<Int>(KEY_AMBIENT_VOLUME, parameters) }
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun ambientVolume_get_returnsCorrectValue() = runTest {
        val mockAudioInputControl = createMockAudioInput(-30, 60, 15)
        volumeControlProfile.stub {
            on { getAudioInputControlServices(bluetoothDevice) } doReturn
                listOf(mockAudioInputControl)
        }

        // Percentage: (15 - (-30)) / (60 - (-30)) * 100 = 45 / 90 * 100 = 50%
        val result = tester.get<Int>(KEY_AMBIENT_VOLUME, parameters)

        assertThat(result).isEqualTo(50)
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun ambientVolume_set_invalidRange_throwsException() = runTest {
        val mockAudioInputControl = createMockAudioInput(-1, -1, -1)
        volumeControlProfile.stub {
            on { getAudioInputControlServices(bluetoothDevice) } doReturn
                listOf(mockAudioInputControl)
        }

        assertFailsWith<IllegalStateException> { tester.set(KEY_AMBIENT_VOLUME, 50, parameters) }
    }

    @Test
    @EnableFlags(
        SettingsFlag.FLAG_CATALYST_MIGRATION_26Q3,
        A11yFlag.FLAG_HEARING_DEVICE_CONTROL_API_SCREEN,
    )
    fun ambientVolume_set_callsSetGainSettingWithCorrectValue() = runTest {
        val mockAudioInputControl = createMockAudioInput(-30, 60, 30)
        volumeControlProfile.stub {
            on { getAudioInputControlServices(bluetoothDevice) } doReturn
                listOf(mockAudioInputControl)
        }

        // Set 50% -> min + (max - min) * 0.5 = -30 + (90 * 0.5) = -30 + 45 = 15
        tester.set(KEY_AMBIENT_VOLUME, 50, parameters)

        verify(mockAudioInputControl).gainSetting = 15
    }

    private fun createMockPresetInfo(presetIndex: Int, presetName: String): BluetoothHapPresetInfo {
        return mock<BluetoothHapPresetInfo> {
            on { index } doReturn presetIndex
            on { name } doReturn presetName
            on { isAvailable } doReturn true
        }
    }

    private fun createMockAudioInput(min: Int, max: Int, current: Int): AudioInputControl {
        return mock {
            on { audioInputType } doReturn AudioInputControl.AUDIO_INPUT_TYPE_AMBIENT
            on { gainMode } doReturn AudioInputControl.GAIN_MODE_MANUAL
            on { audioInputStatus } doReturn AudioInputControl.AUDIO_INPUT_STATUS_ACTIVE
            on { gainSettingMin } doReturn min
            on { gainSettingMax } doReturn max
            on { gainSetting } doReturn current
        }
    }

    private companion object {
        const val TEST_ADDRESS = "00:11:22:33:44:55"
        const val TEST_NAME = "My Hearing Aid"
    }
}
