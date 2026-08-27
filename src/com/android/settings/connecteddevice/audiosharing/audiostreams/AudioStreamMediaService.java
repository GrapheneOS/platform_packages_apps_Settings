/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.connecteddevice.audiosharing.audiostreams;

import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcast.EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.DECRYPTION_FAILED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.PAUSED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.PAUSED_BY_RECEIVER;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.STREAMING;
import static android.app.settings.SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_DURATION;
import static android.app.settings.SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.UNKNOWN_CHANNEL;

import static java.util.Collections.emptyList;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.settings.SettingsEnums;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothVolumeControl;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;

import androidx.annotation.IntRange;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.android.settings.R;
import com.android.settings.bluetooth.Utils;
import com.android.settings.overlay.FeatureFactory;
import com.android.settingslib.bluetooth.BluetoothCallback;
import com.android.settingslib.bluetooth.BluetoothUtils;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.PrivateBroadcastReceiveData;
import com.android.settingslib.bluetooth.VolumeControlProfile;
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider;
import com.android.settingslib.flags.Flags;
import com.android.settingslib.utils.ThreadUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class AudioStreamMediaService extends Service {
    static final String BROADCAST_ID = "audio_stream_media_service_broadcast_id";
    static final String BROADCAST_TITLE = "audio_stream_media_service_broadcast_title";
    static final String DEVICES = "audio_stream_media_service_devices";
    private static final String TAG = "AudioStreamMediaService";
    private static final String DEFAULT_BROADCAST_NAME = "Broadcast";
    private static final int NOTIFICATION_ID = R.string.audio_streams_title;
    private static final int BROADCAST_LISTENING_NOW_TEXT = R.string.audio_streams_listening_now;
    private static final int BROADCAST_STREAM_PAUSED_TEXT = R.string.audio_streams_present_now;
    @VisibleForTesting static final String LEAVE_BROADCAST_ACTION = "leave_broadcast_action";
    private static final String LEAVE_BROADCAST_TEXT = "Leave Broadcast";
    private static final String CHANNEL_ID = "bluetooth_notification_channel";
    private static final String DEFAULT_DEVICE_NAME = "";

    @VisibleForTesting
    static final String EXTRA_BROADCAST_NAME = "com.android.bluetooth.extra.BROADCAST_NAME";

    private static final int STATIC_PLAYBACK_DURATION = 100;
    private static final int STATIC_PLAYBACK_POSITION = 30;
    private static final int ZERO_PLAYBACK_SPEED = 0;
    private static final int UNKNOWN_BROADCAST_ID = -1;
    @VisibleForTesting @Nullable AudioStreamCaptionController mCaptionController;
    @VisibleForTesting @Nullable BluetoothDevice mActiveDevice;

    @VisibleForTesting
    static final String TOGGLE_LIVE_CAPTION_ACTION = "toggle_live_caption_action";

    public static final int ENTRY_POINT_SETTINGS = 0;
    public static final int ENTRY_POINT_UMO = 1;

    private final MetricsFeatureProvider mMetricsFeatureProvider =
            FeatureFactory.getFeatureFactory().getMetricsFeatureProvider();
    private final HandlerThread mHandlerThread =
            new HandlerThread(TAG, Process.THREAD_PRIORITY_BACKGROUND);
    @VisibleForTesting boolean mIsMuted = false;
    // Set 25 as default as the volume range from `VolumeControlProfile` is from 0 to 255.
    // If the initial volume from `onDeviceVolumeChanged` is larger than zero (not muted), we will
    // override this value. Otherwise, we raise the volume to 25 when the play button is clicked.
    @VisibleForTesting int mLatestPositiveVolume = 25;
    private boolean mHysteresisModeFixAvailable;
    private int mBroadcastId = UNKNOWN_BROADCAST_ID;
    private int mSourceId;
    private String mCurrentProgramInfo = "";

    @VisibleForTesting @Nullable
    Map<BluetoothDevice, LocalBluetoothLeBroadcastSourceState> mStateByDevice;

    @VisibleForTesting
    Map<BluetoothDevice, Set<Integer>> mSelectedChannelCacheByDevice = new HashMap<>();

    @Nullable private LocalBluetoothManager mLocalBtManager;
    @Nullable private AudioStreamsHelper mAudioStreamsHelper;
    @Nullable private LocalBluetoothLeBroadcastAssistant mLeBroadcastAssistant;
    @Nullable private VolumeControlProfile mVolumeControl;
    @Nullable private NotificationManager mNotificationManager;
    @Nullable private MediaSession mLocalSession;
    @VisibleForTesting @Nullable AudioStreamsBroadcastAssistantCallback mBroadcastAssistantCallback;
    @VisibleForTesting @Nullable BluetoothCallback mBluetoothCallback;
    @VisibleForTesting @Nullable BluetoothVolumeControl.Callback mVolumeControlCallback;
    @VisibleForTesting @Nullable MediaSession.Callback mMediaSessionCallback;
    private boolean mIsTogglingCaptionFromUmo = false;
    private long mCaptionSessionStartTime = 0;

    @Override
    public void onCreate() {
        if (!BluetoothUtils.isAudioSharingUIAvailable(this)) {
            return;
        }
        Log.d(TAG, "onCreate()");
        super.onCreate();
        if (isBroadcastSinkProfileEnabled()) {
            mCaptionController = createCaptionController();
        }
        mLocalBtManager = Utils.getLocalBtManager(this);
        if (mLocalBtManager == null) {
            Log.w(TAG, "onCreate() : mLocalBtManager is null!");
            return;
        }

        mAudioStreamsHelper = new AudioStreamsHelper(mLocalBtManager);
        mLeBroadcastAssistant = mAudioStreamsHelper.getLeBroadcastAssistant();
        if (mLeBroadcastAssistant == null) {
            Log.w(TAG, "onCreate() : mLeBroadcastAssistant is null!");
            return;
        }

        mNotificationManager = getSystemService(NotificationManager.class);
        if (mNotificationManager == null) {
            Log.w(TAG, "onCreate() : notificationManager is null!");
            return;
        }

        mHandlerThread.start();
        getHandler()
                .post(
                        () -> {
                            if (mLocalBtManager == null
                                    || mLeBroadcastAssistant == null
                                    || mNotificationManager == null) {
                                return;
                            }
                            if (mNotificationManager.getNotificationChannel(CHANNEL_ID) == null) {
                                NotificationChannel notificationChannel =
                                        new NotificationChannel(
                                                CHANNEL_ID,
                                                getString(com.android.settings.R.string.bluetooth),
                                                NotificationManager.IMPORTANCE_HIGH);
                                mNotificationManager.createNotificationChannel(notificationChannel);
                            }

                            mBluetoothCallback = new BtCallback();
                            mLocalBtManager.getEventManager().registerCallback(mBluetoothCallback);

                            mVolumeControl =
                                    mLocalBtManager.getProfileManager().getVolumeControlProfile();
                            if (mVolumeControl != null) {
                                mVolumeControlCallback = new VolumeControlCallback();
                                mVolumeControl.registerCallback(
                                        getHandler()::post, mVolumeControlCallback);
                            }

                            mBroadcastAssistantCallback = new AssistantCallback();
                            mLeBroadcastAssistant.registerServiceCallBack(
                                    getHandler()::post, mBroadcastAssistantCallback);

                            mHysteresisModeFixAvailable =
                                    BluetoothUtils.isAudioSharingHysteresisModeFixAvailable(this);

                            if (mCaptionController != null) {
                                mCaptionController.registerCallback(
                                        enabled -> {
                                            Log.d(TAG, "onCaptionStateChanged: " + enabled);
                                            getHandler().post(() -> {
                                                if (enabled) {
                                                    int entryPoint = mIsTogglingCaptionFromUmo
                                                            ? ENTRY_POINT_UMO
                                                            : ENTRY_POINT_SETTINGS;
                                                    mMetricsFeatureProvider.action(
                                                            getApplicationContext(),
                                                            ACTION_BROADCAST_SINK_CAPTION_ENABLED,
                                                            entryPoint
                                                        );
                                                }
                                                mIsTogglingCaptionFromUmo = false;
                                                updateCaptionSession();
                                                updateMediaSession();
                                            });
                                        });
                            }
                        });
    }

    @VisibleForTesting
    AudioStreamCaptionController createCaptionController() {
        return new AudioStreamCaptionController(this);
    }

    @VisibleForTesting
    Handler getHandler() {
        return mHandlerThread.getThreadHandler();
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "onDestroy()");
        getHandler()
                .post(
                        () -> {
                            stopAndLogCaptionSession();
                            if (mStateByDevice != null) {
                                mStateByDevice.clear();
                                mStateByDevice = null;
                            }
                            mActiveDevice = null;
                            if (mLocalSession != null) {
                                mLocalSession.release();
                                mLocalSession = null;
                            }
                            if (mLocalBtManager != null) {
                                mLocalBtManager
                                        .getEventManager()
                                        .unregisterCallback(mBluetoothCallback);
                            }
                            if (mLeBroadcastAssistant != null
                                    && mBroadcastAssistantCallback != null) {
                                mLeBroadcastAssistant.unregisterServiceCallBack(
                                        mBroadcastAssistantCallback);
                            }
                            if (mVolumeControl != null && mVolumeControlCallback != null) {
                                try {
                                    mVolumeControl.unregisterCallback(mVolumeControlCallback);
                                } catch (IllegalArgumentException e) {
                                    Log.w(
                                            TAG,
                                            "VolumeControl unregister failed. " + e.getMessage());
                                }
                            }
                            if (mCaptionController != null) {
                                mCaptionController.unregisterCallback();
                            }
                            mIsTogglingCaptionFromUmo = false;
                        });
        mHandlerThread.quitSafely();
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        Log.d(TAG, "onStartCommand()");
        if (intent == null) {
            Log.w(TAG, "Intent is null. Service will not start.");
            stopSelf();
            return START_NOT_STICKY;
        }
        PrivateBroadcastReceiveData data =
                intent.getParcelableExtra(
                        EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA, PrivateBroadcastReceiveData.class);
        if (data == null || !PrivateBroadcastReceiveData.Companion.isValid(data)) {
            Log.w(TAG, "Data is null or invalid. Service will not start.");
            stopSelf();
            return START_NOT_STICKY;
        }
        getHandler().post(() -> handleIntentData(data));
        return START_NOT_STICKY;
    }

    private void handleIntentData(PrivateBroadcastReceiveData data) {
        int broadcastId = data.getBroadcastId();
        BluetoothDevice device = data.getSink();
        int sourceId = data.getSourceId();
        var state = data.getState();
        String programInfo = data.getProgramInfo();
        Set<Integer> selectedChannelIndex = data.getSelectedChannelIndex();

        // Service not running yet.
        if (mBroadcastId == UNKNOWN_BROADCAST_ID) {
            Log.d(TAG, "handleIntentData(): sending " + data + " to handleInitialSetup()");
            handleInitialSetup(
                    broadcastId, device, state, sourceId, programInfo, selectedChannelIndex);
            return;
        }

        // Service running with a different broadcast id, most likely staled. We have a new
        // broadcast Id to handle.
        if (mBroadcastId != broadcastId) {
            Log.d(TAG, "handleIntentData(): sending " + data + " to handleNewBroadcastId()");
            handleNewBroadcastId(
                    broadcastId, device, state, sourceId, programInfo, selectedChannelIndex);
            return;
        }

        boolean isStateChanged =
                mStateByDevice != null
                        && (!mStateByDevice.containsKey(device)
                                || mStateByDevice.get(device) != state);

        String resolvedProgramInfo = getResolvedProgramInfo(broadcastId, programInfo);
        boolean isProgramInfoChanged = !Objects.equals(mCurrentProgramInfo, resolvedProgramInfo);

        // Service running with the same broadcast Id, we have new device joining, a state update,
        // or program info update.
        if (isStateChanged || isProgramInfoChanged) {
            Log.d(TAG, "handleIntentData(): sending " + data + " to handleNewDeviceOrState()");
            handleNewDeviceOrState(device, state, sourceId, programInfo, selectedChannelIndex);
            return;
        }

        Log.d(TAG, "handleIntentData(): nothing to update.");
    }

    private void handleInitialSetup(
            int broadcastId,
            BluetoothDevice device,
            LocalBluetoothLeBroadcastSourceState state,
            int sourceId,
            String programInfo,
            Set<Integer> selectedChannelIndex) {
        if (state == DECRYPTION_FAILED) {
            Log.d(TAG, "handleInitialSetup() : decryption failed. Service will not start.");
            stopSelf();
            return;
        }
        mBroadcastId = broadcastId;
        mSourceId = sourceId;
        mActiveDevice = device;
        mStateByDevice = new HashMap<>();
        mStateByDevice.put(device, state);
        cacheSelectedChannelIndex(selectedChannelIndex, device);

        String resolvedProgramInfo = getResolvedProgramInfo(mBroadcastId, programInfo);
        mCurrentProgramInfo = resolvedProgramInfo;

        String broadcastName = getBroadcastName(device, sourceId, resolvedProgramInfo);
        MediaSession.Token token = getOrCreateLocalMediaSession(resolvedProgramInfo, broadcastName);
        startForeground(
                NOTIFICATION_ID, buildNotification(token, resolvedProgramInfo, broadcastName));
        checkAndLogCaptionEnabledMetric(ENTRY_POINT_SETTINGS);
        updateCaptionSession();
    }

    private void handleNewBroadcastId(
            int broadcastId,
            BluetoothDevice device,
            LocalBluetoothLeBroadcastSourceState state,
            int sourceId,
            String programInfo,
            Set<Integer> selectedChannelIndex) {
        if (state == DECRYPTION_FAILED) {
            Log.d(TAG, "handleNewBroadcastId() : decryption failed. Ignore.");
            return;
        }
        stopAndLogCaptionSession();
        mBroadcastId = broadcastId;
        mSourceId = sourceId;
        mActiveDevice = device;
        mStateByDevice = new HashMap<>();
        mStateByDevice.put(device, state);
        cacheSelectedChannelIndex(selectedChannelIndex, device);
        updateMediaSessionAndNotify(device, sourceId, programInfo);
        updateCaptionSession();
    }

    private void handleNewDeviceOrState(
            BluetoothDevice device,
            LocalBluetoothLeBroadcastSourceState state,
            int sourceId,
            String programInfo,
            Set<Integer> selectedChannelIndex) {
        mActiveDevice = device;
        if (mStateByDevice != null) {
            mStateByDevice.put(device, state);
            cacheSelectedChannelIndex(selectedChannelIndex, device);
        }
        if (getDeviceInValidState().isEmpty()) {
            Log.d(TAG, "handleNewDeviceOrState() : no device is in valid state. Stop service.");
            stopSelf();
            return;
        }
        updateMediaSessionAndNotify(device, sourceId, programInfo);
    }

    private void updateMetadataAndExtras(String programInfo, String broadcastName) {
        if (mLocalSession == null) {
            return;
        }
        String title = programInfo;
        if (title.isEmpty()) {
            title = broadcastName;
        }
        mLocalSession.setMetadata(
                new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                        .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, broadcastName)
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, STATIC_PLAYBACK_DURATION)
                        .build());
        Bundle extras = new Bundle();
        extras.putString(EXTRA_BROADCAST_NAME, broadcastName);
        mLocalSession.setExtras(extras);
    }

    private MediaSession.Token getOrCreateLocalMediaSession(
            String programInfo, String broadcastName) {
        if (mLocalSession != null) {
            return mLocalSession.getSessionToken();
        }
        mLocalSession = new MediaSession(this, TAG);
        updateMetadataAndExtras(programInfo, broadcastName);

        mLocalSession.setActive(true);
        mLocalSession.setPlaybackState(getPlaybackState());
        mMediaSessionCallback = new MediaSessionCallback();
        mLocalSession.setCallback(mMediaSessionCallback, getHandler());
        return mLocalSession.getSessionToken();
    }

    @VisibleForTesting
    PlaybackState getPlaybackState() {
        if (Flags.audioStreamPlayPauseByModifySource()) {
            List<BluetoothDevice> deviceStreaming = getDeviceStreaming();
            if (!deviceStreaming.isEmpty()) {
                // Only if any LE headset's source was added by this phone, we can potentially
                // retrieve the selected channel and perform play/pause actions. Otherwise, we hide
                // action buttons (this could happen during multi-point).
                boolean canPlayPause =
                        deviceStreaming.stream()
                                .anyMatch(mSelectedChannelCacheByDevice::containsKey);
                return canPlayPause
                        ? createPlaybackState(
                                PlaybackState.STATE_PLAYING,
                                PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO)
                        : createPlaybackState(PlaybackState.STATE_PLAYING, 0);
            }
            List<BluetoothDevice> deviceReceiverPaused = getDeviceReceiverPaused();
            if (!deviceReceiverPaused.isEmpty()) {
                // Similarly, only if any paused LE headset's source was added by this phone,
                // we can potentially perform play/pause actions. Otherwise, we hide action buttons.
                boolean canPlayPause =
                        deviceReceiverPaused.stream()
                                .anyMatch(mSelectedChannelCacheByDevice::containsKey);
                return canPlayPause
                        ? createPlaybackState(
                                PlaybackState.STATE_PAUSED,
                                PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO)
                        : createPlaybackState(PlaybackState.STATE_PAUSED, 0);
            }
            if (isAllDeviceHysteresis()) {
                return createPlaybackState(PlaybackState.STATE_PAUSED, 0);
            }
            Log.w(TAG, "getPlaybackState() : devices in unexpected state: " + mStateByDevice);
            return createPlaybackState(PlaybackState.STATE_PAUSED, 0);
        }
        if (isAllDeviceHysteresis()) {
            return createPlaybackState(PlaybackState.STATE_PAUSED, 0);
        }
        return mIsMuted
                ? createPlaybackState(
                        PlaybackState.STATE_PAUSED,
                        PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO)
                : createPlaybackState(
                        PlaybackState.STATE_PLAYING,
                        PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO);
    }

    private List<BluetoothDevice> getDeviceStreaming() {
        if (mStateByDevice == null || mStateByDevice.isEmpty()) {
            return emptyList();
        }
        return mStateByDevice.entrySet().stream()
                .filter(entry -> STREAMING.equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private boolean isAnyDeviceStreaming() {
        return mStateByDevice != null
                && mStateByDevice.values().stream().anyMatch(v -> v == STREAMING);
    }

    private List<BluetoothDevice> getDeviceReceiverPaused() {
        if (mStateByDevice == null || mStateByDevice.isEmpty()) {
            return emptyList();
        }
        return mStateByDevice.entrySet().stream()
                .filter(entry -> PAUSED_BY_RECEIVER.equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .toList();
    }

    private boolean isAllDeviceHysteresis() {
        return mHysteresisModeFixAvailable
                && mStateByDevice != null
                && mStateByDevice.values().stream().allMatch(v -> v == PAUSED);
    }

    private String getDeviceName() {
        List<BluetoothDevice> validDevices = getDeviceInValidState();
        if (validDevices.isEmpty() || mLocalBtManager == null) {
            return DEFAULT_DEVICE_NAME;
        }

        CachedBluetoothDeviceManager manager = mLocalBtManager.getCachedDeviceManager();
        if (manager == null) {
            return DEFAULT_DEVICE_NAME;
        }

        CachedBluetoothDevice device = manager.findDevice(validDevices.getFirst());
        return device != null ? device.getName() : DEFAULT_DEVICE_NAME;
    }

    private Notification buildNotification(
            MediaSession.Token token, String programInfo, String broadcastName) {
        String deviceName = getDeviceName();
        Notification.MediaStyle mediaStyle = new Notification.MediaStyle().setMediaSession(token);
        if (deviceName != null && !deviceName.isEmpty()) {
            mediaStyle.setRemotePlaybackInfo(
                    deviceName, com.android.settingslib.R.drawable.ic_bt_le_audio, null);
        }
        boolean isStreaming = isAnyDeviceStreaming();
        CharSequence contentText;
        if (isStreaming && !programInfo.isEmpty() && !Objects.equals(programInfo, broadcastName)) {
            contentText = programInfo;
        } else {
            int textResId =
                    isStreaming ? BROADCAST_LISTENING_NOW_TEXT : BROADCAST_STREAM_PAUSED_TEXT;
            contentText = getString(textResId);
        }
        Notification.Builder notificationBuilder =
                new Notification.Builder(this, CHANNEL_ID)
                        .setSmallIcon(com.android.settingslib.R.drawable.ic_bt_le_audio_sharing)
                        .setStyle(mediaStyle)
                        .setContentTitle(broadcastName)
                        .setContentText(contentText)
                        .setSilent(true);
        return notificationBuilder.build();
    }

    private void updateMediaSessionAndNotify(
            BluetoothDevice device, int sourceId, String programInfo) {
        if (mNotificationManager == null || mLocalSession == null) {
            Log.w(TAG, "mNotificationManager or mLocalSession is null, ignore update.");
            return;
        }
        String resolvedProgramInfo = getResolvedProgramInfo(mBroadcastId, programInfo);
        mCurrentProgramInfo = resolvedProgramInfo;

        String broadcastName = getBroadcastName(device, sourceId, resolvedProgramInfo);
        updateMetadataAndExtras(resolvedProgramInfo, broadcastName);
        mLocalSession.setPlaybackState(getPlaybackState());
        mNotificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(
                        mLocalSession.getSessionToken(), resolvedProgramInfo, broadcastName));
    }

    private String getBroadcastName(BluetoothDevice sink, int sourceId, String programInfo) {
        if (mLeBroadcastAssistant == null || sink == null) {
            return !programInfo.isEmpty() ? programInfo : DEFAULT_BROADCAST_NAME;
        }
        var metadata = mLeBroadcastAssistant.getSourceMetadata(sink, sourceId);
        if (metadata == null
                || metadata.getBroadcastId() != mBroadcastId
                || metadata.getBroadcastName() == null
                || metadata.getBroadcastName().isEmpty()) {
            if (!programInfo.isEmpty()) {
                Log.d(
                        TAG,
                        "getBroadcastName(): source metadata not found, using programInfo: "
                                + programInfo);
                return programInfo;
            }
            Log.d(TAG, "getBroadcastName(): programInfo empty, using default.");
            return DEFAULT_BROADCAST_NAME;
        }
        return metadata.getBroadcastName();
    }

    private String getResolvedProgramInfo(int broadcastId, String fallbackProgramInfo) {
        String resolvedProgramInfo = null;
        if (mAudioStreamsHelper != null) {
            resolvedProgramInfo = mAudioStreamsHelper.getProgramInfo(broadcastId);
        }
        return resolvedProgramInfo != null ? resolvedProgramInfo : fallbackProgramInfo;
    }

    private List<BluetoothDevice> getDeviceInValidState() {
        if (mStateByDevice == null || mStateByDevice.isEmpty()) {
            Log.w(TAG, "getDeviceInValidState() : mStateByDevice is null or empty!");
            return emptyList();
        }
        return mStateByDevice.entrySet().stream()
                .filter(entry -> entry.getValue() != DECRYPTION_FAILED)
                .map(Map.Entry::getKey)
                .toList();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private class AssistantCallback extends AudioStreamsBroadcastAssistantCallback {
        @Override
        public void onSourceLost(int broadcastId) {
            super.onSourceLost(broadcastId);
            handleRemoveSource();
        }

        @Override
        public void onSourceRemoved(BluetoothDevice sink, int sourceId, int reason) {
            super.onSourceRemoved(sink, sourceId, reason);
            handleRemoveSource();
        }

        @Override
        public void onReceiveStateChanged(
                BluetoothDevice sink, int sourceId, BluetoothLeBroadcastReceiveState state) {
            return;
        }

        private void handleRemoveSource() {
            if (mAudioStreamsHelper != null
                    && !mAudioStreamsHelper
                            .getConnectedBroadcastIdAndState(mHysteresisModeFixAvailable)
                            .containsKey(mBroadcastId)) {
                stopSelf();
            }
        }
    }

    private class VolumeControlCallback implements BluetoothVolumeControl.Callback {
        @Override
        public void onDeviceVolumeChanged(
                @NonNull BluetoothDevice device, @IntRange(from = -255, to = 255) int volume) {
            if (Flags.audioStreamPlayPauseByModifySource()) {
                Log.d(
                        TAG,
                        "onDeviceVolumeChanged() : skip as audioStreamPlayPauseByModifySource "
                                + "flag is on.");
                return;
            }
            if (!getDeviceInValidState().contains(device)) {
                Log.w(TAG, "onDeviceVolumeChanged() : device not in valid state list");
                return;
            }
            Log.d(
                    TAG,
                    "onDeviceVolumeChanged() bluetoothDevice : " + device + " volume: " + volume);
            if (volume == 0) {
                mIsMuted = true;
            } else {
                mIsMuted = false;
                mLatestPositiveVolume = volume;
            }
            if (mLocalSession != null) {
                mLocalSession.setPlaybackState(getPlaybackState());
            }
        }
    }

    private class BtCallback implements BluetoothCallback {
        @Override
        public void onBluetoothStateChanged(int bluetoothState) {
            getHandler()
                    .post(
                            () -> {
                                if (BluetoothAdapter.STATE_OFF == bluetoothState) {
                                    Log.d(TAG, "onBluetoothStateChanged() : stopSelf");
                                    stopSelf();
                                }
                            });
        }

        @Override
        public void onProfileConnectionStateChanged(
                @NonNull CachedBluetoothDevice cachedDevice,
                @ConnectionState int state,
                int bluetoothProfile) {
            getHandler()
                    .post(
                            () -> {
                                if (state == BluetoothAdapter.STATE_DISCONNECTED
                                        && bluetoothProfile
                                                == BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT
                                        && mStateByDevice != null) {
                                    mStateByDevice.remove(cachedDevice.getDevice());
                                }
                                if (getDeviceInValidState().isEmpty()) {
                                    Log.d(TAG, "onProfileConnectionStateChanged() : stopSelf");
                                    stopSelf();
                                }
                            });
        }
    }

    private class MediaSessionCallback extends MediaSession.Callback {
        @Override
        public boolean onMediaButtonEvent(@NonNull Intent mediaButtonIntent) {
            KeyEvent keyEvent = mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
            if (keyEvent != null) {
                Log.d(TAG, "onMediaButtonEvent(): triggered by MediaSessionCallback");
                switch (keyEvent.getKeyCode()) {
                    case KeyEvent.KEYCODE_MEDIA_PLAY:
                        handleOnPlay();
                        break;
                    case KeyEvent.KEYCODE_MEDIA_PAUSE:
                        handleOnPause();
                        break;
                    default: // fall out
                }
            }
            return super.onMediaButtonEvent(mediaButtonIntent);
        }

        @Override
        public void onSeekTo(long pos) {
            Log.d(TAG, "onSeekTo: " + pos);
            if (mLocalSession != null) {
                mLocalSession.setPlaybackState(getPlaybackState());
            }
        }

        @Override
        public void onPause() {
            handleOnPause();
        }

        @Override
        public void onPlay() {
            handleOnPlay();
        }

        @Override
        public void onCustomAction(@NonNull String action, Bundle extras) {
            Log.d(TAG, "onCustomAction: " + action);
            if (action.equals(LEAVE_BROADCAST_ACTION) && mAudioStreamsHelper != null) {
                mAudioStreamsHelper.removeSource(mBroadcastId);
                mMetricsFeatureProvider.action(
                        getApplicationContext(),
                        SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_LEAVE_BUTTON_CLICK);
            } else if (action.equals(TOGGLE_LIVE_CAPTION_ACTION)) {
                if (mCaptionController != null && !mCaptionController.isLiveCaptionEnabled()) {
                    mIsTogglingCaptionFromUmo = true;
                }
                toggleLiveCaption();
            }
        }
    }

    private void handleOnPlay() {
        if (Flags.audioStreamPlayPauseByModifySource()) {
            getDeviceInValidState()
                    .forEach(
                            device -> {
                                if (mStateByDevice == null || mLocalBtManager == null) {
                                    return;
                                }
                                var state = mStateByDevice.get(device);
                                if (state != PAUSED_BY_RECEIVER
                                        || !mSelectedChannelCacheByDevice.containsKey(device)) {
                                    Log.d(TAG, "onPlay() skipped. Not paused or no channel cache.");
                                    return;
                                }
                                BluetoothUtils.modifySelectedChannelIndex(
                                        mLocalBtManager.getProfileManager(),
                                        device,
                                        mSourceId,
                                        mSelectedChannelCacheByDevice.get(device),
                                        true);
                            });
            return;
        }
        getDeviceInValidState()
                .forEach(
                        device -> {
                            Log.d(
                                    TAG,
                                    "onPlay() setting volume for device : "
                                            + device
                                            + " volume: "
                                            + mLatestPositiveVolume);
                            setDeviceVolume(device, mLatestPositiveVolume);
                        });
    }

    private void handleOnPause() {
        if (Flags.audioStreamPlayPauseByModifySource()) {
            getDeviceInValidState()
                    .forEach(
                            device -> {
                                if (mStateByDevice == null || mLocalBtManager == null) {
                                    return;
                                }
                                var state = mStateByDevice.get(device);
                                if (state != STREAMING
                                        || !mSelectedChannelCacheByDevice.containsKey(device)) {
                                    Log.d(
                                            TAG,
                                            "onPause() skipped. Not streaming or no channel"
                                                    + " selected: "
                                                    + state);
                                    return;
                                }
                                BluetoothUtils.modifySelectedChannelIndex(
                                        mLocalBtManager.getProfileManager(),
                                        device,
                                        mSourceId,
                                        mSelectedChannelCacheByDevice.get(device),
                                        false);
                            });
            return;
        }
        getDeviceInValidState()
                .forEach(
                        device -> {
                            Log.d(
                                    TAG,
                                    "onPause() setting volume for device : "
                                            + device
                                            + " volume: "
                                            + 0);
                            setDeviceVolume(device, /* volume= */ 0);
                        });
    }

    private void setDeviceVolume(BluetoothDevice device, int volume) {
        int event = SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_MUTE_BUTTON_CLICK;
        var unused =
                ThreadUtils.postOnBackgroundThread(
                        () -> {
                            if (mVolumeControl != null) {
                                mVolumeControl.setDeviceVolume(device, volume, false);
                                mMetricsFeatureProvider.action(
                                        getApplicationContext(), event, volume == 0 ? 1 : 0);
                            }
                        });
    }

    private void cacheSelectedChannelIndex(
            Set<Integer> selectedChannelIndex, BluetoothDevice device) {
        if (!selectedChannelIndex.equals(UNKNOWN_CHANNEL) && !selectedChannelIndex.isEmpty()) {
            mSelectedChannelCacheByDevice.put(device, selectedChannelIndex);
            Log.d(TAG, "mSelectedChannelCacheByDevice:" + mSelectedChannelCacheByDevice);
        }
    }

    private PlaybackState.Builder createBaseBuilder(
            int state,
            long actions,
            boolean showLiveCaption,
            String liveCaptionText,
            int liveCaptionIconRes) {
        PlaybackState.Builder builder =
                new PlaybackState.Builder()
                        .setState(state, STATIC_PLAYBACK_POSITION, ZERO_PLAYBACK_SPEED)
                        .addCustomAction(
                                LEAVE_BROADCAST_ACTION, LEAVE_BROADCAST_TEXT, R.drawable.ic_clear);
        if (actions != 0) {
            builder.setActions(actions);
        }
        if (showLiveCaption) {
            builder.addCustomAction(
                    TOGGLE_LIVE_CAPTION_ACTION, liveCaptionText, liveCaptionIconRes);
        }
        return builder;
    }

    private PlaybackState createPlaybackState(int state, long actions) {
        boolean showLiveCaption =
                mCaptionController != null && mCaptionController.isCaptioningSupported();
        int iconRes = 0;
        String liveCaptionText = "";
        if (showLiveCaption && mCaptionController != null) {
            boolean enabled = mCaptionController.isLiveCaptionEnabled();
            iconRes =
                    enabled
                            ? R.drawable.ic_volume_odi_captions
                            : R.drawable.ic_volume_odi_captions_disabled;
            String status =
                    enabled
                            ? getString(R.string.live_caption_enabled)
                            : getString(R.string.live_caption_disabled);
            liveCaptionText =
                    getString(
                            R.string.live_caption_status_template,
                            status,
                            getString(R.string.live_caption_title));
        }
        return createBaseBuilder(state, actions, showLiveCaption, liveCaptionText, iconRes).build();
    }

    private boolean isBroadcastSinkProfileEnabled() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            Log.i(TAG, "isBroadcastSinkProfileEnabled: adapter is null");
            return false;
        }
        List<Integer> supported = adapter.getSupportedProfiles();
        boolean enabled = supported.contains(BluetoothProfile.LE_AUDIO_BROADCAST_SINK);
        Log.i(
                TAG,
                "isBroadcastSinkProfileEnabled: enabled=" + enabled + ", supported=" + supported);
        return enabled;
    }

    private void updateMediaSession() {
        if (mActiveDevice != null) {
            updateMediaSessionAndNotify(mActiveDevice, mSourceId, mCurrentProgramInfo);
        } else {
            if (mLocalSession != null) {
                mLocalSession.setPlaybackState(getPlaybackState());
            }
        }
    }

    private void toggleLiveCaption() {
        if (mCaptionController != null) {
            mCaptionController.toggleLiveCaption();
        }
    }

    private void checkAndLogCaptionEnabledMetric(int entryPoint) {
        if (mCaptionController != null && mCaptionController.isLiveCaptionEnabled()) {
            mMetricsFeatureProvider.action(
                    getApplicationContext(),
                    ACTION_BROADCAST_SINK_CAPTION_ENABLED,
                    entryPoint
                );
        }
    }

    private void updateCaptionSession() {
        boolean isCaptioningEnabled =
                mCaptionController != null
                        && mCaptionController.isLiveCaptionEnabled()
                        && mBroadcastId != UNKNOWN_BROADCAST_ID;

        if (isCaptioningEnabled) {
            if (mCaptionSessionStartTime == 0) {
                mCaptionSessionStartTime = SystemClock.elapsedRealtime();
                Log.d(TAG, "Caption session started at " + mCaptionSessionStartTime);
            }
        } else {
            stopAndLogCaptionSession();
        }
    }

    private void stopAndLogCaptionSession() {
        if (mCaptionSessionStartTime > 0) {
            long durationMs = SystemClock.elapsedRealtime() - mCaptionSessionStartTime;
            Log.d(TAG, "Logging Live Caption session duration: " + durationMs + " ms");

            mMetricsFeatureProvider.action(
                    getApplicationContext(),
                    ACTION_BROADCAST_SINK_CAPTION_DURATION,
                    (int) durationMs);

            mCaptionSessionStartTime = 0;
        }
    }
}
