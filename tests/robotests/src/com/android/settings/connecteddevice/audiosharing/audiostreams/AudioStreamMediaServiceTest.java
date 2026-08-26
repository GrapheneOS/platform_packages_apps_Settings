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

import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamMediaService.EXTRA_BROADCAST_NAME;
import static com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamMediaService.LEAVE_BROADCAST_ACTION;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcast.EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.DECRYPTION_FAILED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.PAUSED;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.PAUSED_BY_RECEIVER;
import static com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState.STREAMING;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.kotlin.VerificationKt.times;

import static java.util.Collections.emptyList;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.settings.SettingsEnums;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothLeBroadcastMetadata;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.BluetoothVolumeControl;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.media.MediaMetadata;
import android.media.session.ISession;
import android.media.session.ISessionController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;
import android.platform.test.flag.junit.SetFlagsRule;
import android.util.DisplayMetrics;
import android.view.KeyEvent;

import com.android.settings.connecteddevice.audiosharing.audiostreams.testshadows.ShadowAudioStreamsHelper;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter;
import com.android.settings.testutils.shadow.ShadowBluetoothUtils;
import com.android.settings.testutils.shadow.ShadowThreadUtils;
import com.android.settingslib.bluetooth.BluetoothEventManager;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager;
import com.android.settingslib.bluetooth.LocalBluetoothLeBroadcastAssistant;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager;
import com.android.settingslib.bluetooth.PrivateBroadcastReceiveData;
import com.android.settingslib.bluetooth.VolumeControlProfile;
import com.android.settingslib.flags.Flags;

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
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowThreadUtils.class,
            ShadowBluetoothAdapter.class,
            ShadowBluetoothUtils.class,
            ShadowAudioStreamsHelper.class,
        })
public class AudioStreamMediaServiceTest {
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    private static final String DEVICE_ADDRESS = "00:A1:A1:A1:A1:A1";
    private static final String CHANNEL_ID = "bluetooth_notification_channel";
    private static final String DEVICE_NAME = "name";
    private static final String BROADCAST_NAME = "My Broadcast Name";
    private static final String PROGRAM_INFO = "Test Program Info";
    private static final String PROGRAM_INFO_INITIAL = "Initial Program Info";
    private static final String PROGRAM_INFO_UPDATED = "Updated Program Info";
    private static final String DEFAULT_BROADCAST_NAME = "Broadcast";
    private static final int TEST_BROADCAST_ID = 1234;
    @Mock private Resources mResources;
    @Mock private LocalBluetoothManager mLocalBtManager;
    @Mock private LocalBluetoothLeBroadcastAssistant mLeBroadcastAssistant;
    @Mock private BluetoothLeBroadcastReceiveState mBroadcastReceiveState;
    @Mock private AudioStreamsHelper mAudioStreamsHelper;
    @Mock private NotificationManager mNotificationManager;
    @Mock private MediaSessionManager mMediaSessionManager;
    @Mock private BluetoothEventManager mBluetoothEventManager;
    @Mock private LocalBluetoothProfileManager mLocalBluetoothProfileManager;
    @Mock private CachedBluetoothDeviceManager mCachedDeviceManager;
    @Mock private VolumeControlProfile mVolumeControlProfile;
    @Mock private CachedBluetoothDevice mCachedBluetoothDevice;
    @Mock private BluetoothDevice mDevice;
    @Mock private BluetoothDevice mDevice2;
    @Mock private ISession mISession;
    @Mock private ISessionController mISessionController;
    @Mock private PackageManager mPackageManager;
    @Mock private DisplayMetrics mDisplayMetrics;
    @Mock private AudioStreamCaptionController mCaptionController;
    @Mock private Context mContext;
    @Mock private Handler mHandler;
    private FakeFeatureFactory mFeatureFactory;
    private AudioStreamMediaService mAudioStreamMediaService;
    private boolean mCaptioningSupported = true;
    private boolean mLiveCaptionEnabled = false;

    private void setCaptioningSupported(boolean supported) {
        mCaptioningSupported = supported;
        when(mCaptionController.isCaptioningSupported()).thenReturn(supported);
    }

    private void setLiveCaptionEnabled(boolean enabled) {
        mLiveCaptionEnabled = enabled;
        when(mCaptionController.isLiveCaptionEnabled()).thenReturn(enabled);
    }

    @Before
    public void setUp() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mFeatureFactory = FakeFeatureFactory.setupForTest();
        ShadowAudioStreamsHelper.setUseMock(mAudioStreamsHelper);
        when(mAudioStreamsHelper.getLeBroadcastAssistant()).thenReturn(mLeBroadcastAssistant);
        ShadowBluetoothAdapter shadowBluetoothAdapter =
                Shadow.extract(BluetoothAdapter.getDefaultAdapter());
        shadowBluetoothAdapter.setEnabled(true);
        shadowBluetoothAdapter.setIsLeAudioBroadcastSourceSupported(
                BluetoothStatusCodes.FEATURE_SUPPORTED);
        shadowBluetoothAdapter.setIsLeAudioBroadcastAssistantSupported(
                BluetoothStatusCodes.FEATURE_SUPPORTED);
        shadowBluetoothAdapter.addSupportedProfiles(BluetoothProfile.LE_AUDIO_BROADCAST_SINK);
        ShadowBluetoothUtils.sLocalBluetoothManager = mLocalBtManager;
        when(mLocalBtManager.getEventManager()).thenReturn(mBluetoothEventManager);
        when(mLocalBtManager.getProfileManager()).thenReturn(mLocalBluetoothProfileManager);
        when(mLocalBtManager.getCachedDeviceManager()).thenReturn(mCachedDeviceManager);
        when(mCachedDeviceManager.findDevice(any())).thenReturn(mCachedBluetoothDevice);
        when(mCachedBluetoothDevice.getName()).thenReturn(DEVICE_NAME);
        when(mLocalBluetoothProfileManager.getVolumeControlProfile())
                .thenReturn(mVolumeControlProfile);
        when(mLocalBluetoothProfileManager.getLeAudioBroadcastAssistantProfile())
                .thenReturn(mLeBroadcastAssistant);
        when(mHandler.post(any(Runnable.class)))
                .thenAnswer(
                        invocation -> {
                            ((Runnable) invocation.getArgument(0)).run();
                            return null;
                        });
        when(mHandler.getLooper()).thenReturn(Looper.getMainLooper());
        mAudioStreamMediaService = spy(new AudioStreamMediaService());
        doReturn(mHandler).when(mAudioStreamMediaService).getHandler();
        doReturn(mCaptionController).when(mAudioStreamMediaService).createCaptionController();
        ReflectionHelpers.setField(mAudioStreamMediaService, "mBase", mContext);
        when(mContext.getPackageName()).thenReturn("com.android.settings");
        doReturn(mMediaSessionManager).when(mAudioStreamMediaService).getSystemService(anyString());
        when(mMediaSessionManager.createSession(any(), anyString(), any(), any()))
                .thenReturn(mISession);
        try {
            when(mISession.getController()).thenReturn(mISessionController);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
        doReturn(mNotificationManager)
                .when(mAudioStreamMediaService)
                .getSystemService(NotificationManager.class);
        setCaptioningSupported(true);
        setLiveCaptionEnabled(false);
        when(mContext.getPackageName()).thenReturn("com.android.settings");
        doReturn(new ApplicationInfo()).when(mAudioStreamMediaService).getApplicationInfo();
        doReturn(mResources).when(mAudioStreamMediaService).getResources();
        doReturn(mPackageManager).when(mAudioStreamMediaService).getPackageManager();
        when(mResources.getDisplayMetrics()).thenReturn(mDisplayMetrics);
        mDisplayMetrics.density = 1.5f;
        when(mResources.getString(com.android.settings.R.string.live_caption_enabled))
                .thenReturn("On");
        when(mResources.getString(com.android.settings.R.string.live_caption_disabled))
                .thenReturn("Off");
        when(mResources.getString(com.android.settings.R.string.live_caption_title))
                .thenReturn("Live Caption");
        when(mResources.getString(com.android.settings.R.string.bluetooth)).thenReturn("Bluetooth");
        when(mResources.getString(
                        com.android.settings.R.string.live_caption_status_template,
                        "On",
                        "Live Caption"))
                .thenReturn("On, Live Caption");
        when(mResources.getString(
                        com.android.settings.R.string.live_caption_status_template,
                        "Off",
                        "Live Caption"))
                .thenReturn("Off, Live Caption");
    }

    @After
    public void tearDown() {
        mAudioStreamMediaService.stopSelf();
        ShadowBluetoothUtils.reset();
        ShadowAudioStreamsHelper.reset();
    }

    @Test
    public void onCreate_flagOff_doNothing() {
        mSetFlagsRule.disableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);

        mAudioStreamMediaService.onCreate();

        verify(mNotificationManager, never()).createNotificationChannel(any());
        verify(mBluetoothEventManager, never()).registerCallback(any());
        verify(mLeBroadcastAssistant, never()).registerServiceCallBack(any(), any());
        verify(mVolumeControlProfile, never()).registerCallback(any(), any());
    }

    @Test
    public void onCreate_flagOn_init() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);

        mAudioStreamMediaService.onCreate();

        verify(mNotificationManager).createNotificationChannel(any());
        verify(mBluetoothEventManager).registerCallback(any());
        verify(mLeBroadcastAssistant).registerServiceCallBack(any(), any());
        verify(mVolumeControlProfile).registerCallback(any(), any());
    }

    @Test
    public void onCreate_flagOn_createNewChannel() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        when(mNotificationManager.getNotificationChannel(anyString())).thenReturn(null);

        mAudioStreamMediaService.onCreate();

        ArgumentCaptor<NotificationChannel> notificationChannelCapture =
                ArgumentCaptor.forClass(NotificationChannel.class);
        verify(mNotificationManager)
                .createNotificationChannel(notificationChannelCapture.capture());
        NotificationChannel newChannel = notificationChannelCapture.getValue();
        assertThat(newChannel).isNotNull();
        assertThat(newChannel.getId()).isEqualTo(CHANNEL_ID);
        assertThat(newChannel.getName())
                .isEqualTo(mResources.getString(com.android.settings.R.string.bluetooth));
        assertThat(newChannel.getImportance()).isEqualTo(NotificationManager.IMPORTANCE_HIGH);
    }

    @Test
    public void onDestroy_flagOff_doNothing() {
        mSetFlagsRule.disableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);

        mAudioStreamMediaService.onCreate();
        mAudioStreamMediaService.onDestroy();

        verify(mBluetoothEventManager, never()).unregisterCallback(any());
        verify(mLeBroadcastAssistant, never()).unregisterServiceCallBack(any());
        verify(mVolumeControlProfile, never()).unregisterCallback(any());
    }

    @Test
    public void onDestroy_flagOn_cleanup() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);

        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onCreate();
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        mAudioStreamMediaService.onDestroy();

        verify(mBluetoothEventManager).unregisterCallback(any());
        verify(mLeBroadcastAssistant).unregisterServiceCallBack(any());
        verify(mVolumeControlProfile).unregisterCallback(any());
    }

    @Test
    public void onStartCommand_invalidData_stopSelf() {
        Intent intent = setupReceiveDataIntent(-1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        verify(mAudioStreamMediaService).stopSelf();
    }

    @Test
    public void onStartCommand_metadataNull_fallsBackToProgramInfo() {
        mAudioStreamMediaService.onCreate();
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(null);
        doReturn("Listening now")
                .when(mAudioStreamMediaService)
                .getString(com.android.settings.R.string.audio_streams_listening_now);

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();

        CharSequence contentTitle = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        assertThat(contentTitle).isNotNull();
        assertThat(contentTitle.toString()).isEqualTo(programInfo);

        CharSequence contentText = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertThat(contentText).isNotNull();
        assertThat(contentText.toString()).isEqualTo("Listening now");
    }

    @Test
    public void onStartCommand_programInfoDiffersFromBroadcastName_useProgramInfo() {
        mAudioStreamMediaService.onCreate();

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();

        CharSequence contentTitle = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        assertThat(contentTitle).isNotNull();
        assertThat(contentTitle.toString()).isEqualTo(BROADCAST_NAME);

        CharSequence contentText = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertThat(contentText).isNotNull();
        assertThat(contentText.toString()).isEqualTo(programInfo);
    }

    @Test
    public void onStartCommand_hasProgramInfo_setsTitleAndExtras() throws RemoteException {
        mAudioStreamMediaService.onCreate();

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(programInfo);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(BROADCAST_NAME);

        ArgumentCaptor<Bundle> extrasCaptor = ArgumentCaptor.forClass(Bundle.class);
        verify(mISession).setExtras(extrasCaptor.capture());
        Bundle capturedExtras = extrasCaptor.getValue();
        assertThat(capturedExtras.getString(EXTRA_BROADCAST_NAME)).isEqualTo(BROADCAST_NAME);
    }

    @Test
    public void onStartCommand_emptyProgramInfo_fallsBackToBroadcastName() throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);
        doReturn("Listening now")
                .when(mAudioStreamMediaService)
                .getString(com.android.settings.R.string.audio_streams_listening_now);

        String programInfo = "";
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(BROADCAST_NAME);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(BROADCAST_NAME);

        ArgumentCaptor<Bundle> extrasCaptor = ArgumentCaptor.forClass(Bundle.class);
        verify(mISession).setExtras(extrasCaptor.capture());
        Bundle capturedExtras = extrasCaptor.getValue();
        assertThat(capturedExtras.getString(EXTRA_BROADCAST_NAME)).isEqualTo(BROADCAST_NAME);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();

        CharSequence contentTitle = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        assertThat(contentTitle).isNotNull();
        assertThat(contentTitle.toString()).isEqualTo(BROADCAST_NAME);

        CharSequence contentText = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertThat(contentText).isNotNull();
        assertThat(contentText.toString()).isEqualTo("Listening now");
    }

    @Test
    public void onStartCommand_nullAssistantAndEmptyProgramInfo_fallsBackToDefault()
            throws RemoteException {
        when(mLocalBluetoothProfileManager.getLeAudioBroadcastAssistantProfile()).thenReturn(null);
        mAudioStreamMediaService.onCreate();
        doReturn("Listening now")
                .when(mAudioStreamMediaService)
                .getString(com.android.settings.R.string.audio_streams_listening_now);

        String programInfo = "";
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();

        CharSequence contentTitle = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        assertThat(contentTitle).isNotNull();
        assertThat(contentTitle.toString()).isEqualTo(DEFAULT_BROADCAST_NAME);
    }

    @Test
    public void onStartCommand_nullAssistantHasProgramInfo_usesProgramInfo()
            throws RemoteException {
        when(mLocalBluetoothProfileManager.getLeAudioBroadcastAssistantProfile()).thenReturn(null);
        mAudioStreamMediaService.onCreate();

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(programInfo);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(programInfo);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();

        CharSequence contentTitle = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        assertThat(contentTitle).isNotNull();
        assertThat(contentTitle.toString()).isEqualTo(programInfo);
    }

    @Test
    public void onStartCommand_metadataNullAndEmptyProgramInfo_fallsBackToDefault()
            throws RemoteException {
        mAudioStreamMediaService.onCreate();
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(null);
        doReturn("Listening now")
                .when(mAudioStreamMediaService)
                .getString(com.android.settings.R.string.audio_streams_listening_now);

        String programInfo = "";
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
    }

    @Test
    public void onStartCommand_wrongBroadcastId_fallsBackToProgramInfo() throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(2); // Wrong ID
        when(metadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(programInfo);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(programInfo);
    }

    @Test
    public void onStartCommand_wrongBroadcastIdAndEmptyProgramInfo_fallsBackToDefault()
            throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(2); // Wrong ID
        when(metadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = "";
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
    }

    @Test
    public void onStartCommand_metadataNameNull_fallsBackToProgramInfo() throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(null); // Null Name
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(programInfo);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(programInfo);
    }

    @Test
    public void onStartCommand_metadataNameNullAndEmptyProgramInfo_fallsBackToDefault()
            throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(null); // Null Name
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = "";
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
    }

    @Test
    public void onStartCommand_metadataNameEmpty_fallsBackToProgramInfo() throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(""); // Empty Name
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = PROGRAM_INFO;
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(programInfo);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(programInfo);
    }

    @Test
    public void onStartCommand_metadataNameEmptyAndEmptyProgramInfo_fallsBackToDefault()
            throws RemoteException {
        mAudioStreamMediaService.onCreate();
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(""); // Empty Name
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        String programInfo = "";
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, programInfo, STREAMING, new HashSet<>(List.of(1))));

        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<MediaMetadata> metadataCaptor = ArgumentCaptor.forClass(MediaMetadata.class);
        verify(mISession).setMetadata(metadataCaptor.capture(), anyLong(), anyString());
        MediaMetadata capturedMetadata = metadataCaptor.getValue();
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
        assertThat(capturedMetadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
                .isEqualTo(DEFAULT_BROADCAST_NAME);
    }

    @Test
    public void onStartCommand_decryptionFailed_stopSelf() {
        Intent intent =
                setupReceiveDataIntent(1, mDevice, DECRYPTION_FAILED, new HashSet<>(List.of(-1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        verify(mAudioStreamMediaService).stopSelf();
    }

    @Test
    public void onStartCommand_addDevice() {
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        Intent intent2 = setupReceiveDataIntent(1, mDevice2, PAUSED, new HashSet<>(List.of(2)));
        mAudioStreamMediaService.onStartCommand(intent2, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();
        assertThat(notification.getSmallIcon()).isNotNull();
        assertThat(notification.isStyle(Notification.MediaStyle.class)).isTrue();

        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();
        var deviceState = mAudioStreamMediaService.mStateByDevice.get(mDevice);
        assertThat(deviceState).isNotNull();
        assertThat(deviceState).isEqualTo(STREAMING);
        var device2State = mAudioStreamMediaService.mStateByDevice.get(mDevice2);
        assertThat(device2State).isNotNull();
        assertThat(device2State).isEqualTo(PAUSED);
        var device1ToSelectedChannel =
                mAudioStreamMediaService.mSelectedChannelCacheByDevice.get(mDevice);
        assertThat(device1ToSelectedChannel).isNotNull();
        assertThat(device1ToSelectedChannel).isEqualTo(new HashSet<>(List.of(1)));
        var device2ToSelectedChannel =
                mAudioStreamMediaService.mSelectedChannelCacheByDevice.get(mDevice2);
        assertThat(device2ToSelectedChannel).isNotNull();
        assertThat(device2ToSelectedChannel).isEqualTo(new HashSet<>(List.of(2)));
        verify(mAudioStreamMediaService, never()).stopSelf();
        verify(mNotificationManager).notify(anyInt(), any());
    }

    @Test
    public void onStartCommand_updateState() {
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        Intent intent2 = setupReceiveDataIntent(1, mDevice, PAUSED, new HashSet<>(List.of(2)));
        mAudioStreamMediaService.onStartCommand(intent2, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();
        assertThat(notification.getSmallIcon()).isNotNull();
        assertThat(notification.isStyle(Notification.MediaStyle.class)).isTrue();

        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();
        var deviceState = mAudioStreamMediaService.mStateByDevice.get(mDevice);
        assertThat(deviceState).isNotNull();
        assertThat(deviceState).isEqualTo(PAUSED);
        var device1ToSelectedChannel =
                mAudioStreamMediaService.mSelectedChannelCacheByDevice.get(mDevice);
        assertThat(device1ToSelectedChannel).isNotNull();
        assertThat(device1ToSelectedChannel).isEqualTo(new HashSet<>(List.of(2)));
        verify(mAudioStreamMediaService, never()).stopSelf();
        verify(mNotificationManager).notify(anyInt(), any());
    }

    @Test
    public void onStartCommand_updateProgramInfo() {
        mAudioStreamMediaService.onCreate();
        when(mAudioStreamsHelper.getProgramInfo(anyInt())).thenReturn(null);

        Intent intent1 = new Intent();
        intent1.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, PROGRAM_INFO_INITIAL, STREAMING, new HashSet<>(List.of(1))));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        Intent intent2 = new Intent();
        intent2.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        mDevice, 1, 1, PROGRAM_INFO_UPDATED, STREAMING, new HashSet<>(List.of(1))));

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastId()).thenReturn(1);
        when(metadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mLeBroadcastAssistant.getSourceMetadata(any(), anyInt())).thenReturn(metadata);

        mAudioStreamMediaService.onStartCommand(intent2, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mNotificationManager).notify(anyInt(), notificationCapture.capture());
        Notification notification = notificationCapture.getValue();

        CharSequence contentText = notification.extras.getCharSequence(Notification.EXTRA_TEXT);
        assertThat(contentText.toString()).isEqualTo(PROGRAM_INFO_UPDATED);
    }

    @Test
    public void onStartCommand_newBroadcastId() {
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        Intent intent2 = setupReceiveDataIntent(2, mDevice2, PAUSED, new HashSet<>(List.of(2)));
        mAudioStreamMediaService.onStartCommand(intent2, /* flags= */ 0, /* startId= */ 0);

        ArgumentCaptor<Notification> notificationCapture =
                ArgumentCaptor.forClass(Notification.class);
        verify(mAudioStreamMediaService).startForeground(anyInt(), notificationCapture.capture());
        var notification = notificationCapture.getValue();
        assertThat(notification.getSmallIcon()).isNotNull();
        assertThat(notification.isStyle(Notification.MediaStyle.class)).isTrue();

        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();
        var oldDeviceState = mAudioStreamMediaService.mStateByDevice.get(mDevice);
        assertThat(oldDeviceState).isNull();
        var newDeviceState = mAudioStreamMediaService.mStateByDevice.get(mDevice2);
        assertThat(newDeviceState).isEqualTo(PAUSED);
        var device1ToSelectedChannel =
                mAudioStreamMediaService.mSelectedChannelCacheByDevice.get(mDevice2);
        assertThat(device1ToSelectedChannel).isNotNull();
        assertThat(device1ToSelectedChannel).isEqualTo(new HashSet<>(List.of(2)));
        verify(mAudioStreamMediaService, never()).stopSelf();
        verify(mNotificationManager).notify(anyInt(), any());
    }

    @Test
    public void getPlayState_streaming_noActionButton() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(emptyList()));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(buildExpectedPlaybackState(PlaybackState.STATE_PLAYING, 0).toString());
    }

    @Test
    public void getPlayState_streaming_hasActionButton() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(
                        buildExpectedPlaybackState(
                                        PlaybackState.STATE_PLAYING,
                                        PlaybackState.ACTION_PLAY_PAUSE
                                                | PlaybackState.ACTION_SEEK_TO)
                                .toString());
    }

    @Test
    public void getPlayState_pausedByReceiver_noActionButton() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 =
                setupReceiveDataIntent(1, mDevice, PAUSED_BY_RECEIVER, new HashSet<>(emptyList()));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(buildExpectedPlaybackState(PlaybackState.STATE_PAUSED, 0).toString());
    }

    @Test
    public void getPlayState_pausedByReceiver_hasActionButton() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 =
                setupReceiveDataIntent(1, mDevice, PAUSED_BY_RECEIVER, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(
                        buildExpectedPlaybackState(
                                        PlaybackState.STATE_PAUSED,
                                        PlaybackState.ACTION_PLAY_PAUSE
                                                | PlaybackState.ACTION_SEEK_TO)
                                .toString());
    }

    @Test
    public void getPlayState_paused_noActionButton() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, PAUSED, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(buildExpectedPlaybackState(PlaybackState.STATE_PAUSED, 0).toString());
    }

    @Test
    public void bluetoothCallback_onBluetoothOff_stopSelf() {
        mAudioStreamMediaService.onCreate();

        assertThat(mAudioStreamMediaService.mBluetoothCallback).isNotNull();
        mAudioStreamMediaService.mBluetoothCallback.onBluetoothStateChanged(
                BluetoothAdapter.STATE_OFF);

        verify(mAudioStreamMediaService).stopSelf();
    }

    @Test
    public void bluetoothCallback_onDeviceDisconnect_stopSelf() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mAudioStreamMediaService.onCreate();
        assertThat(mAudioStreamMediaService.mBluetoothCallback).isNotNull();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        mAudioStreamMediaService.mBluetoothCallback.onProfileConnectionStateChanged(
                mCachedBluetoothDevice,
                BluetoothAdapter.STATE_DISCONNECTED,
                BluetoothProfile.LE_AUDIO_BROADCAST_ASSISTANT);

        verify(mAudioStreamMediaService).stopSelf();
    }

    @Test
    public void mediaSessionCallback_onPause_setVolume() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.disableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onPause();

        verify(mVolumeControlProfile).setDeviceVolume(any(), anyInt(), anyBoolean());
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_MUTE_BUTTON_CLICK),
                        eq(1));
    }

    @Test
    public void mediaSessionCallback_onPlay_setVolume() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.disableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onPlay();

        verify(mVolumeControlProfile).setDeviceVolume(any(), anyInt(), anyBoolean());
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_MUTE_BUTTON_CLICK),
                        eq(0));
    }

    @Test
    public void mediaSessionCallback_onPlay_modifySource() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onPlay();

        verify(mVolumeControlProfile, never()).setDeviceVolume(any(), anyInt(), anyBoolean());
        verify(mLeBroadcastAssistant).getSourceMetadata(any(), anyInt());
    }

    @Test
    public void mediaSessionCallback_onButtonEventPlay_setVolume() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.disableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();

        Intent buttonEvent = new Intent();
        buttonEvent.putExtra(
                Intent.EXTRA_KEY_EVENT,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY));
        mAudioStreamMediaService.mMediaSessionCallback.onMediaButtonEvent(buttonEvent);

        verify(mVolumeControlProfile).setDeviceVolume(any(), anyInt(), anyBoolean());
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_MUTE_BUTTON_CLICK),
                        eq(0));
    }

    @Test
    public void mediaSessionCallback_onButtonEventPlay_modifySource() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();

        Intent buttonEvent = new Intent();
        buttonEvent.putExtra(
                Intent.EXTRA_KEY_EVENT,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY));
        mAudioStreamMediaService.mMediaSessionCallback.onMediaButtonEvent(buttonEvent);

        verify(mVolumeControlProfile, never()).setDeviceVolume(any(), anyInt(), anyBoolean());
        verify(mLeBroadcastAssistant).getSourceMetadata(any(), anyInt());
    }

    @Test
    public void mediaSessionCallback_onButtonEventPause_setVolume() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.disableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();

        Intent buttonEvent = new Intent();
        buttonEvent.putExtra(
                Intent.EXTRA_KEY_EVENT,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
        mAudioStreamMediaService.mMediaSessionCallback.onMediaButtonEvent(buttonEvent);

        verify(mVolumeControlProfile).setDeviceVolume(any(), anyInt(), anyBoolean());
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_MUTE_BUTTON_CLICK),
                        eq(1));
    }

    @Test
    public void mediaSessionCallback_onButtonEventPause_modifySource() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();

        Intent buttonEvent = new Intent();
        buttonEvent.putExtra(
                Intent.EXTRA_KEY_EVENT,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
        mAudioStreamMediaService.mMediaSessionCallback.onMediaButtonEvent(buttonEvent);

        verify(mVolumeControlProfile, never()).setDeviceVolume(any(), anyInt(), anyBoolean());
        // One is for modifying source, the other one is for getting broadcast name.
        verify(mLeBroadcastAssistant, times(2)).getSourceMetadata(any(), anyInt());
    }

    @Test
    public void mediaSessionCallback_onCustomAction_leaveBroadcast() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);

        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onCustomAction(
                LEAVE_BROADCAST_ACTION, Bundle.EMPTY);

        verify(mAudioStreamsHelper).removeSource(anyInt());
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_AUDIO_STREAM_NOTIFICATION_LEAVE_BUTTON_CLICK));
    }

    @Test
    public void onBind_returnNull() {
        IBinder binder = mAudioStreamMediaService.onBind(new Intent());

        assertThat(binder).isNull();
    }

    @Test
    public void volumeControlCallback_modifySourceFlagOn_doNothing() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();

        BluetoothVolumeControl.Callback callback = mAudioStreamMediaService.mVolumeControlCallback;
        assertThat(callback).isNotNull();

        callback.onDeviceVolumeChanged(mDevice, 0);
        assertThat(mAudioStreamMediaService.mIsMuted).isFalse();
    }

    @Test
    public void volumeControlCallback_modifySourceFlagOff_deviceNotMatch_doNothing() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();

        BluetoothVolumeControl.Callback callback = mAudioStreamMediaService.mVolumeControlCallback;
        assertThat(callback).isNotNull();

        callback.onDeviceVolumeChanged(mDevice2, 0);
        assertThat(mAudioStreamMediaService.mIsMuted).isFalse();
    }

    @Test
    public void volumeControlCallback_modifySourceFlagOff_setMuted() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.disableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();

        BluetoothVolumeControl.Callback callback = mAudioStreamMediaService.mVolumeControlCallback;
        assertThat(callback).isNotNull();

        callback.onDeviceVolumeChanged(mDevice, 0);
        assertThat(mAudioStreamMediaService.mIsMuted).isTrue();
    }

    @Test
    public void volumeControlCallback_modifySourceFlagOff_setVolume() {
        mSetFlagsRule.enableFlags(Flags.FLAG_ENABLE_LE_AUDIO_SHARING);
        mSetFlagsRule.disableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);
        assertThat(mAudioStreamMediaService.mStateByDevice).isNotNull();

        BluetoothVolumeControl.Callback callback = mAudioStreamMediaService.mVolumeControlCallback;
        assertThat(callback).isNotNull();

        callback.onDeviceVolumeChanged(mDevice, 100);
        assertThat(mAudioStreamMediaService.mIsMuted).isFalse();
        assertThat(mAudioStreamMediaService.mLatestPositiveVolume).isEqualTo(100);
    }

    private PlaybackState buildExpectedPlaybackState(int state, long actions) {
        PlaybackState.Builder builder =
                new PlaybackState.Builder()
                        .setState(state, 30, 0)
                        .addCustomAction(
                                "leave_broadcast_action",
                                "Leave Broadcast",
                                com.android.settings.R.drawable.ic_clear);
        if (actions != 0) {
            builder.setActions(actions);
        }
        if (isBroadcastSinkProfileEnabled() && mCaptioningSupported) {
            int iconRes =
                    mLiveCaptionEnabled
                            ? com.android.settings.R.drawable.ic_volume_odi_captions
                            : com.android.settings.R.drawable.ic_volume_odi_captions_disabled;
            String status =
                    mLiveCaptionEnabled
                            ? mResources.getString(
                                    com.android.settings.R.string.live_caption_enabled)
                            : mResources.getString(
                                    com.android.settings.R.string.live_caption_disabled);
            String expectedText =
                    mResources.getString(
                            com.android.settings.R.string.live_caption_status_template,
                            status,
                            mResources.getString(com.android.settings.R.string.live_caption_title));
            builder.addCustomAction("toggle_live_caption_action", expectedText, iconRes);
        }
        return builder.build();
    }

    private boolean isBroadcastSinkProfileEnabled() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            return false;
        }
        return adapter.getSupportedProfiles().contains(BluetoothProfile.LE_AUDIO_BROADCAST_SINK);
    }

    private Intent setupReceiveDataIntent(
            int broadcastId,
            BluetoothDevice device,
            LocalBluetoothLeBroadcastAssistant.LocalBluetoothLeBroadcastSourceState state,
            HashSet<Integer> selectedChannelIndex) {
        when(mCachedBluetoothDevice.getDevice()).thenReturn(mDevice);
        Intent intent = new Intent();
        intent.putExtra(
                EXTRA_PRIVATE_BROADCAST_RECEIVE_DATA,
                new PrivateBroadcastReceiveData(
                        device, 1, broadcastId, "programInfo", state, selectedChannelIndex));
        return intent;
    }

    @Test
    public void getPlayState_liveCaptionEnabled_returnsActiveIcon() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        setCaptioningSupported(true);
        setLiveCaptionEnabled(true);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(
                        buildExpectedPlaybackState(
                                        PlaybackState.STATE_PLAYING,
                                        PlaybackState.ACTION_PLAY_PAUSE
                                                | PlaybackState.ACTION_SEEK_TO)
                                .toString());
    }

    @Test
    public void onCustomAction_toggleLiveCaption_callsController() {
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onCustomAction(
                AudioStreamMediaService.TOGGLE_LIVE_CAPTION_ACTION, /* extras= */ null);
        verify(mCaptionController).toggleLiveCaption();
    }

    @Test
    public void captionCallbackTriggered_updatesMediaSession() throws Exception {
        ArgumentCaptor<AudioStreamCaptionController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(AudioStreamCaptionController.Callback.class);
        mAudioStreamMediaService.onCreate();
        verify(mCaptionController).registerCallback(callbackCaptor.capture());
        AudioStreamCaptionController.Callback callback = callbackCaptor.getValue();
        assertThat(callback).isNotNull();

        // Setup active device to trigger full updateMediaSessionAndNotify path
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Change caption state in mock to true and trigger callback
        setLiveCaptionEnabled(true);
        callback.onCaptionStateChanged(true);

        // Verify media session setPlaybackState gets called with the updated status
        // (which has active icon)
        ArgumentCaptor<PlaybackState> stateCaptor = ArgumentCaptor.forClass(PlaybackState.class);
        verify(mISession, atLeastOnce()).setPlaybackState(stateCaptor.capture());
        List<PlaybackState> capturedStates = stateCaptor.getAllValues();
        PlaybackState lastState = capturedStates.get(capturedStates.size() - 1);
        assertThat(lastState.toString())
                .isEqualTo(
                        buildExpectedPlaybackState(
                                        PlaybackState.STATE_PLAYING,
                                        PlaybackState.ACTION_PLAY_PAUSE
                                                | PlaybackState.ACTION_SEEK_TO)
                                .toString());
    }

    @Test
    public void getPlayState_profileDisabled_noLiveCaptionAction() {
        mSetFlagsRule.enableFlags(Flags.FLAG_AUDIO_STREAM_PLAY_PAUSE_BY_MODIFY_SOURCE);
        setCaptioningSupported(true);

        // Disable the profile in shadow
        ShadowBluetoothAdapter shadowBluetoothAdapter =
                Shadow.extract(BluetoothAdapter.getDefaultAdapter());
        shadowBluetoothAdapter.clearSupportedProfiles();

        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Expect PlaybackState without Live Caption action even if streaming
        assertThat(mAudioStreamMediaService.getPlaybackState().toString())
                .isEqualTo(
                        buildExpectedPlaybackState(
                                        PlaybackState.STATE_PLAYING,
                                        PlaybackState.ACTION_PLAY_PAUSE
                                                | PlaybackState.ACTION_SEEK_TO)
                                .toString());
    }

    @Test
    public void onCustomAction_toggleLiveCaption_profileDisabled_doNothing() {
        // Disable the profile in shadow
        ShadowBluetoothAdapter shadowBluetoothAdapter =
                Shadow.extract(BluetoothAdapter.getDefaultAdapter());
        shadowBluetoothAdapter.clearSupportedProfiles();

        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onCustomAction(
                AudioStreamMediaService.TOGGLE_LIVE_CAPTION_ACTION, /* extras= */ null);

        // Verify toggleLiveCaption is NEVER called because profile is disabled
        verify(mCaptionController, never()).toggleLiveCaption();
    }

    @Test
    public void captionCallbackTriggered_umoToggled_logsCaptionEnabled() throws Exception {
        ArgumentCaptor<AudioStreamCaptionController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(AudioStreamCaptionController.Callback.class);
        mAudioStreamMediaService.onCreate();
        verify(mCaptionController).registerCallback(callbackCaptor.capture());
        AudioStreamCaptionController.Callback callback = callbackCaptor.getValue();
        assertThat(callback).isNotNull();

        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Click caption toggle via custom action (simulating UMO tap)
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onCustomAction(
                AudioStreamMediaService.TOGGLE_LIVE_CAPTION_ACTION, /* extras= */ null);

        // Change caption state in mock to true and trigger callback
        setLiveCaptionEnabled(true);
        callback.onCaptionStateChanged(true);

        // Verify metric ACTION_BROADCAST_SINK_CAPTION_ENABLED is logged with UMO entry point
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED),
                        eq(AudioStreamMediaService.ENTRY_POINT_UMO));
    }

    @Test
    public void captionCallbackTriggered_umoToggledOff_doesNotLog() throws Exception {
        ArgumentCaptor<AudioStreamCaptionController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(AudioStreamCaptionController.Callback.class);
        mAudioStreamMediaService.onCreate();
        verify(mCaptionController).registerCallback(callbackCaptor.capture());
        AudioStreamCaptionController.Callback callback = callbackCaptor.getValue();
        assertThat(callback).isNotNull();

        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Live Caption is ON initially (so toggle will turn it OFF)
        setLiveCaptionEnabled(true);

        // Click caption toggle via custom action (simulating UMO tap)
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onCustomAction(
                AudioStreamMediaService.TOGGLE_LIVE_CAPTION_ACTION, /* extras= */ null);

        // Change caption state in mock to false and trigger callback
        setLiveCaptionEnabled(false);
        callback.onCaptionStateChanged(false);

        // Verify metric ACTION_BROADCAST_SINK_CAPTION_ENABLED is NOT logged
        verify(mFeatureFactory.metricsFeatureProvider, never())
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED),
                        anyInt());
    }

    @Test
    public void captionCallbackTriggered_nonUmoToggled_logsCaptionEnabled() throws Exception {
        ArgumentCaptor<AudioStreamCaptionController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(AudioStreamCaptionController.Callback.class);
        mAudioStreamMediaService.onCreate();
        verify(mCaptionController).registerCallback(callbackCaptor.capture());
        AudioStreamCaptionController.Callback callback = callbackCaptor.getValue();
        assertThat(callback).isNotNull();

        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Change caption state in mock to true and trigger callback (without UMO action)
        setLiveCaptionEnabled(true);
        callback.onCaptionStateChanged(true);

        // Verify metric ACTION_BROADCAST_SINK_CAPTION_ENABLED is logged with Settings entry point
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED),
                        eq(AudioStreamMediaService.ENTRY_POINT_SETTINGS));
    }

    @Test
    public void joinBroadcastWithLiveCaptionActive_logsCaptionEnabled() {
        setLiveCaptionEnabled(true);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Verify metric ACTION_BROADCAST_SINK_CAPTION_ENABLED is logged with Settings entry point
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED),
                        eq(AudioStreamMediaService.ENTRY_POINT_SETTINGS));
    }

    @Test
    public void joinBroadcastWithLiveCaptionInactive_doesNotLogCaptionEnabled() {
        setLiveCaptionEnabled(false);
        mAudioStreamMediaService.onCreate();
        Intent intent1 = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent1, /* flags= */ 0, /* startId= */ 0);

        // Verify metric ACTION_BROADCAST_SINK_CAPTION_ENABLED is NOT logged
        verify(mFeatureFactory.metricsFeatureProvider, never())
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED),
                        anyInt());
    }

    @Test
    public void onDestroy_resetsUmoTogglingState() throws Exception {
        ArgumentCaptor<AudioStreamCaptionController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(AudioStreamCaptionController.Callback.class);
        mAudioStreamMediaService.onCreate();
        verify(mCaptionController).registerCallback(callbackCaptor.capture());
        AudioStreamCaptionController.Callback callback = callbackCaptor.getValue();
        assertThat(callback).isNotNull();

        Intent intent =
                setupReceiveDataIntent(
                        TEST_BROADCAST_ID, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        // Click caption toggle via custom action (simulating UMO tap),
        // setting mIsTogglingCaptionFromUmo to true
        assertThat(mAudioStreamMediaService.mMediaSessionCallback).isNotNull();
        mAudioStreamMediaService.mMediaSessionCallback.onCustomAction(
                AudioStreamMediaService.TOGGLE_LIVE_CAPTION_ACTION, /* extras= */ null);

        // Call onDestroy() which should reset mIsTogglingCaptionFromUmo to false
        mAudioStreamMediaService.onDestroy();

        // Change caption state in mock to true and trigger callback
        setLiveCaptionEnabled(true);
        callback.onCaptionStateChanged(true);

        // Verify metric ACTION_BROADCAST_SINK_CAPTION_ENABLED is logged with
        // SETTINGS (default) entry point, NOT UMO
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_ENABLED),
                        eq(AudioStreamMediaService.ENTRY_POINT_SETTINGS));
        verify(mFeatureFactory.metricsFeatureProvider, never())
                .action(
                        any(),
                        anyInt(),
                        eq(AudioStreamMediaService.ENTRY_POINT_UMO));
    }

    @Test
    public void liveCaptionActive_onDestroy_logsDuration() {
        setLiveCaptionEnabled(true);
        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ShadowSystemClock.advanceBy(Duration.ofMillis(5000));

        mAudioStreamMediaService.onDestroy();

        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_DURATION),
                        eq(5000));
    }

    @Test
    public void liveCaptionActive_onCaptionStateChangedToFalse_logsDuration() throws Exception {
        ArgumentCaptor<AudioStreamCaptionController.Callback> callbackCaptor =
                ArgumentCaptor.forClass(AudioStreamCaptionController.Callback.class);
        mAudioStreamMediaService.onCreate();
        verify(mCaptionController).registerCallback(callbackCaptor.capture());
        AudioStreamCaptionController.Callback callback = callbackCaptor.getValue();
        assertThat(callback).isNotNull();

        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        setLiveCaptionEnabled(true);
        callback.onCaptionStateChanged(true);

        ShadowSystemClock.advanceBy(Duration.ofMillis(3000));

        setLiveCaptionEnabled(false);
        callback.onCaptionStateChanged(false);

        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_DURATION),
                        eq(3000));
    }

    @Test
    public void liveCaptionInactive_onDestroy_doesNotLogDuration() {
        setLiveCaptionEnabled(false);
        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ShadowSystemClock.advanceBy(Duration.ofMillis(5000));

        mAudioStreamMediaService.onDestroy();

        verify(mFeatureFactory.metricsFeatureProvider, never())
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_DURATION),
                        anyInt());
    }

    @Test
    public void liveCaptionActive_newBroadcastIdReceived_logsDurationAndRestarts() {
        setLiveCaptionEnabled(true);
        mAudioStreamMediaService.onCreate();
        Intent intent = setupReceiveDataIntent(1, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(intent, /* flags= */ 0, /* startId= */ 0);

        ShadowSystemClock.advanceBy(Duration.ofMillis(4000));

        // Switch to a new broadcast
        Intent newIntent = setupReceiveDataIntent(2, mDevice, STREAMING, new HashSet<>(List.of(1)));
        mAudioStreamMediaService.onStartCommand(newIntent, /* flags= */ 0, /* startId= */ 0);

        // Verify first session is logged
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_DURATION),
                        eq(4000));

        ShadowSystemClock.advanceBy(Duration.ofMillis(2000));

        mAudioStreamMediaService.onDestroy();

        // Verify second session is also logged
        verify(mFeatureFactory.metricsFeatureProvider)
                .action(
                        any(),
                        eq(SettingsEnums.ACTION_BROADCAST_SINK_CAPTION_DURATION),
                        eq(2000));
    }
}
