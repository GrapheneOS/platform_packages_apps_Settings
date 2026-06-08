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

package com.android.settings.connecteddevice.audiosharing.audiostreams

import android.content.Context
import android.view.accessibility.CaptioningManager
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.Mock
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioStreamCaptionControllerTest {

    @get:Rule val mockitoRule: MockitoRule = MockitoJUnit.rule()

    @Mock private lateinit var context: Context

    @Mock private lateinit var captioningManager: CaptioningManager

    @Mock private lateinit var callback: AudioStreamCaptionController.Callback

    private lateinit var controller: AudioStreamCaptionController

    @Before
    fun setUp() {
        `when`(context.getSystemService(CaptioningManager::class.java))
            .thenReturn(captioningManager)
        controller = AudioStreamCaptionController(context)
    }

    @Test
    fun isCaptioningSupported_managerNull_returnsFalse() {
        `when`(context.getSystemService(CaptioningManager::class.java)).thenReturn(null)
        val testController = AudioStreamCaptionController(context)
        assertThat(testController.isCaptioningSupported()).isFalse()
    }

    @Test
    fun isCaptioningSupported_managerNotNull_returnsTrue() {
        assertThat(controller.isCaptioningSupported()).isTrue()
    }

    @Test
    fun isLiveCaptionEnabled_managerNull_returnsFalse() {
        `when`(context.getSystemService(CaptioningManager::class.java)).thenReturn(null)
        val testController = AudioStreamCaptionController(context)
        assertThat(testController.isLiveCaptionEnabled()).isFalse()
    }

    @Test
    fun isLiveCaptionEnabled_disabled_returnsFalse() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(false)
        assertThat(controller.isLiveCaptionEnabled()).isFalse()
    }

    @Test
    fun isLiveCaptionEnabled_enabled_returnsTrue() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(true)
        assertThat(controller.isLiveCaptionEnabled()).isTrue()
    }

    @Test
    fun toggleLiveCaption_currentlyEnabled_disables() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(true)
        controller.toggleLiveCaption()
        verify(captioningManager).setSystemAudioCaptioningEnabled(false)
    }

    @Test
    fun toggleLiveCaption_currentlyDisabled_enables() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(false)
        controller.toggleLiveCaption()
        verify(captioningManager).setSystemAudioCaptioningEnabled(true)
    }

    @Test
    fun toggleLiveCaption_multipleClicks_tracksPendingState() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(false)
        val orderVerifier = inOrder(captioningManager)

        // Click 1 (target: true)
        controller.toggleLiveCaption()
        orderVerifier.verify(captioningManager).setSystemAudioCaptioningEnabled(true)

        // Click 2 (target: false)
        controller.toggleLiveCaption()
        orderVerifier.verify(captioningManager).setSystemAudioCaptioningEnabled(false)

        // Click 3 (target: true)
        controller.toggleLiveCaption()
        orderVerifier.verify(captioningManager).setSystemAudioCaptioningEnabled(true)
    }

    @Test
    fun onSystemAudioCaptioningChanged_matchingPendingState_clearsPendingAndNotifies() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(false)
        controller.registerCallback(callback)

        val listenerCaptor =
            ArgumentCaptor.forClass(CaptioningManager.CaptioningChangeListener::class.java)
        verify(captioningManager).addCaptioningChangeListener(listenerCaptor.capture())
        val listener = listenerCaptor.value

        // Toggle to true (pendingState = true)
        controller.toggleLiveCaption()
        assertThat(controller.isLiveCaptionEnabled()).isTrue()

        // Trigger change with matching state
        listener.onSystemAudioCaptioningChanged(true)
        verify(callback).onCaptionStateChanged(true)

        // pendingState should be cleared, now it returns real state
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(false)
        assertThat(controller.isLiveCaptionEnabled()).isFalse()
    }

    @Test
    fun onSystemAudioCaptioningChanged_nonMatchingPendingState_ignores() {
        `when`(captioningManager.isSystemAudioCaptioningEnabled).thenReturn(false)
        controller.registerCallback(callback)

        val listenerCaptor =
            ArgumentCaptor.forClass(CaptioningManager.CaptioningChangeListener::class.java)
        verify(captioningManager).addCaptioningChangeListener(listenerCaptor.capture())
        val listener = listenerCaptor.value

        // Click 1 (pendingState = true)
        controller.toggleLiveCaption()
        // Click 2 (pendingState = false)
        controller.toggleLiveCaption()

        // Trigger change with true (non-matching pendingState which is false)
        listener.onSystemAudioCaptioningChanged(true)
        verify(callback, never()).onCaptionStateChanged(anyBoolean())

        // Trigger change with false (matching pendingState)
        listener.onSystemAudioCaptioningChanged(false)
        verify(callback).onCaptionStateChanged(false)
    }

    private fun anyBoolean(): Boolean {
        return org.mockito.ArgumentMatchers.anyBoolean()
    }

    @Test
    fun registerCallback_triggersOnStateChanged() {
        controller.registerCallback(callback)

        val listenerCaptor =
            ArgumentCaptor.forClass(CaptioningManager.CaptioningChangeListener::class.java)
        verify(captioningManager).addCaptioningChangeListener(listenerCaptor.capture())

        val listener = listenerCaptor.value
        assertThat(listener).isNotNull()

        // Trigger change
        listener.onSystemAudioCaptioningChanged(true)
        verify(callback).onCaptionStateChanged(true)
    }

    @Test
    fun unregisterCallback_removesListener() {
        controller.registerCallback(callback)

        val listenerCaptor =
            ArgumentCaptor.forClass(CaptioningManager.CaptioningChangeListener::class.java)
        verify(captioningManager).addCaptioningChangeListener(listenerCaptor.capture())
        val listener = listenerCaptor.value

        controller.unregisterCallback()
        verify(captioningManager).removeCaptioningChangeListener(listener)
    }
}
