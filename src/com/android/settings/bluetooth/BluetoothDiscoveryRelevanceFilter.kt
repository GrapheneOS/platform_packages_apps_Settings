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
import android.os.ParcelUuid
import com.android.settingslib.bluetooth.BluetoothDeviceFilter

/**
 * A [BluetoothDeviceFilter.Filter] that matches only discoverable devices that are relevant for
 * manual pairing in the System Settings UI.
 */
object BluetoothDiscoveryRelevanceFilter : BluetoothDeviceFilter.Filter {

    private val A2DP_SINK_UUIDS = arrayOf(BluetoothUuid.A2DP_SINK, BluetoothUuid.ADV_AUDIO_DIST)

    private val HEADSET_UUIDS = arrayOf(BluetoothUuid.HSP, BluetoothUuid.HFP)

    override fun matches(device: BluetoothDevice): Boolean {
        val btClass = device.bluetoothClass
        val uuids = device.uuids

        if (btClass != null) {
            when (btClass.majorDeviceClass) {
                BluetoothClass.Device.Major.PERIPHERAL,
                BluetoothClass.Device.Major.AUDIO_VIDEO,
                BluetoothClass.Device.Major.COMPUTER,
                BluetoothClass.Device.Major.PHONE -> return true
                BluetoothClass.Device.Major.TOY -> {
                    if (btClass.deviceClass == BluetoothClass.Device.TOY_CONTROLLER) {
                        return true
                    }
                }
                BluetoothClass.Device.Major.WEARABLE -> {
                    if (btClass.deviceClass == BluetoothClass.Device.WEARABLE_WRIST_WATCH) {
                        return true
                    }
                }
            }
        }

        if (uuids != null) {
            when {
                // 1. Productivity HID
                uuids.contains(BluetoothUuid.HID) || uuids.contains(BluetoothUuid.HOGP) -> return true
                // 2. Audio/Comm
                containsAny(uuids, A2DP_SINK_UUIDS) ||
                    containsAny(uuids, HEADSET_UUIDS) ||
                    uuids.contains(BluetoothUuid.HEARING_AID) ||
                    uuids.contains(BluetoothUuid.LE_AUDIO) -> return true
                // 3. PAN
                uuids.contains(BluetoothUuid.PANU) || uuids.contains(BluetoothUuid.NAP) -> return true
            }
        }

        return false
    }

    private fun containsAny(uuids: Array<ParcelUuid>, searchUuids: Array<ParcelUuid>): Boolean {
        return uuids.any { searchUuids.contains(it) }
    }
}
