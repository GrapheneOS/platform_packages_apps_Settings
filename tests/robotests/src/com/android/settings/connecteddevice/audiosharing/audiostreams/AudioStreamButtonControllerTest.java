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

import static com.android.settingslib.flags.Flags.FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX;
import static com.android.settingslib.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.settings.SettingsEnums;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothLeBroadcastAssistant;
import android.bluetooth.BluetoothLeBroadcastMetadata;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.os.Looper;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;

import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.connecteddevice.audiosharing.audiostreams.testshadows.ShadowAudioStreamsHelper;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter;
import com.android.settings.testutils.shadow.ShadowBluetoothUtils;
import com.android.settings.testutils.shadow.ShadowThreadUtils;
import com.android.settingslib.bluetooth.BluetoothEventManager;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.LocalBluetoothProfile;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.widget.ActionButtonsPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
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
            ShadowThreadUtils.class,
            ShadowAudioStreamsHelper.class,
            ShadowBluetoothAdapter.class,
        })
public class AudioStreamButtonControllerTest {
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    private static final String KEY = "audio_stream_button";
    private static final int BROADCAST_ID = 1;
    private static final int SOURCE_ID = 2;
    private final Context mContext = ApplicationProvider.getApplicationContext();
    @Mock private LocalBluetoothManager mLocalBtManager;
    @Mock private BluetoothEventManager mEventManager;
    @Mock private AudioStreamsHelper mAudioStreamsHelper;
    @Mock private PreferenceScreen mScreen;
    @Mock private BluetoothLeBroadcastReceiveState mBroadcastReceiveState;
    @Mock private LocalBluetoothLeBroadcastAssistant mAssistant;
    @Mock private ActionButtonsPreference mPreference;
    @Mock private BluetoothDevice mSourceDevice;
    @Mock private CachedBluetoothDevice mCachedDevice;
    private Lifecycle mLifecycle;
    private LifecycleOwner mLifecycleOwner;
    private FakeFeatureFactory mFeatureFactory;
    private AudioStreamButtonController mController;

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
        ShadowAudioStreamsHelper.setUseMock(mAudioStreamsHelper);
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(mAssistant);
        mFeatureFactory = FakeFeatureFactory.setupForTest();
        LocalBluetoothProfile leAudioProfile = mock(LocalBluetoothProfile.class);
        when(leAudioProfile.getProfileId()).thenReturn(BluetoothProfile.LE_AUDIO);
        when(mCachedDevice.getProfiles()).thenReturn(List.of(leAudioProfile));
        mLifecycleOwner = () -> mLifecycle;
        mLifecycle = new Lifecycle(mLifecycleOwner);
        mController = new AudioStreamButtonController(mContext, KEY);
        mController.init(BROADCAST_ID);
        when(mScreen.findPreference(KEY)).thenReturn(mPreference);
        when(mPreference.getContext()).thenReturn(mContext);
        when(mPreference.setButton1Text(anyInt())).thenReturn(mPreference);
        when(mPreference.setButton1Icon(anyInt())).thenReturn(mPreference);
        when(mPreference.setButton1Enabled(anyBoolean())).thenReturn(mPreference);
        when(mPreference.setButton1OnClickListener(any(View.OnClickListener.class)))
                .thenReturn(mPreference);
    }

    @After
    public void tearDown() {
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
        mController = new AudioStreamButtonController(mContext, KEY);
        mController.init(BROADCAST_ID);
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
        mController = new AudioStreamButtonController(mContext, KEY);
        mController.init(BROADCAST_ID);
        mController.onStop(mLifecycleOwner);
        verify(mAssistant, never())
                .unregisterServiceCallBack(any(BluetoothLeBroadcastAssistant.Callback.class));
    }

    @Test
    public void onProfileConnectionStateChanged_deviceDisconnected_updatesButtonToConnect() {
        setupConnectedSource(BROADCAST_ID);
        mController.displayPreference(mScreen);

        // Verify initially disconnect button
        verify(mPreference).setButton1Text(R.string.audio_streams_disconnect);

        // Device disconnects -> sources become empty
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());
        mController.onProfileConnectionStateChanged(
                mCachedDevice,
                BluetoothAdapter.STATE_DISCONNECTED,
                BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).setButton1Text(R.string.audio_streams_connect);
        verify(mPreference).setButton1Icon(com.android.settings.R.drawable.ic_add_24dp);
    }

    @Test
    public void onAclConnectionStateChanged_leAudioDevice_updatesButton() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());
        mController.displayPreference(mScreen);

        mController.onAclConnectionStateChanged(mCachedDevice, BluetoothAdapter.STATE_DISCONNECTED);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_connect);
    }

    @Test
    public void onAclConnectionStateChanged_nonLeAudioDevice_doesNotUpdateButton() {
        LocalBluetoothProfile classicProfile = mock(LocalBluetoothProfile.class);
        when(classicProfile.getProfileId()).thenReturn(BluetoothProfile.A2DP);
        when(mCachedDevice.getProfiles()).thenReturn(List.of(classicProfile));

        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());
        mController.displayPreference(mScreen);

        mController.onAclConnectionStateChanged(mCachedDevice, BluetoothAdapter.STATE_DISCONNECTED);
        shadowOf(Looper.getMainLooper()).idle();

        // 1 time from displayPreference only
        verify(mPreference, times(1)).setButton1Text(R.string.audio_streams_connect);
    }

    @Test
    public void onActiveDeviceChanged_updatesButton() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());
        mController.displayPreference(mScreen);

        mController.onActiveDeviceChanged(mCachedDevice, BluetoothProfile.LE_AUDIO);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_connect);
    }

    @Test
    public void testDisplayPreference_sourceStreaming_setDisconnectButton() {
        setupConnectedSource(BROADCAST_ID);
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(mAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);
        when(mBroadcastReceiveState.getBroadcastId()).thenReturn(BROADCAST_ID);

        mController.displayPreference(mScreen);

        verify(mPreference).setButton1Enabled(true);
        verify(mPreference).setButton1Text(R.string.audio_streams_disconnect);
        verify(mPreference).setButton1Icon(com.android.settings.R.drawable.ic_settings_close);

        ArgumentCaptor<View.OnClickListener> listenerCaptor =
                ArgumentCaptor.forClass(View.OnClickListener.class);
        verify(mPreference).setButton1OnClickListener(listenerCaptor.capture());
        var listener = listenerCaptor.getValue();

        assertThat(listener).isNotNull();
        listener.onClick(mock(View.class));
        assertThat(mController.mSourceMetadata).isEqualTo(metadata);
        verify(mAssistant).getSourceMetadata(mSourceDevice, SOURCE_ID);
        verify(mAudioStreamsHelper).removeSource(BROADCAST_ID);
        verify(mPreference).setButton1Enabled(false);
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(any(), eq(SettingsEnums.ACTION_AUDIO_STREAM_LEAVE_BUTTON_CLICK));
    }

    @Test
    public void testDisplayPreference_sourceNotConnected_setConnectButton() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());
        var metadataToRejoin = mock(BluetoothLeBroadcastMetadata.class);
        mController.mSourceMetadata = metadataToRejoin;

        mController.displayPreference(mScreen);

        verify(mPreference).setButton1Enabled(true);
        verify(mPreference).setButton1Text(R.string.audio_streams_connect);
        verify(mPreference).setButton1Icon(com.android.settings.R.drawable.ic_add_24dp);

        ArgumentCaptor<View.OnClickListener> listenerCaptor =
                ArgumentCaptor.forClass(View.OnClickListener.class);
        verify(mPreference).setButton1OnClickListener(listenerCaptor.capture());
        var listener = listenerCaptor.getValue();

        assertThat(listener).isNotNull();
        listener.onClick(mock(View.class));
        verify(mAudioStreamsHelper).addSource(metadataToRejoin);
        verify(mPreference).setButton1Enabled(false);
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(any(), eq(SettingsEnums.ACTION_AUDIO_STREAM_JOIN), anyInt());
    }

    @Test
    public void testDisplayPreference_sourceNotConnected_setConnectButton_cannotAddSource() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());
        var metadataToRejoin = mock(BluetoothLeBroadcastMetadata.class);

        mController.displayPreference(mScreen);

        verify(mPreference).setButton1Enabled(true);
        verify(mPreference).setButton1Text(R.string.audio_streams_connect);
        verify(mPreference).setButton1Icon(com.android.settings.R.drawable.ic_add_24dp);

        ArgumentCaptor<View.OnClickListener> listenerCaptor =
                ArgumentCaptor.forClass(View.OnClickListener.class);
        verify(mPreference).setButton1OnClickListener(listenerCaptor.capture());
        var listener = listenerCaptor.getValue();

        assertThat(listener).isNotNull();
        listener.onClick(mock(View.class));
        verify(mAudioStreamsHelper, never()).addSource(metadataToRejoin);
        verify(mPreference, never()).setButton1Enabled(false);
        verify(mFeatureFactory.metricsFeatureProvider, never())
                .action(any(), eq(SettingsEnums.ACTION_AUDIO_STREAM_JOIN), anyInt());
    }

    @Test
    public void testCallback_onSourceRemoved_updateButton() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onSourceRemoved(
                mock(BluetoothDevice.class), /* sourceId= */ 0, /* reason= */ 0);

        // Called twice, once in displayPreference, the other one in callback
        verify(mPreference, times(2)).setButton1Enabled(true);
        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_connect);
        verify(mPreference, times(2)).setButton1Icon(com.android.settings.R.drawable.ic_add_24dp);
    }

    @Test
    public void testCallback_onSourceRemovedFailed_updateButton() {
        setupConnectedSource(BROADCAST_ID);
        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onSourceRemoveFailed(
                mock(BluetoothDevice.class), /* sourceId= */ 0, /* reason= */ 0);

        verify(mFeatureFactory.metricsFeatureProvider)
                .action(any(), eq(SettingsEnums.ACTION_AUDIO_STREAM_LEAVE_FAILED));

        // Called twice, once in displayPreference, the other one in callback
        verify(mPreference, times(2)).setButton1Enabled(true);
        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_disconnect);
        verify(mPreference, times(2))
                .setButton1Icon(com.android.settings.R.drawable.ic_settings_close);
    }

    @Test
    public void testCallback_onReceiveStateChanged_updateButton() {
        setupConnectedSource(BROADCAST_ID);
        BluetoothLeBroadcastReceiveState state = mock(BluetoothLeBroadcastReceiveState.class);
        List<Long> bisSyncState = new ArrayList<>();
        bisSyncState.add(1L);
        when(state.getBisSyncState()).thenReturn(bisSyncState);

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onReceiveStateChanged(
                mock(BluetoothDevice.class), /* sourceId= */ 0, state);

        verify(mFeatureFactory.metricsFeatureProvider)
                .action(any(), eq(SettingsEnums.ACTION_AUDIO_STREAM_JOIN_SUCCEED), anyInt());

        // Called twice, once in displayPreference, the other one in callback
        verify(mPreference, times(2)).setButton1Enabled(true);
        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_disconnect);
        verify(mPreference, times(2))
                .setButton1Icon(com.android.settings.R.drawable.ic_settings_close);
    }

    @Test
    public void testCallback_onReceiveStateChangedWithSourcePaused_updateButton() {
        mSetFlagsRule.enableFlags(FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        String address = "11:22:33:44:55:66";

        BluetoothLeBroadcastReceiveState state = mock(BluetoothLeBroadcastReceiveState.class);
        when(state.getBroadcastId()).thenReturn(BROADCAST_ID);
        when(state.getSourceDevice()).thenReturn(mSourceDevice);
        when(mSourceDevice.getAddress()).thenReturn(address);
        List<Long> bisSyncState = new ArrayList<>();
        when(state.getBisSyncState()).thenReturn(bisSyncState);
        setupConnectedSource(BROADCAST_ID);
        // Create new controller to enable hysteresis mode
        mController = new AudioStreamButtonController(mContext, KEY);
        mController.init(BROADCAST_ID);
        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onReceiveStateChanged(
                mock(BluetoothDevice.class), /* sourceId= */ 0, state);

        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_AUDIO_STREAM_JOIN_PRESENT_SUCCEED),
                        anyInt());

        // Called twice, once in displayPreference, the other one in callback
        verify(mPreference, times(2)).setButton1Enabled(true);
        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_disconnect);
        verify(mPreference, times(2))
                .setButton1Icon(com.android.settings.R.drawable.ic_settings_close);
    }

    @Test
    public void testCallback_onSourceAddFailed_updateButton() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onSourceAddFailed(
                mock(BluetoothDevice.class),
                mock(BluetoothLeBroadcastMetadata.class),
                /* reason= */ 0);

        verify(mFeatureFactory.metricsFeatureProvider)
                .action(any(), eq(SettingsEnums.ACTION_AUDIO_STREAM_JOIN_FAILED_OTHER), anyInt());

        // Called twice, once in displayPreference, the other one in callback
        verify(mPreference, times(2)).setButton1Enabled(true);
        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_connect);
        verify(mPreference, times(2)).setButton1Icon(com.android.settings.R.drawable.ic_add_24dp);
    }

    @Test
    public void testCallback_onSourceLost_updateButton() {
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Collections.emptyMap());

        mController.displayPreference(mScreen);
        mController.mBroadcastAssistantCallback.onSourceLost(/* broadcastId= */ 0);

        // Called twice, once in displayPreference, the other one in callback
        verify(mPreference, times(2)).setButton1Enabled(true);
        verify(mPreference, times(2)).setButton1Text(R.string.audio_streams_connect);
        verify(mPreference, times(2)).setButton1Icon(com.android.settings.R.drawable.ic_add_24dp);
    }

    private void setupConnectedSource(int broadcastId) {
        var connected = mock(BluetoothLeBroadcastReceiveState.class);
        when(connected.getBroadcastId()).thenReturn(broadcastId);
        when(connected.getSourceId()).thenReturn(SOURCE_ID);
        List<BluetoothLeBroadcastReceiveState> list = new ArrayList<>();
        list.add(connected);
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Map.of(mSourceDevice, list));
    }
}
