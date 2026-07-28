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
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment

// LINT.IfChange
class PreviouslyConnectedDeviceDesktopPreferenceController(
    context: Context,
    preferenceKey: String,
) : BaseDeviceGroupPreferenceController(context, preferenceKey) {

    private val devicePreferenceMap = mutableMapOf<BluetoothDevice, Preference>()
    private val bluetoothAdapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    private var bluetoothDeviceUpdater: BluetoothDeviceUpdater? = null

    @VisibleForTesting var seeAllPreference: Preference? = null

    @VisibleForTesting
    val bluetoothStateIntentFilter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)

    @VisibleForTesting
    var receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                updatePreferenceVisibility()
            }
        }

    override fun getAvailabilityStatus(): Int =
        if (mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) AVAILABLE
        else CONDITIONALLY_UNAVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        seeAllPreference = preferenceGroup?.findPreference(KEY_SEE_ALL)
        updatePreferenceVisibility()
        preferenceGroup?.isVisible = true

        if (isAvailable) {
            val context = screen.context
            bluetoothDeviceUpdater?.let {
                it.setPrefContext(context)
                it.forceUpdate()
            }
        }
    }

    @VisibleForTesting
    override fun onStart() {
        bluetoothDeviceUpdater?.registerCallback()
        mContext.registerReceiver(receiver, bluetoothStateIntentFilter, Context.RECEIVER_EXPORTED)
        bluetoothDeviceUpdater?.refreshPreference()
        Log.d(TAG, "Updating preference group by onStart on thread " + Thread.currentThread().name)
        updatePreferenceGroup()
    }

    @VisibleForTesting
    override fun onStop() {
        bluetoothDeviceUpdater?.unregisterCallback()
        mContext.unregisterReceiver(receiver)
    }

    fun init(fragment: DashboardFragment) {
        val context = fragment.context ?: return
        bluetoothDeviceUpdater =
            SavedBluetoothDeviceUpdater(
                context,
                this,
                /* showConnectedDevice= */ false,
                fragment.metricsCategory,
            )
    }

    override fun onDeviceAdded(preference: Preference) {
        val btPref = preference as? BluetoothDevicePreference ?: return
        devicePreferenceMap[btPref.bluetoothDevice.device] = preference
        if (DEBUG) {
            Log.d(TAG, "onDeviceAdded() " + preference.title)
        }
        Log.d(
            TAG,
            "Updating preference group by onDeviceAdded on thread " + Thread.currentThread().name,
        )
        updatePreferenceGroup()
    }

    override fun onDeviceRemoved(preference: Preference) {
        val btPref = preference as? BluetoothDevicePreference ?: return
        devicePreferenceMap.remove(btPref.bluetoothDevice.device)
        if (DEBUG) {
            Log.d(TAG, "onDeviceRemoved() " + preference.title)
        }
        Log.d(
            TAG,
            "Updating preference group by onDeviceRemoved on thread " + Thread.currentThread().name,
        )
        updatePreferenceGroup()
    }

    /** Sort the preferenceGroup by most recently used. */
    fun updatePreferenceGroup() {
        val group = preferenceGroup ?: return
        val seeAll = seeAllPreference ?: return
        val adapter = bluetoothAdapter

        mContext.mainExecutor.execute {
            group.removeAll()
            if (adapter?.isEnabled == true) {
                // Bluetooth is supported
                var order = 0
                for (device in adapter.mostRecentlyConnectedDevices) {
                    devicePreferenceMap[device]?.apply {
                        Log.d(
                            TAG,
                            "Adding preference with order $order when there are " +
                                "${group.preferenceCount}",
                        )
                        this.order = order
                        group.addPreference(this)
                        order += 1
                    }
                    if (order == MAX_DEVICE_NUM) {
                        break
                    }
                }
            }
            group.addPreference(seeAll)
            updatePreferenceVisibility()
        }
    }

    @VisibleForTesting
    fun setBluetoothDeviceUpdater(bluetoothDeviceUpdater: BluetoothDeviceUpdater?) {
        this.bluetoothDeviceUpdater = bluetoothDeviceUpdater
    }

    @VisibleForTesting
    fun updatePreferenceVisibility() {
        val seeAll = seeAllPreference ?: return
        if (bluetoothAdapter?.isEnabled == true) {
            seeAll.summary = ""
        } else {
            seeAll.summary = mContext.getString(R.string.bluetooth_previously_connected_devices_off)
        }
    }

    companion object {
        private const val TAG = "PreviouslyDevicePreController"
        private val DEBUG = Log.isLoggable(TAG, Log.DEBUG)

        private const val MAX_DEVICE_NUM = 3
        private const val KEY_SEE_ALL = "bluetooth_top_level_previously_connected_devices_see_all"
    }
}
// LINT.ThenChange(top_level_bluetooth_screen.xml)
