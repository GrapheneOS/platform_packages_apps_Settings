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

import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothUuid
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when` as whenever
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BluetoothDiscoveryRelevanceFilterTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var device: BluetoothDevice

    @Mock private lateinit var bluetoothClass: BluetoothClass

    @Before
    fun setUp() {
        whenever(device.bluetoothClass).thenReturn(bluetoothClass)
    }

    private fun setDeviceClass(major: Int, minor: Int) {
        whenever(bluetoothClass.majorDeviceClass).thenReturn(major)
        whenever(bluetoothClass.deviceClass).thenReturn(minor)
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_productivityHid_show() {
        // Keyboard
        setDeviceClass(
            BluetoothClass.Device.Major.PERIPHERAL,
            BluetoothClass.Device.PERIPHERAL_KEYBOARD,
        )
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // Mouse
        setDeviceClass(
            BluetoothClass.Device.Major.PERIPHERAL,
            BluetoothClass.Device.PERIPHERAL_POINTING,
        )
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // Gamepad
        setDeviceClass(BluetoothClass.Device.Major.TOY, BluetoothClass.Device.TOY_CONTROLLER)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_audioComm_show() {
        // Headphones
        setDeviceClass(
            BluetoothClass.Device.Major.AUDIO_VIDEO,
            BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
        )
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // Earbuds (Wearable Headset)
        setDeviceClass(
            BluetoothClass.Device.Major.AUDIO_VIDEO,
            BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
        )
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_carAudio_show() {
        // Car Audio should be shown
        setDeviceClass(
            BluetoothClass.Device.Major.AUDIO_VIDEO,
            BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO,
        )
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_pcInfrastructure_show() {
        // Laptop
        setDeviceClass(BluetoothClass.Device.Major.COMPUTER, BluetoothClass.Device.COMPUTER_LAPTOP)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_deviceEcosystem_show() {
        // Phone
        setDeviceClass(BluetoothClass.Device.Major.PHONE, BluetoothClass.Device.PHONE_SMART)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // Smartwatch
        setDeviceClass(
            BluetoothClass.Device.Major.WEARABLE,
            BluetoothClass.Device.WEARABLE_WRIST_WATCH,
        )
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_otherWearables_hide() {
        // Unrecognized tracker / Pager under wearable should be hidden
        setDeviceClass(BluetoothClass.Device.Major.WEARABLE, BluetoothClass.Device.WEARABLE_PAGER)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_outOfContext_hide() {
        // Health thermometer
        setDeviceClass(BluetoothClass.Device.Major.HEALTH, BluetoothClass.Device.HEALTH_THERMOMETER)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()

        // Toy robot
        setDeviceClass(BluetoothClass.Device.Major.TOY, BluetoothClass.Device.TOY_ROBOT)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_noBluetoothClass_useUuids() {
        whenever(device.bluetoothClass).thenReturn(null)

        // HID UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.HID))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // Audio UUID (A2dp Sink)
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.A2DP_SINK))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // Unrelated UUID (e.g., PBAP_PSE)
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.PBAP_PSE))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_noInfo_hide() {
        whenever(device.bluetoothClass).thenReturn(null)
        whenever(device.uuids).thenReturn(null)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()
    }

    @Test
    fun testDeviceRelevanceFilter_propertiesChange() {
        // 1. Initially has no class and no UUIDs -> should not match
        whenever(device.bluetoothClass).thenReturn(null)
        whenever(device.uuids).thenReturn(null)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()

        // 2. Now it gets a Keyboard class (relevant) -> should match!
        val mockBluetoothClass = mock(BluetoothClass::class.java)
        whenever(mockBluetoothClass.majorDeviceClass)
            .thenReturn(BluetoothClass.Device.Major.PERIPHERAL)
        whenever(mockBluetoothClass.deviceClass)
            .thenReturn(BluetoothClass.Device.PERIPHERAL_KEYBOARD)
        whenever(device.bluetoothClass).thenReturn(mockBluetoothClass)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // 3. Now it changes to a Health Thermometer (irrelevant) -> should not match!
        whenever(mockBluetoothClass.majorDeviceClass).thenReturn(BluetoothClass.Device.Major.HEALTH)
        whenever(mockBluetoothClass.deviceClass)
            .thenReturn(BluetoothClass.Device.HEALTH_THERMOMETER)
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_additionalUuids_show() {
        whenever(device.bluetoothClass).thenReturn(null)

        // ADV_AUDIO_DIST UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.ADV_AUDIO_DIST))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // HSP UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.HSP))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // HFP UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.HFP))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // HEARING_AID UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.HEARING_AID))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // LE_AUDIO UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.LE_AUDIO))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // PANU UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.PANU))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()

        // NAP UUID
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.NAP))
        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_irrelevantClass_relevantUuid_show() {
        // Irrelevant class (Health Thermometer)
        setDeviceClass(BluetoothClass.Device.Major.HEALTH, BluetoothClass.Device.HEALTH_THERMOMETER)
        // Relevant UUID (HID)
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.HID))

        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isTrue()
    }

    @Test
    fun testGeneralDiscoveryRelevanceFilter_irrelevantClass_irrelevantUuid_hide() {
        // Irrelevant class (Health Thermometer)
        setDeviceClass(BluetoothClass.Device.Major.HEALTH, BluetoothClass.Device.HEALTH_THERMOMETER)
        // Irrelevant UUID (PBAP_PSE)
        whenever(device.uuids).thenReturn(arrayOf(BluetoothUuid.PBAP_PSE))

        assertThat(BluetoothDiscoveryRelevanceFilter.matches(device)).isFalse()
    }
}
