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
import android.bluetooth.BluetoothLeAudioContentMetadata
import android.bluetooth.BluetoothLeBroadcastAssistant
import android.bluetooth.BluetoothLeBroadcastMetadata
import android.bluetooth.BluetoothLeBroadcastReceiveState
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.settings.testutils.shadow.ShadowBluetoothUtils
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant
import com.android.settingslib.bluetooth.LocalBluetoothManager
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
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
    fun stopClientSession_clearsStateAndUnregistersCallbackWithoutStoppingScan() {
        manager.stopClientSession()

        verify(assistant, never()).stopSearchingForSources()
        verify(assistant).unregisterServiceCallBack(any())
        assertThat(manager.syncedStates.value).isEmpty()
    }

    @Test
    fun onReceiveStateChanged_refreshesSyncedStates() {
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        val callback = captureCallback()
        callback.onReceiveStateChanged(sink, 1, state)

        assertThat(manager.isStreamSynced()).isTrue()
        assertThat(manager.syncedStates.value[sink]).containsExactly(state)
    }

    @Test
    fun onSourceAdded_refreshesSyncedStates() {
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        val callback = captureCallback()
        callback.onSourceAdded(sink, 1, 0)

        assertThat(manager.isStreamSynced()).isTrue()
        assertThat(manager.syncedStates.value[sink]).containsExactly(state)
    }

    @Test
    fun onSourceRemoved_refreshesSyncedStates() {
        val sink = mock(BluetoothDevice::class.java)
        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(emptyList())

        val callback = captureCallback()
        callback.onSourceRemoved(sink, 1, 0)

        assertThat(manager.isStreamSynced()).isFalse()
        assertThat(manager.syncedStates.value[sink]).isEmpty()
    }

    @Test
    fun getSyncedStreamName_hasProgramInfo_returnsProgramInfo() {
        val testStreamName = "Test-Stream"
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)
        val contentMetadata = mock(BluetoothLeAudioContentMetadata::class.java)
        whenever(contentMetadata.programInfo).thenReturn(testStreamName)

        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(state.subgroupMetadata).thenReturn(listOf(contentMetadata))

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        manager.rebindIfActive()

        assertThat(manager.getSyncedStreamName()).isEqualTo(testStreamName)
    }

    @Test
    fun getSyncedStreamName_noProgramInfo_returnsNull() {
        val sink = mock(BluetoothDevice::class.java)
        val state = mock(BluetoothLeBroadcastReceiveState::class.java)

        whenever(state.broadcastId).thenReturn(TEST_BROADCAST_ID_1)
        whenever(state.bisSyncState).thenReturn(listOf(1L))
        whenever(state.subgroupMetadata).thenReturn(emptyList())

        whenever(assistant.connectedDevices).thenReturn(listOf(sink))
        whenever(assistant.getAllSources(sink)).thenReturn(listOf(state))

        manager.rebindIfActive()

        assertThat(manager.getSyncedStreamName()).isNull()
    }

    @Test
    fun assistantCallback_unusedCallbacks_doNotThrow() {
        val callback = captureCallback()
        val sink = mock(BluetoothDevice::class.java)
        val metadata = mock(BluetoothLeBroadcastMetadata::class.java)

        callback.onSearchStarted(0)
        callback.onSearchStartFailed(0)
        callback.onSearchStopped(0)
        callback.onSearchStopFailed(0)
        callback.onSourceFound(metadata)
        callback.onSourceLost(TEST_BROADCAST_ID_1)
        callback.onSourceAddFailed(sink, metadata, 0)
        callback.onSourceRemoveFailed(sink, 1, 0)
        callback.onSourceModified(sink, 1, 0)
        callback.onSourceModifyFailed(sink, 1, 0)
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
    }
}
