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

package com.android.settings.bluetooth.quicksettings.audiostream

import android.app.PendingIntent
import android.app.settings.SettingsEnums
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
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.bluetooth.BluetoothUtils
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider

class AuracastTileService : TileService(), AuracastManager.SyncedStateCallback {

    private val bluetoothAdapter: BluetoothAdapter?
        get() = getSystemService(BluetoothManager::class.java)?.adapter

    private val auracastManager: AuracastManager
        get() = AuracastManager.getInstance(applicationContext)

    private var btStateReceiver: BroadcastReceiver? = null
    private var isMonitoring = false

    private fun recordActionToMetrics(action: Int) {
        FeatureFactory.featureFactory.metricsFeatureProvider.action(
            SettingsEnums.PAGE_UNKNOWN,
            action,
            SettingsEnums.PAGE_UNKNOWN,
            /* key= */ "",
            /* value= */ 0,
        )
    }

    override fun onSyncedStateChanged() {
        updateTileState()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        recordActionToMetrics(SettingsEnums.QS_AURACAST_TILE_ADDED)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        recordActionToMetrics(SettingsEnums.QS_AURACAST_TILE_REMOVED)
    }

    override fun onStartListening() {
        super.onStartListening()
        Log.d(TAG, "onStartListening")

        if (!BluetoothUtils.isAudioSharingUIAvailable(this)) {
            setTileNotSupported()
            return
        }

        // Register receiver to listen to runtime Bluetooth state updates
        if (btStateReceiver == null) {
            btStateReceiver =
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                            Log.i(
                                TAG,
                                "Broadcast received: Bluetooth state change -> State: $state",
                            )
                            if (
                                state == BluetoothAdapter.STATE_OFF ||
                                    state == BluetoothAdapter.STATE_TURNING_OFF
                            ) {
                                setTileUnavailable()
                                stopMonitoring()
                            } else if (state == BluetoothAdapter.STATE_ON) {
                                startMonitoring()
                            }
                        }
                    }
                }
            applicationContext.registerReceiver(
                btStateReceiver,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                Context.RECEIVER_NOT_EXPORTED,
            )
        }

        // Start monitoring if Bluetooth is enabled for the first time
        val adapter = bluetoothAdapter
        if (adapter != null && adapter.isEnabled) {
            startMonitoring()
        } else {
            setTileUnavailable()
        }
    }

    /**
     * Starts monitoring the AuracastManager for synced states and updates the tile state
     * accordingly.
     */
    private fun startMonitoring() {
        if (isMonitoring) return // Already monitoring
        isMonitoring = true
        auracastManager.startClientSession()
        auracastManager.registerCallback(this)
        updateTileState()
    }

    /** Stops monitoring the AuracastManager for synced states and cancels the client session. */
    private fun stopMonitoring() {
        if (!isMonitoring) return // Not monitoring
        isMonitoring = false
        auracastManager.unregisterCallback(this)
        auracastManager.stopClientSession()
    }

    override fun onStopListening() {
        stopMonitoring()

        btStateReceiver?.let {
            applicationContext.unregisterReceiver(it)
            btStateReceiver = null
        }

        super.onStopListening()
        Log.d(TAG, "onStopListening")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy")
        stopMonitoring()
        btStateReceiver?.let {
            applicationContext.unregisterReceiver(it)
            btStateReceiver = null
        }
    }

    override fun onClick() {
        super.onClick()
        Log.d(TAG, "onClick")

        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            Log.w(TAG, "Click ignored: Bluetooth is disabled.")
            return
        }

        recordActionToMetrics(SettingsEnums.ACTION_QS_AURACAST_TILE_CLICK)

        val streamsIntent =
            Intent(BLUETOOTH_AUDIO_STREAMS_SETTINGS_ACTION).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(
                    MetricsFeatureProvider.EXTRA_SOURCE_METRICS_CATEGORY,
                    SettingsEnums.ACTION_QS_AURACAST_TILE_CLICK,
                )
            }

        val pendingIntent =
            PendingIntent.getActivity(this, 0, streamsIntent, PendingIntent.FLAG_IMMUTABLE)

        startActivityAndCollapse(pendingIntent)
    }

    private fun setTileUnavailable() {
        Log.d(TAG, "setTileUnavailable")
        val tile = qsTile ?: return
        tile.state = Tile.STATE_UNAVAILABLE
        tile.icon = Icon.createWithResource(this, R.drawable.audio_sharing_off)
        tile.subtitle = getString(R.string.auracast_bluetooth_off)
        tile.updateTile()
    }

    private fun setTileNotSupported() {
        Log.d(TAG, "setTileNotSupported")
        val tile = qsTile ?: return
        tile.state = Tile.STATE_UNAVAILABLE
        tile.icon = Icon.createWithResource(this, R.drawable.audio_sharing_off)
        tile.subtitle = getString(R.string.auracast_audio_sharing_not_supported)
        tile.updateTile()
    }

    private fun updateTileState() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            setTileUnavailable()
            return
        }

        val tile = qsTile ?: return
        val isSynced = auracastManager.isStreamSynced()

        tile.state = if (isSynced) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon =
            Icon.createWithResource(this, com.android.settingslib.R.drawable.ic_bt_le_audio_sharing)
        tile.label = getString(R.string.auracast_audio_stream)

        if (isSynced) {
            val syncName = auracastManager.getSyncedStreamName()
            tile.subtitle =
                if (!syncName.isNullOrEmpty()) {
                    getString(R.string.auracast_qs_tile_listening_to, syncName)
                } else {
                    getString(R.string.auracast_qs_tile_listening)
                }
        } else {
            tile.subtitle = null
        }

        tile.updateTile()
    }

    companion object {
        private const val TAG = "AuracastTileService"
        const val BLUETOOTH_AUDIO_STREAMS_SETTINGS_ACTION =
            "android.settings.BLUETOOTH_AUDIO_STREAMS_SETTINGS"
    }
}
