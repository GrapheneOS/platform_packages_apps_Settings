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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AuracastManager private constructor(private val context: Context) {
    /** Interface to synchronously observe synced state changes. */
    interface SyncedStateCallback {
        fun onSyncedStateChanged()
    }

    private val callbacks = mutableSetOf<SyncedStateCallback>()

    fun registerCallback(callback: SyncedStateCallback) {
        synchronized(callbacks) { callbacks.add(callback) }
    }

    fun unregisterCallback(callback: SyncedStateCallback) {
        synchronized(callbacks) { callbacks.remove(callback) }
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
        get() = Utils.getLocalBtManager(context)?.profileManager?.leAudioBroadcastAssistantProfile

    // Map of the current sync states for all found sources, keyed by the sink/receive device.
    private val _syncedStates =
        MutableStateFlow<Map<BluetoothDevice, List<BluetoothLeBroadcastReceiveState>>>(emptyMap())
    val syncedStates: StateFlow<Map<BluetoothDevice, List<BluetoothLeBroadcastReceiveState>>> =
        _syncedStates

    // Connection tracking counters
    private var activeClients = 0

    private val assistantCallback =
        object : BluetoothLeBroadcastAssistant.Callback {
            override fun onSearchStarted(reason: Int) {}

            override fun onSearchStartFailed(reason: Int) {}

            override fun onSearchStopped(reason: Int) {}

            override fun onSearchStopFailed(reason: Int) {}

            override fun onSourceFound(source: BluetoothLeBroadcastMetadata) {}

            override fun onSourceLost(broadcastId: Int) {}

            override fun onReceiveStateChanged(
                sink: BluetoothDevice,
                sourceId: Int,
                state: BluetoothLeBroadcastReceiveState,
            ) {
                Log.d(TAG, "onReceiveStateChanged: sink=$sink, sourceId=$sourceId, state=$state")
                refreshSourceStates()
            }

            override fun onSourceAdded(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.d(TAG, "onSourceAdded: sink=$sink, sourceId=$sourceId")
                refreshSourceStates()
            }

            override fun onSourceRemoved(sink: BluetoothDevice, sourceId: Int, reason: Int) {
                Log.d(TAG, "onSourceRemoved: sink=$sink, sourceId=$sourceId")
                refreshSourceStates()
            }

            override fun onSourceAddFailed(
                sink: BluetoothDevice,
                source: BluetoothLeBroadcastMetadata,
                reason: Int,
            ) {}

            override fun onSourceRemoveFailed(sink: BluetoothDevice, sourceId: Int, reason: Int) {}

            override fun onSourceModified(sink: BluetoothDevice, sourceId: Int, reason: Int) {}

            override fun onSourceModifyFailed(sink: BluetoothDevice, sourceId: Int, reason: Int) {}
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
        val assistant = assistant
        if (assistant != null) {
            try {
                assistant.unregisterServiceCallBack(assistantCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unregister assistant callback on unbind", e)
            }
        }
        _syncedStates.value = emptyMap()
        notifySyncedStateChanged()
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
                if (!programInfo.isNullOrEmpty()) {
                    return programInfo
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
