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

import android.Manifest
import android.annotation.RequiresPermission
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothLeBroadcastAssistant
import android.bluetooth.BluetoothLeBroadcastMetadata
import android.bluetooth.BluetoothLeBroadcastReceiveState
import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.settings.bluetooth.Utils
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Sealed interface representing state/connection events for Auracast streams. */
sealed interface AuracastEvent {
    /** Emitted when an audio stream is successfully added. */
    data object StreamAdded : AuracastEvent

    /** Emitted when an audio stream is stopped. */
    data object StreamStopped : AuracastEvent

    /** Emitted when an audio stream is ended. */
    data object StreamEnded : AuracastEvent
}

class AuracastManager private constructor(private val context: Context) {
    /** Interface to synchronously observe synced state changes. */
    interface SyncedStateCallback {
        fun onSyncedStateChanged()
    }

    private val callbacks = mutableSetOf<SyncedStateCallback>()

    fun registerCallback(callback: SyncedStateCallback) {
        synchronized(callbacks) {
            callbacks.add(callback)
        }
    }

    fun unregisterCallback(callback: SyncedStateCallback) {
        synchronized(callbacks) {
            callbacks.remove(callback)
        }
    }

    private fun notifySyncedStateChanged() {
        context.mainExecutor.execute {
            val currentCallbacks = synchronized(callbacks) { callbacks.toList() }
            for (callback in currentCallbacks) {
                callback.onSyncedStateChanged()
            }
        }
    }

    private val assistant: LocalBluetoothLeBroadcastAssistant?
        get() = getLeBroadcastAssistant()

    private fun getLeBroadcastAssistant(): LocalBluetoothLeBroadcastAssistant? {
        val btManager = Utils.getLocalBtManager(context) ?: return null
        return btManager.profileManager?.leAudioBroadcastAssistantProfile
    }

    // True when the assistant is actively scanning for sources.
    private var _isScanning = false

    // List of all broadcast sources that are currently in range.
    private val _foundSources = MutableStateFlow<List<BluetoothLeBroadcastMetadata>>(emptyList())
    val foundSources: StateFlow<List<BluetoothLeBroadcastMetadata>> = _foundSources

    // Map of the current sync states for all found sources, keyed by the sink/receive device.
    private val _syncedStates =
        MutableStateFlow<Map<BluetoothDevice, List<BluetoothLeBroadcastReceiveState>>>(emptyMap())
    val syncedStates: StateFlow<Map<BluetoothDevice, List<BluetoothLeBroadcastReceiveState>>> = _syncedStates

    // The source that most recently failed to connect due to an incorrect password, if any.
    private val _failedPasswordSource = MutableStateFlow<BluetoothLeBroadcastMetadata?>(null)
    val failedPasswordSource: StateFlow<BluetoothLeBroadcastMetadata?> = _failedPasswordSource

    // True if any source has an incorrect password error.
    // This is used to determine whether to show the password entry dialog for a given source.
    private val _hasIncorrectPasswordError = MutableStateFlow(false)
    val hasIncorrectPasswordError: StateFlow<Boolean> = _hasIncorrectPasswordError

    // Data class for tracking pending sources to add to a sink.
    private data class PendingSourceAdd(
        val sourceId: Int,
        val metadata: BluetoothLeBroadcastMetadata,
    )

    // Map of pending sources to add to a sink, keyed by the sink's address.
    // These are encrypted sources that have not yet been added to the sink due to an incorrect
    // password.
    private val pendingAddMetadata = mutableMapOf<String, PendingSourceAdd>()

    // Outflow of connection events like stream added, stopped, or ended.
    private val _events = MutableSharedFlow<AuracastEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<AuracastEvent> = _events.asSharedFlow()

    // Connection tracking counters
    private var activeClients = 0

    private val assistantCallback =
        object : BluetoothLeBroadcastAssistant.Callback {
            override fun onSearchStarted(reason: Int) {
                _isScanning = true
                Log.d(TAG, "onSearchStarted: reason=$reason, isScanning=$_isScanning")
            }

            override fun onSearchStartFailed(reason: Int) {
                _isScanning = assistant?.isSearchInProgress ?: false
                Log.e(TAG, "onSearchStartFailed: reason=$reason, isScanning=$_isScanning")
            }

            override fun onSearchStopped(reason: Int) {
                _isScanning = false
                Log.d(TAG, "onSearchStopped: reason=$reason, isScanning=$_isScanning")
            }

            override fun onSearchStopFailed(reason: Int) {
                _isScanning = assistant?.isSearchInProgress ?: false
                Log.e(TAG, "onSearchStopFailed: reason=$reason, isScanning=$_isScanning")
            }

            override fun onSourceFound(source: BluetoothLeBroadcastMetadata) {
                Log.d(TAG, "onSourceFound: broadcastId=${source.broadcastId}")
                val currentList = _foundSources.value.toMutableList()
                val index = currentList.indexOfFirst { it.broadcastId == source.broadcastId }
                if (index >= 0) {
                    currentList[index] = source
                } else {
                    currentList.add(source)
                }
                // Sort by rssi signal strength descending
                _foundSources.value = currentList.sortedByDescending { it.rssi }
            }

            override fun onSourceLost(broadcastId: Int) {
                Log.d(TAG, "onSourceLost: broadcastId=$broadcastId")
                val currentList = _foundSources.value.toMutableList()
                currentList.removeAll { it.broadcastId == broadcastId }
                _foundSources.value = currentList

                val wasSynced = isAnySinkStreaming(broadcastId)
                if (wasSynced) {
                    _events.tryEmit(AuracastEvent.StreamEnded)
                }
            }

            override fun onReceiveStateChanged(
                sink: BluetoothDevice,
                sourceId: Int,
                state: BluetoothLeBroadcastReceiveState,
            ) {
                Log.d(TAG, "onReceiveStateChanged: sink=$sink, sourceId=$sourceId, state=$state")
                val isStreamingNow = state.bisSyncState.any { isSyncedToBroadcastStream(it) }

                val wasAnySinkStreaming = isAnySinkStreaming(state.broadcastId)
                refreshSourceStates()
                val isAnySinkStreamingNow = isAnySinkStreaming(state.broadcastId)

                // Emit events for stream connection status changes
                if (!wasAnySinkStreaming && isAnySinkStreamingNow) {
                    _events.tryEmit(AuracastEvent.StreamAdded)
                } else if (wasAnySinkStreaming && !isAnySinkStreamingNow) {
                    _events.tryEmit(AuracastEvent.StreamStopped)
                }

                // Emit events for password entry errors
                if (
                    state.bigEncryptionState ==
                        BluetoothLeBroadcastReceiveState.BIG_ENCRYPTION_STATE_BAD_CODE
                ) {
                    // pendingAddMetadata tracks sources that are in the process of being removed
                    // and then added back to the sink after the password has been entered.
                    // Here, only process bad code errors (for showing the password entry dialog) if
                    // this sink is not in the middle of being re-added.
                    if (!pendingAddMetadata.containsKey(sink.address)) {
                        val failingSource =
                            _foundSources.value.find { it.broadcastId == state.broadcastId }
                        if (failingSource != null) {
                            _hasIncorrectPasswordError.value = true
                            _failedPasswordSource.value = failingSource
                        }
                    }
                } else if (isStreamingNow) {
                    // Dismiss the dialog and clear the error state once we successfully sync
                    _hasIncorrectPasswordError.value = false
                    _failedPasswordSource.value = null
                }
            }

            override fun onSourceAdded(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.d(TAG, "onSourceAdded: sink=$sink, sourceId=$sourceId")
                refreshSourceStates()
                _hasIncorrectPasswordError.value = false
                _failedPasswordSource.value = null
            }

            override fun onSourceRemoved(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.d(TAG, "onSourceRemoved: sink=$sink, sourceId=$sourceId")
                val cachedState = _syncedStates.value[sink]?.find { it.sourceId == sourceId }
                val wasSynced =
                    cachedState?.bisSyncState?.any { isSyncedToBroadcastStream(it) } == true
                val broadcastId = cachedState?.broadcastId

                refreshSourceStates()

                val isAnySinkStillSynced =
                    if (broadcastId != null) {
                        isAnySinkStreaming(broadcastId)
                    } else {
                        false
                    }

                if (wasSynced && !isAnySinkStillSynced) {
                    _events.tryEmit(AuracastEvent.StreamEnded)
                }

                val pending = pendingAddMetadata[sink.address]
                if (pending != null && pending.sourceId == sourceId) {
                    pendingAddMetadata.remove(sink.address)
                    try {
                        Log.d(
                            TAG,
                            "Adding pending source after remove to sink $sink: " +
                                "broadcastId=${pending.metadata.broadcastId}",
                        )
                        assistant?.addSource(sink, pending.metadata, true)
                    } catch (e: IllegalStateException) {
                        Log.e(TAG, "Failed to add source: callbacks not registered", e)
                    } catch (e: RuntimeException) {
                        Log.e(
                            TAG,
                            "Failed to add pending source ${pending.metadata.broadcastId}",
                            e,
                        )
                    }
                }
            }

            override fun onSourceAddFailed(
                sink: BluetoothDevice,
                source: BluetoothLeBroadcastMetadata,
                reason: Int,
            ) {
                Log.e(
                    TAG,
                    "onSourceAddFailed: sink=$sink, sourceId=${source.broadcastId}, reason=$reason",
                )
                _hasIncorrectPasswordError.value = true
            }

            override fun onSourceRemoveFailed(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.e(TAG, "onSourceRemoveFailed: sink=$sink, sourceId=$sourceId, reason=$reason")
                val pending = pendingAddMetadata[sink.address]
                if (pending != null && pending.sourceId == sourceId) {
                    pendingAddMetadata.remove(sink.address)
                }
            }

            override fun onSourceModified(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.d(TAG, "onSourceModified: sink=$sink, sourceId=$sourceId, reason=$reason")
            }

            override fun onSourceModifyFailed(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.e(TAG, "onSourceModifyFailed: sink=$sink, sourceId=$sourceId, reason=$reason")
            }

            private fun isAnySinkStreaming(broadcastId: Int): Boolean {
                if (assistant == null) {
                    return false
                }

                return _syncedStates.value.values.flatten().any {
                    it.broadcastId == broadcastId &&
                        it.bisSyncState.any { isSyncedToBroadcastStream(it) }
                }
            }
        }

    @Synchronized
    fun startClientSession() {
        activeClients++
        Log.d(TAG, "startClientSession: activeClients=$activeClients")
        if (activeClients == 1) {
            bindProfileProxy()
        }
    }

    @Synchronized
    fun stopClientSession() {
        activeClients--
        Log.d(TAG, "stopClientSession: activeClients=$activeClients")
        if (activeClients <= 0) {
            activeClients = 0
            unbindProfileProxy()
        }
    }

    @Synchronized
    fun rebindIfActive() {
        if (activeClients > 0) {
            bindProfileProxy()
        }
    }

    private fun bindProfileProxy() {
        val assistant = assistant ?: return
        try {
            assistant.registerServiceCallBack(context.mainExecutor, assistantCallback)
            refreshSourceStates()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register assistant callback", e)
        }
    }

    private fun unbindProfileProxy() {
        stopScan()
        val assistant = assistant
        if (assistant != null) {
            try {
                assistant.unregisterServiceCallBack(assistantCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unregister assistant callback on unbind", e)
            }
        }
        _isScanning = false
        _foundSources.value = emptyList()
        _syncedStates.value = emptyMap()
        notifySyncedStateChanged()
        _failedPasswordSource.value = null
        _hasIncorrectPasswordError.value = false
        pendingAddMetadata.clear()
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    fun startScan() {
        val currentAssistant = assistant
        if (currentAssistant == null) {
            Log.w(TAG, "startScan: assistant is null")
            return
        }
        try {
            currentAssistant.startSearchingForSources(emptyList())
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Failed to start scan: callbacks not registered", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Unexpected Bluetooth runtime failure", e)
        }
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    fun stopScan() {
        val currentAssistant = assistant
        if (currentAssistant == null) return
        try {
            if (currentAssistant.isSearchInProgress) {
                currentAssistant.stopSearchingForSources()
            }
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Failed to stop scan: callbacks not registered", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Unexpected Bluetooth runtime failure", e)
        }
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    fun addSource(source: BluetoothLeBroadcastMetadata, password: String? = null) {
        // Clear password error state when attempting a new connection
        _hasIncorrectPasswordError.value = false

        val assistant = assistant ?: return
        val finalSource =
            if (!password.isNullOrBlank()) {
                BluetoothLeBroadcastMetadata.Builder(source)
                    .setBroadcastCode(password.toByteArray(StandardCharsets.UTF_8))
                    .build()
            } else {
                source
            }

        val sinks = assistant.connectedDevices ?: emptyList()
        if (sinks.isEmpty()) return

        for (sink in sinks) {
            val existingSources = assistant.getAllSources(sink) ?: emptyList()
            val matchingSource = existingSources.find { it.broadcastId == source.broadcastId }
            for (existing in existingSources) {
                if (existing.broadcastId == source.broadcastId) {
                    continue
                }
                try {
                    Log.d(
                        TAG,
                        "Removing other existing source: sourceId=${existing.sourceId} for sink $sink",
                    )
                    assistant.removeSource(sink, existing.sourceId)
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "Failed to remove source: callbacks not registered", e)
                } catch (e: RuntimeException) {
                    Log.e(TAG, "Failed to remove source ${existing.sourceId}", e)
                }
            }
            if (matchingSource != null) {
                try {
                    Log.d(
                        TAG,
                        "Removing existing source: sourceId=${matchingSource.sourceId} for sink $sink",
                    )
                    pendingAddMetadata[sink.address] =
                        PendingSourceAdd(matchingSource.sourceId, finalSource)
                    assistant.removeSource(sink, matchingSource.sourceId)
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "Failed to remove source: callbacks not registered", e)
                    pendingAddMetadata.remove(sink.address)
                } catch (e: RuntimeException) {
                    Log.e(TAG, "Failed to remove source ${matchingSource.sourceId}", e)
                    pendingAddMetadata.remove(sink.address)
                }
            } else {
                try {
                    Log.d(
                        TAG,
                        "Adding new source: broadcastId=${finalSource.broadcastId} to sink $sink",
                    )
                    assistant.addSource(sink, finalSource, true)
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "Failed to add source: callbacks not registered", e)
                } catch (e: RuntimeException) {
                    Log.e(TAG, "Failed to add source ${finalSource.broadcastId}", e)
                }
            }
        }
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    fun removeSource(broadcastId: Int) {
        pendingAddMetadata.values.removeAll { it.metadata.broadcastId == broadcastId }

        val assistant = assistant ?: return
        try {
            val devices = assistant.connectedDevices ?: return
            for (sink in devices) {
                val existingState =
                    assistant.getAllSources(sink)?.find { it.broadcastId == broadcastId }
                if (existingState != null) {
                    Log.d(TAG, "Removing source: sourceId=${existingState.sourceId} for sink $sink")
                    assistant.removeSource(sink, existingState.sourceId)
                }
            }
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Failed to remove source: callbacks not registered", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Failed to remove source $broadcastId", e)
        }
    }

    fun isSyncedToBroadcastStream(syncState: Long): Boolean {
        return syncState != BCAST_RCVR_STATE_BIS_SYNC_NOT_SYNCED &&
            syncState != BCAST_RCVR_STATE_BIS_SYNC_FAILED
    }

    fun isStreamSynced(): Boolean {
        return _syncedStates.value.values.flatten().any { src ->
            src.bisSyncState.any { isSyncedToBroadcastStream(it) }
        }
    }

    fun getSyncedStreamName(): String? {
        for (src in _syncedStates.value.values.flatten()) {
            if (src.bisSyncState.any { isSyncedToBroadcastStream(it) }) {
                val programInfo =
                    src.subgroupMetadata
                        .mapNotNull { it.programInfo }
                        .firstOrNull { it.isNotEmpty() }
                if (programInfo != null) {
                    return programInfo
                }
                val scanMetadata = _foundSources.value.find { it.broadcastId == src.broadcastId }
                val broadcastName = scanMetadata?.broadcastName
                if (!broadcastName.isNullOrEmpty()) {
                    return broadcastName
                }
            }
        }
        return null
    }

    private fun refreshSourceStates() {
        val assistant = assistant ?: return
        val currentStates = mutableMapOf<BluetoothDevice, List<BluetoothLeBroadcastReceiveState>>()
        try {
            val devices = assistant.connectedDevices ?: return
            for (device in devices) {
                try {
                    val sources = assistant.getAllSources(device) ?: continue
                    currentStates[device] = sources
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to get sources for device $device", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get connected devices", e)
        }
        _syncedStates.value = currentStates
        notifySyncedStateChanged()
    }

    fun hasConnectedBuds(): Boolean {
        val assistant = assistant ?: return false
        val sinks = assistant.connectedDevices ?: emptyList()
        return sinks.isNotEmpty()
    }

    fun clearPasswordError() {
        _hasIncorrectPasswordError.value = false
        _failedPasswordSource.value = null
    }

    companion object {
        private const val TAG = "AuracastManager"
        private const val BCAST_RCVR_STATE_BIS_SYNC_NOT_SYNCED = 0x00000000L
        private const val BCAST_RCVR_STATE_BIS_SYNC_FAILED = 0xFFFFFFFFL

        @SuppressLint("StaticFieldLeak") @Volatile private var instance: AuracastManager? = null

        fun getInstance(context: Context): AuracastManager =
            instance
                ?: synchronized(this) {
                    instance ?: AuracastManager(context.applicationContext).also { instance = it }
                }

        @VisibleForTesting
        fun setInstanceForTesting(manager: AuracastManager?) {
            instance = manager
        }
    }
}
