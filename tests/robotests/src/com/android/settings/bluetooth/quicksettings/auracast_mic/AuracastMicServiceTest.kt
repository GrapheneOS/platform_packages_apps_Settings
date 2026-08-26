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

import android.app.Application
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import com.android.settings.flags.Flags
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.doNothing
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@SmallTest
@RunWith(RobolectricTestRunner::class)
@EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
class AuracastMicServiceTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()

    private lateinit var service: AuracastMicService
    private lateinit var actualService: AuracastMicService
    private lateinit var contextSpy: Context
    private lateinit var loopbackManager: AudioLoopbackManager
    private lateinit var broadcastController: LeAudioBroadcastController

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        contextSpy = spy(app)

        // Use Robolectric to build the service and inject base context, avoiding reflection
        actualService = Robolectric.buildService(AuracastMicService::class.java).create().get()

        loopbackManager = spy(AudioLoopbackManager(contextSpy))
        broadcastController = mock<LeAudioBroadcastController>()

        actualService.loopbackManager = loopbackManager
        actualService.broadcastController = broadcastController
        service = spy(actualService)

        doReturn(app.packageName).whenever(service).packageName
        doReturn(app.resources).whenever(service).resources
        doNothing().whenever(service).sendBroadcast(any<Intent>())

        val realBluetoothManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        doReturn(realBluetoothManager).whenever(service).getSystemService(Context.BLUETOOTH_SERVICE)
    }

    @After
    fun tearDown() {
        if (::service.isInitialized) {
            Mockito.reset(loopbackManager)
            Mockito.reset(broadcastController)
            // service.onDestroy()
        }
    }

    @Test
    fun onStartCommand_whenIntentNull_stopsSelf() {
        val result = service.onStartCommand(null, 0, 1)
        assertThat(result).isEqualTo(Service.START_NOT_STICKY)
    }

    @Test
    fun onStartCommand_actionStop_returnsStartNotSticky() {
        val intent = Intent(AuracastMicService.ACTION_STOP_BROADCAST)
        val result = service.onStartCommand(intent, 0, 1)
        assertThat(result).isEqualTo(Service.START_NOT_STICKY)
    }

    @Test
    fun onStartCommand_actionToggleMute_returnsStartNotSticky() {
        val intent = Intent(AuracastMicService.ACTION_TOGGLE_MUTE)
        val result = service.onStartCommand(intent, 0, 1)
        assertThat(result).isEqualTo(Service.START_NOT_STICKY)
    }

    @Test
    fun onStartCommand_actionChangeMic() {
        val intent =
            Intent(AuracastMicService.ACTION_CHANGE_MIC).apply {
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_ID, 12)
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_NAME, "Builtin Mic")
            }
        val result = service.onStartCommand(intent, 0, 1)
        assertThat(result).isEqualTo(Service.START_NOT_STICKY)
        verify(loopbackManager).setRecordingDeviceId(12)
    }

    @Test
    fun onStartCommand_actionStartBroadcast() {
        val audioManager = mock<AudioManager>()
        doReturn(audioManager).whenever(service).getSystemService(Context.AUDIO_SERVICE)
        doReturn(12345).whenever(audioManager).generateAudioSessionId()

        val intent =
            Intent(AuracastMicService.ACTION_START_BROADCAST).apply {
                putExtra(AuracastMicService.EXTRA_BROADCAST_NAME, "MyBroadcast")
                putExtra(AuracastMicService.EXTRA_BROADCAST_CODE, "pass123")
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_ID, 101)
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_NAME, "MyMic")
            }

        val result = service.onStartCommand(intent, 0, 1)

        assertThat(result).isEqualTo(Service.START_NOT_STICKY)
        verify(loopbackManager).setRecordingDeviceId(101)
        verify(broadcastController).startBroadcast(eq("MyBroadcast"), eq("pass123"), eq(12345))
    }

    @Test
    fun onStartCommand_actionStartBroadcast_setsContentIntentToQsSetupActivityInNotification() {
        val audioManager = mock<AudioManager>()
        doReturn(audioManager).whenever(service).getSystemService(Context.AUDIO_SERVICE)
        doReturn(12345).whenever(audioManager).generateAudioSessionId()

        val intent =
            Intent(AuracastMicService.ACTION_START_BROADCAST).apply {
                putExtra(AuracastMicService.EXTRA_BROADCAST_NAME, "TestBroadcast")
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_ID, 1)
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_NAME, "Builtin Mic")
            }

        service.onStartCommand(intent, 0, 1)

        val shadowService = shadowOf(service as Service)
        val notification = shadowService.lastForegroundNotification
        assertThat(notification).isNotNull()

        val contentIntent = notification.contentIntent
        assertThat(contentIntent).isNotNull()

        val shadowPendingIntent = shadowOf(contentIntent)
        val savedIntent = shadowPendingIntent.savedIntent
        assertThat(savedIntent).isNotNull()
        assertThat(savedIntent.component?.className).isEqualTo(QsSetupActivity::class.java.name)
        assertThat(savedIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
        assertThat(savedIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP).isNotEqualTo(0)
    }

    @Test
    fun onStartCommand_unknownAction() {
        val intent = Intent("UNKNOWN_ACTION")
        val result = service.onStartCommand(intent, 0, 1)
        assertThat(result).isEqualTo(Service.START_NOT_STICKY)
    }

    @Test
    fun testOnBind_returnsNull() {
        val intent = Intent()
        assertThat(service.onBind(intent)).isNull()
    }

    @Test
    fun testOnDestroy() {
        service.btStateReceiver = null
        service.onDestroy()
        assertThat(AuracastMicService.isServiceRunning).isFalse()
        assertThat(AuracastMicService.isMuted).isFalse()
        verify(loopbackManager).stop()
        verify(broadcastController).cleanup()
    }

    @Test
    fun testAudioDeviceCallback_onAudioDevicesAdded() {
        val callback = service.audioDeviceCallback

        // Get a real device from the real device to replace the mock
        val realAudioManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(AudioManager::class.java)
        val dummyDevice =
            realAudioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull()

        if (dummyDevice != null) {
            callback.onAudioDevicesAdded(arrayOf(dummyDevice))
        }
    }

    @Test
    fun testAudioDeviceCallback_onAudioDevicesRemoved() {
        val callback = service.audioDeviceCallback

        // Get a real device from the real device to replace the mock
        val realAudioManager =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(AudioManager::class.java)
        val dummyDevice =
            realAudioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull()

        val audioManager = mock<AudioManager>()
        doReturn(audioManager).whenever(service).getSystemService(Context.AUDIO_SERVICE)
        doReturn(emptyArray<AudioDeviceInfo>())
            .whenever(audioManager)
            .getDevices(AudioManager.GET_DEVICES_INPUTS)

        if (dummyDevice != null) {
            callback.onAudioDevicesRemoved(arrayOf(dummyDevice))
        }
    }

    @Test
    fun testBtStateReceiver_whenBluetoothTurningOff_stopsBroadcast() {
        val intent =
            Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_TURNING_OFF)
            }
        val context = ApplicationProvider.getApplicationContext<Context>()

        service.onCreate()

        service.loopbackManager = loopbackManager
        service.broadcastController = broadcastController

        val receiver = service.btStateReceiver
        assertThat(receiver).isNotNull()

        receiver?.onReceive(context, intent)

        val shadowApp = shadowOf(context as Application)
        val nextService = shadowApp.peekNextStartedService()
        assertThat(nextService).isNotNull()
        assertThat(nextService.getBooleanExtra(AuracastMicService.EXTRA_FORCE_STOP, false)).isTrue()
    }

    @Test
    fun onStartCommand_actionStop_whenExceptionOccurs_performsFallbackRecovery() {
        doThrow(RuntimeException("Mock broadcast stop failure"))
            .whenever(broadcastController).stopBroadcast()

        val intent = Intent(AuracastMicService.ACTION_STOP_BROADCAST)
        service.onStartCommand(intent, 0, 1)

        verify(loopbackManager, timeout(TEST_TIMEOUT_MS)).stop()
        verify(service, timeout(TEST_TIMEOUT_MS)).stopForeground(Service.STOP_FOREGROUND_REMOVE)
        verify(service, timeout(TEST_TIMEOUT_MS)).stopSelf()
    }

    @Test
    fun onStartCommand_actionStop_withForceStop_stopsService() {
        val intent = Intent(AuracastMicService.ACTION_STOP_BROADCAST)
        intent.putExtra(AuracastMicService.EXTRA_FORCE_STOP, true)
        service.onStartCommand(intent, 0, 1)

        verify(loopbackManager, timeout(TEST_TIMEOUT_MS)).stop()
        verify(service, timeout(TEST_TIMEOUT_MS)).stopForeground(Service.STOP_FOREGROUND_REMOVE)
        verify(service, timeout(TEST_TIMEOUT_MS)).stopSelf()
    }

    @Test
    fun broadcastStateCallback_onPlaybackStartedAndStopped_updatesLoopbackAndPlaybackState() {
        actualService.broadcastStateCallback.onPlaybackStarted(0, 1)
        verify(loopbackManager).onPlaybackStarted()
        assertThat(loopbackManager.isPlaybackStarted).isTrue()

        actualService.broadcastStateCallback.onPlaybackStopped(0, 1)
        verify(loopbackManager).onPlaybackStopped()
        assertThat(loopbackManager.isPlaybackStarted).isFalse()
    }

    @Test
    fun broadcastStateCallback_onBroadcastStarted_startsLoopback() {
        actualService.broadcastStateCallback.onBroadcastStarted(101)

        assertThat(actualService.isBroadcasting).isTrue()
        assertThat(actualService.isLoopbackStarted).isTrue()
        assertThat(actualService.loopbackManager.isRunning).isTrue()
    }

    @Test
    fun broadcastStateCallback_onBroadcastStopped_tearsDownLoopbackAndService() {
        actualService.broadcastStateCallback.onBroadcastStarted(101)

        actualService.broadcastStateCallback.onBroadcastStopped()

        assertThat(actualService.isBroadcasting).isFalse()
        verify(loopbackManager).stop()
        val shadowService = shadowOf(actualService as Service)
        assertThat(shadowService.isStoppedBySelf).isTrue()
        assertThat(shadowService.isForegroundStopped).isTrue()
    }

    @Test
    fun broadcastStateCallback_onBroadcastFailed_tearsDownService() {
        actualService.broadcastStateCallback.onBroadcastStarted(101)

        actualService.broadcastStateCallback.onBroadcastFailed(1)

        assertThat(actualService.isBroadcasting).isFalse()
        val shadowService = shadowOf(actualService as Service)
        assertThat(shadowService.isStoppedBySelf).isTrue()
        assertThat(shadowService.isForegroundStopped).isTrue()
    }

    @Test
    fun getDefaultBroadcastName_returnsNameWithFourDigitPostfix() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = AuracastMicService.getDefaultBroadcastName(context)
        assertThat(name).contains("_")

        val prefix = name.substringBeforeLast("_")
        assertThat(prefix).isNotEmpty()

        val postfixStr = name.substringAfterLast("_")
        val postfix = postfixStr.toIntOrNull()
        assertThat(postfix).isNotNull()
        assertThat(postfix).isAtLeast(AuracastMicService.BROADCAST_NAME_POSTFIX_MIN)
        assertThat(postfix).isAtMost(AuracastMicService.BROADCAST_NAME_POSTFIX_MAX)
        assertThat(name.toByteArray(Charsets.UTF_8).size)
            .isAtMost(AuracastMicService.BROADCAST_NAME_MAX_LENGTH)
    }

    @Test
    fun getDefaultBroadcastName_whenSecurityExceptionThrown_fallsBackToBuildModel() {
        val mockContext = mock<Context>()
        val mockBluetoothManager = mock<BluetoothManager>()
        val mockBluetoothAdapter = mock<BluetoothAdapter>()

        doReturn(mockBluetoothManager)
            .whenever(mockContext)
            .getSystemService(BluetoothManager::class.java)
        doReturn(mockBluetoothAdapter).whenever(mockBluetoothManager).adapter
        doThrow(SecurityException("Mock permission denied")).whenever(mockBluetoothAdapter).name

        val name = AuracastMicService.getDefaultBroadcastName(mockContext)
        assertThat(name).contains("_")

        val prefix = name.substringBeforeLast("_")
        var expectedPrefix = Build.MODEL
        val maxPrefixLength =
            AuracastMicService.BROADCAST_NAME_MAX_LENGTH -
                AuracastMicService.BROADCAST_NAME_POSTFIX_LENGTH
        while (expectedPrefix.toByteArray(Charsets.UTF_8).size > maxPrefixLength) {
            val lastCodePoint = expectedPrefix.codePointBefore(expectedPrefix.length)
            expectedPrefix = expectedPrefix.dropLast(Character.charCount(lastCodePoint))
        }
        expectedPrefix = expectedPrefix.trimEnd()
        assertThat(prefix).isEqualTo(expectedPrefix)

        val postfix = name.substringAfterLast("_").toIntOrNull()
        assertThat(postfix).isNotNull()
        assertThat(postfix).isAtLeast(AuracastMicService.BROADCAST_NAME_POSTFIX_MIN)
        assertThat(postfix).isAtMost(AuracastMicService.BROADCAST_NAME_POSTFIX_MAX)
        assertThat(name.toByteArray(Charsets.UTF_8).size)
            .isAtMost(AuracastMicService.BROADCAST_NAME_MAX_LENGTH)
    }

    @Test
    fun getDefaultBroadcastName_returnsNameWithUTF8ByteLengthTruncation() {
        val mockContext = mock<Context>()
        val mockBluetoothManager = mock<BluetoothManager>()
        val mockBluetoothAdapter = mock<BluetoothAdapter>()

        // Musical symbol G clef, takes 4 bytes and uses a surrogate pair
        val testLongName = "\uD834\uDD1E".repeat(15)
        doReturn(mockBluetoothManager)
            .whenever(mockContext)
            .getSystemService(BluetoothManager::class.java)
        doReturn(mockBluetoothAdapter).whenever(mockBluetoothManager).adapter
        doReturn(testLongName).whenever(mockBluetoothAdapter).name

        val name = AuracastMicService.getDefaultBroadcastName(mockContext)

        val prefix = name.substringBeforeLast("_")

        assertThat(prefix.toByteArray(Charsets.UTF_8).size)
            .isAtMost(
                AuracastMicService.BROADCAST_NAME_MAX_LENGTH -
                    AuracastMicService.BROADCAST_NAME_POSTFIX_LENGTH
            )

        // Ensure the last character isn't an invalid isolated high surrogate
        if (prefix.isNotEmpty()) {
            val validEnding = !Character.isHighSurrogate(prefix.last())
            assertThat(validEnding).isTrue()
        }

        assertThat(name.toByteArray(Charsets.UTF_8).size)
            .isAtMost(AuracastMicService.BROADCAST_NAME_MAX_LENGTH)
    }

    companion object {
        private const val TEST_TIMEOUT_MS = 5000L
    }
}
