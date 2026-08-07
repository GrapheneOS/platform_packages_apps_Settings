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

import android.Manifest
import android.annotation.RequiresPermission
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.android.settings.R
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.hours

open class AuracastMicService : Service() {

    private val serviceExecutor = Executors.newSingleThreadExecutor()

    private var mediaSession: MediaSession? = null
    private var lastBroadcastName = ""
    private var lastMicDeviceName = ""

    @VisibleForTesting internal var btStateReceiver: BroadcastReceiver? = null
    @VisibleForTesting internal lateinit var loopbackManager: AudioLoopbackManager
    @VisibleForTesting internal lateinit var broadcastController: LeAudioBroadcastController

    @VisibleForTesting internal var isBroadcasting = false
    @VisibleForTesting internal var isLoopbackStarted = false

    @get:VisibleForTesting
    internal val audioDeviceCallback =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                super.onAudioDevicesAdded(addedDevices)
                var hasWiredMicAdded = false
                for (device in addedDevices ?: emptyArray()) {
                    if (device.type == AudioDeviceInfo.TYPE_BLE_BROADCAST) {
                        Log.i(
                            TAG,
                            "SUCCESS! [OnCallback] BLE Broadcast device appeared " +
                                "in system output list!",
                        )
                        if (isLoopbackStarted) {
                            loopbackManager.routeToBroadcast()
                        } else {
                            checkAndStartLoopback()
                        }
                    } else if (
                        device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            device.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    ) {
                        hasWiredMicAdded = true
                    }
                }
                if (hasWiredMicAdded) {
                    updateMicUiState()
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                super.onAudioDevicesRemoved(removedDevices)
                var hasWiredMicRemoved = false
                for (device in removedDevices ?: emptyArray()) {
                    if (
                        device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            device.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    ) {
                        hasWiredMicRemoved = true
                    }
                }
                if (hasWiredMicRemoved) {
                    updateMicUiState()
                }
            }
        }

    private fun updateMicUiState() {
        val audioManager = getSystemService(AudioManager::class.java)
        val allDevices = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS) ?: emptyArray()
        val wiredDevice = allDevices.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                info.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val cleanMicName =
            if (wiredDevice != null) {
                wiredDevice.productName?.toString()
                    ?: getString(R.string.auracast_mic_default_wired_mic_name)
            } else {
                getString(R.string.auracast_mic_default_built_in_mic_name)
            }
        Log.i(TAG, "updateMicUiState: hotplug detected, updating UMO chip to: $cleanMicName")
        lastMicDeviceName = cleanMicName
        val newDeviceId =
            wiredDevice?.id
                ?: allDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }?.id
                ?: 0
        loopbackManager.setRecordingDeviceId(newDeviceId)
        updateMediaMetadata(lastBroadcastName, lastMicDeviceName)
        updateUmoNotification(lastBroadcastName, lastMicDeviceName)
    }

    private fun checkAndStartLoopback() {
        if (isBroadcasting && !isLoopbackStarted) {
            Log.i(TAG, "Both Preconditions met! Starting AudioLoopbackManager...")
            isLoopbackStarted = true
            loopbackManager.start()
        } else {
            Log.d(
                TAG,
                "checkAndStartLoopback: isBroadcasting=$isBroadcasting, " +
                    "isLoopbackStarted=$isLoopbackStarted. Not starting loopback.",
            )
        }
    }

    @get:VisibleForTesting
    internal val broadcastStateCallback =
        object : LeAudioBroadcastController.StateCallback {
            override fun onBroadcastStarted(broadcastId: Int) {
                Log.i(TAG, "BroadcastStarted ID: $broadcastId")
                isBroadcasting = true
                checkAndStartLoopback()
            }

            override fun onBroadcastStopped() {
                Log.i(TAG, "BroadcastStopped")
                isBroadcasting = false
                loopbackManager.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            override fun onBroadcastFailed(reason: Int) {
                Log.e(TAG, "BroadcastFailed reason: $reason")
                isBroadcasting = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            override fun onPlaybackStarted(reason: Int, broadcastId: Int) {
                Log.d(TAG, "onPlaybackStarted: reason=$reason, id=$broadcastId")
                loopbackManager.onPlaybackStarted()
                updatePlaybackState()
                updateUmoNotification(lastBroadcastName, lastMicDeviceName)
            }

            override fun onPlaybackStopped(reason: Int, broadcastId: Int) {
                Log.d(TAG, "onPlaybackStopped: reason=$reason, id=$broadcastId")
                loopbackManager.onPlaybackStopped()
                updatePlaybackState()
                updateUmoNotification(lastBroadcastName, lastMicDeviceName)
            }
        }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "onCreate")
        isServiceRunning = true
        val stateIntent = Intent(ACTION_SERVICE_STATE_CHANGED).apply { setPackage(packageName) }
        sendBroadcast(stateIntent)
        lastBroadcastName = getDefaultBroadcastName(this)
        lastMicDeviceName = getString(R.string.auracast_mic_default_built_in_mic_name)
        mediaSession = MediaSession(this, "AuracastMicSession").apply { isActive = true }
        loopbackManager = AudioLoopbackManager(this)

        val audioManager = getSystemService(AudioManager::class.java)
        audioManager?.registerAudioDeviceCallback(audioDeviceCallback, null)

        btStateReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                        if (
                            state == BluetoothAdapter.STATE_TURNING_OFF ||
                                state == BluetoothAdapter.STATE_OFF
                        ) {
                            Log.i(TAG, "BT turning off detected during live session, self stopping")
                            val stopIntent =
                                Intent(this@AuracastMicService, AuracastMicService::class.java)
                                    .apply {
                                        setAction(ACTION_STOP_BROADCAST)
                                        putExtra(EXTRA_FORCE_STOP, true)
                                    }
                            startService(stopIntent)
                        }
                    }
                }
            }
        registerReceiver(
            btStateReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            Context.RECEIVER_NOT_EXPORTED,
        )

        broadcastController =
            LeAudioBroadcastController(
                this,
                broadcastStateCallback,
            )
        broadcastController.init()
    }

    @SuppressLint("IncorrectRequiresPermissionPropagation")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            Log.w(
                TAG,
                "onStartCommand: intent is null, stop service to prevent accidental broadcasting",
            )
            stopSelf()
            return START_NOT_STICKY
        }
        Log.i(TAG, "onStartCommand, intent action: ${intent.action}")

        if (intent.action == ACTION_STOP_BROADCAST) {
            val forceStop = intent.getBooleanExtra(EXTRA_FORCE_STOP, false)
            Log.i(
                TAG,
                "Received STOP intent, executing teardown asynchronously in background thread " +
                    "to prevent Main Thread ANR, forceStop=$forceStop",
            )
            serviceExecutor.execute {
                loopbackManager.stop()
                val hasError =
                    try {
                        broadcastController.stopBroadcast()
                        false
                    } catch (e: Exception) {
                        Log.e(TAG, "Error during asynchronous broadcast teardown", e)
                        true
                    }

                if (forceStop || hasError) {
                    Log.i(TAG, "Tear-down execution complete, stopping foreground and self")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_TOGGLE_MUTE) {
            loopbackManager.isMuted = !loopbackManager.isMuted
            Log.i(
                TAG,
                "Received ACTION_TOGGLE_MUTE, Muted state is now: ${loopbackManager.isMuted}",
            )
            updatePlaybackState()
            updateUmoNotification(lastBroadcastName, lastMicDeviceName)
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_CHANGE_MIC) {
            val micDeviceId = intent.getIntExtra(EXTRA_MIC_DEVICE_ID, 0)
            if (micDeviceId != 0) {
                Log.i(TAG, "Received CHANGE_MIC intent: $micDeviceId")
                loopbackManager.setRecordingDeviceId(micDeviceId)
                val cleanName =
                    intent.getStringExtra(EXTRA_MIC_DEVICE_NAME)
                        ?: getString(R.string.auracast_mic_default_built_in_mic_name)
                lastMicDeviceName = cleanName
                updateMediaMetadata(lastBroadcastName, lastMicDeviceName)
                updateUmoNotification(lastBroadcastName, lastMicDeviceName)
            }
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_START_BROADCAST) {
            // Handle incoming Broadcast start configuration
            val broadcastName =
                intent.getStringExtra(EXTRA_BROADCAST_NAME)?.takeIf { it.isNotBlank() }
                    ?: lastBroadcastName
            val broadcastCode = intent.getStringExtra(EXTRA_BROADCAST_CODE) ?: ""
            val micDeviceId = intent.getIntExtra(EXTRA_MIC_DEVICE_ID, 0)
            val micDeviceName =
                intent.getStringExtra(EXTRA_MIC_DEVICE_NAME)
                    ?: getString(R.string.auracast_mic_default_built_in_mic_name)

            lastBroadcastName = broadcastName
            lastMicDeviceName = micDeviceName

            startLiveMicMechanism(broadcastName, broadcastCode, micDeviceId, micDeviceName)
        } else {
            Log.w(TAG, "Unknown action: ${intent.action}, ignoring")
        }

        return START_NOT_STICKY
    }

    @RequiresPermission(
        allOf = [Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_PRIVILEGED]
    )
    private fun startLiveMicMechanism(
        name: String,
        code: String,
        micDeviceId: Int,
        micDeviceName: String,
    ) {
        Log.d(
            TAG,
            "startLiveMicMechanism name: $name, code: $code, micDeviceId: $micDeviceId, " +
                "micName: $micDeviceName",
        )
        val audioManager = getSystemService(AudioManager::class.java)
        val sessionId =
            audioManager?.generateAudioSessionId() ?: AudioManager.AUDIO_SESSION_ID_GENERATE

        loopbackManager.audioSessionId = sessionId
        if (micDeviceId != 0) {
            loopbackManager.setRecordingDeviceId(micDeviceId)
        }

        // Universal Media Object (UMO) Integration
        setupMediaSessionCallbacks()
        updateMediaMetadata(name, micDeviceName)
        updatePlaybackState()
        updateUmoNotification(name, micDeviceName)

        broadcastController.startBroadcast(name, code, sessionId)
    }

    private fun setupMediaSessionCallbacks() {
        mediaSession?.setCallback(
            object : MediaSession.Callback() {
                override fun onPlay() {
                    Log.i(TAG, "MediaSession Callback: onPlay (Unmute)")
                    if (loopbackManager.isMuted) {
                        loopbackManager.isMuted = false
                        updatePlaybackState()
                        updateUmoNotification(lastBroadcastName, lastMicDeviceName)
                    }
                }

                override fun onPause() {
                    Log.i(TAG, "MediaSession Callback: onPause (Mute)")
                    if (!loopbackManager.isMuted) {
                        loopbackManager.isMuted = true
                        updatePlaybackState()
                        updateUmoNotification(lastBroadcastName, lastMicDeviceName)
                    }
                }

                override fun onCustomAction(action: String, extras: Bundle?) {
                    Log.i(TAG, "MediaSession Callback: onCustomAction=$action")
                    when (action) {
                        CUSTOM_ACTION_STOP -> {
                            Log.i(TAG, "Stop broadcast request received via custom action")
                            val stopIntent =
                                Intent(this@AuracastMicService, AuracastMicService::class.java)
                                    .apply { setAction(ACTION_STOP_BROADCAST) }
                            startService(stopIntent)
                        }
                    }
                }
            }
        )
    }

    private fun getAlbumArtBitmap(): Bitmap? {
        var bitmap: Bitmap? = null
        val maxDim = 800
        try {
            val secureImageUri =
                Settings.Secure.getString(contentResolver, "bluetooth_le_broadcast_image_uri")
            if (!secureImageUri.isNullOrEmpty()) {
                val uri = secureImageUri.toUri()
                val options = BitmapFactory.Options()
                options.inJustDecodeBounds = true
                contentResolver.openInputStream(uri)?.use { inputStream ->
                    BitmapFactory.decodeStream(inputStream, null, options)
                }
                var sampleSize = 1
                while (
                    options.outWidth / sampleSize > maxDim ||
                        options.outHeight / sampleSize > maxDim
                ) {
                    sampleSize *= 2
                }
                options.inJustDecodeBounds = false
                options.inSampleSize = sampleSize

                if (Thread.currentThread().isInterrupted) return null

                contentResolver.openInputStream(uri)?.use { inputStream ->
                    bitmap = BitmapFactory.decodeStream(inputStream, null, options)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load secure image uri for UMO background", e)
        }

        if (Thread.currentThread().isInterrupted) return null

        if (bitmap == null) {
            try {
                bitmap = BitmapFactory.decodeResource(resources, R.drawable.bg_umo_default)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load default ai image", e)
            }
        }

        if (Thread.currentThread().isInterrupted) return null

        bitmap?.let {
            if (it.width > maxDim || it.height > maxDim) {
                val scale = maxDim.toFloat() / kotlin.math.max(it.width, it.height)
                val newWidth = (it.width * scale).toInt()
                val newHeight = (it.height * scale).toInt()
                try {
                    val scaled = it.scale(newWidth, newHeight, true)
                    if (scaled != it) {
                        it.recycle()
                    }
                    bitmap = scaled
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to scale bitmap", e)
                }
            }
        }
        return bitmap
    }

    private fun updateMediaMetadata(broadcastName: String, micDeviceName: String) {
        val session = mediaSession ?: return
        val builder =
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, broadcastName)
                .putString(
                    MediaMetadata.METADATA_KEY_ARTIST,
                    getString(R.string.auracast_mic_umo_artist),
                )
                .putString(MediaMetadata.METADATA_KEY_ALBUM, micDeviceName)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, 24.hours.inWholeMilliseconds)

        session.setMetadata(builder.build())

        serviceExecutor.execute {
            val bitmap = getAlbumArtBitmap()
            if (bitmap != null) {
                builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bitmap)
                builder.putBitmap(MediaMetadata.METADATA_KEY_ART, bitmap)
                session.setMetadata(builder.build())
            }
        }
    }

    private fun updatePlaybackState() {
        val session = mediaSession ?: return
        val isMuted = loopbackManager.isMuted
        val isPlaybackStarted = loopbackManager.isPlaybackStarted
        val state =
            if (isMuted || !isPlaybackStarted) {
                PlaybackState.STATE_PAUSED
            } else {
                PlaybackState.STATE_PLAYING
            }

        val actions = (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)

        // Declare CustomAction for Stop/Terminate button
        val stopCustomAction =
            PlaybackState.CustomAction.Builder(
                    CUSTOM_ACTION_STOP,
                    "Stop",
                    android.R.drawable.ic_menu_close_clear_cancel,
                )
                .build()

        val playbackState =
            PlaybackState.Builder()
                .setState(
                    state,
                    // 100% position to force full-length wavy scrubber waves rendering
                    24.hours.inWholeMilliseconds,
                    1.0f,
                )
                .setActions(actions)
                .addCustomAction(stopCustomAction)
                .build()
        session.setPlaybackState(playbackState)
    }

    private fun updateUmoNotification(broadcastName: String, micDeviceName: String) {
        Log.i(
            TAG,
            "updateUmoNotification: name=$broadcastName, mic=$micDeviceName, " +
                "isMuted=${loopbackManager.isMuted}",
        )
        val notificationManager = getSystemService(NotificationManager::class.java)
        if (notificationManager?.getNotificationChannel(CHANNEL_ID) == null) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.auracast_mic_title),
                    NotificationManager.IMPORTANCE_LOW,
                )
            notificationManager?.createNotificationChannel(channel)
        }

        val session = mediaSession ?: return
        val style = Notification.MediaStyle().setMediaSession(session.sessionToken)

        try {
            style.setRemotePlaybackInfo(micDeviceName, android.R.drawable.ic_btn_speak_now, null)
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing MEDIA_CONTENT_CONTROL permission to route remote playback info", e)
        }

        val notification =
            Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_voice_selection)
                .setContentTitle(broadcastName)
                .setContentText(getString(R.string.auracast_mic_umo_artist))
                .setStyle(style)
                .setOngoing(true)
                .build()

        try {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: Exception) {
            Log.e(
                TAG,
                "Failed to start foreground service with mic and connected device type, " +
                    "fallback to default",
                e,
            )
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("IncorrectRequiresPermissionPropagation")
    override fun onDestroy() {
        Log.i(TAG, "onDestroy")
        isServiceRunning = false
        isMuted = false
        if (this::loopbackManager.isInitialized) {
            loopbackManager.isMuted = false
        }
        val stateIntent = Intent(ACTION_SERVICE_STATE_CHANGED).apply { setPackage(packageName) }
        sendBroadcast(stateIntent)
        mediaSession?.let {
            it.isActive = false
            it.release()
        }
        mediaSession = null

        val audioManager = getSystemService(AudioManager::class.java)
        audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)

        btStateReceiver?.let {
            unregisterReceiver(it)
            btStateReceiver = null
        }

        if (this::loopbackManager.isInitialized) {
            loopbackManager.stop()
        }
        if (this::broadcastController.isInitialized) {
            broadcastController.cleanup()
        }
        isLoopbackStarted = false
        isBroadcasting = false
        serviceExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        // Not supporting bound service interactions at the moment
        return null
    }

    companion object {
        private const val TAG = "AuracastMicService"
        @Volatile var isServiceRunning = false
        @Volatile var isMuted = false

        const val ACTION_START_BROADCAST =
            "com.android.settings.bluetooth.quicksettings.action.START"
        const val ACTION_STOP_BROADCAST = "com.android.settings.bluetooth.quicksettings.action.STOP"
        const val ACTION_CHANGE_MIC =
            "com.android.settings.bluetooth.quicksettings.action.CHANGE_MIC"
        const val ACTION_TOGGLE_MUTE =
            "com.android.settings.bluetooth.quicksettings.action.TOGGLE_MUTE"
        const val ACTION_SERVICE_STATE_CHANGED =
            "com.android.settings.bluetooth.quicksettings.action.SERVICE_STATE_CHANGED"

        const val EXTRA_BROADCAST_NAME = "extra_broadcast_name"
        const val EXTRA_BROADCAST_CODE = "extra_broadcast_code"
        const val EXTRA_MIC_DEVICE_ID = "extra_mic_device_id"
        const val EXTRA_MIC_DEVICE_NAME = "extra_mic_device_name"
        const val EXTRA_FORCE_STOP = "extra_force_stop"

        private const val CHANNEL_ID = "AuracastMicChannel"
        val NOTIFICATION_ID = R.string.auracast_mic_title

        const val CUSTOM_ACTION_STOP = "action_stop"

        const val BROADCAST_NAME_POSTFIX_MIN = 1000
        const val BROADCAST_NAME_POSTFIX_MAX = 9999
        const val BROADCAST_NAME_MAX_LENGTH = 32
        const val BROADCAST_NAME_POSTFIX_LENGTH = 5

        @SuppressLint("MissingPermission")
        fun getDefaultBroadcastName(context: Context): String {
            val phoneName =
                try {
                    context.getSystemService(BluetoothManager::class.java)?.adapter?.name?.takeIf {
                        it.isNotBlank()
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "Missing permission to get Bluetooth name", e)
                    null
                } ?: Build.MODEL

            val maxPrefixLength = BROADCAST_NAME_MAX_LENGTH - BROADCAST_NAME_POSTFIX_LENGTH
            var prefix = phoneName
            while (prefix.toByteArray(Charsets.UTF_8).size > maxPrefixLength) {
                val lastCodePoint = prefix.codePointBefore(prefix.length)
                prefix = prefix.dropLast(Character.charCount(lastCodePoint))
            }
            prefix = prefix.trimEnd()
            val randomDigits = (BROADCAST_NAME_POSTFIX_MIN..BROADCAST_NAME_POSTFIX_MAX).random()
            return "${prefix}_$randomDigits"
        }
    }
}
