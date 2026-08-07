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
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.annotation.VisibleForTesting
import com.android.settings.slices.SliceBackgroundWorker

/**
 * Listener for background changes to Bluetooth state in Slice search results.
 *
 * Listens to broadcasts from [BluetoothAdapter.ACTION_STATE_CHANGED] and notifies the slice when
 * the adapter state transitions to ON or OFF.
 */
class BluetoothSwitchSliceWorker(context: Context, uri: Uri) :
    SliceBackgroundWorker<Void>(context, uri) {

    @VisibleForTesting
    val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                when (state) {
                    BluetoothAdapter.STATE_ON,
                    BluetoothAdapter.STATE_OFF -> notifySliceChange()
                }
            }
        }

    @VisibleForTesting
    public override fun onSlicePinned() {
        context.registerReceiver(
            receiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            Context.RECEIVER_EXPORTED,
        )
    }

    @VisibleForTesting
    public override fun onSliceUnpinned() {
        context.unregisterReceiver(receiver)
    }

    override fun close() {}
}
