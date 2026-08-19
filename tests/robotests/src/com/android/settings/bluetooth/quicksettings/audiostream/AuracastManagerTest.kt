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

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothLeAudioCodecConfigMetadata
import android.bluetooth.BluetoothLeAudioContentMetadata
import android.bluetooth.BluetoothLeBroadcastAssistant
import android.bluetooth.BluetoothLeBroadcastChannel
import android.bluetooth.BluetoothLeBroadcastMetadata
import android.bluetooth.BluetoothLeBroadcastReceiveState
import android.bluetooth.BluetoothLeBroadcastSubgroup
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowBluetoothUtils::class])
@OptIn(ExperimentalCoroutinesApi::class)
class AuracastManagerTest {

    @get:Rule val mockitoRule: OrderRuleProxy = OrderRuleProxy(MockitoJUnit.rule())

    private lateinit var context: Context
    private lateinit var manager: AuracastManager

    @Mock private lateinit var localBtManager: LocalBluetoothManager

    @Mock private lateinit var profileManager: LocalBluetoothProfileManager

    @Mock private lateinit var assistant: LocalBluetoothLeBroadcastAssistant

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        whenever(localBtManager.profileManager).thenReturn(profileManager)
        whenever(profileManager.leAudioBroadcastAssistantProfile).thenReturn(assistant)
        ShadowBluetoothUtils.sLocalBluetoothManager = localBtManager

        manager = AuracastManager.getInstance(context)
        manager.startClientSession()
        ShadowLooper.idleMainLooper()
    }

    @After
    fun tearDown() {
        ShadowBluetoothUtils.sLocalBluetoothManager = null
        ShadowBluetoothUtils.reset()

        // Reset the singleton instance using reflection for pure sandbox isolation
        try {
            val instanceField = AuracastManager::class.java.getDeclaredField("instance")
            instanceField.isAccessible = true
            instanceField.set(null, null)
        } catch (e: NoSuchFieldException) {
            try {
                val companionField = AuracastManager::class.java.getField("Companion")
                val companionObj = companionField.get(null)
                val instanceField = companionObj.javaClass.getDeclaredField("instance")
                instanceField.isAccessible = true
                instanceField.set(companionObj, null)
            } catch (ex: Exception) {
                // Ignore
            }
        } catch (e: Exception) {
            // Ignore
        }
    }

    private fun captureCallback(): BluetoothLeBroadcastAssistant.Callback {
        val captor = ArgumentCaptor.forClass(BluetoothLeBroadcastAssistant.Callback::class.java)
        verify(assistant, atLeastOnce()).registerServiceCallBack(any(), captor.capture())
        return captor.value
    }

    private fun mockMetadata(
        broadcastId: Int,
        rssi: Int = TEST_RSSI_LOW,
        broadcastName: String = "Test-Stream",
    ): BluetoothLeBroadcastMetadata {
        val metadata = mock(BluetoothLeBroadcastMetadata::class.java)
        val sourceDevice = mock(BluetoothDevice::class.java)
        val subgroup = mock(BluetoothLeBroadcastSubgroup::class.java)
        val codecConfig = mock(BluetoothLeAudioCodecConfigMetadata::class.java)
        val contentMetadata = mock(BluetoothLeAudioContentMetadata::class.java)
        val channel = mock(BluetoothLeBroadcastChannel::class.java)
        val channelCodec = mock(BluetoothLeAudioCodecConfigMetadata::class.java)

        whenever(channel.channelIndex).thenReturn(1)
        whenever(channel.codecMetadata).thenReturn(channelCodec)

        whenever(subgroup.codecSpecificConfig).thenReturn(codecConfig)
        whenever(subgroup.contentMetadata).thenReturn(contentMetadata)
        whenever(subgroup.channels).thenReturn(listOf(channel))

        whenever(metadata.broadcastId).thenReturn(broadcastId)
        whenever(metadata.rssi).thenReturn(rssi)
        whenever(metadata.sourceDevice).thenReturn(sourceDevice)
        whenever(metadata.sourceAddressType).thenReturn(BluetoothDevice.ADDRESS_TYPE_RANDOM)
        whenever(metadata.sourceAdvertisingSid).thenReturn(1)
        whenever(metadata.paSyncInterval).thenReturn(0xFFFF)
        whenever(metadata.isEncrypted).thenReturn(true)
        whenever(metadata.broadcastCode).thenReturn(null)
        whenever(metadata.presentationDelayMicros).thenReturn(0)
        whenever(metadata.subgroups).thenReturn(listOf(subgroup))
        whenever(metadata.audioConfigQuality)
            .thenReturn(BluetoothLeBroadcastMetadata.AUDIO_CONFIG_QUALITY_STANDARD)
        whenever(metadata.broadcastName).thenReturn(broadcastName)
        whenever(metadata.publicBroadcastMetadata).thenReturn(null)
        return metadata
    }

    @Test
    fun startClientSession_registersCallback() {
        // Assert startClientSession in setUp registers callback
        verify(assistant, atLeastOnce()).registerServiceCallBack(any(), any())
    }

    @Test
    fun registerCallback_notifiesOnChange() {
        val callback = mock(AuracastManager.SyncedStateCallback::class.java)
        manager.registerCallback(callback)

        val assistantCallback = captureCallback()
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        assistantCallback.onReceiveStateChanged(sink, 1, state)
        ShadowLooper.idleMainLooper()

        verify(callback).onSyncedStateChanged()

        manager.unregisterCallback(callback)
    }

    @Test
    fun unregisterCallback_stopsNotifications() {
        val callback = mock(AuracastManager.SyncedStateCallback::class.java)
        manager.registerCallback(callback)
        manager.unregisterCallback(callback)

        val assistantCallback = captureCallback()
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        assistantCallback.onReceiveStateChanged(sink, 1, state)
        ShadowLooper.idleMainLooper()

        verifyNoInteractions(callback)
    }

    @Test
    fun stopClientSession_clearsStateAndUnregistersCallback() {
        whenever(assistant.isSearchInProgress).thenReturn(true)

        manager.stopClientSession()

        verify(assistant).stopSearchingForSources()
        verify(assistant).unregisterServiceCallBack(any())
        assertThat(manager.foundSources.value).isEmpty()
        assertThat(manager.syncedStates.value).isEmpty()
        assertThat(manager.failedPasswordSource.value).isNull()
        assertThat(manager.hasIncorrectPasswordError.value).isFalse()
    }

    @Test
    fun callbackOnSourceFound_sortsByRssiDescending() {
        val callback = captureCallback()

        val metadataLow = mockMetadata(TEST_BROADCAST_ID_1, rssi = TEST_RSSI_LOW)
        val metadataHigh = mockMetadata(TEST_BROADCAST_ID_2, rssi = TEST_RSSI_HIGH)

        callback.onSourceFound(metadataLow)
        callback.onSourceFound(metadataHigh)

        val result = manager.foundSources.value
        assertThat(result).hasSize(2)
        assertThat(result[0].broadcastId).isEqualTo(TEST_BROADCAST_ID_2)
        assertThat(result[1].broadcastId).isEqualTo(TEST_BROADCAST_ID_1)
    }

    @Test
    fun addSource_withoutConflict_addsToConnectedSinks() {
        val sink = mock(BluetoothDevice::class.java)
        whenever(sink.address).thenReturn(TEST_SINK_ADDRESS_1)
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(emptyList())

        val source = mockMetadata(TEST_BROADCAST_ID_1)

        manager.addSource(source)

        verify(assistant).addSource(eq(sink), eq(source), eq(true))
    }

    @Test
    fun addSource_withConflict_removesOldSourceFirst() {
        // Mock a connected earbud (sink) with ADDRESS_1
        val sink = mock(BluetoothDevice::class.java)
        whenever(sink.address).thenReturn(TEST_SINK_ADDRESS_1)
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))

        // Mock an existing receive state on the earbud representing the OLD stream
        // (TEST_BROADCAST_ID_2)
        // which is registered with the system as sourceId = 12
        val conflictingSource = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(conflictingSource.broadcastId).thenReturn(TEST_BROADCAST_ID_2)
        whenever(conflictingSource.sourceId).thenReturn(12)
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(conflictingSource))

        // Create a mock metadata instance for the NEW stream (TEST_BROADCAST_ID_1)
        val newSource = mockMetadata(TEST_BROADCAST_ID_1)

        // Trigger the addition of the new stream
        manager.addSource(newSource)

        // Assert: The system stopped the old stream (12) first, and then added the new stream
        verify(assistant).removeSource(eq(sink), eq(12))
        verify(assistant).addSource(eq(sink), eq(newSource), eq(true))
    }

    @Test
    fun addSource_matchingExistingSource_removesAndQueuesAddAfterRemoved() {
        val sink = mock(BluetoothDevice::class.java)
        whenever(sink.address).thenReturn(TEST_SINK_ADDRESS_1)
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))

        val matchingState = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(matchingState.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(matchingState.sourceId).thenReturn(34)
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(matchingState))

        val newSource = mockMetadata(TEST_BROADCAST_ID_1)

        manager.addSource(newSource, TEST_PASSWORD)

        verify(assistant).removeSource(eq(sink), eq(34))

        val callback = captureCallback()
        callback.onSourceRemoved(sink, 34, BluetoothStatusCodes.SUCCESS)

        val metadataCaptor = ArgumentCaptor.forClass(BluetoothLeBroadcastMetadata::class.java)
        verify(assistant).addSource(eq(sink), metadataCaptor.capture(), eq(true))
        assertThat(metadataCaptor.value.broadcastId).isEqualTo(TEST_BROADCAST_ID_1)
    }

    @Test
    fun onReceiveStateChanged_syncsStream_emitsStreamAdded() = runTest {
        val eventsList = mutableListOf<AuracastEvent>()
        val collectJob = launch { manager.events.collect { eventsList.add(it) } }
        runCurrent() // Allow coroutine collector to initialize and start subscribing

        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        val callback = captureCallback()
        callback.onReceiveStateChanged(sink, 1, state)

        runCurrent()

        assertThat(eventsList).contains(AuracastEvent.StreamAdded)
        assertThat(manager.isStreamSynced()).isTrue()

        collectJob.cancel()
    }

    @Test
    fun onReceiveStateChanged_stopsStream_emitsStreamStopped() = runTest {
        val sink = mock(BluetoothDevice::class.java)
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))

        val syncedState = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(syncedState.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(syncedState.bisSyncState).thenReturn(listOf(1L))

        whenever(assistant.getAllSources(sink)).thenReturn(listOf(syncedState))
        manager.rebindIfActive()

        val eventsList = mutableListOf<AuracastEvent>()
        val collectJob = launch { manager.events.collect { eventsList.add(it) } }
        runCurrent() // Allow coroutine collector to initialize and start subscribing

        val unsyncedState = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(unsyncedState.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(unsyncedState.bisSyncState).thenReturn(listOf(0L))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(unsyncedState))

        val callback = captureCallback()
        callback.onReceiveStateChanged(sink, 1, unsyncedState)

        runCurrent()

        assertThat(eventsList).contains(AuracastEvent.StreamStopped)
        assertThat(manager.isStreamSynced()).isFalse()

        collectJob.cancel()
    }

    @Test
    fun onReceiveStateChanged_badCodeError_updatesPasswordErrorStates() {
        val sink = mock(BluetoothDevice::class.java)
        whenever(sink.address).thenReturn(TEST_SINK_ADDRESS_1)

        val metadata = mockMetadata(TEST_BROADCAST_ID_1)
        val callback = captureCallback()
        callback.onSourceFound(metadata)

        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(0L))
        whenever(state.bigEncryptionState)
            .thenReturn(BluetoothLeBroadcastReceiveState.BIG_ENCRYPTION_STATE_BAD_CODE)

        callback.onReceiveStateChanged(sink, 1, state)

        assertThat(manager.hasIncorrectPasswordError.value).isTrue()
        assertThat(manager.failedPasswordSource.value).isEqualTo(metadata)
    }

    @Test
    fun clearPasswordError_clearsErrorStates() {
        val sink = mock(BluetoothDevice::class.java)
        whenever(sink.address).thenReturn(TEST_SINK_ADDRESS_1)
        val metadata = mockMetadata(TEST_BROADCAST_ID_1)
        val callback = captureCallback()
        callback.onSourceFound(metadata)

        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(0L))
        whenever(state.bigEncryptionState)
            .thenReturn(BluetoothLeBroadcastReceiveState.BIG_ENCRYPTION_STATE_BAD_CODE)

        callback.onReceiveStateChanged(sink, 1, state)

        assertThat(manager.hasIncorrectPasswordError.value).isTrue()
        assertThat(manager.failedPasswordSource.value).isNotNull()

        manager.clearPasswordError()

        assertThat(manager.hasIncorrectPasswordError.value).isFalse()
        assertThat(manager.failedPasswordSource.value).isNull()
    }

    @Test
    fun getSyncedStreamName_hasProgramInfo_returnsProgramInfo() {
        val TEST_STREAM_NAME = "Test-Stream"
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        val contentMetadata = mock(BluetoothLeAudioContentMetadata::class.java)
        whenever(contentMetadata.programInfo).thenReturn(TEST_STREAM_NAME)

        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(state.subgroupMetadata).thenReturn(listOf(contentMetadata))

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        manager.rebindIfActive()

        assertThat(manager.getSyncedStreamName()).isEqualTo(TEST_STREAM_NAME)
    }

    @Test
    fun getSyncedStreamName_noProgramInfo_hasScanMetadataBroadcastName_returnsBroadcastName() {
        val TEST_BROADCAST_NAME = "Broadcast-Name"
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)

        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(state.subgroupMetadata).thenReturn(emptyList())

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        manager.rebindIfActive()

        val scanMetadata = mockMetadata(TEST_BROADCAST_ID_1, broadcastName = TEST_BROADCAST_NAME)
        val callback = captureCallback()
        callback.onSourceFound(scanMetadata)

        assertThat(manager.getSyncedStreamName()).isEqualTo(TEST_BROADCAST_NAME)
    }

    @Test
    fun getSyncedStreamName_noProgramInfo_noScanMetadataBroadcastName_returnsNull() {
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)

        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(state.subgroupMetadata).thenReturn(emptyList())

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        manager.rebindIfActive()

        assertThat(manager.getSyncedStreamName()).isEqualTo(null)
    }

    class OrderRuleProxy(private val rule: MockitoRule) : org.junit.rules.MethodRule {
        override fun apply(
            base: org.junit.runners.model.Statement,
            method: org.junit.runners.model.FrameworkMethod,
            target: Any,
        ): org.junit.runners.model.Statement {
            return rule.apply(base, method, target)
        }
    }

    private companion object {
        const val TEST_BROADCAST_ID_1 = 123
        const val TEST_BROADCAST_ID_2 = 456
        const val TEST_RSSI_HIGH = -50
        const val TEST_RSSI_LOW = -90
        const val TEST_PASSWORD = "test-broadcast-code"
        const val TEST_SINK_ADDRESS_1 = "11:22:33:44:55:66"
    }
}
