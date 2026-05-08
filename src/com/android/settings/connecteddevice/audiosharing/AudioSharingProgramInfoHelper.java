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

package com.android.settings.connecteddevice.audiosharing;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Pair;

import androidx.annotation.Nullable;

import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AudioSharingProgramInfoHelper {
    private static final String TAG = "AudioSharingProgramInfoHelper";
    private final MediaSessionManager mMediaSessionManager;
    private final LocalBluetoothLeBroadcast mLeBroadcast;

    private final Map<MediaSession.Token, Pair<MediaController, MediaController.Callback>>
            mRegisteredCallbacks = new HashMap<>();

    private class ControllerCallback extends MediaController.Callback {
        private final MediaController mController;

        ControllerCallback(MediaController controller) {
            mController = controller;
        }

        @Override
        public void onMetadataChanged(@Nullable MediaMetadata metadata) {
            Log.d(TAG, "onMetadataChanged called for " + mController.getPackageName());
            if (metadata != null) {
                PlaybackState state = mController.getPlaybackState();
                if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                    String title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
                    Log.d(TAG, "Metadata title: " + title);
                    if (title != null) {
                        updateProgramInfo(title);
                    }
                }
            }
        }
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener mSessionListener =
            controllers -> updateActiveController(controllers);

    public AudioSharingProgramInfoHelper(Context context, LocalBluetoothLeBroadcast broadcast) {
        mLeBroadcast = broadcast;
        mMediaSessionManager = context.getSystemService(MediaSessionManager.class);
    }

    /** Starts listening for active media sessions. */
    public void start() {
        if (mMediaSessionManager != null) {
            new Handler(Looper.getMainLooper()).post(() -> {
                mMediaSessionManager.addOnActiveSessionsChangedListener(
                        mSessionListener, null, new Handler(Looper.getMainLooper()));
                updateActiveController(mMediaSessionManager.getActiveSessions(null));
            });
        }
    }

    /** Stops listening for active media sessions. */
    public void stop() {
        if (mMediaSessionManager != null) {
            new Handler(Looper.getMainLooper()).post(() -> {
                mMediaSessionManager.removeOnActiveSessionsChangedListener(mSessionListener);
                unregisterAllCallbacks();
            });
        }
    }

    private void updateActiveController(List<MediaController> controllers) {
        if (controllers == null) return;

        // Collect new tokens
        Map<MediaSession.Token, MediaController> newControllersMap = new HashMap<>();
        for (MediaController controller : controllers) {
            newControllersMap.put(controller.getSessionToken(), controller);
        }

        // Find tokens to remove
        List<MediaSession.Token> tokensToRemove = new ArrayList<>();
        for (MediaSession.Token token : mRegisteredCallbacks.keySet()) {
            if (!newControllersMap.containsKey(token)) {
                tokensToRemove.add(token);
            }
        }

        // Unregister removed controllers
        for (MediaSession.Token token : tokensToRemove) {
            Pair<MediaController, MediaController.Callback> pair =
                    mRegisteredCallbacks.remove(token);
            if (pair != null) {
                pair.first.unregisterCallback(pair.second);
            }
        }

        // Register new controllers and update info if playing
        for (Map.Entry<MediaSession.Token, MediaController> entry : newControllersMap.entrySet()) {
            MediaSession.Token token = entry.getKey();
            MediaController controller = entry.getValue();

            if (!mRegisteredCallbacks.containsKey(token)) {
                ControllerCallback callback = new ControllerCallback(controller);
                controller.registerCallback(callback);
                mRegisteredCallbacks.put(token, new Pair<>(controller, callback));
            }

            // Initial update if playing
            PlaybackState state = controller.getPlaybackState();
            if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                MediaMetadata metadata = controller.getMetadata();
                if (metadata != null) {
                    String title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
                    if (title != null) {
                        updateProgramInfo(title);
                        return;
                    }
                }
            }
        }
    }

    private void unregisterAllCallbacks() {
        for (Pair<MediaController, MediaController.Callback> pair : mRegisteredCallbacks.values()) {
            pair.first.unregisterCallback(pair.second);
        }
        mRegisteredCallbacks.clear();
    }

    private void updateProgramInfo(String programInfo) {
        if (mLeBroadcast != null) {
            mLeBroadcast.setProgramInfo(programInfo);
            mLeBroadcast.updateBroadcast();
        }
    }
}
