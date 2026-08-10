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
import android.content.Context
import android.icu.text.MessageFormat
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.utils.DesktopSettingsUtils
import com.android.settingslib.bluetooth.BluetoothCallback
import com.android.settingslib.bluetooth.BluetoothUtils
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager

// LINT.IfChange
class TopLevelBluetoothDashboardController(private val context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey),
    DefaultLifecycleObserver,
    BluetoothCallback,
    LocalBluetoothProfileManager.ServiceListener {

    private val localManager: LocalBluetoothManager? = Utils.getLocalBtManager(context)
    @VisibleForTesting var preference: Preference? = null

    override fun getAvailabilityStatus(): Int =
        if (DesktopSettingsUtils.isDesktopSettingsReorgEnabled()) AVAILABLE
        else CONDITIONALLY_UNAVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
        updateSummary()
    }

    override fun onStart(owner: LifecycleOwner) {
        localManager?.eventManager?.registerCallback(this)
        localManager?.profileManager?.addServiceListener(this)
        updateSummary()
    }

    override fun onStop(owner: LifecycleOwner) {
        localManager?.eventManager?.unregisterCallback(this)
        localManager?.profileManager?.removeServiceListener(this)
    }

    override fun onBluetoothStateChanged(bluetoothState: Int) {
        updateSummary()
    }

    override fun onDeviceBondStateChanged(cachedDevice: CachedBluetoothDevice, bondState: Int) {
        updateSummary()
    }

    override fun onProfileConnectionStateChanged(
        cachedDevice: CachedBluetoothDevice,
        state: Int,
        bluetoothProfile: Int,
    ) {
        updateSummary()
    }

    override fun onServiceConnected() {
        updateSummary()
    }

    override fun onServiceDisconnected() {
        updateSummary()
    }

    private fun isDeviceConnected(cachedDevice: CachedBluetoothDevice): Boolean {
        val device = cachedDevice.device
        if (device != null && BluetoothUtils.isExclusivelyManagedBluetoothDevice(context, device)) {
            return false
        }
        return cachedDevice.isConnected
    }

    private fun updateSummary() {
        val pref = preference ?: return
        val manager = localManager
        if (manager == null) {
            pref.summary = context.getString(R.string.summary_placeholder)
            return
        }

        val state = manager.bluetoothAdapter.state
        if (state == BluetoothAdapter.STATE_ON) {
            val cachedDevices = manager.cachedDeviceManager.cachedDevicesCopy
            val connectedDevices = cachedDevices.filter { isDeviceConnected(it) }
            if (connectedDevices.isEmpty()) {
                pref.summary = context.getString(R.string.bluetooth_pair_to_connect)
            } else if (connectedDevices.size == 1) {
                pref.summary = connectedDevices.first().name
            } else {
                val firstDevice = connectedDevices.first()
                val remainingCount = connectedDevices.size - 1
                val pattern =
                    context.getString(R.string.top_level_bluetooth_device_summary_multiple)
                val arguments = mapOf("device_name" to firstDevice.name, "count" to remainingCount)
                pref.summary = MessageFormat.format(pattern, arguments)
            }
        } else {
            pref.summary = context.getString(R.string.bluetooth_disabled)
        }
    }
}
// LINT.ThenChange(TopLevelBluetoothDashboardFragment.kt)
