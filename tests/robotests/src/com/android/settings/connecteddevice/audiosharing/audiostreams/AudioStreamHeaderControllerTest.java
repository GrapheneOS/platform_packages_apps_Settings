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

import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamHeaderController.AUDIO_STREAM_HEADER_LISTENING_NOW_SUMMARY;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamHeaderController.AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamHeaderController.AUDIO_STREAM_HEADER_PRESENT_NOW_SUMMARY;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.PAUSED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.STREAMING;
import static com.android.settingslib.flags.Flags.FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX;
import static com.android.settingslib.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothLeAudioContentMetadata;
import android.bluetooth.BluetoothLeBroadcastAssistant;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.connecteddevice.audiosharing.audiostreams.testshadows.ShadowAudioStreamsHelper;
import com.android.settings.connecteddevice.audiosharing.audiostreams.testshadows.ShadowEntityHeaderController;
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter;
import com.android.settings.testutils.shadow.ShadowBluetoothUtils;
import com.android.settings.testutils.shadow.ShadowThreadUtils;
import com.android.settings.widget.EntityHeaderController;
import com.android.settingslib.bluetooth.BluetoothEventManager;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.LocalBluetoothProfile;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.widget.LayoutPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowBluetoothUtils.class,
            ShadowEntityHeaderController.class,
            ShadowThreadUtils.class,
            ShadowAudioStreamsHelper.class,
            ShadowBluetoothAdapter.class,
        })
public class AudioStreamHeaderControllerTest {
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String KEY = "audio_stream_header";
    private static final int BROADCAST_ID = 1;
    private static final String BROADCAST_NAME = "broadcast name";
    private final Context mContext = ApplicationProvider.getApplicationContext();
    @Mock private LocalBluetoothManager mLocalBtManager;
    @Mock private BluetoothEventManager mEventManager;
    @Mock private AudioStreamsHelper mAudioStreamsHelper;
    @Mock private PreferenceScreen mScreen;
    @Mock private BluetoothLeBroadcastReceiveState mBroadcastReceiveState;
    @Mock private LocalBluetoothLeBroadcastAssistant mAssistant;
    @Mock private AudioStreamDetailsFragment mFragment;
    @Mock private LayoutPreference mPreference;
    @Mock private EntityHeaderController mHeaderController;
    @Mock private BluetoothDevice mBluetoothDevice;
    @Mock private CachedBluetoothDevice mCachedDevice;
    private Lifecycle mLifecycle;
    private LifecycleOwner mLifecycleOwner;
    private AudioStreamHeaderController mController;

    @Before
    public void setUp() {
        mSetFlagsRule.disableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        ShadowBluetoothAdapter shadowBluetoothAdapter =
                Shadow.extract(BluetoothAdapter.getDefaultAdapter());
        shadowBluetoothAdapter.setEnabled(true);
        shadowBluetoothAdapter.setIsLeAudioBroadcastSourceSupported(
                BluetoothStatusCodes.FEATURE_SUPPORTED);
        shadowBluetoothAdapter.setIsLeAudioBroadcastAssistantSupported(
                BluetoothStatusCodes.FEATURE_SUPPORTED);

        ShadowBluetoothUtils.sLocalBluetoothManager = mLocalBtManager;
        when(mLocalBtManager.getEventManager()).thenReturn(mEventManager);
        ShadowEntityHeaderController.setUseMock(mHeaderController);
        ShadowAudioStreamsHelper.setUseMock(mAudioStreamsHelper);
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(mAssistant);
        LocalBluetoothProfile leAudioProfile = mock(LocalBluetoothProfile.class);
        when(leAudioProfile.getProfileId()).thenReturn(BluetoothProfile.LE_AUDIO);
        when(mCachedDevice.getProfiles()).thenReturn(List.of(leAudioProfile));
        mLifecycleOwner = () -> mLifecycle;
        mLifecycle = new Lifecycle(mLifecycleOwner);
        mController = new AudioStreamHeaderController(mContext, KEY);
        mController.init(mFragment, BROADCAST_NAME, BROADCAST_ID);
        when(mScreen.findPreference(KEY)).thenReturn(mPreference);
        when(mScreen.getContext()).thenReturn(mContext);
        when(mPreference.getContext()).thenReturn(mContext);
    }

    @After
    public void tearDown() {
        ShadowEntityHeaderController.reset();
        ShadowAudioStreamsHelper.reset();
        ShadowBluetoothUtils.sLocalBluetoothManager = null;
    }

    @Test
    public void onStart_registerCallbacks() {
        mController.onStart(mLifecycleOwner);
        verify(mAssistant)
                .registerServiceCallBack(
                        any(Executor.class), any(BluetoothLeBroadcastAssistant.Callback.class));
        verify(mEventManager).registerCallback(mController);
    }

    @Test
    public void onStart_nullAssistant_doNothing() {
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(null);
        mController = new AudioStreamHeaderController(mContext, KEY);
        mController.onStart(mLifecycleOwner);
        verify(mAssistant, never())
                .registerServiceCallBack(
                        any(Executor.class), any(BluetoothLeBroadcastAssistant.Callback.class));
    }

    @Test
    public void onStop_unregisterCallbacks() {
        mController.onStop(mLifecycleOwner);
        verify(mAssistant)
                .unregisterServiceCallBack(any(BluetoothLeBroadcastAssistant.Callback.class));
        verify(mEventManager).unregisterCallback(mController);
    }

    @Test
    public void onStop_nullAssistant_doNothing() {
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(null);
        mController = new AudioStreamHeaderController(mContext, KEY);
        mController.onStop(mLifecycleOwner);
        verify(mAssistant, never())
                .unregisterServiceCallBack(any(BluetoothLeBroadcastAssistant.Callback.class));
    }

    @Test
    public void onProfileConnectionStateChanged_deviceDisconnected_updatesSummary() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.onProfileConnectionStateChanged(
                mCachedDevice,
                BluetoothAdapter.STATE_DISCONNECTED,
                BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mHeaderController, times(2)).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController, times(2)).done(true);
    }

    @Test
    public void onAclConnectionStateChanged_leAudioDevice_updatesSummary() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.onAclConnectionStateChanged(mCachedDevice, BluetoothAdapter.STATE_DISCONNECTED);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mHeaderController, times(2)).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController, times(2)).done(true);
    }

    @Test
    public void onAclConnectionStateChanged_nonLeAudioDevice_doesNotUpdateSummary() {
        LocalBluetoothProfile classicProfile = mock(LocalBluetoothProfile.class);
        when(classicProfile.getProfileId()).thenReturn(BluetoothProfile.A2DP);
        when(mCachedDevice.getProfiles()).thenReturn(List.of(classicProfile));

        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.onAclConnectionStateChanged(mCachedDevice, BluetoothAdapter.STATE_DISCONNECTED);
        shadowOf(Looper.getMainLooper()).idle();

        // 1 time from displayPreference only
        verify(mHeaderController, times(1)).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController, times(1)).done(true);
    }

    @Test
    public void onActiveDeviceChanged_updatesSummary() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.onActiveDeviceChanged(mCachedDevice, BluetoothProfile.LE_AUDIO);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mHeaderController, times(2)).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController, times(2)).done(true);
    }

    @Test
    public void testDisplayPreference_sourceStreaming_setSummary() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, STREAMING));

        mController.displayPreference(mScreen);

        verify(mHeaderController).setLabel(BROADCAST_NAME);
        verify(mHeaderController).setIcon(any(Drawable.class));
        verify(mHeaderController)
                .setSummary(mContext.getString(AUDIO_STREAM_HEADER_LISTENING_NOW_SUMMARY));
        verify(mHeaderController).done(true);
        verify(mScreen).addPreference(any());
    }

    @Test
    public void testDisplayPreference_sourceStreaming_hasProgramInfo_setSummary() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, STREAMING));
        when(mAudioStreamsHelper.getProgramInfo(anyInt())).thenReturn("Program Info Test");

        mController.displayPreference(mScreen);

        verify(mHeaderController).setLabel(BROADCAST_NAME);
        verify(mHeaderController).setIcon(any(Drawable.class));
        verify(mHeaderController).setSummary("Program Info Test");
        verify(mHeaderController).done(true);
        verify(mScreen).addPreference(any());
    }

    @Test
    public void testDisplayPreference_streaming_sameName_fallback() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, STREAMING));
        when(mAudioStreamsHelper.getProgramInfo(BROADCAST_ID)).thenReturn(BROADCAST_NAME);

        mController.displayPreference(mScreen);

        verify(mHeaderController).setLabel(BROADCAST_NAME);
        verify(mHeaderController).setIcon(any(Drawable.class));
        verify(mHeaderController)
                .setSummary(mContext.getString(AUDIO_STREAM_HEADER_LISTENING_NOW_SUMMARY));
        verify(mHeaderController).done(true);
        verify(mScreen).addPreference(any());
    }

    @Test
    public void testDisplayPreference_sourceNotStreaming_setSummary() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);

        verify(mHeaderController).setLabel(BROADCAST_NAME);
        verify(mHeaderController).setIcon(any(Drawable.class));
        verify(mHeaderController).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController).done(true);
        verify(mScreen).addPreference(any());
    }

    @Test
    public void testDisplayPreference_sourcePaused_setSummary() {
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, PAUSED));

        // Create new controller to enable hysteresis mode
        mController = new AudioStreamHeaderController(mContext, KEY);
        mController.init(mFragment, BROADCAST_NAME, BROADCAST_ID);
        mController.displayPreference(mScreen);

        verify(mHeaderController).setLabel(BROADCAST_NAME);
        verify(mHeaderController).setIcon(any(Drawable.class));
        verify(mHeaderController)
                .setSummary(mContext.getString(AUDIO_STREAM_HEADER_PRESENT_NOW_SUMMARY));
        verify(mHeaderController).done(true);
        verify(mScreen).addPreference(any());
    }

    @Test
    public void testDisplayPreference_sourceNotPaused_setSummary() {
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);

        verify(mHeaderController).setLabel(BROADCAST_NAME);
        verify(mHeaderController).setIcon(any(Drawable.class));
        verify(mHeaderController).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController).done(true);
        verify(mScreen).addPreference(any());
    }

    @Test
    public void testCallback_onSourceRemoved_updateButton() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onSourceRemoved(
                mock(BluetoothDevice.class), /* sourceId= */ 0, /* reason= */ 0);

        // Called twice, once in displayPreference, the other one in callback
        verify(mHeaderController, times(2)).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController, times(2)).done(true);
    }

    @Test
    public void testCallback_onSourceLost_updateButton() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onSourceLost(/* broadcastId= */ 1);

        // Called twice, once in displayPreference, the other one in callback
        verify(mHeaderController, times(2)).setSummary(AUDIO_STREAM_HEADER_NOT_LISTENING_SUMMARY);
        verify(mHeaderController, times(2)).done(true);
    }

    @Test
    public void testCallback_onReceiveStateChanged_updateButton() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, STREAMING));
        when(mBroadcastReceiveState.getBroadcastId()).thenReturn(BROADCAST_ID);
        BluetoothLeBroadcastReceiveState state = mock(BluetoothLeBroadcastReceiveState.class);
        List<Long> bisSyncState = new ArrayList<>();
        bisSyncState.add(1L);
        when(state.getBisSyncState()).thenReturn(bisSyncState);

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onReceiveStateChanged(
                mock(BluetoothDevice.class), /* sourceId= */ 0, state);

        // Called twice, once in displayPreference, the other one in callback
        verify(mHeaderController, times(2))
                .setSummary(mContext.getString(AUDIO_STREAM_HEADER_LISTENING_NOW_SUMMARY));
        verify(mHeaderController, times(2)).done(true);
        verify(mAudioStreamsHelper, never()).startMediaService(any(), anyInt(), anyString());
    }

    @Test
    public void testCallback_onReceiveStateChangedWithSourcePaused_updateButton() {
        mSetFlagsRule.enableFlags(FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        String address = "11:22:33:44:55:66";

        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, PAUSED));
        when(mBroadcastReceiveState.getBroadcastId()).thenReturn(BROADCAST_ID);
        when(mBroadcastReceiveState.getSourceDevice()).thenReturn(mBluetoothDevice);
        when(mBluetoothDevice.getAddress()).thenReturn(address);

        // Create new controller to enable hysteresis mode
        mController = new AudioStreamHeaderController(mContext, KEY);
        mController.init(mFragment, BROADCAST_NAME, BROADCAST_ID);
        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onReceiveStateChanged(
                mock(BluetoothDevice.class), /* sourceId= */ 0, mBroadcastReceiveState);

        // Called twice, once in displayPreference, the other one in callback
        verify(mHeaderController, times(2))
                .setSummary(mContext.getString(AUDIO_STREAM_HEADER_PRESENT_NOW_SUMMARY));
        verify(mHeaderController, times(2)).done(true);
    }

    @Test
    public void testCallback_onReceiveStateChanged_updateProgramInfo() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(BROADCAST_ID, STREAMING));

        BluetoothLeBroadcastReceiveState state = mock(BluetoothLeBroadcastReceiveState.class);
        List<Long> bisSyncState = new ArrayList<>();
        bisSyncState.add(1L);
        when(state.getBisSyncState()).thenReturn(bisSyncState);

        BluetoothLeAudioContentMetadata contentMetadata =
                mock(BluetoothLeAudioContentMetadata.class);
        when(contentMetadata.getProgramInfo()).thenReturn("New Program Info");
        when(state.getSubgroupMetadata()).thenReturn(Collections.singletonList(contentMetadata));

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onReceiveStateChanged(
                mock(BluetoothDevice.class), /* sourceId= */ 0, state);

        verify(mHeaderController).setSummary("New Program Info");
        verify(mHeaderController, times(2)).done(true);
    }
}
