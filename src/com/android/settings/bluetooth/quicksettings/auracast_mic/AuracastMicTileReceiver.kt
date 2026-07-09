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

package com.android.settings.bluetooth.quicksettings.auracast_mic

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.Keep
import com.android.internal.annotations.VisibleForTesting
import com.android.settings.flags.Flags

@Keep
open class AuracastMicTileReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.i(TAG, "onReceive: action=$action")
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == BluetoothAdapter.ACTION_STATE_CHANGED
        ) {
            checkAndToggleTileService(context)
        }
    }

    @VisibleForTesting
    fun checkAndToggleTileService(context: Context) {
        if (!Flags.addAuracastMicQsTile()) {
            Log.i(TAG, "Auracast Mic QS tile flag is disabled. Disable tile service.")
            setTileServiceEnabled(context, false)
            return
        }
        val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
        val adapter = bluetoothManager?.adapter
        if (adapter == null) {
            Log.i(TAG, "BluetoothAdapter is null. Disable tile service.")
            setTileServiceEnabled(context, false)
            return
        }
        if (adapter.isEnabled) {
            val isSupported =
                adapter.isLeAudioBroadcastSourceSupported() ==
                    BluetoothStatusCodes.FEATURE_SUPPORTED
            Log.i(TAG, "LE Audio Broadcast Source supported: $isSupported")
            setTileServiceEnabled(context, isSupported)
        } else {
            val supported = adapter.isLeAudioBroadcastSourceSupported()
            if (supported == BluetoothStatusCodes.FEATURE_SUPPORTED) {
                Log.i(TAG, "LE Audio Broadcast Source supported when BT off: true")
                setTileServiceEnabled(context, true)
            } else if (supported == BluetoothStatusCodes.FEATURE_NOT_SUPPORTED) {
                Log.i(TAG, "LE Audio Broadcast Source supported when BT off: false")
                setTileServiceEnabled(context, false)
            } else {
                Log.i(
                    TAG,
                    "Bluetooth is not enabled, cannot verify LE Audio Broadcast support yet.",
                )
            }
        }
    }

    private fun setTileServiceEnabled(context: Context, enabled: Boolean) {
        val componentName = ComponentName(context, AuracastMicTileService::class.java)
        val packageManager = context.packageManager
        val newState =
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        val oldState = packageManager.getComponentEnabledSetting(componentName)
        if (oldState != newState) {
            Log.i(TAG, "Updating AuracastMicTileService enabled state from $oldState to $newState")
            packageManager.setComponentEnabledSetting(
                componentName,
                newState,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    companion object {
        private const val TAG = "AuracastMicTileReceiver"
    }
}
