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

import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothLeBroadcast
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import com.android.settings.testutils.FakeFeatureFactory
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@SmallTest
@RunWith(RobolectricTestRunner::class)
class LeAudioBroadcastControllerTest {

    private lateinit var controller: LeAudioBroadcastController
    private lateinit var stateCallback: LeAudioBroadcastController.StateCallback
    private lateinit var contextSpy: Context
    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        // 1. Provide a real Context to let the business logic naturally obtain
        // the device's real BluetoothAdapter (or null).
        // We do not use mock(), completely avoiding the "Cannot mock final class" crash.
        contextSpy = spy(ApplicationProvider.getApplicationContext<Context>())

        // 2. Mock our custom interface, which is completely legal.
        stateCallback = mock<LeAudioBroadcastController.StateCallback>()

        controller = LeAudioBroadcastController(contextSpy, stateCallback)
    }

    @After
    fun tearDown() {
        // Safely shutdown the executor and unregister callbacks.
        controller.cleanup()
    }

    @Test
    fun testInitAndInitialState() {
        assertThat(controller.isBroadcastStarted).isFalse()
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)

        // Verify that registering a Proxy with the real Adapter during initialization does not
        // crash.
        controller.init()
    }

    @Test
    fun testStartBroadcast_whenProfilesNotReady_queuesPendingArgs() {
        // Since the real Bluetooth Profile connection is asynchronous in the test environment,
        // leBroadcaster must be null at this point.
        // Testing that calling startBroadcast at this time safely adds the arguments to the
        // PendingArgs queue.
        controller.startBroadcast("TestCast", "1234", 101)

        // The state should still be STOPPED, because the broadcast hasn't actually started yet;
        // it's just queued.
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
    }

    @Test
    fun testStopBroadcast_whenPendingArgsExist_cancelsAndCallsCallback() {
        // 1. Simulate the user clicking to start the broadcast first (adding to queue).
        controller.startBroadcast("PendingCast", "pass", 123)

        // 2. Immediately after, the user clicks stop; it should cancel the pending task and trigger
        // the callback immediately.
        controller.stopBroadcast()

        ShadowLooper.idleMainLooper()

        // 3. Verify if the callback was triggered correctly.
        verify(stateCallback).onBroadcastStopped()
    }

    @Test
    fun testStopBroadcast_whenAlreadyStopped_doesNothing() {
        // The initial state itself is STOPPED.
        controller.stopBroadcast()

        // Verify that the system directly ignores this request and does not trigger the callback
        // repeatedly.
        verifyNoInteractions(stateCallback)
    }

    @Test
    fun testCleanup_executesSafely() {
        // Verify that the cleanup logic at the end of the lifecycle runs safely without crashing.
        controller.cleanup()
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
    }

    private fun captureBroadcastCallback(): BluetoothLeBroadcast.Callback {
        val mockAdapter = mock<BluetoothAdapter>()
        val mockManager = mock<BluetoothManager>()
        whenever(contextSpy.getSystemService(BluetoothManager::class.java)).thenReturn(mockManager)
        whenever(mockManager.adapter).thenReturn(mockAdapter)

        controller = LeAudioBroadcastController(contextSpy, stateCallback)
        controller.init()

        val serviceListenerCaptor = argumentCaptor<BluetoothProfile.ServiceListener>()
        verify(mockAdapter)
            .getProfileProxy(
                eq(contextSpy),
                serviceListenerCaptor.capture(),
                eq(BluetoothProfile.LE_AUDIO_BROADCAST),
            )

        val serviceListener = serviceListenerCaptor.firstValue
        val mockBroadcaster = mock<BluetoothLeBroadcast>()
        serviceListener.onServiceConnected(BluetoothProfile.LE_AUDIO_BROADCAST, mockBroadcaster)

        val callbackCaptor = argumentCaptor<BluetoothLeBroadcast.Callback>()
        verify(mockBroadcaster).registerCallback(any(), callbackCaptor.capture())
        return callbackCaptor.firstValue
    }

    @Test
    fun testBroadcastCallback_onBroadcastStopFailed_whenStopping() {
        val broadcastCallback = captureBroadcastCallback()

        // Transition state to STARTED
        broadcastCallback.onBroadcastStarted(0, 100)
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STARTED)

        // Calling stopBroadcast transitions state from STARTED to STOPPING when leBroadcaster is
        // present
        controller.stopBroadcast()
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPING)

        // Trigger stop failed
        broadcastCallback.onBroadcastStopFailed(1)
        ShadowLooper.idleMainLooper()

        // Verify state is STOPPED and onBroadcastStopped is called
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
        verify(stateCallback).onBroadcastStopped()
    }

    @Test
    fun testBroadcastCallback_onBroadcastStopFailed_withPendingArgs() {
        val broadcastCallback = captureBroadcastCallback()

        // queue pending args (leAudio is null, so startBroadcast queues the request)
        controller.startBroadcast("TestCast", "1234", 101)

        // Trigger stop failed
        broadcastCallback.onBroadcastStopFailed(2)
        ShadowLooper.idleMainLooper()

        // Verify state is STOPPED and onBroadcastFailed is called
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
        verify(stateCallback).onBroadcastFailed(2)
    }

    @Test
    fun testBroadcastCallback_onBroadcastStartFailed_logsMetric() {
        val broadcastCallback = captureBroadcastCallback()

        broadcastCallback.onBroadcastStartFailed(2)
        ShadowLooper.idleMainLooper()

        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
        verify(stateCallback).onBroadcastFailed(2)
        verify(featureFactory.metricsFeatureProvider)
            .action(any(), eq(SettingsEnums.ACTION_AURACAST_LIVE_MIC_FAIL), eq(2))
    }

    private data class MockProfiles(
        val serviceListener: BluetoothProfile.ServiceListener,
        val mockBroadcaster: BluetoothLeBroadcast,
        val mockAudio: android.bluetooth.BluetoothLeAudio,
        val broadcastCallback: BluetoothLeBroadcast.Callback,
    )

    private fun setupMockProfiles(): MockProfiles {
        val mockAdapter = mock<BluetoothAdapter>()
        val mockManager = mock<BluetoothManager>()
        whenever(contextSpy.getSystemService(BluetoothManager::class.java)).thenReturn(mockManager)
        whenever(mockManager.adapter).thenReturn(mockAdapter)

        controller = LeAudioBroadcastController(contextSpy, stateCallback)
        controller.init()

        val serviceListenerCaptor = argumentCaptor<BluetoothProfile.ServiceListener>()
        verify(mockAdapter)
            .getProfileProxy(
                eq(contextSpy),
                serviceListenerCaptor.capture(),
                eq(BluetoothProfile.LE_AUDIO_BROADCAST),
            )

        val serviceListener = serviceListenerCaptor.firstValue
        val mockBroadcaster = mock<BluetoothLeBroadcast>()
        val mockAudio = mock<android.bluetooth.BluetoothLeAudio>()

        serviceListener.onServiceConnected(BluetoothProfile.LE_AUDIO_BROADCAST, mockBroadcaster)
        val callbackCaptor = argumentCaptor<BluetoothLeBroadcast.Callback>()
        verify(mockBroadcaster).registerCallback(any(), callbackCaptor.capture())

        serviceListener.onServiceConnected(BluetoothProfile.LE_AUDIO, mockAudio)

        return MockProfiles(serviceListener, mockBroadcaster, mockAudio, callbackCaptor.firstValue)
    }

    @Test
    fun testBroadcastCallback_onBroadcastStopped_withPendingArgs_executesPending() {
        val mocks = setupMockProfiles()

        val mockMetadata = mock<android.bluetooth.BluetoothLeBroadcastMetadata>()
        whenever(mockMetadata.broadcastId).thenReturn(999)
        whenever(mocks.mockBroadcaster.allBroadcastMetadata)
            .thenReturn(listOf(mockMetadata), emptyList())

        // Queue pending args (since allBroadcastMetadata is non-empty, startBroadcast records
        // pendingArgs and calls stopBroadcast(999))
        controller.startBroadcast("TestCast", "1234", 101)

        // Set currentBroadcastId to simulate an existing active local broadcast
        mocks.broadcastCallback.onBroadcastStarted(0, 999)

        // Trigger stop success for our own local broadcast ID
        mocks.broadcastCallback.onBroadcastStopped(0, 999)

        // Idle the main looper to clear Handler postDelayed mechanism (200ms)
        ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)

        // Validation 1: It shouldn't crash because we mocked the underlying proxies
        // Validation 2: Since we simulated execution of checkAndExecutePendingBroadcast,
        // startBroadcast was called with valid proxies. Due to no existing broadcast
        // metadata on the mock, state would drop safely to STARTING.
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STARTING)
    }

    @Test
    fun testBroadcastCallback_onBroadcastStopped_externalBroadcast_executesPending() {
        val mocks = setupMockProfiles()

        // 1. Initial state: Mock the system to say there's NO local broadcast initialized in our
        // controller.
        // currentBroadcastId remains the default -1.

        val mockMetadata = mock<android.bluetooth.BluetoothLeBroadcastMetadata>()
        whenever(mockMetadata.broadcastId).thenReturn(888) // 888 represents an external broadcast
        whenever(mocks.mockBroadcaster.allBroadcastMetadata)
            .thenReturn(listOf(mockMetadata), emptyList())

        // 2. We start a broadcast. Because there is an existing (external) broadcast,
        // it suspends our request into pendingArgs and calls stopBroadcast(888).
        controller.startBroadcast("TestCast", "1234", 101)

        // 3. We simulate the Bluetooth callback reporting that the external broadcast 888 has
        // successfully stopped.
        // Because 888 != currentBroadcastId (-1), it hits the "else" external branch!
        mocks.broadcastCallback.onBroadcastStopped(0, 888)

        // Idle the main looper to flush Handler postDelayed mechanism (200ms)
        ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS)

        // 4. Verification: If the bugs were present, this delayed execution would either:
        // - Hit the premature nullification in checkAndExecutePendingBroadcast() and trigger the
        // anti-spam trap.
        // But since we fixed it, it successfully passes the `startBroadcast` validations and
        // transitions to STARTING
        // while it actually queries the mocks.
        verify(mocks.mockBroadcaster).startBroadcast(any())
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STARTING)
    }

    @Test
    fun testStopBroadcast_whenPendingArgsExist_cancelsAndClearsStateSafely() {
        val mocks = setupMockProfiles()

        val mockMetadata = mock<android.bluetooth.BluetoothLeBroadcastMetadata>()
        whenever(mockMetadata.broadcastId).thenReturn(999)
        whenever(mocks.mockBroadcaster.allBroadcastMetadata).thenReturn(listOf(mockMetadata))

        // Queue pending args (since allBroadcastMetadata has active broadcast 999,
        // startBroadcast records pendingArgs and sets internal state to STARTING organically)
        controller.startBroadcast("PendingCast", "pass", 123)
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STARTING)

        // Calling stopBroadcast should clear pending args, tell callback it's stopped,
        // AND revert the internal state to STOPPED correctly.
        controller.stopBroadcast()

        ShadowLooper.idleMainLooper()
        verify(stateCallback).onBroadcastStopped()
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
    }

    @Test
    fun testStopBroadcast_whenStarting_setsIsStopPending() {
        val mocks = setupMockProfiles()

        // 1. Start broadcast to transition to STARTING state
        controller.startBroadcast(TEST_BROADCAST_NAME, TEST_BROADCAST_CODE, TEST_CAPTURE_SESSION_ID)
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STARTING)

        // 2. Call stopBroadcast while in STARTING state
        controller.stopBroadcast()

        // Verify that it doesn't call stopBroadcast on leBroadcaster yet, but marks it as pending
        verify(mocks.mockBroadcaster, never()).stopBroadcast(any())

        // 3. Simulate the broadcast starting successfully
        mocks.broadcastCallback.onBroadcastStarted(0, TEST_BROADCAST_ID)

        // 4. Since isStopPending was true, it should immediately call stopBroadcast on the proxy
        verify(mocks.mockBroadcaster).stopBroadcast(TEST_BROADCAST_ID)
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPING)
    }

    @Test
    fun testStopBroadcast_whenStartedAndBroadcasterNull_stopsSafely() {
        val mocks = setupMockProfiles()

        // 1. Start broadcast and transition to STARTED
        controller.startBroadcast(TEST_BROADCAST_NAME, TEST_BROADCAST_CODE, TEST_CAPTURE_SESSION_ID)
        mocks.broadcastCallback.onBroadcastStarted(0, TEST_BROADCAST_ID)
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STARTED)

        // 2. Simulate broadcaster disconnect (e.g., Bluetooth turned off)
        mocks.serviceListener.onServiceDisconnected(BluetoothProfile.LE_AUDIO_BROADCAST)

        // 3. Call stopBroadcast
        controller.stopBroadcast()

        ShadowLooper.idleMainLooper()

        // 4. Verify state is safely reverted to STOPPED and callback is triggered
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPED)
        verify(stateCallback).onBroadcastStopped()
    }

    @Test
    fun testStopBroadcast_whenStopping_doesNothing() {
        val mocks = setupMockProfiles()

        // 1. Start broadcast and transition to STARTED
        controller.startBroadcast(TEST_BROADCAST_NAME, TEST_BROADCAST_CODE, TEST_CAPTURE_SESSION_ID)
        mocks.broadcastCallback.onBroadcastStarted(0, TEST_BROADCAST_ID)

        // 2. Call stopBroadcast to transition to STOPPING
        controller.stopBroadcast()
        assertThat(controller.broadcastState)
            .isEqualTo(LeAudioBroadcastController.BroadcastState.STOPPING)

        // 3. Call stopBroadcast again while already STOPPING
        controller.stopBroadcast()

        // 4. Verify stopBroadcast on proxy was only called once (ignored the second call)
        verify(mocks.mockBroadcaster).stopBroadcast(TEST_BROADCAST_ID)
    }

    companion object {
        private const val TEST_BROADCAST_NAME = "TestCast"
        private const val TEST_BROADCAST_CODE = "1234"
        private const val TEST_CAPTURE_SESSION_ID = 101
        private const val TEST_BROADCAST_ID = 123
    }
}
