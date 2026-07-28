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
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController

/** Controller to show a footer explaining that Bluetooth must be enabled to see saved devices. */
class PreviouslyConnectedDeviceFooterPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey), DefaultLifecycleObserver {

    private val bluetoothAdapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    @VisibleForTesting var preference: Preference? = null

    @VisibleForTesting
    val bluetoothStateIntentFilter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)

    @VisibleForTesting
    val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                updateFooterVisibility()
            }
        }

    override fun getAvailabilityStatus(): Int =
        if (mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
            AVAILABLE_UNSEARCHABLE
        else UNSUPPORTED_ON_DEVICE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference = screen.findPreference(preferenceKey)
        updateFooterVisibility()
    }

    override fun onStart(owner: LifecycleOwner) {
        mContext.registerReceiver(receiver, bluetoothStateIntentFilter, Context.RECEIVER_EXPORTED)
        updateFooterVisibility()
    }

    override fun onStop(owner: LifecycleOwner) {
        mContext.unregisterReceiver(receiver)
    }

    @VisibleForTesting
    fun updateFooterVisibility() {
        preference?.isVisible = isAvailable && (bluetoothAdapter?.isEnabled == false)
    }
}
