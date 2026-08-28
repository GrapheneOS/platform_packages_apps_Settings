/*
 * Copyright (C) 2023 The Android Open Source Project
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

import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.PAUSED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.STREAMING;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.getLocalSourceState;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothLeAudioContentMetadata;
import android.bluetooth.BluetoothLeBroadcastAssistant;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.bluetooth.Utils;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.widget.EntityHeaderController;
import com.android.settingslib.bluetooth.BluetoothCallback;
import com.android.settingslib.bluetooth.BluetoothEventManager;
import com.android.settingslib.bluetooth.BluetoothUtils;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.LayoutPreference;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class AudioStreamHeaderController extends BasePreferenceController
        implements DefaultLifecycleObserver, BluetoothCallback {
    @VisibleForTesting
    static final int AUDIO_STREAM_HEADER_LISTENING_NOW_SUMMARY =
            R.string.audio_streams_listening_now;

    static final int AUDIO_STREAM_HEADER_PRESENT_NOW_SUMMARY = R.string.audio_streams_present_now;

    @VisibleForTesting static final String AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY = "";
    private static final String TAG = "AudioStreamHeaderController";
    private static final String KEY = "audio_stream_header";
    private final Executor mExecutor;
    private final AudioStreamsHelper mAudioStreamsHelper;
    @Nullable private final LocalBluetoothLeBroadcastAssistant mLeBroadcastAssistant;
    private final boolean mHysteresisModeFixAvailable;

    @VisibleForTesting
    final BluetoothLeBroadcastAssistant.Callback mBroadcastAssistantCallback =
            new AudioStreamsBroadcastAssistantCallback() {
                @Override
                public void onSourceRemoved(BluetoothDevice sink, int sourceId, int reason) {
                    super.onSourceRemoved(sink, sourceId, reason);
                    updateSummary();
                }

                @Override
                public void onSourceLost(int broadcastId) {
                    super.onSourceLost(broadcastId);
                    updateSummary();
                }

                @Override
                public void onReceiveStateChanged(
                        BluetoothDevice sink,
                        int sourceId,
                        BluetoothLeBroadcastReceiveState state) {
                    super.onReceiveStateChanged(sink, sourceId, state);
                    var localSourceState = getLocalSourceState(state);
                    if (localSourceState == STREAMING) {
                        updateSummary(state);
                    } else if (mHysteresisModeFixAvailable && localSourceState == PAUSED) {
                        // if source paused, only update the summary
                        updateSummary(state);
                    }
                }
            };

    private final @Nullable LocalBluetoothManager mBluetoothManager;
    private final @Nullable BluetoothEventManager mEventManager;
    private @Nullable EntityHeaderController mHeaderController;
    private @Nullable DashboardFragment mFragment;
    private String mBroadcastName = "";
    private int mBroadcastId = -1;

    public AudioStreamHeaderController(Context context, String preferenceKey) {
        super(context, preferenceKey);
        mExecutor = Executors.newSingleThreadExecutor();
        mBluetoothManager = Utils.getLocalBtManager(context);
        mEventManager = mBluetoothManager != null ? mBluetoothManager.getEventManager() : null;
        mAudioStreamsHelper = new AudioStreamsHelper(mBluetoothManager);
        mLeBroadcastAssistant = mAudioStreamsHelper.getLeBroadcastAssistant();
        mHysteresisModeFixAvailable =
                BluetoothUtils.isAudioSharingHysteresisModeFixAvailable(context);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        if (mLeBroadcastAssistant == null) {
            Log.w(TAG, "onStart(): LeBroadcastAssistant is null!");
            return;
        }
        mLeBroadcastAssistant.registerServiceCallBack(mExecutor, mBroadcastAssistantCallback);
        if (mEventManager != null) {
            mEventManager.registerCallback(this);
        }
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        if (mLeBroadcastAssistant == null) {
            Log.w(TAG, "onStop(): LeBroadcastAssistant is null!");
            return;
        }
        mLeBroadcastAssistant.unregisterServiceCallBack(mBroadcastAssistantCallback);
        if (mEventManager != null) {
            mEventManager.unregisterCallback(this);
        }
    }

    @Override
    public void onProfileConnectionStateChanged(
            @NonNull CachedBluetoothDevice cachedDevice, int state, int bluetoothProfile) {
        if (bluetoothProfile == BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT
                || bluetoothProfile == BluetoothProfile.LE_AUDIO) {
            updateSummary();
        }
    }

    @Override
    public void onAclConnectionStateChanged(
            @NonNull CachedBluetoothDevice cachedDevice, int state) {
        if (isLeAudioDevice(cachedDevice)) {
            updateSummary();
        }
    }

    private boolean isLeAudioDevice(@NonNull CachedBluetoothDevice cachedDevice) {
        return cachedDevice.getProfiles().stream()
                .anyMatch(
                        profile ->
                                profile.getProfileId()
                                                == BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT
                                        || profile.getProfileId() == BluetoothProfile.LE_AUDIO);
    }

    @Override
    public void onActiveDeviceChanged(
            @Nullable CachedBluetoothDevice activeDevice, int bluetoothProfile) {
        if (bluetoothProfile == BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT
                || bluetoothProfile == BluetoothProfile.LE_AUDIO) {
            updateSummary();
        }
    }

    @Override
    public final void displayPreference(PreferenceScreen screen) {
        LayoutPreference headerPreference = screen.findPreference(KEY);
        if (headerPreference != null && mFragment != null) {
            mHeaderController =
                    EntityHeaderController.newInstance(
                            mFragment.getActivity(),
                            mFragment,
                            headerPreference.findViewById(com.android.settings.R.id.entity_header));
            if (mBroadcastName != null) {
                mHeaderController.setLabel(mBroadcastName);
            }
            mHeaderController.setIcon(
                    screen.getContext()
                            .getDrawable(
                                    com.android.settingslib.R.drawable.ic_bt_le_audio_sharing));
            screen.addPreference(headerPreference);
            updateSummary();
        }
        super.displayPreference(screen);
    }

    private void updateSummary() {
        updateSummary(null);
    }

    private void updateSummary(@Nullable BluetoothLeBroadcastReceiveState state) {
        var unused =
                ThreadUtils.postOnBackgroundThread(
                        () -> {
                            var sourceState =
                                    state != null
                                            ? getLocalSourceState(state)
                                            : mAudioStreamsHelper
                                                    .getConnectedBroadcastIdAndState(
                                                            mHysteresisModeFixAvailable)
                                                    .get(mBroadcastId);

                            String programInfo = null;
                            if (state != null) {
                                programInfo =
                                        state.getSubgroupMetadata().stream()
                                                .map(
                                                        BluetoothLeAudioContentMetadata
                                                                ::getProgramInfo)
                                                .filter(i -> i != null && !i.isEmpty())
                                                .findFirst()
                                                .orElse(null);
                            }
                            if (programInfo == null) {
                                programInfo = mAudioStreamsHelper.getProgramInfo(mBroadcastId);
                            }

                            var latestSummary = getLatestSummary(sourceState, programInfo);
                            ThreadUtils.postOnMainThread(
                                    () -> {
                                        if (mHeaderController != null) {
                                            mHeaderController.setSummary(latestSummary);
                                            mHeaderController.done(true);
                                        }
                                    });
                        });
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public String getPreferenceKey() {
        return KEY;
    }

    /** Initialize with {@link AudioStreamDetailsFragment} and broadcast name and id */
    void init(
            AudioStreamDetailsFragment audioStreamDetailsFragment,
            String broadcastName,
            int broadcastId) {
        mFragment = audioStreamDetailsFragment;
        mBroadcastName = broadcastName;
        mBroadcastId = broadcastId;
    }

    private String getLatestSummary(
            @Nullable LocalBluetoothLeBroadcastSourceState state, @Nullable String programInfo) {
        if (state == null) {
            return AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY;
        }

        if (mHysteresisModeFixAvailable && state != STREAMING) {
            return mContext.getString(AUDIO_STREAM_HEADER_PRESENT_NOW_SUMMARY);
        }

        if (programInfo != null && !Objects.equals(programInfo, mBroadcastName)) {
            return programInfo;
        }
        return mContext.getString(AUDIO_STREAM_HEADER_LISTENING_NOW_SUMMARY);
    }
}
