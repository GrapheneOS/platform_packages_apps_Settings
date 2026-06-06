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

package com.android.settings.accessibility.hearingdevices

import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.LocalBluetoothManager

/** Extension to find a [CachedBluetoothDevice] by its MAC address. */
fun LocalBluetoothManager.getCachedDevice(address: String): CachedBluetoothDevice? {
    val remoteDevice = this.bluetoothAdapter?.getRemoteDevice(address) ?: return null
    return this.cachedDeviceManager?.findDevice(remoteDevice)
}
