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

import android.app.ActivityOptions
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import com.android.settings.R

open class AuracastMicTileService : TileService() {
    open val bluetoothAdapter: BluetoothAdapter?
        get() = getSystemService(BluetoothManager::class.java)?.adapter

    private var stateReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        Log.i(TAG, "onCreate")
        super.onCreate()
    }

    override fun onStartListening() {
        super.onStartListening()

        if (stateReceiver == null) {
            stateReceiver =
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        val action = intent?.action
                        if (action == AuracastMicService.ACTION_SERVICE_STATE_CHANGED) {
                            Log.i(TAG, "Received SERVICE_STATE_CHANGED broadcast, updating tile")
                            updateTileState()
                        } else if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                            if (
                                state == BluetoothAdapter.STATE_TURNING_OFF ||
                                    state == BluetoothAdapter.STATE_OFF
                            ) {
                                Log.i(TAG, "BT turning off detected, making tile unavailable")
                                setTileUnavailable()
                            } else if (state == BluetoothAdapter.STATE_ON) {
                                Log.i(TAG, "BT turned ON detected, restoring tile state")
                                updateTileState()
                            }
                        }
                    }
                }
            val filter =
                IntentFilter().apply {
                    addAction(AuracastMicService.ACTION_SERVICE_STATE_CHANGED)
                    addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                }
            registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        }

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            setTileUnavailable()
            return
        }
        updateTileState()
    }

    override fun onStopListening() {
        stateReceiver?.let {
            unregisterReceiver(it)
            stateReceiver = null
        }
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        Log.i(TAG, "onClick")
        val setupIntent =
            Intent(this, QsSetupActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

        val options =
            ActivityOptions.makeCustomAnimation(
                this,
                android.R.anim.fade_in,
                android.R.anim.fade_out,
            )

        val pendingIntent =
            PendingIntent.getActivity(
                this,
                0,
                setupIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                options.toBundle(),
            )

        // Use standard TileService API to start the activity and collapse the QS panel.
        // This is strictly required to handle permissions and ensure the UI is visible.
        startActivityAndCollapse(pendingIntent)
    }

    private fun setTileUnavailable() {
        Log.v(TAG, "setTileUnavailable")
        val tile = qsTile ?: return
        tile.state = Tile.STATE_UNAVAILABLE
        tile.icon = Icon.createWithResource(this, R.drawable.ic_voice_selection)
        tile.label = getString(R.string.auracast_mic_title)
        tile.subtitle = getString(R.string.auracast_mic_bt_off_subtitle)
        tile.updateTile()
    }

    private fun isServiceRunning(): Boolean {
        // Polling LeAudioBroadcast profile or caching state
        // For simplicity, check if there's a live instance of BluetoothLeBroadcast providing audio
        // Here we could use ActivityManager checkService, but it's not ideal.
        // Easiest is to keep a bound variable or use system property for demo purposes.
        val adapter = bluetoothAdapter
        return adapter != null && AuracastMicService.isServiceRunning
    }

    private fun updateTileState() {
        val isRunning = isServiceRunning()
        setTileState(isRunning)
    }

    private fun setTileState(isActive: Boolean) {
        Log.v(TAG, "setTileState: $isActive")
        val tile = qsTile ?: return
        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(this, R.drawable.ic_voice_selection)
        tile.label = getString(R.string.auracast_mic_title)
        tile.subtitle = null
        tile.updateTile()
    }

    companion object {
        private const val TAG = "AuracastMicTileService"
    }
}
