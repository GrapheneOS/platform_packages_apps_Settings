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

import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.ADD_SOURCE_BAD_CODE;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.ADD_SOURCE_FAILED;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.ADD_SOURCE_WAIT_FOR_RESPONSE;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.ADD_SOURCE_WAIT_FOR_RESPONSE_FROM_QR;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.SOURCE_ADDED;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.SOURCE_LOST;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.SOURCE_PRESENT;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.SYNCED;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState.WAIT_FOR_SYNC;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.UNSET_BROADCAST_ID;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.getStateHandler;
import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.STREAMING;
import static com.android.settingslib.flags.Flags.FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX;
import static com.android.settingslib.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import static java.util.Collections.emptyMap;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothLeAudioContentMetadata;
import android.bluetooth.BluetoothLeBroadcastMetadata;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.bluetooth.BluetoothProfile;
import android.content.ComponentName;
import android.content.Context;
import android.os.Looper;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState;
import com.android.settings.connecteddevice.audiosharing.audiostreams.testshadows.ShadowAudioStreamScanHelper;
import com.android.settings.connecteddevice.audiosharing.audiostreams.testshadows.ShadowAudioStreamsHelper;
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat;
import com.android.settings.testutils.shadow.ShadowBluetoothUtils;
import com.android.settings.testutils.shadow.ShadowThreadUtils;
import com.android.settingslib.bluetooth.BluetoothEventManager;
import com.android.settingslib.bluetooth.BluetoothLeBroadcastMetadataExt;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.LocalBluetoothAdapter;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager;
import com.android.settingslib.core.lifecycle.Lifecycle;

import com.google.common.collect.ImmutableList;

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
import org.robolectric.shadows.androidx.fragment.FragmentController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowBluetoothUtils.class,
            ShadowAudioStreamsHelper.class,
            ShadowAudioStreamScanHelper.class,
            ShadowThreadUtils.class,
            ShadowAlertDialogCompat.class,
        })
public class AudioStreamsProgressCategoryControllerTest {
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String VALID_METADATA =
            "BLUETOOTH:UUID:184F;BN:VGVzdA==;AT:1;AD:00A1A1A1A1A1;BI:1E240;BC:VGVzdENvZGU=;"
                    + "MD:BgNwVGVzdA==;AS:1;PI:A0;NS:1;BS:3;NB:2;SM:BQNUZXN0BARlbmc=;;";
    private static final String KEY = "audio_streams_nearby_category";
    private static final int QR_CODE_BROADCAST_ID = 1;
    private static final int ALREADY_CONNECTED_BROADCAST_ID = 2;
    private static final int NEWLY_FOUND_BROADCAST_ID = 3;
    private static final String BROADCAST_NAME_1 = "name_1";
    private static final String BROADCAST_NAME_2 = "name_2";
    private static final byte[] BROADCAST_CODE = new byte[] {1};
    private final Context mContext = spy(ApplicationProvider.getApplicationContext());
    @Mock private LocalBluetoothManager mLocalBtManager;
    @Mock private LocalBluetoothProfileManager mLocalBtProfileManager;
    @Mock private LocalBluetoothAdapter mLocalBluetoothAdapter;
    @Mock private BluetoothEventManager mBluetoothEventManager;
    @Mock private AccessibilityManager mAccessibilityManager;
    @Mock private PreferenceScreen mScreen;
    @Mock private AudioStreamsHelper mAudioStreamsHelper;
    @Mock private AudioStreamScanHelper mAudioStreamScanHelper;
    @Mock private LocalBluetoothLeBroadcastAssistant mLeBroadcastAssistant;
    @Mock private BluetoothLeBroadcastMetadata mMetadata;
    @Mock private CachedBluetoothDevice mDevice;
    @Mock private AudioStreamsProgressCategoryPreference mPreference;
    @Mock private BluetoothDevice mSourceDevice;
    private Lifecycle mLifecycle;
    private LifecycleOwner mLifecycleOwner;
    private Fragment mFragment;
    private TestController mController;

    @Before
    public void setUp() {
        mContext.setTheme(androidx.appcompat.R.style.Theme_AppCompat);
        ShadowAudioStreamsHelper.setUseMock(mAudioStreamsHelper);
        ShadowAudioStreamScanHelper.setUseMock(mAudioStreamScanHelper);
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(mLeBroadcastAssistant);
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(emptyMap());
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        when(mLeBroadcastAssistant.isProfileReady()).thenReturn(true);
        mSetFlagsRule.disableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);

        ShadowBluetoothUtils.sLocalBluetoothManager = mLocalBtManager;
        when(mLocalBtManager.getBluetoothAdapter()).thenReturn(mLocalBluetoothAdapter);
        when(mLocalBluetoothAdapter.isEnabled()).thenReturn(true);
        when(mLocalBtManager.getEventManager()).thenReturn(mBluetoothEventManager);
        when(mLocalBtManager.getProfileManager()).thenReturn(mLocalBtProfileManager);
        when(mContext.getSystemService(AccessibilityManager.class))
                .thenReturn(mAccessibilityManager);

        when(mScreen.findPreference(anyString())).thenReturn(mPreference);

        mLifecycleOwner = () -> mLifecycle;
        mLifecycle = new Lifecycle(mLifecycleOwner);

        mFragment = new Fragment();
        mController = spy(new TestController(mContext, KEY));
    }

    @After
    public void tearDown() {
        ShadowBluetoothUtils.reset();
        ShadowAudioStreamsHelper.reset();
        ShadowAlertDialogCompat.reset();
    }

    @Test
    public void testGetAvailabilityStatus() {
        int status = mController.getAvailabilityStatus();

        assertThat(status).isEqualTo(AVAILABLE);
    }

    @Test
    public void testDisplayPreference() {
        mController.displayPreference(mScreen);

        verify(mPreference).setVisible(true);
    }

    @Test
    public void testSetScanning() {
        mController.displayPreference(mScreen);
        mController.setScanningIconSpinning(true);

        verify(mPreference).setProgress(true);
    }

    @Test
    public void testShowToast_noError() {
        mController.showToast(BROADCAST_NAME_1);
    }

    @Test
    public void testOnStart_register() {
        mController.onStart(mLifecycleOwner);

        verify(mBluetoothEventManager).registerCallback(any());
        verify(mLocalBtProfileManager).addServiceListener(mController);
    }

    @Test
    public void testOnStop_unregister() {
        mController.onStop(mLifecycleOwner);

        verify(mBluetoothEventManager).unregisterCallback(any());
        verify(mLocalBtProfileManager).removeServiceListener(mController);
        verify(mAccessibilityManager).removeAccessibilityServicesStateChangeListener(any());
    }

    @Test
    public void testOnServiceConnected_reInit() {
        mController.displayPreference(mScreen);
        mController.onServiceConnected();
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAudioStreamScanHelper).startScanning();
    }

    @Test
    public void testOnServiceDisconnected_noCrash() {
        mController.onServiceDisconnected();
    }

    @Test
    public void testOnStart_nullProfileManager_noCrash() {
        when(mLocalBtManager.getProfileManager()).thenReturn(null);
        mController.onStart(mLifecycleOwner);

        verify(mBluetoothEventManager).registerCallback(any());
        verify(mLocalBtProfileManager, never()).addServiceListener(any());
    }

    @Test
    public void testOnStop_nullProfileManager_noCrash() {
        when(mLocalBtManager.getProfileManager()).thenReturn(null);
        mController.onStop(mLifecycleOwner);

        verify(mBluetoothEventManager).unregisterCallback(any());
        verify(mLocalBtProfileManager, never()).removeServiceListener(any());
    }

    @Test
    public void testOnStart_nullBluetoothManager_noCrash() {
        ShadowBluetoothUtils.sLocalBluetoothManager = null;
        AudioStreamsProgressCategoryController controller =
                new AudioStreamsProgressCategoryController(mContext, KEY);
        controller.onStart(mLifecycleOwner);
    }

    @Test
    public void testOnStop_nullBluetoothManager_noCrash() {
        ShadowBluetoothUtils.sLocalBluetoothManager = null;
        AudioStreamsProgressCategoryController controller =
                new AudioStreamsProgressCategoryController(mContext, KEY);
        controller.onStop(mLifecycleOwner);
    }

    @Test
    public void testOnStop_assistantNull_doesNotCrash() {
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(null);
        TestController controllerWithNullAssistant = spy(new TestController(mContext, KEY));
        controllerWithNullAssistant.onStop(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mLeBroadcastAssistant, never()).unregisterServiceCallBack(any());
    }

    @Test
    public void testOnServiceConnected_assistantNotReady_doesNotScan() {
        when(mLeBroadcastAssistant.isProfileReady()).thenReturn(false);
        mController.displayPreference(mScreen);
        mController.onServiceConnected();
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAudioStreamScanHelper, never()).startScanning();
    }

    @Test
    public void testStartScanningIfNeeded_assistantNotReady_doesNothing() {
        when(mLeBroadcastAssistant.isProfileReady()).thenReturn(false);
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAudioStreamScanHelper, never()).startScanning();
    }

    @Test
    public void testStartScanningIfNeeded_assistantNull_doesNothing() {
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(null);
        TestController controllerWithNullAssistant = spy(new TestController(mContext, KEY));
        controllerWithNullAssistant.displayPreference(mScreen);
        controllerWithNullAssistant.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAudioStreamScanHelper, never()).startScanning();
    }

    @Test
    public void testGetFragment_returnFragment() {
        mController.setFragment(mFragment);

        assertThat(mController.getFragment()).isEqualTo(mFragment);
    }

    @Test
    public void testOnStart_initNoDevice_showDialog() {
        // Turn Bluetooth OFF so that "No LE Device" dialog is shown and clean up occurs
        when(mLocalBluetoothAdapter.isEnabled()).thenReturn(false);

        FragmentController.setupFragment(mFragment);
        mController.setFragment(mFragment);
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Called twice, once in displayPreference, the other in init()
        verify(mPreference, times(2)).setVisible(anyBoolean());
        verify(mPreference).removeAudioStreamPreferences();
        verify(mLeBroadcastAssistant).unregisterServiceCallBack(any());

        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        assertThat(dialog.isShowing()).isTrue();

        TextView title = dialog.findViewById(R.id.dialog_title);
        assertThat(title).isNotNull();
        assertThat(title.getText())
                .isEqualTo(mContext.getString(R.string.audio_streams_dialog_no_le_device_title));
        TextView subtitle1 = dialog.findViewById(R.id.dialog_subtitle);
        assertThat(subtitle1).isNotNull();
        assertThat(subtitle1.getVisibility()).isEqualTo(View.GONE);
        TextView subtitle2 = dialog.findViewById(R.id.dialog_subtitle_2);
        assertThat(subtitle2).isNotNull();
        assertThat(subtitle2.getText())
                .isEqualTo(mContext.getString(R.string.audio_streams_dialog_no_le_device_subtitle));
        View leftButton = dialog.findViewById(android.R.id.button2);
        assertThat(leftButton).isNotNull();
        assertThat(leftButton.getVisibility()).isEqualTo(View.VISIBLE);
        Button rightButton = dialog.findViewById(android.R.id.button1);
        assertThat(rightButton).isNotNull();
        assertThat(rightButton.getText())
                .isEqualTo(mContext.getString(R.string.audio_streams_dialog_no_le_device_button));
        assertThat(rightButton.hasOnClickListeners()).isTrue();

        dialog.cancel();
    }

    @Test
    @EnableFlags(com.android.settings.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING_DISCOVERY_FIRST)
    public void testOnStart_initNoDevice_flagEnabled_startScanning() {
        FragmentController.setupFragment(mFragment);
        mController.setFragment(mFragment);
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Under discovery-first flow, it starts scanning even when no device is connected.
        verify(mAudioStreamScanHelper).startScanning();
        verify(mPreference, times(2)).setVisible(true);

        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNull();
    }

    @Test
    @EnableFlags(com.android.settings.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING_DISCOVERY_FIRST)
    public void testOnStart_initNoDevice_flagEnabled_bluetoothOff_showDialog() {
        // Turn Bluetooth OFF
        when(mLocalBluetoothAdapter.isEnabled()).thenReturn(false);

        FragmentController.setupFragment(mFragment);
        mController.setFragment(mFragment);
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Should not scan
        verify(mAudioStreamScanHelper, never()).startScanning();

        // Should show "No LE Device" dialog because Bluetooth is off
        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        assertThat(dialog.isShowing()).isTrue();

        TextView title = dialog.findViewById(R.id.dialog_title);
        assertThat(title).isNotNull();
        assertThat(title.getText().toString())
                .isEqualTo(mContext.getString(R.string.audio_streams_dialog_no_le_device_title));
        dialog.cancel();
    }

    @Test
    public void testOnStart_initTalkbackOn_showDialog() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);
        // Enable a screen reader service
        ShadowAudioStreamsHelper.setEnabledScreenReaderService(new ComponentName("pkg", "class"));

        FragmentController.setupFragment(mFragment);
        mController.setFragment(mFragment);
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Called twice, once in displayPreference, the other in init()
        verify(mPreference, times(2)).setVisible(anyBoolean());
        verify(mPreference).removeAudioStreamPreferences();
        verify(mAudioStreamScanHelper).stopScanning();
        verify(mLeBroadcastAssistant).unregisterServiceCallBack(any());

        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        assertThat(dialog.isShowing()).isTrue();

        TextView title = dialog.findViewById(R.id.dialog_title);
        assertThat(title).isNotNull();
        assertThat(title.getText())
                .isEqualTo(
                        mContext.getString(R.string.audio_streams_dialog_turn_off_talkback_title));
        TextView subtitle1 = dialog.findViewById(R.id.dialog_subtitle);
        assertThat(subtitle1).isNotNull();
        assertThat(subtitle1.getVisibility()).isEqualTo(View.GONE);
        TextView subtitle2 = dialog.findViewById(R.id.dialog_subtitle_2);
        assertThat(subtitle2).isNotNull();
        assertThat(subtitle2.getText())
                .isEqualTo(
                        mContext.getString(
                                R.string.audio_streams_dialog_turn_off_talkback_subtitle));
        View leftButton = dialog.findViewById(android.R.id.button2);
        assertThat(leftButton).isNotNull();
        assertThat(leftButton.getVisibility()).isEqualTo(View.VISIBLE);
        Button rightButton = dialog.findViewById(android.R.id.button1);
        assertThat(rightButton).isNotNull();
        assertThat(rightButton.getText())
                .isEqualTo(
                        mContext.getString(R.string.audio_streams_dialog_turn_off_talkback_button));
        assertThat(rightButton.hasOnClickListeners()).isTrue();

        dialog.cancel();
    }

    @Test
    public void testBluetoothOff_triggerRunnable() {
        mController.mBluetoothCallback.onBluetoothStateChanged(BluetoothAdapter.STATE_OFF);

        verify(mController.mExecutor).execute(any());
    }

    @Test
    public void testDeviceConnectionStateChanged_triggerRunnable() {
        mController.mBluetoothCallback.onProfileConnectionStateChanged(
                mDevice,
                BluetoothAdapter.STATE_DISCONNECTED,
                BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT);

        verify(mController.mExecutor).execute(any());
    }

    @Test
    public void testDeviceConnectionStateChanged_connected_triggerRunnable() {
        mController.mBluetoothCallback.onProfileConnectionStateChanged(
                mDevice,
                BluetoothAdapter.STATE_CONNECTED,
                BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT);

        verify(mController.mExecutor).execute(any());
    }

    @Test
    public void testDeviceConnectionStateChanged_otherProfile_doesNothing() {
        mController.mBluetoothCallback.onProfileConnectionStateChanged(
                mDevice, BluetoothAdapter.STATE_CONNECTED, BluetoothProfile.A2DP);

        verify(mController.mExecutor, never()).execute(any());
    }

    @Test
    public void testDeviceConnectionStateChanged_otherState_doesNothing() {
        mController.mBluetoothCallback.onProfileConnectionStateChanged(
                mDevice,
                BluetoothAdapter.STATE_CONNECTING,
                BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT);

        verify(mController.mExecutor, never()).execute(any());
    }

    @Test
    public void testOnStart_initHasDevice_noPreference() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mLeBroadcastAssistant).registerServiceCallBack(any(), any());
        verify(mAudioStreamScanHelper).startScanning();

        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNull();

        verify(mController, never()).moveToState(any(), any());
    }

    @Test
    public void testOnStart_initHasDevice_getPresentSources() {
        mSetFlagsRule.enableFlags(FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);

        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Empty connected device list
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(emptyMap());

        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mAudioStreamScanHelper).startScanning();

        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNull();

        verify(mController, never()).moveToState(any(), any());
    }

    @Test
    public void testOnStart_handleSourceFromQrCode() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup a source from qr code
        mController.setSourceFromQrCode(mMetadata, SourceOriginForLogging.UNKNOWN);
        when(mMetadata.getBroadcastId()).thenReturn(QR_CODE_BROADCAST_ID);

        // Handle the source from qr code in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Verify the connected source is created and moved to WAIT_FOR_SYNC
        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController).moveToState(preference.capture(), state.capture());
        assertThat(preference.getValue()).isNotNull();
        assertThat(preference.getValue().getAudioStreamBroadcastId())
                .isEqualTo(QR_CODE_BROADCAST_ID);
        assertThat(state.getValue()).isEqualTo(WAIT_FOR_SYNC);
    }

    @Test
    public void testOnStart_handleSourceAlreadyStreaming_useNameFromMetadata() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup a connected source
        BluetoothLeBroadcastReceiveState connected =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        List<BluetoothLeBroadcastReceiveState> list = new ArrayList<>();
        var data = mock(BluetoothLeAudioContentMetadata.class);
        when(connected.getSubgroupMetadata()).thenReturn(ImmutableList.of(data));
        when(data.getProgramInfo()).thenReturn(BROADCAST_NAME_1);
        list.add(connected);
        when(mMetadata.getBroadcastId()).thenReturn(ALREADY_CONNECTED_BROADCAST_ID);
        when(mMetadata.getBroadcastName()).thenReturn(BROADCAST_NAME_2);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(mMetadata);
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Map.of(mSourceDevice, list));
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));

        // Handle already connected source in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        // Verify the connected source is created and moved to SOURCE_ADDED
        verify(mController).moveToState(preference.capture(), state.capture());
        assertThat(preference.getValue()).isNotNull();
        assertThat(preference.getValue().getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(preference.getValue().getTitle()).isEqualTo(BROADCAST_NAME_2);
        assertThat(state.getValue()).isEqualTo(SOURCE_ADDED);
    }

    @Test
    public void testOnStart_sourceFromQrCodeNoId_sourceAlreadyConnected_sameName_updateId() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup source from qr code with unset id and BROADCAST_NAME_1. Creating a real metadata
        // for properly update its id.
        var metadata =
                BluetoothLeBroadcastMetadataExt.INSTANCE.convertToBroadcastMetadata(VALID_METADATA);
        assertThat(metadata).isNotNull();
        var metadataWithNoIdAndSameName =
                new BluetoothLeBroadcastMetadata.Builder(metadata)
                        .setBroadcastId(UNSET_BROADCAST_ID)
                        .setBroadcastName(BROADCAST_NAME_1)
                        .build();
        mController.setSourceFromQrCode(
                metadataWithNoIdAndSameName, SourceOriginForLogging.UNKNOWN);

        // Handle both source from qr code and already connected source in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Setup a connected source with name BROADCAST_NAME_1 and id
        BluetoothLeBroadcastReceiveState connected =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        var data = mock(BluetoothLeAudioContentMetadata.class);
        when(connected.getSubgroupMetadata()).thenReturn(ImmutableList.of(data));
        when(data.getProgramInfo()).thenReturn(BROADCAST_NAME_1);
        when(mDevice.getDevice()).thenReturn(mSourceDevice);
        mController.handleSourceStreaming(mSourceDevice, connected);

        // Verify two preferences created, one moved to state WAIT_FOR_SYNC, one to SOURCE_ADDED.
        // Both has ALREADY_CONNECTED_BROADCAST_ID as the UNSET_ID is updated to match.
        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);
        verify(mController, times(2)).moveToState(preference.capture(), state.capture());

        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // The preference contains source from qr code
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(WAIT_FOR_SYNC);

        // The preference contains already connected source
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(SOURCE_ADDED);
    }

    @Test
    public void testHandleSourceStreaming_updateProgramInfo() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup initial source streaming
        BluetoothLeBroadcastReceiveState connected =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        List<BluetoothLeBroadcastReceiveState> list = new ArrayList<>();
        var data = mock(BluetoothLeAudioContentMetadata.class);
        when(connected.getSubgroupMetadata()).thenReturn(ImmutableList.of(data));
        when(data.getProgramInfo()).thenReturn("Initial Program Info");
        list.add(connected);
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(Map.of(mSourceDevice, list));
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));
        when(mAudioStreamsHelper.getProgramInfo(ALREADY_CONNECTED_BROADCAST_ID))
                .thenReturn("Different Info");
        when(mDevice.getDevice()).thenReturn(mSourceDevice);

        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Verify first preference created with state SOURCE_ADDED
        ArgumentCaptor<AudioStreamPreference> preferenceCaptor =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        verify(mController).moveToState(preferenceCaptor.capture(), eq(SOURCE_ADDED));
        var preference = preferenceCaptor.getValue();
        assertThat(preference).isNotNull();

        // Now simulate an update with new program info
        BluetoothLeBroadcastReceiveState updated =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        var updatedData = mock(BluetoothLeAudioContentMetadata.class);
        when(updated.getSubgroupMetadata()).thenReturn(ImmutableList.of(updatedData));
        when(updatedData.getProgramInfo()).thenReturn("Updated Program Info");

        mController.handleSourceStreaming(mSourceDevice, updated);
        shadowOf(Looper.getMainLooper()).idle();

        // Verify that preference summary was updated
        assertThat(preference.getSummary().toString()).isEqualTo("Updated Program Info");
    }

    @Test
    public void testHandleSourceFound_addNew() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        // A new source is found
        mController.handleSourceFound(mMetadata);

        // Verify a preference is created with state SYNCED.
        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController).moveToState(preference.capture(), state.capture());
        assertThat(preference.getValue()).isNotNull();
        assertThat(preference.getValue().getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(state.getValue()).isEqualTo(SYNCED);
    }

    @Test
    public void testHandleSourceAddRequest_updateMetadataAndState() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        var metadata =
                BluetoothLeBroadcastMetadataExt.INSTANCE.convertToBroadcastMetadata(VALID_METADATA);
        assertThat(metadata).isNotNull();
        var metadataWithNoCode =
                new BluetoothLeBroadcastMetadata.Builder(metadata)
                        .setBroadcastId(NEWLY_FOUND_BROADCAST_ID)
                        .setBroadcastName(BROADCAST_NAME_1)
                        .build();
        // A new source is found
        mController.handleSourceFound(metadataWithNoCode);

        ArgumentCaptor<AudioStreamPreference> preferenceCaptor =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> stateCaptor =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        // moving state to SYNCED
        verify(mController).moveToState(preferenceCaptor.capture(), stateCaptor.capture());
        var preference = preferenceCaptor.getValue();
        var state = stateCaptor.getValue();

        assertThat(preference).isNotNull();
        assertThat(preference.getAudioStreamBroadcastId()).isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(state).isEqualTo(SYNCED);

        var updatedMetadata =
                new BluetoothLeBroadcastMetadata.Builder(metadataWithNoCode)
                        .setBroadcastCode(BROADCAST_CODE)
                        .build();
        mController.handleSourceAddRequest(preference, updatedMetadata);
        // state updated to ADD_SOURCE_WAIT_FOR_RESPONSE
        assertThat(preference.getAudioStreamBroadcastId()).isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(preference.getAudioStreamMetadata().getBroadcastCode())
                .isEqualTo(BROADCAST_CODE);
        assertThat(preference.getAudioStreamState()).isEqualTo(ADD_SOURCE_WAIT_FOR_RESPONSE);
    }

    @Test
    public void testHandleSourceFound_sameIdWithSourceFromQrCode_updateMetadataAndState() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup source from qr code with QR_CODE_BROADCAST_ID, BROADCAST_NAME_1 and BROADCAST_CODE.
        var metadata =
                BluetoothLeBroadcastMetadataExt.INSTANCE.convertToBroadcastMetadata(VALID_METADATA);
        assertThat(metadata).isNotNull();
        var metadataFromQrCode =
                new BluetoothLeBroadcastMetadata.Builder(metadata)
                        .setBroadcastId(QR_CODE_BROADCAST_ID)
                        .setBroadcastName(BROADCAST_NAME_1)
                        .setBroadcastCode(BROADCAST_CODE)
                        .build();
        mController.setSourceFromQrCode(metadataFromQrCode, SourceOriginForLogging.UNKNOWN);

        // Handle the source from qr code in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // A new source is found
        mController.handleSourceFound(
                new BluetoothLeBroadcastMetadata.Builder(metadata)
                        .setBroadcastId(QR_CODE_BROADCAST_ID)
                        .setBroadcastName(BROADCAST_NAME_2)
                        .build());
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();

        // Verify the qr code source is created with WAIT_FOR_SYNC, broadcast name got updated to
        // BROADCAST_NAME_2
        var sourceFromQrCode = preferences.get(0);
        assertThat(sourceFromQrCode.getAudioStreamBroadcastId()).isEqualTo(QR_CODE_BROADCAST_ID);
        assertThat(sourceFromQrCode.getAudioStreamMetadata()).isNotNull();
        assertThat(sourceFromQrCode.getAudioStreamMetadata().getBroadcastName())
                .isEqualTo(BROADCAST_NAME_2);
        assertThat(sourceFromQrCode.getAudioStreamMetadata().getBroadcastCode())
                .isEqualTo(BROADCAST_CODE);
        assertThat(states.get(0)).isEqualTo(WAIT_FOR_SYNC);

        // Verify the newly found source is created, broadcast code is retrieved from the source
        // from qr code, and state updated to ADD_SOURCE_WAIT_FOR_RESPONSE
        var newlyFoundSource = preferences.get(1);
        assertThat(newlyFoundSource.getAudioStreamBroadcastId()).isEqualTo(QR_CODE_BROADCAST_ID);
        assertThat(newlyFoundSource.getAudioStreamMetadata()).isNotNull();
        assertThat(newlyFoundSource.getAudioStreamMetadata().getBroadcastName())
                .isEqualTo(BROADCAST_NAME_2);
        assertThat(newlyFoundSource.getAudioStreamMetadata().getBroadcastCode())
                .isEqualTo(BROADCAST_CODE);
        assertThat(states.get(1)).isEqualTo(ADD_SOURCE_WAIT_FOR_RESPONSE_FROM_QR);
    }

    @Test
    @EnableFlags(com.android.settings.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING_DISCOVERY_FIRST)
    public void testOnStart_qrCode_flagEnabled_noDevice_showDialogImmediately() {
        // Setup source from qr code with QR_CODE_BROADCAST_ID, BROADCAST_NAME_1 and BROADCAST_CODE.
        var metadata =
                BluetoothLeBroadcastMetadataExt.INSTANCE.convertToBroadcastMetadata(VALID_METADATA);
        assertThat(metadata).isNotNull();
        var metadataFromQrCode =
                new BluetoothLeBroadcastMetadata.Builder(metadata)
                        .setBroadcastId(QR_CODE_BROADCAST_ID)
                        .setBroadcastName(BROADCAST_NAME_1)
                        .setBroadcastCode(BROADCAST_CODE)
                        .build();
        mController.setSourceFromQrCode(metadataFromQrCode, SourceOriginForLogging.UNKNOWN);

        // Handle the source from qr code in onStart
        FragmentController.setupFragment(mFragment);
        mController.setFragment(mFragment);
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // Verify "No LE Device" dialog is shown immediately on start (resume)
        var dialog = ShadowAlertDialogCompat.getLatestAlertDialog();
        assertThat(dialog).isNotNull();
        assertThat(dialog.isShowing()).isTrue();
        TextView title = dialog.findViewById(R.id.dialog_title);
        assertThat(title).isNotNull();
        assertThat(title.getText().toString())
                .isEqualTo(mContext.getString(R.string.audio_streams_dialog_no_le_device_title));
        dialog.cancel();

        // Verify no preference was added under WAIT_FOR_SYNC state
        verify(mController, never()).moveToState(any(), any());
    }

    @Test
    public void testHandleSourceFound_sameIdWithOtherState_doNothing() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup source already connected
        BluetoothLeBroadcastReceiveState connected =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        when(mAudioStreamsHelper.getAllSourcesByDevice())
                .thenReturn(Map.of(mSourceDevice, List.of(connected)));
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));
        // Handle source already connected in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // A new source found
        when(mMetadata.getBroadcastId()).thenReturn(ALREADY_CONNECTED_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        shadowOf(Looper.getMainLooper()).idle();

        // Verify only the connected source has created a preference, and its state remains as
        // SOURCE_ADDED
        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController).moveToState(preference.capture(), state.capture());
        assertThat(preference.getValue()).isNotNull();
        assertThat(preference.getValue().getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(preference.getValue().getAudioStreamState()).isEqualTo(SOURCE_ADDED);
    }

    @Test
    public void testHandleSourceLost_updateMetadataAndState() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup mPreference so it's not null
        mController.displayPreference(mScreen);

        // A new source found
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        shadowOf(Looper.getMainLooper()).idle();

        // A new source found is lost
        mController.handleSourceLost(NEWLY_FOUND_BROADCAST_ID);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // Verify a new preference is created with state SYNCED.
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(SYNCED);

        // Verify the new source is updated to state SOURCE_LOST
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(SOURCE_LOST);
    }

    @Test
    public void testHandleSourceLost_sourceConnected_doNothing() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup mPreference so it's not null
        mController.displayPreference(mScreen);

        // A new source found
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        shadowOf(Looper.getMainLooper()).idle();

        // A new source found is lost, but the source is still connected
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(NEWLY_FOUND_BROADCAST_ID, STREAMING));
        mController.handleSourceLost(NEWLY_FOUND_BROADCAST_ID);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preferenceToAdd =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        // Verify a new preference is created with state SYNCED.
        verify(mController).moveToState(preferenceToAdd.capture(), state.capture());
        assertThat(preferenceToAdd.getValue()).isNotNull();
        assertThat(preferenceToAdd.getValue().getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(state.getValue()).isEqualTo(SYNCED);

        // No preference is removed.
        verify(mPreference, never()).removePreference(any());
    }

    @Test
    public void testHandleSourceRemoved_removed() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup already connected source
        BluetoothLeBroadcastReceiveState connected =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        when(mAudioStreamsHelper.getAllSourcesByDevice())
                .thenReturn(Map.of(mSourceDevice, List.of(connected)));
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));

        // Handle connected source in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // The connect source is no longer connected
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(emptyMap());
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        mController.handleSourceRemoved();
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // Verify the connected preference is created with state SOURCE_ADDED.
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(SOURCE_ADDED);

        // Verify the connected preference is updated to state SOURCE_LOST
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(SOURCE_LOST);
    }

    @Test
    public void testHandleSourceRemoved_updateState() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup a connected source
        BluetoothLeBroadcastReceiveState connected =
                createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID);
        when(mAudioStreamsHelper.getAllSourcesByDevice())
                .thenReturn(Map.of(mSourceDevice, List.of(connected)));
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));

        // Handle connected source in onStart
        mController.displayPreference(mScreen);
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        // The connected source is identified as having a bad code
        BluetoothLeBroadcastReceiveState badCode = mock(BluetoothLeBroadcastReceiveState.class);
        when(badCode.getBroadcastId()).thenReturn(ALREADY_CONNECTED_BROADCAST_ID);
        when(badCode.getPaSyncState())
                .thenReturn(BluetoothLeBroadcastReceiveState.PA_SYNC_STATE_SYNCHRONIZED);
        when(badCode.getBigEncryptionState())
                .thenReturn(BluetoothLeBroadcastReceiveState.BIG_ENCRYPTION_STATE_BAD_CODE);
        mController.handleSourceConnectBadCode(badCode);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // Verify the connected source is created state SOURCE_ADDED
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(SOURCE_ADDED);

        // Verify the connected source is updated to state ADD_SOURCE_BAD_CODE
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(ALREADY_CONNECTED_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(ADD_SOURCE_BAD_CODE);
    }

    @Test
    public void testHandleSourceFailedToConnect_updateState() {
        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Setup mPreference so it's not null
        mController.displayPreference(mScreen);

        // A new source found
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        shadowOf(Looper.getMainLooper()).idle();

        // The new found source is identified as failed to connect
        mController.handleSourceFailedToConnect(NEWLY_FOUND_BROADCAST_ID);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // Verify one preference is created with SYNCED
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(SYNCED);

        // Verify the preference is updated to state ADD_SOURCE_FAILED
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(ADD_SOURCE_FAILED);
    }

    @Test
    public void testHandleSourcePaused_updateState() {
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        String address = "11:22:33:44:55:66";

        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Create new controller to enable hysteresis mode
        mController = spy(new TestController(mContext, KEY));
        // Setup mPreference so it's not null
        mController.displayPreference(mScreen);

        // A new source found
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        shadowOf(Looper.getMainLooper()).idle();

        // The connected source is identified as having a bad code
        BluetoothLeBroadcastReceiveState receiveState =
                mock(BluetoothLeBroadcastReceiveState.class);
        when(receiveState.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        when(receiveState.getSourceDevice()).thenReturn(mSourceDevice);
        when(mSourceDevice.getAddress()).thenReturn(address);
        List<Long> bisSyncState = new ArrayList<>();
        when(receiveState.getBisSyncState()).thenReturn(bisSyncState);

        // The new found source is identified as failed to connect
        mController.handleSourcePaused(mSourceDevice, receiveState);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // Verify one preference is created with SYNCED
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(SYNCED);

        // Verify the preference is updated to state ADD_SOURCE_FAILED
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(SOURCE_PRESENT);
    }

    @Test
    public void testHandleSourcePaused_retryBadCode_skipUpdateState() {
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        String address = "11:22:33:44:55:66";

        // Setup a device
        ShadowAudioStreamsHelper.setCachedBluetoothDeviceInSharingOrLeConnected(mDevice);

        // Create new controller to enable hysteresis mode
        mController = spy(new TestController(mContext, KEY));
        // Setup mPreference so it's not null
        mController.displayPreference(mScreen);

        // A new source found
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        shadowOf(Looper.getMainLooper()).idle();

        // The newly found source is identified as having a bad code
        BluetoothLeBroadcastReceiveState badCode = mock(BluetoothLeBroadcastReceiveState.class);
        when(badCode.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        when(badCode.getPaSyncState())
                .thenReturn(BluetoothLeBroadcastReceiveState.PA_SYNC_STATE_SYNCHRONIZED);
        when(badCode.getBigEncryptionState())
                .thenReturn(BluetoothLeBroadcastReceiveState.BIG_ENCRYPTION_STATE_BAD_CODE);
        mController.handleSourceConnectBadCode(badCode);
        shadowOf(Looper.getMainLooper()).idle();

        // Device retrying with bad code
        BluetoothLeBroadcastReceiveState receiveState =
                mock(BluetoothLeBroadcastReceiveState.class);
        when(receiveState.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        when(receiveState.getSourceDevice()).thenReturn(mSourceDevice);
        when(mSourceDevice.getAddress()).thenReturn(address);
        List<Long> bisSyncState = new ArrayList<>();
        when(receiveState.getBisSyncState()).thenReturn(bisSyncState);

        mController.handleSourcePaused(mSourceDevice, receiveState);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preference =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> state =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(2)).moveToState(preference.capture(), state.capture());
        List<AudioStreamPreference> preferences = preference.getAllValues();
        assertThat(preferences.size()).isEqualTo(2);
        List<AudioStreamsProgressCategoryController.AudioStreamState> states = state.getAllValues();
        assertThat(states.size()).isEqualTo(2);

        // Verify one preference is created with SYNCED
        assertThat(preferences.get(0).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(0)).isEqualTo(SYNCED);

        // Verify the preference is updated to state BAD_CODE, and there's no preference updated
        // to PAUSED
        assertThat(preferences.get(1).getAudioStreamBroadcastId())
                .isEqualTo(NEWLY_FOUND_BROADCAST_ID);
        assertThat(states.get(1)).isEqualTo(ADD_SOURCE_BAD_CODE);
    }

    @Test
    public void testGetStateHandler_SyncedState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.SYNCED);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(SyncedState.class);
    }

    @Test
    public void testGetStateHandler_WaitForSyncState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.WAIT_FOR_SYNC);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(WaitForSyncState.class);
    }

    @Test
    public void testGetStateHandler_AddSourceWaitForResponseState() {
        AudioStreamStateHandler handler =
                getStateHandler(AudioStreamState.ADD_SOURCE_WAIT_FOR_RESPONSE);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(AddSourceWaitForResponseState.class);
    }

    @Test
    public void testGetStateHandler_AddSourceWaitForResponseFromQrState() {
        AudioStreamStateHandler handler =
                getStateHandler(AudioStreamState.ADD_SOURCE_WAIT_FOR_RESPONSE_FROM_QR);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(AddSourceWaitForResponseFromQrState.class);
    }

    @Test
    public void testGetStateHandler_AddSourceBadCodeState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.ADD_SOURCE_BAD_CODE);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(AddSourceBadCodeState.class);
    }

    @Test
    public void testGetStateHandler_AddSourceFailedState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.ADD_SOURCE_FAILED);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(AddSourceFailedState.class);
    }

    @Test
    public void testGetStateHandler_SourcePresentState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.SOURCE_PRESENT);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(SourcePresentState.class);
    }

    @Test
    public void testGetStateHandler_SourceAddedState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.SOURCE_ADDED);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(SourceAddedState.class);
    }

    @Test
    public void testGetStateHandler_SourceLostState() {
        AudioStreamStateHandler handler = getStateHandler(AudioStreamState.SOURCE_LOST);
        assertThat(handler).isNotNull();
        assertThat(handler).isInstanceOf(SourceLostState.class);
    }

    @Test
    public void testSetScanningIconSpinning_notConnected_showsProgress() {
        mController.displayPreference(mScreen);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());

        mController.setScanningIconSpinning(true);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).setProgress(true);
    }

    @Test
    public void testSetScanningIconSpinning_userConnected_hidesProgress() {
        mController.displayPreference(mScreen);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));

        mController.setScanningIconSpinning(true);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).setProgress(false);
    }

    @Test
    public void testIsUserConnectedToAudioStream_connectedHelperNotEmpty_returnsTrue() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));

        assertThat(mController.isUserConnectedToAudioStream()).isTrue();
    }

    @Test
    public void testIsUserConnectedToAudioStream_preferenceMapHasSourceAdded_returnsTrue() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        mController.handleSourceStreaming(
                mSourceDevice, createConnectedMock(NEWLY_FOUND_BROADCAST_ID));

        assertThat(mController.isUserConnectedToAudioStream()).isTrue();
    }

    @Test
    public void testIsUserConnectedToAudioStream_preferenceMapHasSourcePresent_returnsTrue() {
        mSetFlagsRule.enableFlags(FLAG_AUDIO_SHARING_HYSTERESIS_MODE_FIX);
        mController = new TestController(mContext, KEY);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        mController.handleSourcePaused(mSourceDevice, createPausedMock(NEWLY_FOUND_BROADCAST_ID));

        assertThat(mController.isUserConnectedToAudioStream()).isTrue();
    }

    @Test
    public void testIsUserConnectedToAudioStream_noConnectedSourcesOrPreferences_returnsFalse() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);

        assertThat(mController.isUserConnectedToAudioStream()).isFalse();
    }

    @Test
    public void testUpdateCategoryProgress_whenScanningAndConnected_hidesProgress() {
        mController.displayPreference(mScreen);
        when(mAudioStreamScanHelper.hasStartedScanning()).thenReturn(true);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(Map.of(ALREADY_CONNECTED_BROADCAST_ID, STREAMING));

        mController.setScanningIconSpinning(true);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).setProgress(false);
    }

    @Test
    public void testUpdateCategoryProgress_whenScanningAndNotConnected_showsProgress() {
        mController.displayPreference(mScreen);
        when(mAudioStreamScanHelper.hasStartedScanning()).thenReturn(true);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());

        mController.setScanningIconSpinning(true);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).setProgress(true);
    }

    @Test
    public void testUpdateCategoryProgress_whenNotScanning_hidesProgress() {
        mController.displayPreference(mScreen);
        when(mAudioStreamScanHelper.hasStartedScanning()).thenReturn(false);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());

        mController.setScanningIconSpinning(false);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).setProgress(false);
    }

    @Test
    public void testRemovePreference_categoryPreferenceNotNull_removesPreferenceAndUpdates() {
        AudioStreamsProgressCategoryController realController =
                new AudioStreamsProgressCategoryController(mContext, KEY);
        realController.displayPreference(mScreen);
        AudioStreamPreference preference = mock(AudioStreamPreference.class);

        realController.removePreference(preference);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).removePreference(preference);
        verify(mPreference).setProgress(anyBoolean());
    }

    @Test
    public void testRemovePreference_categoryPreferenceNull_doesNothing() {
        AudioStreamsProgressCategoryController realController =
                new AudioStreamsProgressCategoryController(mContext, KEY);
        AudioStreamPreference preference = mock(AudioStreamPreference.class);

        realController.removePreference(preference);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference, never()).removePreference(any());
    }

    @Test
    public void testMoveToState_realController_addsPreferenceAndUpdatesProgress() {
        AudioStreamsProgressCategoryController realController =
                new AudioStreamsProgressCategoryController(mContext, KEY);
        realController.displayPreference(mScreen);
        AudioStreamPreference preference = mock(AudioStreamPreference.class);
        when(preference.getAudioStreamState()).thenReturn(AudioStreamState.SYNCED);

        realController.moveToState(preference, AudioStreamState.SYNCED);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference).addAudioStreamPreference(eq(preference), any());
        verify(mPreference).setProgress(anyBoolean());
    }

    @Test
    public void testMoveToState_categoryPreferenceNull_doesNotAddPreference() {
        AudioStreamsProgressCategoryController realController =
                new AudioStreamsProgressCategoryController(mContext, KEY);
        AudioStreamPreference preference = mock(AudioStreamPreference.class);
        when(preference.getAudioStreamState()).thenReturn(AudioStreamState.SYNCED);

        realController.moveToState(preference, AudioStreamState.SYNCED);
        shadowOf(Looper.getMainLooper()).idle();

        verify(mPreference, never()).addAudioStreamPreference(any(), any());
    }

    @Test
    public void testHandleSourceRemoved_sourceNotConnected_movesBackToSynced() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        mController.handleSourceStreaming(
                mSourceDevice, createConnectedMock(NEWLY_FOUND_BROADCAST_ID));

        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        mController.handleSourceRemoved();
        shadowOf(Looper.getMainLooper()).idle();

        verify(mController, times(3)).moveToState(any(), any());
    }

    @Test
    public void testHandleSourceRemoved_multipleDisconnectedSources_allMovedBackToSynced() {
        BluetoothLeBroadcastMetadata metadata2 = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata2.getBroadcastId()).thenReturn(ALREADY_CONNECTED_BROADCAST_ID);
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());

        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        mController.handleSourceStreaming(
                mSourceDevice, createConnectedMock(NEWLY_FOUND_BROADCAST_ID));

        mController.handleSourceFound(metadata2);
        mController.handleSourceStreaming(
                mSourceDevice, createConnectedMock(ALREADY_CONNECTED_BROADCAST_ID));

        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        mController.handleSourceRemoved();
        shadowOf(Looper.getMainLooper()).idle();

        // 2 from handleSourceFound (SYNCED), 2 from handleSourceStreaming (SOURCE_ADDED), 2 from
        // handleSourceRemoved (SYNCED)
        verify(mController, times(6)).moveToState(any(), any());
    }

    @Test
    @EnableFlags(com.android.settings.flags.Flags.FLAG_ENABLE_LE_AUDIO_SHARING_DISCOVERY_FIRST)
    public void testStartScanningIfNeeded_connectedSourceDisconnected_movesBackToSynced() {
        when(mAudioStreamsHelper.getConnectedBroadcastIdAndState(anyBoolean()))
                .thenReturn(emptyMap());
        when(mMetadata.getBroadcastId()).thenReturn(NEWLY_FOUND_BROADCAST_ID);
        mController.handleSourceFound(mMetadata);
        mController.handleSourceStreaming(
                mSourceDevice, createConnectedMock(NEWLY_FOUND_BROADCAST_ID));

        // Headset disconnected, getAllSourcesByDevice returns empty
        when(mAudioStreamsHelper.getAllSourcesByDevice()).thenReturn(emptyMap());
        mController.onStart(mLifecycleOwner);
        shadowOf(Looper.getMainLooper()).idle();

        ArgumentCaptor<AudioStreamPreference> preferenceCaptor =
                ArgumentCaptor.forClass(AudioStreamPreference.class);
        ArgumentCaptor<AudioStreamsProgressCategoryController.AudioStreamState> stateCaptor =
                ArgumentCaptor.forClass(
                        AudioStreamsProgressCategoryController.AudioStreamState.class);

        verify(mController, times(3))
                .moveToState(preferenceCaptor.capture(), stateCaptor.capture());
        List<AudioStreamsProgressCategoryController.AudioStreamState> states =
                stateCaptor.getAllValues();
        assertThat(states.get(0)).isEqualTo(SYNCED);
        assertThat(states.get(1)).isEqualTo(SOURCE_ADDED);
        assertThat(states.get(2)).isEqualTo(SYNCED);
    }

    private static BluetoothLeBroadcastReceiveState createConnectedMock(int id) {
        var connected = mock(BluetoothLeBroadcastReceiveState.class);
        List<Long> bisSyncState = new ArrayList<>();
        bisSyncState.add(1L);
        when(connected.getBroadcastId()).thenReturn(id);
        when(connected.getBisSyncState()).thenReturn(bisSyncState);
        BluetoothDevice sourceDevice = mock(BluetoothDevice.class);
        when(sourceDevice.getAddress()).thenReturn("00:11:22:33:44:55");
        when(connected.getSourceDevice()).thenReturn(sourceDevice);
        return connected;
    }

    private static BluetoothLeBroadcastReceiveState createPausedMock(int id) {
        var paused = mock(BluetoothLeBroadcastReceiveState.class);
        when(paused.getBroadcastId()).thenReturn(id);
        when(paused.getPaSyncState())
                .thenReturn(BluetoothLeBroadcastReceiveState.PA_SYNC_STATE_SYNCHRONIZED);
        when(paused.getBisSyncState()).thenReturn(java.util.Collections.emptyList());
        BluetoothDevice sourceDevice = mock(BluetoothDevice.class);
        when(sourceDevice.getAddress()).thenReturn("00:11:22:33:44:55");
        when(paused.getSourceDevice()).thenReturn(sourceDevice);
        return paused;
    }

    static class TestController extends AudioStreamsProgressCategoryController {
        TestController(Context context, String preferenceKey) {
            super(context, preferenceKey);
            mExecutor = spy(mContext.getMainExecutor());
        }

        @Override
        void moveToState(AudioStreamPreference preference, AudioStreamState state) {
            preference.setAudioStreamState(state);
            // Do nothing else to avoid side effect from AudioStreamStateHandler#performAction
        }
    }
}
