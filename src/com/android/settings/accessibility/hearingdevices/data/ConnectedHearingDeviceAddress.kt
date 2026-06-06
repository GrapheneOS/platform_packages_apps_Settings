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

import android.content.Context
import com.android.settings.R
import com.android.settings.bluetooth.Utils
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.safe
import com.android.settingslib.metadata.preferencesapi.types.DirectFiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.metadata.preferencesapi.unsafe

/**
 * A parameter provider that returns the Bluetooth MAC addresses of all connected hearing devices.
 */
// This is only open to allow the companion object to be created. Do not subclass.
open class ConnectedHearingDeviceAddress : DirectFiniteOptionsType<String> {
    override val externalType: EType<String> = EType.String

    override fun getKey() = "ConnectedHearingDeviceAddress"

    override fun getDescription(context: Context): String =
        context.getString(R.string.hearing_device_bluetooth_address_description)

    override suspend fun getOptions(
        context: Context,
        apiContext: ApiContext
    ): List<Pair<SafetyAnnotated<String>, SafetyAnnotated<String>>> {
        val bluetoothManager = Utils.getLocalBtManager(context)
        val ashaProfile = bluetoothManager?.profileManager?.hearingAidProfile
        val hapClientProfile = bluetoothManager?.profileManager?.hapClientProfile
        val connectedDevices = mutableSetOf<CachedBluetoothDevice>()

        ashaProfile?.connectedDevices?.forEach {
            bluetoothManager.cachedDeviceManager?.findDevice(it)?.let { cached ->
                connectedDevices.add(cached)
            }
        }
        hapClientProfile?.connectedDevices?.forEach {
            bluetoothManager.cachedDeviceManager?.findDevice(it)?.let { cached ->
                connectedDevices.add(cached)
            }
        }
        return connectedDevices.map {
            it.address.safe() to (it.name?.unsafe() ?: it.address.safe())
        }
    }

    companion object : ConnectedHearingDeviceAddress()
}
