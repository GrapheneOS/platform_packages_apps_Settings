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
import androidx.annotation.VisibleForTesting
import androidx.preference.PreferenceScreen
import com.android.settings.dashboard.DashboardFragment

/** Controller to maintain the [androidx.preference.PreferenceGroup] for all saved devices. */
class SavedDeviceBluetoothGroupController(context: Context, preferenceKey: String) :
    BaseDeviceGroupPreferenceController(context, preferenceKey) {

    private var bluetoothDeviceUpdater: BluetoothDeviceUpdater? = null

    @VisibleForTesting
    override fun onStart() {
        bluetoothDeviceUpdater?.let {
            it.registerCallback()
            it.refreshPreference()
        }
    }

    @VisibleForTesting
    override fun onStop() {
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
        if (mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
            AVAILABLE_UNSEARCHABLE
        else UNSUPPORTED_ON_DEVICE

    fun init(fragment: DashboardFragment) {
        val context = fragment.context ?: return
        bluetoothDeviceUpdater =
            SavedBluetoothDeviceUpdater(
                context,
                this,
                /* showDeviceWithoutNames= */ false,
                fragment.metricsCategory,
            )
    }

    @VisibleForTesting
    fun setBluetoothDeviceUpdater(bluetoothDeviceUpdater: BluetoothDeviceUpdater?) {
        this.bluetoothDeviceUpdater = bluetoothDeviceUpdater
    }
}
