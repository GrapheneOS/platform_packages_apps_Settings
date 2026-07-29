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

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settingslib.Utils.isAudioModeOngoingCall
import com.android.settingslib.bluetooth.BluetoothCallback
import com.android.settingslib.bluetooth.BluetoothDeviceFilter
import com.android.settingslib.bluetooth.BluetoothUtils
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.search.SearchIndexableRaw
import com.android.settingslib.utils.ThreadUtils

/** Controller to maintain the [androidx.preference.PreferenceGroup] for all connected devices. */
class ConnectedDeviceGroupController(context: Context, preferenceKey: String) :
    BaseDeviceGroupPreferenceController(context, preferenceKey), BluetoothCallback {

    private var isStarted = false
    private var bluetoothDeviceUpdater: BluetoothDeviceUpdater? = null
    private val packageManager: PackageManager = context.packageManager
    private val localBluetoothManager: LocalBluetoothManager? =
        Utils.getLocalBluetoothManager(context)

    @VisibleForTesting
    override fun onStart() {
        isStarted = true
        if (bluetoothDeviceUpdater != null) {
            ThreadUtils.postOnBackgroundThread {
                val isOngoingCall = isAudioModeOngoingCall(mContext)
                val updater = bluetoothDeviceUpdater
                if (updater is ConnectedBluetoothDeviceUpdater) {
                    updater.setIsOngoingCall(isOngoingCall)
                }
                mContext.mainExecutor.execute {
                    if (isStarted) {
                        bluetoothDeviceUpdater?.let {
                            it.registerCallback()
                            it.refreshPreference()
                        }
                    }
                }
            }
        }
    }

    @VisibleForTesting
    override fun onStop() {
        isStarted = false
        bluetoothDeviceUpdater?.unregisterCallback()
    }

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        if (isAvailable) {
            val context = screen.context
            bluetoothDeviceUpdater?.let {
                it.setPrefContext(context)
                it.forceUpdate()
            }
        }
    }

    override fun getAvailabilityStatus(): Int =
        if (hasBluetoothFeature()) AVAILABLE_UNSEARCHABLE else UNSUPPORTED_ON_DEVICE

    override fun onAudioModeChanged() {
        ThreadUtils.postOnBackgroundThread {
            val isOngoingCall = isAudioModeOngoingCall(mContext)
            Log.d(TAG, "onAudioModeChanged, in call mode = $isOngoingCall")
            val updater = bluetoothDeviceUpdater
            if (updater is ConnectedBluetoothDeviceUpdater) {
                updater.setIsOngoingCall(isOngoingCall)
            }
            mContext.mainExecutor.execute {
                if (isStarted) {
                    bluetoothDeviceUpdater?.forceUpdate()
                }
            }
        }
    }

    @VisibleForTesting
    fun init(bluetoothDeviceUpdater: BluetoothDeviceUpdater?) {
        this.bluetoothDeviceUpdater = bluetoothDeviceUpdater
    }

    fun init(fragment: DashboardFragment) {
        val context = fragment.context ?: return
        init(
            if (hasBluetoothFeature())
                ConnectedBluetoothDeviceUpdater(context, this, fragment.metricsCategory)
            else null
        )
    }

    private fun hasBluetoothFeature(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)

    override fun updateDynamicRawDataToIndex(rawData: MutableList<SearchIndexableRaw>) {
        if (localBluetoothManager == null) {
            Log.d(TAG, "Bluetooth is not supported")
            return
        }
        val cachedDeviceManager = localBluetoothManager.cachedDeviceManager ?: return
        for (cachedDevice in cachedDeviceManager.cachedDevicesCopy) {
            if (!BluetoothDeviceFilter.BONDED_DEVICE_FILTER.matches(cachedDevice.device)) {
                continue
            }
            if (BluetoothUtils.isExclusivelyManagedBluetoothDevice(mContext, cachedDevice.device)) {
                continue
            }
            val data = SearchIndexableRaw(mContext)
            // Include the identity address as well to ensure the key is unique.
            data.key = cachedDevice.name + cachedDevice.identityAddress
            data.title = cachedDevice.name
            data.summaryOn = mContext.getString(R.string.connected_devices_dashboard_title)
            rawData.add(data)
        }
    }

    companion object {
        private const val TAG = "ConnectedDeviceGroupController"
    }
}
