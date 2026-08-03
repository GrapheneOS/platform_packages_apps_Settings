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
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRouting
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.android.settings.overlay.FeatureFactory
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

open class AudioLoopbackManager(private val context: Context) {
    private var loopbackThread: Thread? = null
    @VisibleForTesting @Volatile internal var isRunning = false
    @Volatile private var audioRecord: AudioRecord? = null

    private inline fun <T> withAppOpUpdate(action: () -> T): T {
        synchronized(lock) {
            val wasStarted = isRunning && !isMuted && isPlaybackStarted
            val result = action()
            val shouldBeStarted = isRunning && !isMuted && isPlaybackStarted

            if (wasStarted != shouldBeStarted) {
                val appOps = context.getSystemService(AppOpsManager::class.java)
                if (shouldBeStarted) {
                    appOps?.startOpNoThrow(
                        AppOpsManager.OPSTR_RECORD_AUDIO,
                        Process.myUid(),
                        context.packageName,
                        context.attributionTag,
                        null,
                    )
                } else {
                    appOps?.finishOp(
                        AppOpsManager.OPSTR_RECORD_AUDIO,
                        Process.myUid(),
                        context.packageName,
                        context.attributionTag,
                    )
                }
            }
            return result
        }
    }

    @Volatile private var audioTrack: AudioTrack? = null
    private val metricsFeatureProvider = FeatureFactory.featureFactory.metricsFeatureProvider
    private val audioManager: AudioManager? by lazy {
        context.getSystemService(AudioManager::class.java)
    }
    private var successfulStartTimeMillis: Long = 0L
    private var preferredRecordingDeviceId = 0
    private var preferredPlaybackDeviceId = 0
    private val lock = Any()
    var audioSessionId = AudioManager.AUDIO_SESSION_ID_GENERATE
        set(value) {
            Log.d(TAG, "setAudioSessionId: $value")
            field = value
        }

    @Volatile
    var isMuted = false
        set(value) {
            val shouldProceed = withAppOpUpdate {
                if (field == value) return@withAppOpUpdate false
                Log.i(TAG, "isMuted changed: $value")
                field = value
                true
            }
            if (!shouldProceed) return
            AuracastMicService.isMuted = value
            val stateIntent =
                Intent(AuracastMicService.ACTION_SERVICE_STATE_CHANGED).apply {
                    setPackage(context.packageName)
                }
            context.sendBroadcast(stateIntent)
        }

    @Volatile
    var isPlaybackStarted = false
        @VisibleForTesting
        internal set(value) {
            withAppOpUpdate {
                if (field == value) return@withAppOpUpdate
                Log.i(TAG, "isPlaybackStarted changed: $value")
                field = value
            }
        }

    open fun onPlaybackStarted() {
        Log.i(TAG, "onPlaybackStarted")
        isPlaybackStarted = true
    }

    open fun onPlaybackStopped() {
        Log.i(TAG, "onPlaybackStopped")
        isPlaybackStarted = false
    }

    open fun setRecordingDeviceId(deviceId: Int) {
        preferredRecordingDeviceId = deviceId
        Log.i(TAG, "setRecordingDeviceId: $deviceId")
        val inDevice =
            if (deviceId != 0) {
                getDeviceInfo(deviceId, AudioManager.GET_DEVICES_INPUTS)
            } else {
                null
            }
        audioRecord?.setPreferredDevice(inDevice)
    }

    private fun getDeviceInfo(deviceId: Int, direction: Int): AudioDeviceInfo? {
        if (deviceId == 0) return null // Auto
        val devices = audioManager?.getDevices(direction) ?: return null
        for (info in devices) {
            if (info.id == deviceId) {
                return info
            }
        }
        return null
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    fun start() {
        withAppOpUpdate {
            Log.i(TAG, "start, isRunning= $isRunning")
            if (isRunning) return@withAppOpUpdate

            // Wait for previous loopbackThread to completely finish
            while (loopbackThread != null) {
                Log.i(TAG, "Waiting for previous loopbackThread to terminate...")
                try {
                    (lock as java.lang.Object).wait(1000)
                } catch (e: InterruptedException) {
                    Log.e(TAG, "Interrupted while waiting for previous thread", e)
                    Thread.currentThread().interrupt()
                    return@withAppOpUpdate
                }
            }

            isRunning = true
            loopbackThread =
                Thread { runLoopbackThread() }
                    .apply {
                        priority = Thread.MAX_PRIORITY
                        start()
                    }
        }
    }

    open fun stop() {
        var threadToJoin: Thread? = null
        withAppOpUpdate {
            Log.i(
                TAG,
                "stop, audioRecord=$audioRecord, audioTrack=$audioTrack, isRunning=$isRunning",
            )
            if (!isRunning) return@withAppOpUpdate
            isRunning = false
            // Keep isRunning = false before resetting isPlaybackStarted = false so that the nested
            // withAppOpUpdate evaluates wasStarted as false and avoids duplicating finishOp call.
            isPlaybackStarted = false
            try {
                audioRecord?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to stop audioRecord", e)
            }
            try {
                audioTrack?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to stop audioTrack", e)
            }
            threadToJoin = loopbackThread
        }
        threadToJoin?.let {
            try {
                it.join(1500)
            } catch (e: InterruptedException) {
                Log.e(TAG, "Interrupted while waiting for thread to stop", e)
                Thread.currentThread().interrupt()
            }
        }
    }

    fun routeToBroadcast() {
        Log.i(TAG, "routeToBroadcast")
        val audioTrack = this.audioTrack ?: return
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return
        for (device in devices) {
            Log.v(
                TAG,
                "Output device: type: ${device.type}, " +
                    "id: ${device.id}, name: ${device.productName}",
            )
            if (device.type == AudioDeviceInfo.TYPE_BLE_BROADCAST) {
                Log.i(
                    TAG,
                    "Found BLE Broadcast device: audioTrack.setPreferredDevice: " +
                        "${device.type}, id: ${device.id}, name: ${device.productName}.",
                )
                audioTrack.setPreferredDevice(device)
                return
            }
        }
        Log.w(TAG, "BLE Broadcast device NOT found in output list!")
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private fun runLoopbackThread() {
        Log.d(TAG, "runLoopbackThread")
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            runLoopbackSession()
        } catch (e: Exception) {
            Log.e(TAG, "Exception in runLoopbackThread", e)
        } finally {
            withAppOpUpdate {
                isRunning = false
                loopbackThread = null
                (lock as java.lang.Object).notifyAll()
            }
        }
    }

    private fun runLoopbackSession() {
        Log.i(TAG, "runLoopbackSession")

        // Dynamically build AudioFormats, letting the Android framework handle parsing
        val recordFormat =
            AudioFormat.Builder()
                .setSampleRate(AUDIO_SAMPLE_RATE_HZ)
                .setEncoding(AUDIO_ENCODING_FORMAT)
                .setChannelMask(AUDIO_CHANNEL_IN)
                .build()

        val trackFormat =
            AudioFormat.Builder()
                .setSampleRate(AUDIO_SAMPLE_RATE_HZ)
                .setEncoding(AUDIO_ENCODING_FORMAT)
                .setChannelMask(AUDIO_CHANNEL_OUT)
                .build()

        // Dynamically deduce channel count and bytes per sample
        val channelCount = recordFormat.channelCount
        val bytesPerSample = if (AUDIO_ENCODING_FORMAT == AudioFormat.ENCODING_PCM_16BIT) 2 else 1
        val bytesPerFrame = channelCount * bytesPerSample

        // Consistently use Bytes to calculate the underlying buffer sizes
        val minRecordBufferSizeInBytes =
            AudioRecord.getMinBufferSize(
                recordFormat.sampleRate,
                recordFormat.channelMask,
                recordFormat.encoding,
            )
        val minTrackBufferSizeInBytes =
            AudioTrack.getMinBufferSize(
                trackFormat.sampleRate,
                trackFormat.channelMask,
                trackFormat.encoding,
            )
        val internalMinCapacityInBytes = BUFFER_INTERNAL_MIN_CAPACITY_FRAMES * bytesPerFrame
        // Ensure the values passed to the system are strictly in Bytes and independently aligned
        val finalRecordBufferSizeInBytes =
            max(minRecordBufferSizeInBytes, internalMinCapacityInBytes)
        val finalTrackBufferSizeInBytes = max(minTrackBufferSizeInBytes, internalMinCapacityInBytes)

        try {
            val recordBuilder =
                AudioRecord.Builder()
                    .setContext(context)
                    .setAudioSource(AUDIO_INPUT_SOURCE)
                    .setAudioFormat(recordFormat)
                    .setBufferSizeInBytes(finalRecordBufferSizeInBytes)

            if (audioSessionId != AudioManager.AUDIO_SESSION_ID_GENERATE) {
                recordBuilder.setSessionId(audioSessionId)
            }
            val record = recordBuilder.build()
            audioRecord = record
            audioSessionId = record.audioSessionId
            Log.d(TAG, "AudioSessionId: $audioSessionId")

            val audioAttributes =
                AudioAttributes.Builder()
                    .setUsage(AUDIO_ATTRIBUTES_USAGE)
                    .setContentType(AUDIO_ATTRIBUTES_CONTENT_TYPE)
                    .build()

            audioTrack =
                AudioTrack.Builder()
                    .setContext(context)
                    .setAudioAttributes(audioAttributes)
                    .setAudioFormat(trackFormat)
                    .setBufferSizeInBytes(finalTrackBufferSizeInBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .setSessionId(audioSessionId)
                    .build()

            audioTrack?.addOnRoutingChangedListener(
                AudioRouting.OnRoutingChangedListener { router ->
                    val routedDevice = router.routedDevice
                    val routingTarget =
                        routedDevice?.let { "${it.productName}, Type: ${it.type}" } ?: "None"

                    val currAudioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
                    val isNormalAudioMode = currAudioMode == AudioManager.MODE_NORMAL
                    Log.i(
                        TAG,
                        "Routing Changed! Now routed to: [$routingTarget], " +
                            "currAudioMode: $currAudioMode, " +
                            "isNormalAudioMode: $isNormalAudioMode, " +
                            "AuracastMicService.isServiceRunning: " +
                            "${AuracastMicService.isServiceRunning}",
                    )

                    val isBroadcastOutputExpected =
                        isNormalAudioMode && AuracastMicService.isServiceRunning
                    val isRoutedToOtherDevice =
                        routedDevice != null &&
                            routedDevice.type != AudioDeviceInfo.TYPE_BLE_BROADCAST

                    if (isBroadcastOutputExpected && isRoutedToOtherDevice) {
                        Log.w(
                            TAG,
                            "Broadcast output is expected " +
                                "(MODE_NORMAL, AuracastMicService is running), " +
                                "but AudioTrack is routed to type ${routedDevice.type}. " +
                                "Re-routing to BLE Broadcast to restore broadcast audio output.",
                        )
                        routeToBroadcast()
                    }
                },
                null,
            )

            try {
                audioTrack?.setVolume(1.0f)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to set volume on audioTrack", e)
            }

            // Application-layer data pump array size
            val buffer = ShortArray(BUFFER_LOOPBACK_CHUNK_SIZE)

            // Dynamically calculate I/O underrun-prevention sleep parameters
            val chunkDuration =
                ((buffer.size / channelCount) * 1000L / recordFormat.sampleRate).milliseconds
            val safeSleep = max(1L, chunkDuration.inWholeMilliseconds / 2).milliseconds
            var consecutiveErrorCount = 0

            Log.i(
                TAG,
                "Starting recording and playback, " +
                    "preferredPlaybackDeviceId=$preferredPlaybackDeviceId, " +
                    "preferredRecordingDeviceId=$preferredRecordingDeviceId. " +
                    "ChunkDuration: $chunkDuration, SafeSleep: $safeSleep",
            )

            if (preferredPlaybackDeviceId != 0) {
                val outDevice =
                    getDeviceInfo(preferredPlaybackDeviceId, AudioManager.GET_DEVICES_OUTPUTS)
                if (outDevice != null) {
                    audioTrack?.setPreferredDevice(outDevice)
                } else {
                    Log.w(TAG, "Failed to get preferred playback device")
                }
            } else {
                routeToBroadcast()
            }
            // Prime the buffer first
            buffer.fill(0)
            audioTrack?.write(buffer, 0, buffer.size)
            // Start playing after priming
            audioTrack?.play()

            var playbackHeadPollCount = 0
            while (
                isRunning &&
                    (audioTrack?.playbackHeadPosition ?: 0) == 0 &&
                    playbackHeadPollCount < PLAYBACK_HEAD_POLL_COUNT_MAX
            ) {
                playbackHeadPollCount++
                try {
                    Thread.sleep(PLAYBACK_HEAD_POLL_INTERVAL.inWholeMilliseconds)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            val headPos = audioTrack?.playbackHeadPosition ?: 0
            Log.d(
                TAG,
                "AudioTrack DMA primed PlaybackHeadPosition=$headPos, Polls=$playbackHeadPollCount",
            )
            successfulStartTimeMillis = SystemClock.elapsedRealtime()

            if (preferredRecordingDeviceId != 0) {
                val inDevice =
                    getDeviceInfo(preferredRecordingDeviceId, AudioManager.GET_DEVICES_INPUTS)
                if (inDevice != null) {
                    audioRecord?.setPreferredDevice(inDevice)
                } else {
                    Log.w(TAG, "Failed to get preferred recording device")
                }
            }

            // High-reliability audio read and anti-underrun playback loop
            while (isRunning) {
                if (isMuted || !isPlaybackStarted) {
                    if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        Log.i(
                            TAG,
                            "Stopped recording (isMuted=$isMuted, " +
                                "isPlaybackStarted=$isPlaybackStarted)",
                        )
                        audioRecord?.stop()
                    }
                    buffer.fill(0)
                    val written = audioTrack?.write(buffer, 0, buffer.size) ?: 0
                    if (written <= 0) {
                        try {
                            Thread.sleep(safeSleep.inWholeMilliseconds)
                        } catch (e: InterruptedException) {
                            Thread.currentThread().interrupt()
                        }
                    }
                    continue
                } else {
                    if (audioRecord?.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                        Log.i(
                            TAG,
                            "Started recording (isMuted=$isMuted, " +
                                "isPlaybackStarted=$isPlaybackStarted)",
                        )
                        audioRecord?.startRecording()
                    }
                }

                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    consecutiveErrorCount = 0
                    audioTrack?.write(buffer, 0, read)
                } else {
                    consecutiveErrorCount++
                    // Fill with silence to keep the underlying DMA consumption stream unbroken
                    buffer.fill(0)
                    audioTrack?.write(buffer, 0, buffer.size)

                    // Yield the CPU using the dynamically calculated compensation duration
                    try {
                        Thread.sleep(safeSleep.inWholeMilliseconds)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                    } catch (e: Exception) {
                        Log.w(TAG, "Unexpected exception during loopback sleep", e)
                    }

                    // Fatal error escape hatch (approx. 1 second of consecutive failures > 100)
                    if (consecutiveErrorCount > CONSECUTIVE_READ_ERRORS_MAX) {
                        Log.e(TAG, "Fatal: AudioRecord HAL seems dead. Aborting loopback.")
                        metricsFeatureProvider.action(
                            context,
                            SettingsEnums.ACTION_AURACAST_LIVE_MIC_FAIL,
                            BluetoothStatusCodes.ERROR_HARDWARE_GENERIC,
                        )
                        break
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in audio loopback session", e)
            metricsFeatureProvider.action(
                context,
                SettingsEnums.ACTION_AURACAST_LIVE_MIC_FAIL,
                BluetoothStatusCodes.ERROR_UNKNOWN,
            )
        } finally {
            if (successfulStartTimeMillis > 0L) {
                val durationSeconds =
                    ((SystemClock.elapsedRealtime() - successfulStartTimeMillis) / 1000).toInt()
                if (durationSeconds >= 0) {
                    metricsFeatureProvider.action(
                        context,
                        SettingsEnums.ACTION_AURACAST_LIVE_MIC_SUCCESS,
                        durationSeconds,
                    )
                }
                successfulStartTimeMillis = 0L
            }
            synchronized(lock) {
                Log.i(TAG, "Tearing down session tracks...")
                audioTrack?.let {
                    if (it.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        try {
                            it.stop()
                        } catch (e: Exception) {
                            Log.w(TAG, "Exception while stopping audioTrack during teardown", e)
                        }
                    }
                    it.release()
                }
                audioTrack = null

                audioRecord?.let {
                    if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        try {
                            it.stop()
                        } catch (e: Exception) {
                            Log.w(TAG, "Exception while stopping audioRecord during teardown", e)
                        }
                    }
                    it.release()
                }
                audioRecord = null
            }
        }
    }

    companion object {
        private const val TAG = "AudioLoopbackManager"

        // Audio Hardware & Codec Specification
        private const val AUDIO_INPUT_SOURCE = MediaRecorder.AudioSource.MIC
        private const val AUDIO_SAMPLE_RATE_HZ = 48000
        private const val AUDIO_ENCODING_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val AUDIO_CHANNEL_IN = AudioFormat.CHANNEL_IN_STEREO
        private const val AUDIO_CHANNEL_OUT = AudioFormat.CHANNEL_OUT_STEREO
        private const val AUDIO_ATTRIBUTES_USAGE = AudioAttributes.USAGE_MEDIA
        private const val AUDIO_ATTRIBUTES_CONTENT_TYPE = AudioAttributes.CONTENT_TYPE_SPEECH

        // Ring Buffer & Transfer Chunk Capacity
        private const val BUFFER_INTERNAL_MIN_CAPACITY_FRAMES = 2048
        // 10ms stereo: 480 frames * 2 channels
        private const val BUFFER_LOOPBACK_CHUNK_SIZE = 960

        // Thread Clock & Scheduling Timing
        // Circuit breaker threshold for consecutive read failures (corresponds to approx. 0.5~1
        // second of system unresponsiveness)
        private const val CONSECUTIVE_READ_ERRORS_MAX = 100
        // Max number of polls to check if the playback head has been primed
        private const val PLAYBACK_HEAD_POLL_COUNT_MAX = 50
        private val PLAYBACK_HEAD_POLL_INTERVAL = 10.milliseconds
    }
}
