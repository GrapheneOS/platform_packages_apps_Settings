/*
 * Copyright (C) 2022 The Android Open Source Project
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

import static android.bluetooth.BluetoothDevice.DEVICE_TYPE_LE;
import static android.media.AudioManager.AUDIO_DEVICE_CATEGORY_SPEAKER;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothDevice;
import android.media.AudioManager;
import android.os.Bundle;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.fragment.app.Fragment;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.flags.Flags;
import com.android.settingslib.bluetooth.A2dpProfile;
import com.android.settingslib.bluetooth.LeAudioProfile;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.bluetooth.LocalBluetoothProfileManager;
import com.android.settingslib.core.lifecycle.Lifecycle;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            BluetoothDetailsAudioDeviceTypeControllerTest.ClearShadowFragment.class,
            com.android.settings.testutils.shadow.ShadowRestrictedLockUtilsInternal.class
        })
public class BluetoothDetailsAudioDeviceTypeControllerTest
        extends BluetoothDetailsControllerTestBase {
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @org.robolectric.annotation.Implements(Fragment.class)
    public static class ClearShadowFragment {
        // Dummy empty shadow to override and disable the broken platform ShadowFragment.
    }

    private static final String MAC_ADDRESS = "04:52:C7:0B:D8:3C";
    private static final String KEY_BT_AUDIO_DEVICE_TYPE = "bluetooth_audio_device_type";

    @Mock private AudioManager mAudioManager;
    @Mock private Lifecycle mAudioDeviceTypeLifecycle;
    @Mock private BluetoothDevice mBluetoothDevice;
    @Mock private LocalBluetoothManager mManager;
    @Mock private LocalBluetoothProfileManager mProfileManager;
    @Mock private LeAudioProfile mLeAudioProfile;

    private PreferenceCategory mProfilesContainer;
    private BluetoothDetailsAudioDeviceTypeController mController;
    private Preference mAudioDeviceTypePref;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        super.setUp();

        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getSystemService(AudioManager.class)).thenReturn(mAudioManager);
        when(mCachedDevice.getAddress()).thenReturn(MAC_ADDRESS);
        when(mCachedDevice.getDevice()).thenReturn(mBluetoothDevice);
        when(mBluetoothDevice.getAnonymizedAddress()).thenReturn(MAC_ADDRESS);
        when(mBluetoothDevice.getType()).thenReturn(DEVICE_TYPE_LE);
        when(mManager.getProfileManager()).thenReturn(mProfileManager);
        when(mProfileManager.getLeAudioProfile()).thenReturn(mLeAudioProfile);
        when(mLeAudioProfile.isEnabled(mCachedDevice.getDevice())).thenReturn(true);

        // Use real SupportFragmentManager from ActivityScenario instead of mocking it
        when(mFragment.getChildFragmentManager()).thenReturn(mActivity.getSupportFragmentManager());
        when(mFragment.getLifecycle()).thenReturn(mLifecycle);

        // Fix theme and lifecycle constraints for native AlertDialog and result listener
        mActivity.setTheme(androidx.appcompat.R.style.Theme_AppCompat);
        mLifecycle.handleLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_RESUME);

        mSetFlagsRule.enableFlags(Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG);

        mController =
                new BluetoothDetailsAudioDeviceTypeController(
                        mContext, mFragment, mManager, mCachedDevice, mAudioDeviceTypeLifecycle);

        // Natively instantiate and attach a real PreferenceCategory
        mProfilesContainer = new PreferenceCategory(mContext);
        mProfilesContainer.setKey(mController.getPreferenceKey());
        mScreen.addPreference(mProfilesContainer);

        // Initialize the controller to setup dynamic bindings and add the row natively
        mController.init(mScreen);
        mAudioDeviceTypePref = mController.getAudioDeviceTypePreference();
    }

    @Test
    public void createAudioDeviceTypePreference_btDeviceIsCategorized_checkSelection() {
        int deviceType = AUDIO_DEVICE_CATEGORY_SPEAKER;
        when(mAudioManager.getBluetoothAudioDeviceCategory(MAC_ADDRESS)).thenReturn(deviceType);

        mController.refresh();
        mAudioDeviceTypePref = mController.getAudioDeviceTypePreference();

        assertThat(mAudioDeviceTypePref.getSummary().toString())
                .isEqualTo(
                        mContext.getString(R.string.bluetooth_details_audio_device_type_speaker));
    }

    @Test
    public void clickPreference_showBluetoothPairingDeviceInfoDialogFragment() {
        mAudioDeviceTypePref.getOnPreferenceClickListener().onPreferenceClick(mAudioDeviceTypePref);
        ShadowLooper.idleMainLooper();

        Fragment dialogFragment =
                mFragment
                        .getChildFragmentManager()
                        .findFragmentByTag(BluetoothPairingDeviceInfoDialogFragment.TAG);

        assertThat(dialogFragment).isNotNull();
        assertThat(dialogFragment).isInstanceOf(BluetoothPairingDeviceInfoDialogFragment.class);
    }

    @Test
    public void fragmentResult_invokeOnAudioDeviceCategoryChanged() {
        // Natively fire the Fragment Result callback using the real FragmentManager
        mFragment
                .getChildFragmentManager()
                .setFragmentResult(
                        BluetoothPairingDeviceInfoDialogFragment.REQUEST_KEY_DEVICE_TYPE,
                        new Bundle());
        ShadowLooper.idleMainLooper();

        verify(mCachedDevice).onAudioDeviceCategoryChanged();
    }

    @Test
    public void createAudioDeviceTypePreference_flagDisabled_checkSelection() {
        mSetFlagsRule.disableFlags(Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG);

        // Natively remove the old standard preference so the container can re-create the
        // ListPreference
        mProfilesContainer.removeAll();

        int deviceType = AUDIO_DEVICE_CATEGORY_SPEAKER;
        when(mAudioManager.getBluetoothAudioDeviceCategory(MAC_ADDRESS)).thenReturn(deviceType);

        mController.createAudioDeviceTypePreference(mContext);
        mController.refresh();
        ListPreference pref = (ListPreference) mController.getAudioDeviceTypePreference();

        assertThat(pref.getValue()).isEqualTo(Integer.toString(deviceType));
    }

    @Test
    public void selectDeviceTypeSpeaker_flagDisabled_invokeSetBluetoothAudioDeviceType() {
        mSetFlagsRule.disableFlags(Flags.FLAG_SHOW_USER_SELECTION_DEVICE_TYPE_PAIRING_DIALOG);

        // Natively remove the old standard preference
        mProfilesContainer.removeAll();

        mController.createAudioDeviceTypePreference(mContext);
        ListPreference pref = (ListPreference) mController.getAudioDeviceTypePreference();
        int deviceType = AUDIO_DEVICE_CATEGORY_SPEAKER;
        pref.setValue(Integer.toString(deviceType));

        mController.onPreferenceChange(pref, Integer.toString(deviceType));

        verify(mAudioManager)
                .setBluetoothAudioDeviceCategory(
                        eq(MAC_ADDRESS), eq(AUDIO_DEVICE_CATEGORY_SPEAKER));
    }

    @Test
    public void isAvailable_uiAccessibleProfileHasLeAudio_returnsTrue() {
        when(mCachedDevice.getUiAccessibleProfiles()).thenReturn(List.of(mLeAudioProfile));

        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_uiAccessibleProfileHasA2dp_returnsTrue() {
        A2dpProfile a2dpProfile = org.mockito.Mockito.mock(A2dpProfile.class);
        when(mCachedDevice.getUiAccessibleProfiles()).thenReturn(List.of(a2dpProfile));

        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_noAudioProfilesAndProfilesDisabled_returnsFalse() {
        when(mCachedDevice.getUiAccessibleProfiles()).thenReturn(List.of());
        when(mLeAudioProfile.isEnabled(mCachedDevice.getDevice())).thenReturn(false);

        assertThat(mController.isAvailable()).isFalse();
    }

    @Test
    public void onResume_addServiceListener() {
        mController.onResume();

        verify(mProfileManager).addServiceListener(mController);
    }

    @Test
    public void onPause_removeServiceListener() {
        mController.onPause();

        verify(mProfileManager).removeServiceListener(mController);
    }
}
