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

package com.android.settings.accessibility.hearingdevices.ui

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.SystemProperties
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.R
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.BluetoothEventManager
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager
import com.android.settingslib.bluetooth.HapClientProfile
import com.android.settingslib.bluetooth.HearingAidInfo
import com.android.settingslib.bluetooth.HearingAidProfile
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowBluetoothAdapter::class, ShadowBluetoothUtils::class])
class HearingDevicesScreenTest {

    private val appContext = ApplicationProvider.getApplicationContext<Context>()
    val mockAshaProfile = mock<HearingAidProfile>()
    val mockHapClientProfile = mock<HapClientProfile>()
    val mockProfileManager =
        mock<LocalBluetoothProfileManager> {
            on { hearingAidProfile } doReturn mockAshaProfile
            on { hapClientProfile } doReturn mockHapClientProfile
        }
    val mockDeviceLeft = mock<BluetoothDevice> { on { isConnected } doReturn true }
    val mockDeviceRight = mock<BluetoothDevice> { on { isConnected } doReturn true }
    val mockCachedDeviceLeft =
        mock<CachedBluetoothDevice> {
            on { name } doReturn TEST_DEVICE_NAME
            on { deviceSide } doReturn HearingAidInfo.DeviceSide.SIDE_LEFT
            on { device } doReturn mockDeviceLeft
        }
    val mockCachedDeviceRight =
        mock<CachedBluetoothDevice> {
            on { name } doReturn TEST_DEVICE_NAME
            on { deviceSide } doReturn HearingAidInfo.DeviceSide.SIDE_RIGHT
            on { device } doReturn mockDeviceRight
        }
    val mockDeviceManager =
        mock<CachedBluetoothDeviceManager> {
            on { findDevice(mockDeviceLeft) } doReturn mockCachedDeviceLeft
            on { findDevice(mockDeviceRight) } doReturn mockCachedDeviceRight
        }
    val mockLocalBluetoothManager =
        mock<LocalBluetoothManager> {
            on { profileManager } doReturn mockProfileManager
            on { cachedDeviceManager } doReturn mockDeviceManager
            on { eventManager } doReturn mock<BluetoothEventManager>()
        }
    val mockPreferenceLifecycleContext = mock<PreferenceLifecycleContext>()
    val bluetoothAdapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()

    init {
        ShadowBluetoothUtils.sLocalBluetoothManager = mockLocalBluetoothManager
        SystemProperties.set(ASHA_PROFILE_CENTRAL_PROPERTY, "true")
        SystemProperties.set(HAP_PROFILE_CLIENT_PROPERTY, "true")
    }

    val preferenceScreenCreator = HearingDevicesScreen(appContext)

    @Before
    fun setUp() {
        bluetoothAdapter?.enable()
    }

    @After
    fun tearDown() {
        SystemProperties.set(ASHA_PROFILE_CENTRAL_PROPERTY, "")
        SystemProperties.set(HAP_PROFILE_CLIENT_PROPERTY, "")
    }

    @Test
    fun getSummary_connectedAshaHearingAidRightSide_connectedRightSideSummary() {
        mockAshaProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceRight) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME / Right only")
    }

    @Test
    fun getSummary_connectedAshaHearingAidBothSide_connectedBothSideSummary() {
        mockCachedDeviceLeft.stub { on { subDevice } doReturn mockCachedDeviceRight }
        mockAshaProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceLeft) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME / Left and right")
    }

    @Test
    fun getSummary_connectedLeHearingAidRightSide_connectedRightSideSummary() {
        mockHapClientProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceRight) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME / Right only")
    }

    @Test
    fun getSummary_connectedLeHearingAidBothSide_connectedBothSideSummary() {
        mockCachedDeviceLeft.stub { on { memberDevice } doReturn setOf(mockCachedDeviceRight) }
        mockHapClientProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceLeft) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME / Left and right")
    }

    @Test
    fun getSummary_connectedLeHearingAidMonoSide_connectedBothSideSummary() {
        mockCachedDeviceLeft.stub {
            on { deviceSide } doReturn HearingAidInfo.DeviceSide.SIDE_MONO
            on { memberDevice } doReturn setOf()
        }
        mockHapClientProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceLeft) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME active")
    }

    @Test
    fun getSummary_connectedMultipleHearingAids_connectedMultipleDevicesSummary() {
        mockHapClientProfile.stub {
            on { connectedDevices } doReturn listOf(mockDeviceLeft, mockDeviceRight)
        }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME +1 more")
    }

    @Test
    fun getSummary_bluetoothOff_disconnectedSummary() {
        bluetoothAdapter?.disable()

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo(appContext.getText(R.string.accessibility_hearingaid_not_connected_summary))
    }

    @Test
    fun onServiceConnected_onHearingAidProfileConnected_updateSummary() {
        mockAshaProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceLeft) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onServiceConnected()

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME / Left only")
    }

    @Test
    fun onServiceConnected_onHapClientProfileConnected_updateSummary() {
        mockHapClientProfile.stub { on { connectedDevices } doReturn listOf(mockDeviceRight) }

        preferenceScreenCreator.onCreate(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onStart(mockPreferenceLifecycleContext)
        preferenceScreenCreator.onServiceConnected()

        assertThat(preferenceScreenCreator.getSummary(appContext))
            .isEqualTo("$TEST_DEVICE_NAME / Right only")
    }

    companion object {
        const val TEST_DEVICE_NAME = "TEST_HEARING_AID_BT_DEVICE_NAME"
        private const val ASHA_PROFILE_CENTRAL_PROPERTY = "bluetooth.profile.asha.central.enabled"
        private const val HAP_PROFILE_CLIENT_PROPERTY = "bluetooth.profile.hap.client.enabled"
    }
}
