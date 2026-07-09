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

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@SmallTest
@RunWith(RobolectricTestRunner::class)
class LeAudioBroadcastControllerTest {

    private lateinit var controller: LeAudioBroadcastController
    private lateinit var stateCallback: LeAudioBroadcastController.StateCallback
    private lateinit var contextSpy: Context

    @Before
    fun setUp() {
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
}
