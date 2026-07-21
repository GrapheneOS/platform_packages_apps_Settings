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

import android.Manifest
import android.annotation.RequiresPermission
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothCsipSetCoordinator
import android.bluetooth.BluetoothLeAudio
import android.bluetooth.BluetoothLeAudioContentMetadata
import android.bluetooth.BluetoothLeBroadcast
import android.bluetooth.BluetoothLeBroadcastMetadata
import android.bluetooth.BluetoothLeBroadcastSettings
import android.bluetooth.BluetoothLeBroadcastSubgroupSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.settings.overlay.FeatureFactory
import java.util.concurrent.Executors

open class LeAudioBroadcastController(
    private val context: Context,
    private val stateCallback: StateCallback,
) {

    interface StateCallback {
        fun onBroadcastStarted(broadcastId: Int)

        fun onBroadcastStopped()

        fun onBroadcastFailed(reason: Int)

        fun onPlaybackStarted(reason: Int, broadcastId: Int)

        fun onPlaybackStopped(reason: Int, broadcastId: Int)
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bluetoothAdapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private val metricsFeatureProvider = FeatureFactory.featureFactory.metricsFeatureProvider

    private var leBroadcaster: BluetoothLeBroadcast? = null
    private var leAudio: BluetoothLeAudio? = null

    enum class BroadcastState {
        STOPPED,
        STARTING,
        STARTED,
        STOPPING,
    }

    @get:VisibleForTesting
    @Volatile
    var broadcastState = BroadcastState.STOPPED
        private set

    val isBroadcastStarted: Boolean
        get() = broadcastState == BroadcastState.STARTED

    private var currentBroadcastId = -1

    private data class PendingBroadcastArgs(
        val broadcastName: String,
        val broadcastCode: String?,
        val captureSessionId: Int,
    )

    @Volatile private var pendingArgs: PendingBroadcastArgs? = null
    @Volatile private var isStopPending = false

    private val serviceListener =
        object : BluetoothProfile.ServiceListener {
            @RequiresPermission(
                allOf =
                    [
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_PRIVILEGED,
                    ]
            )
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.LE_AUDIO_BROADCAST) {
                    Log.i(TAG, "BluetoothLeBroadcast connected")
                    leBroadcaster = proxy as BluetoothLeBroadcast
                    try {
                        leBroadcaster?.registerCallback(executor, broadcastCallback)
                    } catch (e: IllegalArgumentException) {
                        Log.w(
                            TAG,
                            "Callback already registered, unregistering and re-registering...",
                            e,
                        )
                        try {
                            leBroadcaster?.unregisterCallback(broadcastCallback)
                            leBroadcaster?.registerCallback(executor, broadcastCallback)
                        } catch (inner: Exception) {
                            Log.e(TAG, "Failed to re-register callback", inner)
                        }
                    }
                    checkAndExecutePendingBroadcast()
                } else if (profile == BluetoothProfile.LE_AUDIO) {
                    Log.i(TAG, "BluetoothLeAudio connected")
                    leAudio = proxy as BluetoothLeAudio
                    checkAndExecutePendingBroadcast()
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile == BluetoothProfile.LE_AUDIO_BROADCAST) {
                    Log.i(TAG, "BluetoothLeBroadcast disconnected")
                    leBroadcaster = null
                } else if (profile == BluetoothProfile.LE_AUDIO) {
                    Log.i(TAG, "BluetoothLeAudio disconnected")
                    leAudio = null
                }
            }
        }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    private fun checkAndExecutePendingBroadcast() {
        if (leBroadcaster == null || leAudio == null) return

        val args = pendingArgs ?: return
        Log.i(TAG, "Executing pending startBroadcast with both profiles ready")
        // Note: intentionally not clearing pendingArgs here to prevent the anti-spam mechanism
        // in startBroadcast from aborting the request. We clear it inside startBroadcast right
        // before physical launch.
        startBroadcast(args.broadcastName, args.broadcastCode, args.captureSessionId)
    }

    private val broadcastCallback =
        object : BluetoothLeBroadcast.Callback {
            override fun onBroadcastStarted(reason: Int, broadcastId: Int) {
                Log.i(TAG, "onBroadcastStarted: reason=$reason, id=$broadcastId")
                currentBroadcastId = broadcastId
                if (isStopPending) {
                    Log.i(
                        TAG,
                        "onBroadcastStarted: stop request is pending, executing stopBroadcast now",
                    )
                    isStopPending = false
                    broadcastState = BroadcastState.STARTED
                    stopBroadcast()
                    return
                }
                broadcastState = BroadcastState.STARTED
                mainHandler.post { stateCallback.onBroadcastStarted(broadcastId) }
            }

            override fun onBroadcastStartFailed(reason: Int) {
                Log.e(TAG, "onBroadcastStartFailed: reason=$reason")
                metricsFeatureProvider.action(
                    context,
                    SettingsEnums.ACTION_AURACAST_LIVE_MIC_FAIL,
                    reason,
                )
                isStopPending = false
                broadcastState = BroadcastState.STOPPED
                mainHandler.post { stateCallback.onBroadcastFailed(reason) }
            }

            override fun onBroadcastStopped(reason: Int, broadcastId: Int) {
                Log.i(TAG, "onBroadcastStopped: reason=$reason, id=$broadcastId")
                if (broadcastId == currentBroadcastId) {
                    broadcastState = BroadcastState.STOPPED
                    currentBroadcastId = -1
                    mainHandler.post { stateCallback.onBroadcastStopped() }
                } else {
                    Log.i(TAG, "External broadcast $broadcastId stopped.")
                }
                if (pendingArgs != null) {
                    mainHandler.postDelayed({ checkAndExecutePendingBroadcast() }, 200)
                }
            }

            override fun onBroadcastStopFailed(reason: Int) {
                Log.e(TAG, "onBroadcastStopFailed: reason=$reason")
                if (broadcastState == BroadcastState.STOPPING) {
                    // If stop failed for our broadcast, we still tear down the local UI state
                    broadcastState = BroadcastState.STOPPED
                    mainHandler.post { stateCallback.onBroadcastStopped() }
                } else if (pendingArgs != null) {
                    Log.e(TAG, "Failed to stop existing broadcast, aborting pending live mic start")
                    pendingArgs = null
                    broadcastState = BroadcastState.STOPPED
                    mainHandler.post { stateCallback.onBroadcastFailed(reason) }
                }
            }

            override fun onPlaybackStarted(reason: Int, broadcastId: Int) {
                Log.i(TAG, "onPlaybackStarted: reason=$reason, id=$broadcastId")
                mainHandler.post { stateCallback.onPlaybackStarted(reason, broadcastId) }
            }

            override fun onPlaybackStopped(reason: Int, broadcastId: Int) {
                Log.i(TAG, "onPlaybackStopped: reason=$reason, id=$broadcastId")
                mainHandler.post { stateCallback.onPlaybackStopped(reason, broadcastId) }
            }

            override fun onBroadcastUpdated(reason: Int, broadcastId: Int) {
                Log.d(TAG, "onBroadcastUpdated: reason=$reason, id=$broadcastId")
            }

            override fun onBroadcastUpdateFailed(reason: Int, broadcastId: Int) {
                Log.d(TAG, "onBroadcastUpdateFailed: reason=$reason, id=$broadcastId")
            }

            override fun onBroadcastMetadataChanged(
                broadcastId: Int,
                metadata: BluetoothLeBroadcastMetadata,
            ) {
                Log.d(TAG, "onBroadcastMetadataChanged: id=$broadcastId")
            }
        }

    fun init() {
        Log.d(TAG, "init")
        bluetoothAdapter?.getProfileProxy(
            context,
            serviceListener,
            BluetoothProfile.LE_AUDIO_BROADCAST,
        )
        bluetoothAdapter?.getProfileProxy(context, serviceListener, BluetoothProfile.LE_AUDIO)
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    open fun cleanup() {
        Log.d(TAG, "cleanup")
        isStopPending = false
        bluetoothAdapter?.let { adapter ->
            leBroadcaster?.let { proxy ->
                if (isBroadcastStarted) {
                    stopBroadcast()
                }
                try {
                    proxy.unregisterCallback(broadcastCallback)
                    Log.i(TAG, "Successfully unregistered broadcastCallback")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to unregister callback during cleanup", e)
                }
                adapter.closeProfileProxy(BluetoothProfile.LE_AUDIO_BROADCAST, proxy)
                leBroadcaster = null
            }
            leAudio?.let { proxy ->
                Log.d(TAG, "Closing LeAudio profile proxy")
                adapter.closeProfileProxy(BluetoothProfile.LE_AUDIO, proxy)
                leAudio = null
            }
        }
        broadcastState = BroadcastState.STOPPED
        executor.shutdown()
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    open fun startBroadcast(broadcastName: String, broadcastCode: String?, captureSessionId: Int) {
        Log.d(
            TAG,
            "startBroadcast: name=$broadcastName, code=$broadcastCode, " +
                "captureSessionId=$captureSessionId",
        )
        isStopPending = false
        if (broadcastState == BroadcastState.STARTING && pendingArgs == null) {
            Log.w(TAG, "Redundant start requested while physically starting. Ignoring.")
            return
        }

        val broadcaster = leBroadcaster
        if (broadcaster == null || leAudio == null) {
            Log.w(
                TAG,
                "Profiles not initialized, queueing request. " +
                    "leBroadcaster=${broadcaster!=null}, leAudio=${leAudio!=null}",
            )
            pendingArgs = PendingBroadcastArgs(broadcastName, broadcastCode, captureSessionId)
            return
        }

        // Before starting our broadcast, check if there are other active LE audio broadcasts.
        // The framework currently limits maximum concurrent broadcasts (usually to 1).
        // If there's an active one, stop it first.
        val existingBroadcasts = broadcaster.allBroadcastMetadata
        if (existingBroadcasts.isNotEmpty()) {
            Log.i(
                TAG,
                "Found ${existingBroadcasts.size} active broadcast(s). " +
                    "Stopping them before starting live mic.",
            )
            pendingArgs = PendingBroadcastArgs(broadcastName, broadcastCode, captureSessionId)

            if (broadcastState == BroadcastState.STARTING) {
                Log.i(
                    TAG,
                    "Already STARTING and clearing existing broadcasts, avoid redundant stop call.",
                )
                return
            }

            broadcastState = BroadcastState.STARTING
            for (metadata in existingBroadcasts) {
                val id = metadata.broadcastId
                Log.i(TAG, "Stopping existing broadcast: $id")
                broadcaster.stopBroadcast(id)
            }
            return
        }

        // Set fallback group ID for active LE Audio devices
        val audio = leAudio ?: return
        val activeDevice =
            bluetoothAdapter?.getActiveDevices(BluetoothProfile.LE_AUDIO)?.firstOrNull {
                it != null
            }
        val groupId =
            activeDevice?.let { audio.getGroupId(it) }
                ?: BluetoothCsipSetCoordinator.GROUP_ID_INVALID

        when {
            activeDevice == null ->
                Log.d(TAG, "No active LE Audio devices found to set as fallback")
            groupId == BluetoothCsipSetCoordinator.GROUP_ID_INVALID ->
                Log.w(TAG, "Active device has invalid group ID")
            else -> {
                val address = activeDevice.getAnonymizedAddress()
                Log.d(TAG, "Setting fallback group ID: $groupId for active device: $address")
                audio.setBroadcastToUnicastFallbackGroup(groupId)
            }
        }

        // Context Type: Live (0x0400)
        // LTV: Length=3, Type=0x02, Value=0x00, 0x04
        val contextType = byteArrayOf(0x03, 0x02, 0x00, 0x04)
        val rawMd = BluetoothLeAudioContentMetadata.fromRawBytes(contextType)

        val metadata =
            BluetoothLeAudioContentMetadata.Builder(rawMd).setProgramInfo(broadcastName).build()

        val settingsBuilder =
            BluetoothLeBroadcastSettings.Builder()
                .setPublicBroadcast(true)
                .setBroadcastName(broadcastName)
                .addSubgroupSettings(
                    BluetoothLeBroadcastSubgroupSettings.Builder()
                        .setContentMetadata(metadata)
                        .setPreferredQuality(BluetoothLeBroadcastSubgroupSettings.QUALITY_STANDARD)
                        .build()
                )
                .setAudioRecordingSessionId(captureSessionId)

        if (!broadcastCode.isNullOrEmpty()) {
            settingsBuilder.setBroadcastCode(broadcastCode.toByteArray())
        }

        Log.i(TAG, "Requesting leBroadcaster to startBroadcast")
        broadcastState = BroadcastState.STARTING
        pendingArgs = null
        broadcaster.startBroadcast(settingsBuilder.build())
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    open fun stopBroadcast() {
        Log.i(TAG, "stopBroadcast, currentState=$broadcastState")
        if (pendingArgs != null) {
            Log.i(TAG, "Cancelling pending broadcast start")
            pendingArgs = null
            broadcastState = BroadcastState.STOPPED
            mainHandler.post { stateCallback.onBroadcastStopped() }
            return
        }
        when (broadcastState) {
            BroadcastState.STARTING -> {
                Log.i(TAG, "stopBroadcast called while STARTING, marking stop request as pending")
                isStopPending = true
            }
            BroadcastState.STARTED -> {
                if (leBroadcaster != null) {
                    broadcastState = BroadcastState.STOPPING
                    leBroadcaster?.stopBroadcast(currentBroadcastId)
                } else {
                    broadcastState = BroadcastState.STOPPED
                    mainHandler.post { stateCallback.onBroadcastStopped() }
                }
            }
            BroadcastState.STOPPING,
            BroadcastState.STOPPED -> {
                Log.i(TAG, "stopBroadcast ignored, already STOPPING or STOPPED")
            }
        }
    }

    companion object {
        private const val TAG = "LeAudioBroadcastController"
    }
}
