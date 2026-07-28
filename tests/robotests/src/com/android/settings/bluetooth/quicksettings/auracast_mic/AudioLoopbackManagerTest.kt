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

import android.app.AppOpsManager
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import com.android.settings.testutils.FakeFeatureFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@SmallTest
@RunWith(RobolectricTestRunner::class)
class AudioLoopbackManagerTest {

    private lateinit var manager: AudioLoopbackManager
    private lateinit var context: Context
    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        context = spy(ApplicationProvider.getApplicationContext<Context>())
        manager = AudioLoopbackManager(context)
    }

    @Test
    fun testStartAndStop() {
        manager.start()
        // Calling start again when running should be a no-op
        manager.start()
        manager.stop()
        // Calling stop when not running should be a no-op
        manager.stop()
    }

    @Test
    fun testSetRecordingDeviceId() {
        manager.setRecordingDeviceId(42)
        // Reset back to auto
        manager.setRecordingDeviceId(0)
    }

    @Test
    fun testIsMutedToggleSendsBroadcast() {
        manager.isMuted = true
        assertThat(manager.isMuted).isTrue()
        assertThat(AuracastMicService.isMuted).isTrue()
        verify(context).sendBroadcast(any<Intent>())
    }

    @Test
    fun testLoopbackSession_routingToBleBroadcast() {
        val audioManager = mock<AudioManager>()
        doReturn(audioManager).whenever(context).getSystemService(Context.AUDIO_SERVICE)
        val realAudioManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(AudioManager::class.java)
        val dummyRealDevice =
            realAudioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull()
        if (dummyRealDevice != null) {
            doReturn(arrayOf(dummyRealDevice))
                .whenever(audioManager)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } else {
            doReturn(emptyArray<AudioDeviceInfo>())
                .whenever(audioManager)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }

        manager.start()
        Thread.sleep(300)
        manager.stop()
    }

    @Test
    fun testLoopbackSession_preferredDevices() {
        val audioManager = mock<AudioManager>()
        doReturn(audioManager).whenever(context).getSystemService(Context.AUDIO_SERVICE)

        val realAudioManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(AudioManager::class.java)
        val inDevice = realAudioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull()
        if (inDevice != null) {
            doReturn(arrayOf(inDevice))
                .whenever(audioManager)
                .getDevices(AudioManager.GET_DEVICES_INPUTS)
        } else {
            doReturn(emptyArray<AudioDeviceInfo>())
                .whenever(audioManager)
                .getDevices(AudioManager.GET_DEVICES_INPUTS)
        }

        val outDevice =
            realAudioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull()
        if (outDevice != null) {
            doReturn(arrayOf(outDevice))
                .whenever(audioManager)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } else {
            doReturn(emptyArray<AudioDeviceInfo>())
                .whenever(audioManager)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        }

        if (inDevice != null) {
            manager.setRecordingDeviceId(inDevice.id)
        }

        manager.start()
        Thread.sleep(300)
        manager.stop()
    }

    @Test
    fun testLoopbackSession_mutedAndConsecutiveErrors() {
        manager.isMuted = true
        manager.start()
        Thread.sleep(500)
        manager.stop()
    }

    @Test
    fun testLoopbackSession_toggleMuteWhileRunning() {
        manager.start()
        manager.onPlaybackStarted()
        Thread.sleep(200)

        // Mute - should pause AudioRecord
        manager.isMuted = true
        Thread.sleep(300)

        // Unmute - should resume AudioRecord
        manager.isMuted = false
        Thread.sleep(300)

        manager.stop()
    }

    @Test
    fun testAppOpsManager_calledOnStartMuteStop() {
        val appOpsManager = mock<AppOpsManager>()
        doReturn(appOpsManager).whenever(context).getSystemService(AppOpsManager::class.java)

        manager.start()
        manager.onPlaybackStarted()
        Thread.sleep(100)
        verify(appOpsManager)
            .startOpNoThrow(
                eq(AppOpsManager.OPSTR_RECORD_AUDIO),
                any<Int>(),
                any<String>(),
                anyOrNull<String>(),
                anyOrNull<String>(),
            )

        manager.isMuted = true
        Thread.sleep(100)
        verify(appOpsManager)
            .finishOp(eq(AppOpsManager.OPSTR_RECORD_AUDIO), any<Int>(), any<String>(), anyOrNull())

        manager.isMuted = false
        Thread.sleep(100)
        verify(appOpsManager, times(2))
            .startOpNoThrow(
                eq(AppOpsManager.OPSTR_RECORD_AUDIO),
                any<Int>(),
                any<String>(),
                anyOrNull<String>(),
                anyOrNull<String>(),
            )

        manager.stop()
        verify(appOpsManager, times(2))
            .finishOp(eq(AppOpsManager.OPSTR_RECORD_AUDIO), any<Int>(), any<String>(), anyOrNull())
    }

    @Test
    fun testOnPlaybackStartedAndStopped() {
        val appOpsManager = mock<AppOpsManager>()
        doReturn(appOpsManager).whenever(context).getSystemService(AppOpsManager::class.java)

        manager.start()
        assertThat(manager.isPlaybackStarted).isFalse()

        manager.onPlaybackStarted()
        assertThat(manager.isPlaybackStarted).isTrue()
        verify(appOpsManager)
            .startOpNoThrow(
                eq(AppOpsManager.OPSTR_RECORD_AUDIO),
                any<Int>(),
                any<String>(),
                anyOrNull<String>(),
                anyOrNull<String>(),
            )

        manager.onPlaybackStopped()
        assertThat(manager.isPlaybackStarted).isFalse()
        verify(appOpsManager)
            .finishOp(eq(AppOpsManager.OPSTR_RECORD_AUDIO), any<Int>(), any<String>(), anyOrNull())
    }

    @Test
    fun testLoopbackSession_invalidSessionId_catchesException() {
        manager.audioSessionId = -999
        manager.start()
        Thread.sleep(100)
        manager.stop()

        verify(featureFactory.metricsFeatureProvider)
            .action(
                any(),
                eq(SettingsEnums.ACTION_AURACAST_LIVE_MIC_FAIL),
                eq(BluetoothStatusCodes.ERROR_UNKNOWN),
            )
    }

    @Test
    fun testAppOpsManager_stopWhileMuted_doesNotCallFinishOpAnExtraTime() {
        val appOpsManager = mock<AppOpsManager>()
        doReturn(appOpsManager).whenever(context).getSystemService(AppOpsManager::class.java)

        manager.start()
        manager.onPlaybackStarted()
        Thread.sleep(100)
        verify(appOpsManager)
            .startOpNoThrow(
                eq(AppOpsManager.OPSTR_RECORD_AUDIO),
                any<Int>(),
                any<String>(),
                anyOrNull(),
                anyOrNull(),
            )

        manager.isMuted = true
        Thread.sleep(100)
        verify(appOpsManager, times(1))
            .finishOp(eq(AppOpsManager.OPSTR_RECORD_AUDIO), any<Int>(), any<String>(), anyOrNull())

        manager.stop()
        verify(appOpsManager, times(1))
            .finishOp(eq(AppOpsManager.OPSTR_RECORD_AUDIO), any<Int>(), any<String>(), anyOrNull())
    }

    @Test
    fun testLoopbackSession_successMetric() {
        manager.start()
        Thread.sleep(1000)
        manager.stop()

        verify(featureFactory.metricsFeatureProvider)
            .action(any(), eq(SettingsEnums.ACTION_AURACAST_LIVE_MIC_SUCCESS), any<Int>())
    }
}
