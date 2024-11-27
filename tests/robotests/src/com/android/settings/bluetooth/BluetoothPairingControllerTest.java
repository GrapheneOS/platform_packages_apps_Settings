/*
 * Copyright (C) 2018 The Android Open Source Project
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
package com.android.settings.bluetooth;

import static android.bluetooth.BluetoothDevice.PAIRING_VARIANT_CONSENT;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.os.Parcel;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settings.flags.Flags;
import com.android.settings.testutils.shadow.ShadowBluetoothAdapter;
import com.android.settings.testutils.shadow.ShadowBluetoothUtils;
import com.android.settings.testutils.shadow.ShadowDeviceConfig;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.CachedBluetoothDeviceManager;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.LocalBluetoothProfile;
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowBluetoothAdapter.class, ShadowBluetoothUtils.class,
        ShadowDeviceConfig.class})
public class BluetoothPairingControllerTest {
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private final BluetoothClass mBluetoothClass =
            createBtClass(BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE);

    @Mock
    private CachedBluetoothDeviceManager mCachedDeviceManager;
    @Mock
    private LocalBluetoothManager mLocalBluetoothManager;
    @Mock
    private LocalBluetoothProfileManager mLocalBluetoothProfileManager;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private BluetoothDevice mBluetoothDevice;
    @Mock
    private CachedBluetoothDevice mCachedDevice;
    @Mock
    private LocalBluetoothProfile mLocalBluetoothProfile;
    @Mock
    private LocalBluetoothProfile mPbapLocalBluetoothProfile;

    private Context mContext;
    private BluetoothPairingController mBluetoothPairingController;
    private ShadowBluetoothAdapter mShadowBluetoothAdapter;

    private BluetoothClass createBtClass(int deviceClass) {
        Parcel p = Parcel.obtain();
        p.writeInt(deviceClass);
        p.setDataPosition(0); // reset position of parcel before passing to constructor

        BluetoothClass bluetoothClass = BluetoothClass.CREATOR.createFromParcel(p);
        p.recycle();
        return bluetoothClass;
    }

    private BluetoothPairingController createBluetoothPairingController() {
        final Intent intent = new Intent();
        intent.putExtra(BluetoothDevice.EXTRA_DEVICE, mBluetoothDevice);
        return new BluetoothPairingController(intent, mContext);
    }

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.application;
        mShadowBluetoothAdapter = Shadow.extract(BluetoothAdapter.getDefaultAdapter());
        mShadowBluetoothAdapter.setEnabled(true);
        ShadowBluetoothUtils.sLocalBluetoothManager = mLocalBluetoothManager;
        mLocalBluetoothManager = Utils.getLocalBtManager(mContext);
        when(mLocalBluetoothManager.getCachedDeviceManager()).thenReturn(mCachedDeviceManager);
        when(mLocalBluetoothManager.getProfileManager()).thenReturn(mLocalBluetoothProfileManager);
        when(mCachedDeviceManager.findDevice(mBluetoothDevice)).thenReturn(mCachedDevice);
        List<LocalBluetoothProfile> localBluetoothProfiles = new ArrayList<>();
        mockIsLeAudio(false);
        localBluetoothProfiles.add(mLocalBluetoothProfile);
        when(mCachedDevice.getProfiles()).thenReturn(localBluetoothProfiles);
        when(mCachedDevice.getDevice()).thenReturn(mBluetoothDevice);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);
    }

    @Test
    public void onDialogPositiveClick_confirmationDialog_setPBAP() {
        mBluetoothPairingController.mType = PAIRING_VARIANT_CONSENT;
        mBluetoothPairingController.onCheckedChanged(null, true);

        mBluetoothPairingController.onDialogPositiveClick(null);

        verify(mBluetoothDevice).setPhonebookAccessPermission(BluetoothDevice.ACCESS_ALLOWED);
    }

    @Test
    public void onPasskeyDisplayPairingAccepted_setsPairingConfirmationOnDevice() {
        mBluetoothPairingController.onPasskeyDisplayPairingAccepted();

        verify(mBluetoothDevice).setPairingConfirmation(true);
    }

    @Test
    public void onPinDialogDisplayed_setsPinOnDevice() {
        final Intent intent = new Intent();
        intent.putExtra(BluetoothDevice.EXTRA_DEVICE, mBluetoothDevice);
        intent.putExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT,
                BluetoothDevice.PAIRING_VARIANT_DISPLAY_PIN);
        intent.putExtra(BluetoothDevice.EXTRA_PAIRING_KEY, 1234);
        mBluetoothPairingController = new BluetoothPairingController(intent, mContext);

        mBluetoothPairingController.onPinDialogDisplayed();

        verify(mBluetoothDevice).setPin("1234");
    }

    @Test
    public void onSetContactSharingState_permissionAllowed_setPBAPAllowed() {
        when(mBluetoothDevice.getPhonebookAccessPermission()).thenReturn(
                BluetoothDevice.ACCESS_ALLOWED);
        // mBluetoothPairingController.setContactSharingState();
        mBluetoothPairingController.onDialogPositiveClick(null);

        verify(mBluetoothDevice).setPhonebookAccessPermission(BluetoothDevice.ACCESS_ALLOWED);
    }

    @Test
    public void onSetContactSharingState_permissionUnknown_audioVideoHandsfree_setPBAPAllowed() {
        when(mBluetoothDevice.getPhonebookAccessPermission()).thenReturn(
                BluetoothDevice.ACCESS_UNKNOWN);
        when(mBluetoothDevice.getBluetoothClass()).thenReturn(mBluetoothClass);
        // mBluetoothPairingController.setContactSharingState();
        mBluetoothPairingController.onDialogPositiveClick(null);

        verify(mBluetoothDevice).setPhonebookAccessPermission(BluetoothDevice.ACCESS_ALLOWED);
    }

    @Test
    public void onSetContactSharingState_permissionRejected_setPBAPRejected() {
        when(mBluetoothDevice.getPhonebookAccessPermission()).thenReturn(
                BluetoothDevice.ACCESS_REJECTED);
        when(mBluetoothDevice.getBluetoothClass()).thenReturn(mBluetoothClass);
        // mBluetoothPairingController.setContactSharingState();
        mBluetoothPairingController.onDialogPositiveClick(null);

        verify(mBluetoothDevice).setPhonebookAccessPermission(BluetoothDevice.ACCESS_REJECTED);
    }

    @Test
    public void isLeAudio_noLeProfile_returnsFalse() {
        mockIsLeAudio(false);

        mBluetoothPairingController = createBluetoothPairingController();

        assertThat(mBluetoothPairingController.isLeAudio()).isFalse();
    }

    @Test
    public void isLeAudio_isLeProfile_returnsTrue() {
        mockIsLeAudio(true);

        mBluetoothPairingController = createBluetoothPairingController();

        assertThat(mBluetoothPairingController.isLeAudio()).isTrue();
    }

    @Test
    public void isContactSharingVisible_profileIsNotReady_returnsTrue() {
        // isProfileReady=false, isLeAudio=false
        mockIsProfileReady(false);
        mockIsLeAudio(false);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);

        assertThat(mBluetoothPairingController.isContactSharingVisible()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_HIDE_PHONEBOOK_ACCESS_TOGGLE_FOR_WEARABLE_DEVICES_WHEN_PAIRING)
    public void isContactSharingVisible_wearableDevice_flagEnabled_returnsFalse() {
        // isProfileReady=false, isLeAudio=false
        mockIsProfileReady(false);
        mockIsLeAudio(false);
        when(mBluetoothDevice.getBluetoothClass().getMajorDeviceClass())
                .thenReturn(BluetoothClass.Device.Major.WEARABLE);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);

        assertThat(mBluetoothPairingController.isContactSharingVisible()).isFalse();
    }

    @Test
    @DisableFlags(Flags.FLAG_HIDE_PHONEBOOK_ACCESS_TOGGLE_FOR_WEARABLE_DEVICES_WHEN_PAIRING)
    public void isContactSharingVisible_wearableDevice_flagDisabled_returnsTrue() {
        // isProfileReady=false, isLeAudio=false
        mockIsProfileReady(false);
        mockIsLeAudio(false);
        when(mBluetoothDevice.getBluetoothClass().getMajorDeviceClass())
                .thenReturn(BluetoothClass.Device.Major.WEARABLE);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);

        assertThat(mBluetoothPairingController.isContactSharingVisible()).isTrue();
    }

    @Test
    public void isContactSharingVisible_profileIsReady_returnsFalse() {
        // isProfileReady=true, isLeAudio=false
        mockIsProfileReady(true);
        mockIsLeAudio(false);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);

        assertThat(mBluetoothPairingController.isContactSharingVisible()).isFalse();
    }

    @Test
    public void isContactSharingVisible_DeviceIsLeAudioAndProfileIsReady_returnsFalse() {
        // isProfileReady=true, isLeAudio=true
        mockIsProfileReady(true);
        mockIsLeAudio(true);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);

        assertThat(mBluetoothPairingController.isContactSharingVisible()).isFalse();
    }

    @Test
    public void isContactSharingVisible_DeviceIsLeAudioAndProfileIsNotReady_returnsTrue() {
        // isProfileReady=false, isLeAudio=true
        mockIsProfileReady(false);
        mockIsLeAudio(true);

        mBluetoothPairingController = createBluetoothPairingController();
        mBluetoothPairingController.mockPbapClientProfile(mPbapLocalBluetoothProfile);

        assertThat(mBluetoothPairingController.isContactSharingVisible()).isTrue();
    }

    private void mockIsProfileReady(boolean mockValue) {
        when(mPbapLocalBluetoothProfile.isProfileReady()).thenReturn(mockValue);
    }

    private void mockIsLeAudio(boolean mockValue) {
        int profileId = BluetoothProfile.HEADSET;
        if (mockValue) {
            profileId = BluetoothProfile.LE_AUDIO;
        }
        when(mLocalBluetoothProfile.getProfileId()).thenReturn(profileId);
    }

    @Test
    @EnableFlags({
        Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG,
        com.android.bluetooth.flags.Flags.FLAG_REPORT_LE_APPEARANCE_TO_APPS
    })
    public void onDialogPositiveClick_flagEnabled_nullBtClass_showsDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass()).thenReturn(null);
        when(mBluetoothDevice.getLeAppearance()).thenReturn(BluetoothDevice.LE_APPEARANCE_UNKNOWN);

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNotNull();
        assertThat(nextIntent.getComponent().getClassName())
                .isEqualTo(BluetoothPairingDeviceInfoDialog.class.getName());
        assertThat(nextIntent.getAction())
                .isEqualTo("android.bluetooth.device.action.DEVICE_TYPE");
        assertThat((BluetoothDevice) nextIntent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE))
                .isEqualTo(mBluetoothDevice);
    }

    @Test
    @EnableFlags({
        Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG,
        com.android.bluetooth.flags.Flags.FLAG_REPORT_LE_APPEARANCE_TO_APPS
    })
    public void onDialogPositiveClick_flagEnabled_uncategorizedBtClass_showsDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass())
                .thenReturn(createBtClass(BluetoothClass.Device.Major.UNCATEGORIZED));
        when(mBluetoothDevice.getLeAppearance()).thenReturn(BluetoothDevice.LE_APPEARANCE_UNKNOWN);

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNotNull();
        assertThat(nextIntent.getComponent().getClassName())
                .isEqualTo(BluetoothPairingDeviceInfoDialog.class.getName());
        assertThat(nextIntent.getAction())
                .isEqualTo("android.bluetooth.device.action.DEVICE_TYPE");
        assertThat((BluetoothDevice) nextIntent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE))
                .isEqualTo(mBluetoothDevice);
    }

    @Test
    @EnableFlags({
        Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG,
        com.android.bluetooth.flags.Flags.FLAG_REPORT_LE_APPEARANCE_TO_APPS
    })
    public void onDialogPositiveClick_flagEnabled_miscBtClass_showsDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass())
                .thenReturn(createBtClass(BluetoothClass.Device.Major.MISC));
        when(mBluetoothDevice.getLeAppearance()).thenReturn(BluetoothDevice.LE_APPEARANCE_UNKNOWN);

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNotNull();
        assertThat(nextIntent.getComponent().getClassName())
                .isEqualTo(BluetoothPairingDeviceInfoDialog.class.getName());
        assertThat(nextIntent.getAction())
                .isEqualTo("android.bluetooth.device.action.DEVICE_TYPE");
        assertThat((BluetoothDevice) nextIntent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE))
                .isEqualTo(mBluetoothDevice);
    }

    @Test
    @EnableFlags({
        Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG,
        com.android.bluetooth.flags.Flags.FLAG_REPORT_LE_APPEARANCE_TO_APPS
    })
    public void onDialogPositiveClick_flagEnabled_knownBtClass_doesNotShowDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass()).thenReturn(mBluetoothClass);
        when(mBluetoothDevice.getLeAppearance()).thenReturn(BluetoothDevice.LE_APPEARANCE_UNKNOWN);

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNull();
        verify(mBluetoothDevice, never()).getLeAppearance();
    }

    @Test
    @EnableFlags({
        Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG,
        com.android.bluetooth.flags.Flags.FLAG_REPORT_LE_APPEARANCE_TO_APPS
    })
    public void onDialogPositiveClick_flagEnabled_knownLeAppearance_doesNotShowDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass()).thenReturn(null);
        when(mBluetoothDevice.getLeAppearance()).thenReturn(1);

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNull();
    }

    @Test
    @DisableFlags(Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG)
    public void onDialogPositiveClick_flagDisabled_doesNotShowDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass()).thenReturn(null);
        when(mBluetoothDevice.getLeAppearance()).thenReturn(BluetoothDevice.LE_APPEARANCE_UNKNOWN);

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNull();
    }

    @Test
    @EnableFlags(Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG)
    @DisableFlags(com.android.bluetooth.flags.Flags.FLAG_REPORT_LE_APPEARANCE_TO_APPS)
    public void onDialogPositiveClick_reportLeAppearanceFlagDisabled_showsDeviceTypeDialog() {
        when(mBluetoothDevice.getBluetoothClass())
                .thenReturn(createBtClass(BluetoothClass.Device.Major.MISC));

        mBluetoothPairingController.onDialogPositiveClick(null);

        Intent nextIntent = Shadows.shadowOf(RuntimeEnvironment.application)
                .getNextStartedActivity();
        assertThat(nextIntent).isNotNull();
        assertThat(nextIntent.getComponent().getClassName())
                .isEqualTo(BluetoothPairingDeviceInfoDialog.class.getName());
        verify(mBluetoothDevice, never()).getLeAppearance();
    }
}
