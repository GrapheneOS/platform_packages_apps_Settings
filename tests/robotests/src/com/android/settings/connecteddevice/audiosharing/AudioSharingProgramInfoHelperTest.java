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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;

import androidx.test.core.app.ApplicationProvider;

import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcast;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class AudioSharingProgramInfoHelperTest {
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();

    private final Context mContext = spy(ApplicationProvider.getApplicationContext());
    @Mock private MediaSessionManager mMediaSessionManager;
    @Mock private LocalBluetoothLeBroadcast mBroadcast;
    @Mock private MediaController mController1;
    @Mock private MediaController mController2;

    @Mock private PlaybackState mPlaybackStatePlaying;
    @Mock private MediaMetadata mMetadata;

    private AudioSharingProgramInfoHelper mHelper;
    private MediaSessionManager.OnActiveSessionsChangedListener mListener;

    @Before
    public void setUp() {
        when(mContext.getSystemService(MediaSessionManager.class)).thenReturn(mMediaSessionManager);
        MediaSession session1 = new MediaSession(mContext, "tag1");
        MediaSession session2 = new MediaSession(mContext, "tag2");
        MediaSession.Token token1 = session1.getSessionToken();
        MediaSession.Token token2 = session2.getSessionToken();

        when(mController1.getSessionToken()).thenReturn(token1);
        when(mController2.getSessionToken()).thenReturn(token2);
        when(mPlaybackStatePlaying.getState()).thenReturn(PlaybackState.STATE_PLAYING);

        when(mController1.getPackageName()).thenReturn("package1");
        when(mController2.getPackageName()).thenReturn("package2");

        mHelper = new AudioSharingProgramInfoHelper(mContext, mBroadcast);
        mHelper.start();
        ShadowLooper.idleMainLooper();

        ArgumentCaptor<MediaSessionManager.OnActiveSessionsChangedListener> captor =
                ArgumentCaptor.forClass(MediaSessionManager.OnActiveSessionsChangedListener.class);
        verify(mMediaSessionManager)
                .addOnActiveSessionsChangedListener(captor.capture(), eq(null), any(Handler.class));
        mListener = captor.getValue();
    }

    @Test
    public void updateActiveController_unregisterRemoved() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback1 = callbackCaptor.getValue();

        controllers.clear();
        controllers.add(mController2);
        mListener.onActiveSessionsChanged(controllers);

        verify(mController1).unregisterCallback(callback1);
        verify(mController2).registerCallback(any(MediaController.Callback.class));
    }

    @Test
    public void updateActiveController_registerNew() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        verify(mController1).registerCallback(any(MediaController.Callback.class));
    }

    @Test
    public void updateActiveController_noActionForUnchanged() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        verify(mController1).registerCallback(any(MediaController.Callback.class));

        mListener.onActiveSessionsChanged(controllers);

        // Verify total 1 invocation
        verify(mController1).registerCallback(any(MediaController.Callback.class));
        verify(mController1, never()).unregisterCallback(any(MediaController.Callback.class));
    }

    @Test
    public void onMetadataChanged_nullTitle_noUpdate() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback = callbackCaptor.getValue();

        when(mController1.getPlaybackState()).thenReturn(mPlaybackStatePlaying);
        when(mMetadata.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn(null);

        callback.onMetadataChanged(mMetadata);

        verify(mBroadcast, never()).setProgramInfo(any());
    }

    @Test
    public void onMetadataChanged_notNullTitle_update() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback = callbackCaptor.getValue();

        when(mController1.getPlaybackState()).thenReturn(mPlaybackStatePlaying);
        when(mMetadata.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song Title");

        callback.onMetadataChanged(mMetadata);

        verify(mBroadcast).setProgramInfo("Song Title");
        verify(mBroadcast).updateBroadcast();
    }

    @Test
    public void onMetadataChanged_switchSong_updateProgramInfo() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback = callbackCaptor.getValue();

        when(mController1.getPlaybackState()).thenReturn(mPlaybackStatePlaying);

        when(mMetadata.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song 1");
        callback.onMetadataChanged(mMetadata);
        verify(mBroadcast).setProgramInfo("Song 1");

        MediaMetadata metadata2 = mock(MediaMetadata.class);
        when(metadata2.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song 2");
        callback.onMetadataChanged(metadata2);
        verify(mBroadcast).setProgramInfo("Song 2");
    }

    @Test
    public void updateActiveController_switchMediaSession_updateProgramInfo() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        when(mController1.getPlaybackState()).thenReturn(mPlaybackStatePlaying);
        when(mController1.getMetadata()).thenReturn(mMetadata);
        when(mMetadata.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song 1");

        mListener.onActiveSessionsChanged(controllers);

        verify(mBroadcast).setProgramInfo("Song 1");

        controllers.clear();
        controllers.add(mController2);
        when(mController2.getPlaybackState()).thenReturn(mPlaybackStatePlaying);
        MediaMetadata metadata2 = mock(MediaMetadata.class);
        when(mController2.getMetadata()).thenReturn(metadata2);
        when(metadata2.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song 2");

        mListener.onActiveSessionsChanged(controllers);

        verify(mBroadcast).setProgramInfo("Song 2");
    }

    @Test
    public void onMetadataChanged_notPlaying_noUpdate() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback = callbackCaptor.getValue();

        PlaybackState statePaused = mock(PlaybackState.class);
        when(statePaused.getState()).thenReturn(PlaybackState.STATE_PAUSED);
        when(mController1.getPlaybackState()).thenReturn(statePaused);
        when(mMetadata.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song Title");

        callback.onMetadataChanged(mMetadata);

        verify(mBroadcast, never()).setProgramInfo(any());
    }

    @Test
    public void stop_unregistersAllAndRemovesListener() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback1 = callbackCaptor.getValue();

        mHelper.stop();
        ShadowLooper.idleMainLooper();

        verify(mMediaSessionManager).removeOnActiveSessionsChangedListener(mListener);
        verify(mController1).unregisterCallback(callback1);
    }

    @Test
    public void updateActiveController_emptyList_unregistersAll() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback1 = callbackCaptor.getValue();

        controllers.clear();
        mListener.onActiveSessionsChanged(controllers);

        verify(mController1).unregisterCallback(callback1);
    }

    @Test
    public void onMetadataChanged_nullMetadata_noUpdate() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback = callbackCaptor.getValue();

        when(mController1.getPlaybackState()).thenReturn(mPlaybackStatePlaying);

        callback.onMetadataChanged(null);

        verify(mBroadcast, never()).setProgramInfo(any());
    }

    @Test
    public void onMetadataChanged_nullPlaybackState_noUpdate() {
        List<MediaController> controllers = new ArrayList<>();
        controllers.add(mController1);
        mListener.onActiveSessionsChanged(controllers);

        ArgumentCaptor<MediaController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(MediaController.Callback.class);
        verify(mController1).registerCallback(callbackCaptor.capture());
        MediaController.Callback callback = callbackCaptor.getValue();

        when(mController1.getPlaybackState()).thenReturn(null);
        when(mMetadata.getString(MediaMetadata.METADATA_KEY_TITLE)).thenReturn("Song Title");

        callback.onMetadataChanged(mMetadata);

        verify(mBroadcast, never()).setProgramInfo(any());
    }

    @Test
    public void updateActiveController_nullList_noAction() {
        mListener.onActiveSessionsChanged(null);
        verify(mController1, never()).registerCallback(any());
    }
}
