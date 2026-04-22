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

package com.android.settings;

import static android.app.admin.flags.Flags.FLAG_POLICY_STREAMLINING;
import static android.content.Intent.EXTRA_USER;
import static android.content.Intent.EXTRA_USER_ID;
import static android.hardware.biometrics.SensorProperties.STRENGTH_CONVENIENCE;
import static android.hardware.biometrics.SensorProperties.STRENGTH_STRONG;
import static android.hardware.biometrics.SensorProperties.STRENGTH_WEAK;
import static android.hardware.devicestate.DeviceState.PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_INNER_PRIMARY;
import static android.hardware.devicestate.DeviceState.PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_OUTER_PRIMARY;

import static com.android.internal.hidden_from_bootclasspath.android.hardware.devicestate.feature.flags.Flags.FLAG_DEVICE_STATE_PROPERTY_MIGRATION;
import static com.android.settings.flags.Flags.FLAG_HIDE_DREAM_SETTING_IN_DEMO_MODE;
import static com.android.settings.flags.Flags.FLAG_HIDE_MODES_SETTING_IN_DEMO_MODE;
import static com.android.settings.flags.Flags.FLAG_HIDE_SUPERVISION_SETTING_IN_DEMO_MODE;
import static com.android.settings.Utils.SETTINGS_PACKAGE_NAME;
import static com.android.settings.password.ConfirmDeviceCredentialActivity.BIOMETRIC_PROMPT_AUTHENTICATORS;
import static com.android.settings.password.ConfirmDeviceCredentialActivity.BIOMETRIC_PROMPT_HIDE_BACKGROUND;
import static com.android.settings.password.ConfirmDeviceCredentialActivity.BIOMETRIC_PROMPT_NEGATIVE_BUTTON_TEXT;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

import android.app.ActionBar;
import android.app.IActivityManager;
import android.app.KeyguardManager;
import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.UserInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.VectorDrawable;
import android.hardware.biometrics.BiometricManager;
import android.hardware.devicestate.DeviceState;
import android.hardware.devicestate.DeviceStateManager;
import android.hardware.face.FaceManager;
import android.hardware.face.FaceSensorProperties;
import android.hardware.face.FaceSensorPropertiesInternal;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.os.UserHandle;
import android.os.UserManager;
import android.os.storage.DiskInfo;
import android.os.storage.StorageManager;
import android.os.storage.VolumeInfo;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;
import android.util.IconDrawableFactory;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.drawable.IconCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.password.ChooseLockSettingsHelper;
import com.android.settings.password.ConfirmDeviceCredentialActivity;
import com.android.settings.testutils.shadow.ShadowActivityManager;
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settings.testutils.shadow.ShadowLockPatternUtils;
import com.android.settingslib.datastore.SettingsGlobalStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBinder;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(
        shadows = {
            ShadowLockPatternUtils.class,
            ShadowDevicePolicyManager.class,
            ShadowActivityManager.class
        })
public class UtilsTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PACKAGE_NAME = "com.android.app";
    private static final int USER_ID = 1;
    private static final int CURRENT_USER_ID = 0;
    private static final int OTHER_USER_ID = 10;
    private static final int OTHER_UID = 10 * 100000;

    @Mock
    private WifiManager wifiManager;
    @Mock
    private Network network;
    @Mock
    private ConnectivityManager connectivityManager;
    @Mock
    private DevicePolicyManager mDevicePolicyManager;
    @Mock
    private UserManager mMockUserManager;
    @Mock
    private PackageManager mPackageManager;
    @Mock
    private IconDrawableFactory mIconDrawableFactory;
    @Mock
    private ApplicationInfo mApplicationInfo;
    @Mock
    private BiometricManager mBiometricManager;
    @Mock
    private Fragment mFragment;
    @Mock
    private DeviceStateManager mMockDeviceStateManager;
    @Mock
    private IBinder mMockActivityToken;
    @Mock
    private IActivityManager mMockActivityManager;

    private UserHandle mCurrentUserHandle;
    private UserHandle mOtherUserHandle;

    private Context mContext;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        Context baseContext = RuntimeEnvironment.application;
        mContext = spy(new ContextWrapper(baseContext) {
            @Override
            public Context createContextAsUser(UserHandle user, int flags) {
                return new ContextWrapper(getBaseContext()) {
                    @Override
                    public int getUserId() {
                        return user.getIdentifier();
                    }
                };
            }
        });
        doReturn(mMockDeviceStateManager).when(mContext).getSystemService(DeviceStateManager.class);
        when(mContext.getSystemService(WifiManager.class)).thenReturn(wifiManager);
        when(mContext.getSystemService(Context.CONNECTIVITY_SERVICE))
                .thenReturn(connectivityManager);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);
        when(mContext.getSystemService(BiometricManager.class)).thenReturn(mBiometricManager);
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
    }

    private void setUpForGetSecureTargetUserTests(boolean enabledProfilesOnly)
            throws RemoteException {
        mCurrentUserHandle = UserHandle.of(CURRENT_USER_ID);
        mOtherUserHandle = UserHandle.of(OTHER_USER_ID);

        if (enabledProfilesOnly) {
            when(mMockUserManager.getUserProfiles()).thenReturn(
                    Arrays.asList(mCurrentUserHandle, mOtherUserHandle));
        } else {
            when(mMockUserManager.getProfileIdsWithDisabled(CURRENT_USER_ID)).thenReturn(
                    new int[]{CURRENT_USER_ID, OTHER_USER_ID});
        }

        UserInfo currentUserInfo = new UserInfo();
        currentUserInfo.id = CURRENT_USER_ID;
        when(mMockUserManager.getUserInfo(CURRENT_USER_ID)).thenReturn(currentUserInfo);

        UserInfo otherUserInfo = new UserInfo();
        otherUserInfo.id = OTHER_USER_ID;
        otherUserInfo.userType = UserManager.USER_TYPE_FULL_SECONDARY;
        when(mMockUserManager.getUserInfo(OTHER_USER_ID)).thenReturn(otherUserInfo);

        ShadowActivityManager.setService(mMockActivityManager);
        when(mMockActivityManager.getLaunchedFromPackage(mMockActivityToken)).thenReturn(
                Utils.SETTINGS_PACKAGE_NAME);
        when(mMockActivityManager.getLaunchedFromUid(mMockActivityToken)).thenReturn(
                UserHandle.getUid(CURRENT_USER_ID, 12345));
    }

    @After
    public void tearDown() {
        ShadowLockPatternUtils.reset();
        ShadowDevicePolicyManager.reset();
        ShadowActivityManager.reset();
    }

    @Test
    public void getWifiIpAddresses_succeeds() throws Exception {
        when(wifiManager.getCurrentNetwork()).thenReturn(network);
        LinkAddress address = new LinkAddress(InetAddress.getByName("127.0.0.1"), 0);
        LinkProperties lp = new LinkProperties();
        lp.addLinkAddress(address);
        when(connectivityManager.getLinkProperties(network)).thenReturn(lp);

        assertThat(Utils.getWifiIpAddresses(mContext)).isEqualTo("127.0.0.1");
    }

    @Test
    public void getWifiIpAddresses_nullLinkProperties() {
        when(wifiManager.getCurrentNetwork()).thenReturn(network);
        // Explicitly set the return value to null for readability sake.
        when(connectivityManager.getLinkProperties(network)).thenReturn(null);

        assertThat(Utils.getWifiIpAddresses(mContext)).isNull();
    }

    @Test
    public void getWifiIpAddresses_nullNetwork() {
        // Explicitly set the return value to null for readability sake.
        when(wifiManager.getCurrentNetwork()).thenReturn(null);

        assertThat(Utils.getWifiIpAddresses(mContext)).isNull();
    }

    @Test
    public void initializeVolumeDoesntBreakOnNullVolume() {
        VolumeInfo info = new VolumeInfo("id", 0, new DiskInfo("id", 0), "");
        StorageManager storageManager = mock(StorageManager.class, RETURNS_DEEP_STUBS);
        when(storageManager.findVolumeById(anyString())).thenReturn(info);

        Utils.maybeInitializeVolume(storageManager, new Bundle());
    }

    @Test
    public void isProfileOrDeviceOwner_deviceOwnerApp_returnTrue() {
        when(mDevicePolicyManager.isDeviceOwnerAppOnAnyUser(PACKAGE_NAME)).thenReturn(true);

        assertThat(
            Utils.isProfileOrDeviceOwner(mMockUserManager, mDevicePolicyManager, PACKAGE_NAME))
                .isTrue();
    }

    @Test
    public void isProfileOrDeviceOwner_profileOwnerApp_returnTrue() {
        final List<UserInfo> userInfos = new ArrayList<>();
        userInfos.add(new UserInfo());

        when(mMockUserManager.getUsers()).thenReturn(userInfos);
        when(mDevicePolicyManager.getProfileOwnerAsUser(userInfos.get(0).id))
            .thenReturn(new ComponentName(PACKAGE_NAME, ""));

        assertThat(
            Utils.isProfileOrDeviceOwner(mMockUserManager, mDevicePolicyManager, PACKAGE_NAME))
                .isTrue();
    }

    @Test
    public void setEditTextCursorPosition_shouldGetExpectedEditTextLenght() {
        final EditText editText = new EditText(mContext);
        final CharSequence text = "test";
        editText.setText(text, TextView.BufferType.EDITABLE);
        final int length = editText.getText().length();
        Utils.setEditTextCursorPosition(editText);

        assertThat(editText.getSelectionEnd()).isEqualTo(length);
    }

    @Test
    public void createIconWithDrawable_BitmapDrawable() {
        final Bitmap bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        final BitmapDrawable drawable = new BitmapDrawable(mContext.getResources(), bitmap);

        final IconCompat icon = Utils.createIconWithDrawable(drawable);

        assertThat(icon.getBitmap()).isNotNull();
    }

    @Test
    public void createIconWithDrawable_ColorDrawable() {
        final ColorDrawable drawable = new ColorDrawable(Color.BLACK);

        final IconCompat icon = Utils.createIconWithDrawable(drawable);

        assertThat(icon.getBitmap()).isNotNull();
    }

    @Test
    public void createIconWithDrawable_VectorDrawable() {
        final VectorDrawable drawable = VectorDrawable.create(mContext.getResources(),
                R.drawable.ic_settings_accent);

        final IconCompat icon = Utils.createIconWithDrawable(drawable);

        assertThat(icon.getBitmap()).isNotNull();
    }

    @Test
    public void getBadgedIcon_usePackageNameAndUserId()
        throws PackageManager.NameNotFoundException {
        doReturn(mApplicationInfo).when(mPackageManager).getApplicationInfoAsUser(
                PACKAGE_NAME, PackageManager.GET_META_DATA, USER_ID);

        Utils.getBadgedIcon(mIconDrawableFactory, mPackageManager, PACKAGE_NAME, USER_ID);

        // Verify that it uses the correct user id
        verify(mPackageManager).getApplicationInfoAsUser(eq(PACKAGE_NAME), anyInt(), eq(USER_ID));
        verify(mIconDrawableFactory).getBadgedIcon(mApplicationInfo, USER_ID);
    }

    @Test
    public void isPackageEnabled_appEnabled_returnTrue()
            throws PackageManager.NameNotFoundException{
        mApplicationInfo.enabled = true;
        when(mPackageManager.getApplicationInfo(PACKAGE_NAME, 0)).thenReturn(mApplicationInfo);

        assertThat(Utils.isPackageEnabled(mContext, PACKAGE_NAME)).isTrue();
    }

    @Test
    public void isPackageEnabled_appDisabled_returnTrue()
            throws PackageManager.NameNotFoundException{
        mApplicationInfo.enabled = false;
        when(mPackageManager.getApplicationInfo(PACKAGE_NAME, 0)).thenReturn(mApplicationInfo);

        assertThat(Utils.isPackageEnabled(mContext, PACKAGE_NAME)).isFalse();
    }

    @Test
    public void isPackageEnabled_noApp_returnFalse() {
        assertThat(Utils.isPackageEnabled(mContext, PACKAGE_NAME)).isFalse();
    }

    @Test
    public void setActionBarShadowAnimation_nullParameters_shouldNotCrash() {
        // no crash here
        Utils.setActionBarShadowAnimation(null, null, null);
    }

    @Test
    public void setActionBarShadowAnimation_shouldSetElevationToZero() {
        final FragmentActivity activity = Robolectric.setupActivity(FragmentActivity.class);
        final ActionBar actionBar = activity.getActionBar();

        Utils.setActionBarShadowAnimation(activity, activity.getLifecycle(),
                new ScrollView(mContext));

        assertThat(actionBar.getElevation()).isEqualTo(0.f);
    }

    @Test
    public void isSettingsIntelligence_IsSI_returnTrue() {
        final String siPackageName = mContext.getString(
                R.string.config_settingsintelligence_package_name);
        ShadowBinder.setCallingUid(USER_ID);
        when(mPackageManager.getPackagesForUid(USER_ID)).thenReturn(new String[]{siPackageName});

        assertThat(Utils.isSettingsIntelligence(mContext)).isTrue();
    }

    @Test
    public void isSettingsIntelligence_IsNotSI_returnFalse() {
        ShadowBinder.setCallingUid(USER_ID);
        when(mPackageManager.getPackagesForUid(USER_ID)).thenReturn(new String[]{PACKAGE_NAME});

        assertThat(Utils.isSettingsIntelligence(mContext)).isFalse();
    }

    @Test
    public void canCurrentUserDream_isMainUser_returnTrue() {
        Context mockContext = mock(Context.class);
        UserManager mockUserManager = mock(UserManager.class);

        when(mockContext.getSystemService(UserManager.class)).thenReturn(mockUserManager);

        // mock MainUser
        UserHandle mainUser = new UserHandle(10);
        when(mockUserManager.getMainUser()).thenReturn(mainUser);
        when(mockUserManager.isUserForeground()).thenReturn(true);

        when(mockContext.createContextAsUser(mainUser, 0)).thenReturn(mockContext);

        assertThat(Utils.canCurrentUserDream(mockContext)).isTrue();
    }

    @Test
    public void canCurrentUserDream_nullMainUser_returnFalse() {
        Context mockContext = mock(Context.class);
        UserManager mockUserManager = mock(UserManager.class);

        when(mockContext.getSystemService(UserManager.class)).thenReturn(mockUserManager);
        when(mockUserManager.getMainUser()).thenReturn(null);

        assertThat(Utils.canCurrentUserDream(mockContext)).isFalse();
    }

    @Test
    public void canCurrentUserDream_notMainUser_returnFalse() {
        Context mockContext = mock(Context.class);
        UserManager mockUserManager = mock(UserManager.class);

        when(mockContext.getSystemService(UserManager.class)).thenReturn(mockUserManager);
        when(mockUserManager.isUserForeground()).thenReturn(false);

        assertThat(Utils.canCurrentUserDream(mockContext)).isFalse();
    }

    @Test
    public void
            shouldDisableKeyboardSettingsInDemoMode_inDemoMode_configDisableInDemo_returnTrue() {
        verifyshouldDisableKeyboardSettingsInDemoMode(
                /* isDemoMode= */ 1, /* configDisableInDemo= */ true, /* expectedResult= */ true);
    }

    @Test
    public void shouldDisableKeyboardSettingsInDemoMode_notConfigDisableInDemo_returnFalse() {
        verifyshouldDisableKeyboardSettingsInDemoMode(
                /* isDemoMode= */ 1, /* configDisableInDemo= */ false, /* expectedResult= */ false);
        verifyshouldDisableKeyboardSettingsInDemoMode(
                /* isDemoMode= */ 0, /* configDisableInDemo= */ false, /* expectedResult= */ false);
    }

    @Test
    public void shouldDisableKeyboardSettingsInDemoMode_notInDemoMode_returnFalse() {
        verifyshouldDisableKeyboardSettingsInDemoMode(
                /* isDemoMode= */ 0, /* configDisableInDemo= */ true, /* expectedResult= */ false);
        verifyshouldDisableKeyboardSettingsInDemoMode(
                /* isDemoMode= */ 0, /* configDisableInDemo= */ false, /* expectedResult= */ false);
    }

    @Test
    public void shouldDisableKeyboardSettingsInDemoMode_unexpectedException_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_disable_keyboard_settings_in_demo_mode))
                .thenReturn(true);
        when(mContext.getContentResolver()).thenThrow(
                new NullPointerException("Test: null pointer"));
        assertThat(Utils.shouldDisableKeyboardSettingsInDemoMode(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_HIDE_DREAM_SETTING_IN_DEMO_MODE)
    public void areDreamsAvailableToCurrentUser_hideSettingInDemoMode_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_dream_setting_in_demo_mode))
                .thenReturn(true);

        // Mock demo mode:
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.DEVICE_DEMO_MODE, 1);

        assertThat(Utils.areDreamsAvailableToCurrentUser(mContext)).isFalse();

        // Clean up to default value:
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.DEVICE_DEMO_MODE, 0);
    }

    @Test
    @DisableFlags(FLAG_HIDE_DREAM_SETTING_IN_DEMO_MODE)
    public void shouldHideDreamsInDemoMode_disableFlag_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_dream_setting_in_demo_mode))
                .thenReturn(true);

        // Mock demo mode:
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.DEVICE_DEMO_MODE, 1);

        assertThat(Utils.shouldHideDreamsInDemoMode(mContext)).isFalse();

        // Clean up to default value:
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.DEVICE_DEMO_MODE, 0);
    }

    @Test
    @EnableFlags(FLAG_HIDE_DREAM_SETTING_IN_DEMO_MODE)
    public void shouldHideDreamsInDemoMode_notDemoMode_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_dream_setting_in_demo_mode))
                .thenReturn(true);
        assertThat(UserManager.isDeviceInDemoMode(mContext)).isFalse();

        assertThat(Utils.shouldHideDreamsInDemoMode(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_HIDE_DREAM_SETTING_IN_DEMO_MODE)
    public void areDreamsAvailableToCurrentUser_notHideSettingInDemoMode_returnTrue() {
        assertThat(mContext.getResources()
                .getBoolean(R.bool.config_hide_dream_setting_in_demo_mode)).isFalse();

        // Mock demo mode:
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.DEVICE_DEMO_MODE, 1);

        assertThat(Utils.areDreamsAvailableToCurrentUser(mContext)).isTrue();

        // Clean up to default value:
        Settings.Global.putInt(mContext.getContentResolver(),
                Settings.Global.DEVICE_DEMO_MODE, 0);
    }

    @Test
    @EnableFlags(FLAG_HIDE_DREAM_SETTING_IN_DEMO_MODE)
    public void shouldHideDreamsInDemoMode_unExpectedException_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_dream_setting_in_demo_mode))
                .thenReturn(true);
        when(mContext.getContentResolver()).thenThrow(
            new NullPointerException("Test: null pointer"));
        assertThat(Utils.shouldHideDreamsInDemoMode(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_HIDE_MODES_SETTING_IN_DEMO_MODE)
    public void shouldHideModesInDemoMode_inDemoMode_configHideInDemo_returnTrue() {
        verifyshouldHideModesInDemoMode(
                1 /*isDemoMode*/, true /*configHideInDemo*/, true /*expectedResult*/);
    }

    @Test
    @EnableFlags(FLAG_HIDE_MODES_SETTING_IN_DEMO_MODE)
    public void shouldHideModesInDemoMode_notConfigHideInDemo_returnFalse() {
        verifyshouldHideModesInDemoMode(
                1 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
        verifyshouldHideModesInDemoMode(
                0 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
    }

    @Test
    @EnableFlags(FLAG_HIDE_MODES_SETTING_IN_DEMO_MODE)
    public void shouldHideModesInDemoMode_notInDemoMode_returnFalse() {
        verifyshouldHideModesInDemoMode(
                0 /*isDemoMode*/, true /*configHideInDemo*/, false /*expectedResult*/);
        verifyshouldHideModesInDemoMode(
                0 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
    }

    @Test
    @DisableFlags(FLAG_HIDE_MODES_SETTING_IN_DEMO_MODE)
    public void shouldHideModesInDemoMode_disableFlag_returnFalse() {
        verifyshouldHideModesInDemoMode(
                1 /*isDemoMode*/, true /*configHideInDemo*/, false /*expectedResult*/);
        verifyshouldHideModesInDemoMode(
                1 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
    }

    @Test
    @EnableFlags(FLAG_HIDE_MODES_SETTING_IN_DEMO_MODE)
    public void shouldHideModesInDemoMode_unexpectedException_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_modes_setting_in_demo_mode))
                .thenReturn(true);
        when(mContext.getContentResolver()).thenThrow(
            new NullPointerException("Test: null pointer"));
        assertThat(Utils.shouldHideDreamsInDemoMode(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_HIDE_SUPERVISION_SETTING_IN_DEMO_MODE)
    public void shouldHideSupervisionInDemoMode_inDemoMode_configHideInDemo_returnTrue() {
        verifyshouldHideSupervisionInDemoMode(
                1 /*isDemoMode*/, true /*configHideInDemo*/, true /*expectedResult*/);
    }

    @Test
    @EnableFlags(FLAG_HIDE_SUPERVISION_SETTING_IN_DEMO_MODE)
    public void shouldHideSupervisionInDemoMode_notConfigHideInDemo_returnFalse() {
        verifyshouldHideSupervisionInDemoMode(
                1 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
        verifyshouldHideSupervisionInDemoMode(
                0 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
    }

    @Test
    @EnableFlags(FLAG_HIDE_SUPERVISION_SETTING_IN_DEMO_MODE)
    public void shouldHideSupervisionInDemoMode_notInDemoMode_returnFalse() {
        verifyshouldHideSupervisionInDemoMode(
                0 /*isDemoMode*/, true /*configHideInDemo*/, false /*expectedResult*/);
        verifyshouldHideSupervisionInDemoMode(
                0 /*isDemoMode*/, false /*configHideInDemo*/, false /*expectedResult*/);
    }

    @Test
    @DisableFlags(FLAG_HIDE_SUPERVISION_SETTING_IN_DEMO_MODE)
    public void shouldHideSupervisionInDemoMode_disableFlag_returnFalse() {
        verifyshouldHideSupervisionInDemoMode(
                1 /*isDemoMode*/, true /*configHideInDemo*/, false /*expectedResult*/);
    }

    @Test
    @EnableFlags(FLAG_HIDE_SUPERVISION_SETTING_IN_DEMO_MODE)
    public void shouldHideSupervisionInDemoMode_unexpectedException_returnFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_supervision_setting_in_demo_mode))
                .thenReturn(true);
        when(mContext.getContentResolver()).thenThrow(
            new NullPointerException("Test: null pointer"));
        assertThat(Utils.shouldHideDreamsInDemoMode(mContext)).isFalse();
    }

    @Test
    public void checkUserOwnsFrpCredential_userOwnsFrpCredential_returnUserId() {
        ShadowLockPatternUtils.setUserOwnsFrpCredential(true);

        assertThat(Utils.checkUserOwnsFrpCredential(mContext, 123)).isEqualTo(123);
    }

    @Test
    public void checkUserOwnsFrpCredential_userNotOwnsFrpCredential_returnUserId() {
        ShadowLockPatternUtils.setUserOwnsFrpCredential(false);

        assertThrows(
                SecurityException.class,
                () -> Utils.checkUserOwnsFrpCredential(mContext, 123));
    }

    @Test
    public void getConfirmCredentialStringForUser_Pin_shouldReturnCorrectString() {
        setUpForConfirmCredentialString(false /* isEffectiveUserManagedProfile */);

        when(mContext.getString(R.string.lockpassword_confirm_your_pin_generic))
                .thenReturn("PIN");

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_PIN);

        assertThat(confirmCredentialString).isEqualTo("PIN");
    }

    @Test
    public void getConfirmCredentialStringForUser_Pattern_shouldReturnCorrectString() {
        setUpForConfirmCredentialString(false /* isEffectiveUserManagedProfile */);

        when(mContext.getString(R.string.lockpassword_confirm_your_pattern_generic))
                .thenReturn("PATTERN");

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_PATTERN);

        assertThat(confirmCredentialString).isEqualTo("PATTERN");
    }

    @Test
    public void getConfirmCredentialStringForUser_Password_shouldReturnCorrectString() {
        setUpForConfirmCredentialString(false /* isEffectiveUserManagedProfile */);

        when(mContext.getString(R.string.lockpassword_confirm_your_password_generic))
                .thenReturn("PASSWORD");

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_PASSWORD);

        assertThat(confirmCredentialString).isEqualTo("PASSWORD");
    }

    @Test
    public void getConfirmCredentialStringForUser_workPin_shouldReturnNull() {
        setUpForConfirmCredentialString(true /* isEffectiveUserManagedProfile */);

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_PIN);

        assertNull(confirmCredentialString);
    }

    @Test
    public void getConfirmCredentialStringForUser_workPattern_shouldReturnNull() {
        setUpForConfirmCredentialString(true /* isEffectiveUserManagedProfile */);

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_PATTERN);

        assertNull(confirmCredentialString);
    }

    @Test
    public void getConfirmCredentialStringForUser_workPassword_shouldReturnNull() {
        setUpForConfirmCredentialString(true /* isEffectiveUserManagedProfile */);

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_PASSWORD);

        assertNull(confirmCredentialString);
    }

    @Test
    public void getConfirmCredentialStringForUser_credentialTypeNone_shouldReturnNull() {
        setUpForConfirmCredentialString(false /* isEffectiveUserManagedProfile */);

        String confirmCredentialString = Utils.getConfirmCredentialStringForUser(mContext,
                USER_ID, LockPatternUtils.CREDENTIAL_TYPE_NONE);

        assertNull(confirmCredentialString);
    }

    @Test
    public void isFaceNotConvenienceBiometric_faceStrengthStrong_shouldReturnTrue() {
        FaceManager mockFaceManager = mock(FaceManager.class);
        when(mContext.getSystemService(Context.FACE_SERVICE)).thenReturn(mockFaceManager);
        doReturn(true).when(mPackageManager).hasSystemFeature(anyString());
        List<FaceSensorPropertiesInternal> props = List.of(new FaceSensorPropertiesInternal(
                0 /* id */,
                STRENGTH_STRONG,
                1 /* maxTemplatesAllowed */,
                new ArrayList<>() /* componentInfo */,
                FaceSensorProperties.TYPE_UNKNOWN,
                true /* supportsFaceDetection */,
                true /* supportsSelfIllumination */,
                false /* resetLockoutRequiresChallenge */));
        doReturn(props).when(mockFaceManager).getSensorPropertiesInternal();

        assertThat(Utils.isFaceNotConvenienceBiometric(mContext)).isTrue();
    }

    @Test
    public void isFaceNotConvenienceBiometric_faceStrengthWeak_shouldReturnTrue() {
        FaceManager mockFaceManager = mock(FaceManager.class);
        when(mContext.getSystemService(Context.FACE_SERVICE)).thenReturn(mockFaceManager);
        doReturn(true).when(mPackageManager).hasSystemFeature(anyString());
        List<FaceSensorPropertiesInternal> props = List.of(new FaceSensorPropertiesInternal(
                0 /* id */,
                STRENGTH_WEAK,
                1 /* maxTemplatesAllowed */,
                new ArrayList<>() /* componentInfo */,
                FaceSensorProperties.TYPE_UNKNOWN,
                true /* supportsFaceDetection */,
                true /* supportsSelfIllumination */,
                false /* resetLockoutRequiresChallenge */));
        doReturn(props).when(mockFaceManager).getSensorPropertiesInternal();

        assertThat(Utils.isFaceNotConvenienceBiometric(mContext)).isTrue();
    }

    @Test
    public void isFaceNotConvenienceBiometric_faceStrengthConvenience_shouldReturnFalse() {
        FaceManager mockFaceManager = mock(FaceManager.class);
        when(mContext.getSystemService(Context.FACE_SERVICE)).thenReturn(mockFaceManager);
        doReturn(true).when(mPackageManager).hasSystemFeature(anyString());
        List<FaceSensorPropertiesInternal> props = List.of(new FaceSensorPropertiesInternal(
                0 /* id */,
                STRENGTH_CONVENIENCE,
                1 /* maxTemplatesAllowed */,
                new ArrayList<>() /* componentInfo */,
                FaceSensorProperties.TYPE_UNKNOWN,
                true /* supportsFaceDetection */,
                true /* supportsSelfIllumination */,
                false /* resetLockoutRequiresChallenge */));
        doReturn(props).when(mockFaceManager).getSensorPropertiesInternal();

        assertThat(Utils.isFaceNotConvenienceBiometric(mContext)).isFalse();
    }

    @Test
    public void isFaceNotConvenienceBiometric_faceManagerNull_shouldReturnFalse() {
        when(mContext.getSystemService(Context.FACE_SERVICE)).thenReturn(null);
        assertThat(Utils.isFaceNotConvenienceBiometric(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_v31_deviceStateManagerIsNull_returnsFalse() {
        when(mContext.getSystemService(DeviceStateManager.class)).thenReturn(null);
        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_v31_supportedStatesIsNull_returnsFalse() {
        when(mMockDeviceStateManager.getSupportedDeviceStates()).thenReturn(null);
        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_v31_noSupportedStates_returnsFalse() {
        when(mMockDeviceStateManager.getSupportedDeviceStates()).thenReturn(emptyList());
        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_v31_noFoldablePropertiesInStates_returnsFalse() {
        DeviceState mockDeviceStateWithoutFoldableProperties = mock(DeviceState.class);
        when(mMockDeviceStateManager.getSupportedDeviceStates())
                .thenReturn(singletonList(mockDeviceStateWithoutFoldableProperties));

        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_v31_stateWithOuterProperty_returnsTrue() {
        DeviceState mockDeviceStateWithoutFoldableProperties = mock(DeviceState.class);
        when(mockDeviceStateWithoutFoldableProperties.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_OUTER_PRIMARY)).thenReturn(false);
        when(mockDeviceStateWithoutFoldableProperties.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_INNER_PRIMARY)).thenReturn(false);

        DeviceState mockDeviceStateWithOuterProperty = mock(DeviceState.class);
        when(mockDeviceStateWithOuterProperty.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_OUTER_PRIMARY)).thenReturn(true);
        when(mockDeviceStateWithOuterProperty.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_INNER_PRIMARY)).thenReturn(false);

        when(mMockDeviceStateManager.getSupportedDeviceStates()).thenReturn(
                Arrays.asList(mockDeviceStateWithoutFoldableProperties,
                        mockDeviceStateWithOuterProperty));

        assertThat(Utils.isDeviceFoldable(mContext)).isTrue();
    }

    @Test
    @EnableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_v31_stateWithInnerProperty_returnsTrue() {
        DeviceState mockDeviceStateWithInnerProperty = mock(DeviceState.class);
        when(mockDeviceStateWithInnerProperty.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_OUTER_PRIMARY)).thenReturn(false);
        when(mockDeviceStateWithInnerProperty.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_INNER_PRIMARY)).thenReturn(true);

        DeviceState mockDeviceStateWithoutFoldableProperties = mock(DeviceState.class);
        when(mockDeviceStateWithoutFoldableProperties.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_OUTER_PRIMARY)).thenReturn(false);
        when(mockDeviceStateWithoutFoldableProperties.hasProperty(
                PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_INNER_PRIMARY)).thenReturn(false);

        when(mMockDeviceStateManager.getSupportedDeviceStates()).thenReturn(
                Arrays.asList(mockDeviceStateWithoutFoldableProperties,
                        mockDeviceStateWithInnerProperty));

        assertThat(Utils.isDeviceFoldable(mContext)).isTrue();
    }

    @Test
    @DisableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_legacy_resourceNotFound_returnsFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getIntArray(eq(com.android.internal.R.array.config_foldedDeviceStates)))
                .thenThrow(new Resources.NotFoundException("Test: Resource not found"));

        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    @DisableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_legacy_emptyResourceArray_returnsFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getIntArray(eq(com.android.internal.R.array.config_foldedDeviceStates)))
                .thenReturn(new int[0]);

        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    @DisableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_legacy_nonEmptyResourceArray_returnsTrue() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getIntArray(eq(com.android.internal.R.array.config_foldedDeviceStates)))
                .thenReturn(new int[]{1, 2});

        assertThat(Utils.isDeviceFoldable(mContext)).isTrue();
    }

    @Test
    @DisableFlags(FLAG_DEVICE_STATE_PROPERTY_MIGRATION)
    public void isDeviceFoldable_legacy_unexpectedExceptionAccessingResource_returnsFalse() {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getIntArray(eq(com.android.internal.R.array.config_foldedDeviceStates)))
                .thenThrow(new RuntimeException("Test: Unexpected resource access error"));

        assertThat(Utils.isDeviceFoldable(mContext)).isFalse();
    }

    @Test
    public void testRequestBiometricAuthentication_biometricManagerNull_shouldReturnNotActive() {
        when(mContext.getSystemService(BiometricManager.class)).thenReturn(null);
        assertThat(Utils.requestBiometricAuthenticationForMandatoryBiometrics(mContext,
                false /* biometricsAuthenticationRequested */, USER_ID)).isEqualTo(
                        Utils.BiometricStatus.NOT_ACTIVE);
    }

    @Test
    public void testRequestBiometricAuthentication_biometricManagerReturnsSuccess_shouldReturnOk() {
        when(mBiometricManager.canAuthenticate(USER_ID,
                BiometricManager.Authenticators.IDENTITY_CHECK))
                .thenReturn(BiometricManager.BIOMETRIC_SUCCESS);
        final Utils.BiometricStatus requestBiometricAuthenticationForMandatoryBiometrics =
                Utils.requestBiometricAuthenticationForMandatoryBiometrics(mContext,
                        false /* biometricsAuthenticationRequested */, USER_ID);
        assertThat(requestBiometricAuthenticationForMandatoryBiometrics).isEqualTo(
                Utils.BiometricStatus.OK);
    }

    @Test
    public void testRequestBiometricAuthentication_biometricManagerReturnsError_shouldReturnError() {
        when(mBiometricManager.canAuthenticate(anyInt(),
                eq(BiometricManager.Authenticators.IDENTITY_CHECK)))
                .thenReturn(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE);
        assertThat(Utils.requestBiometricAuthenticationForMandatoryBiometrics(mContext,
                false /* biometricsAuthenticationRequested */, USER_ID)).isEqualTo(
                        Utils.BiometricStatus.ERROR);
    }

    @Test
    public void testRequestBiometricAuthentication_biometricManagerReturnsSuccessForDifferentUser_shouldReturnError() {
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getCredentialOwnerProfile(USER_ID)).thenReturn(USER_ID);
        when(mBiometricManager.canAuthenticate(anyInt(),
                eq(BiometricManager.Authenticators.IDENTITY_CHECK)))
                .thenReturn(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE);
        when(mBiometricManager.canAuthenticate(0 /* userId */,
                BiometricManager.Authenticators.IDENTITY_CHECK))
                .thenReturn(BiometricManager.BIOMETRIC_SUCCESS);
        assertThat(Utils.requestBiometricAuthenticationForMandatoryBiometrics(mContext,
                false /* biometricsAuthenticationRequested */, USER_ID)).isEqualTo(
                        Utils.BiometricStatus.ERROR);
    }

    @Test
    public void testLaunchBiometricPrompt_checkIntentValues() {
        when(mFragment.getContext()).thenReturn(mContext);
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getCredentialOwnerProfile(USER_ID)).thenReturn(USER_ID);

        final int requestCode = 1;
        final ArgumentCaptor<Intent> intentArgumentCaptor = ArgumentCaptor.forClass(Intent.class);
        Utils.launchBiometricPromptForMandatoryBiometrics(mFragment, requestCode, USER_ID,
                false /* hideBackground */);

        verify(mFragment).startActivityForResult(intentArgumentCaptor.capture(), eq(requestCode));

        final Intent intent = intentArgumentCaptor.getValue();

        assertThat(intent.getExtra(BIOMETRIC_PROMPT_AUTHENTICATORS)).isEqualTo(
                BiometricManager.Authenticators.IDENTITY_CHECK);
        assertThat(intent.getExtra(BIOMETRIC_PROMPT_NEGATIVE_BUTTON_TEXT)).isNotNull();
        assertThat(intent.getExtra(KeyguardManager.EXTRA_DESCRIPTION)).isNotNull();
        assertThat(intent.getBooleanExtra(ChooseLockSettingsHelper.EXTRA_KEY_ALLOW_ANY_USER, false))
                .isTrue();
        assertThat(intent.getBooleanExtra(BIOMETRIC_PROMPT_HIDE_BACKGROUND, true))
                .isFalse();
        assertThat(intent.getIntExtra(Intent.EXTRA_USER_ID, 0)).isEqualTo(USER_ID);
        assertThat(intent.getComponent().getPackageName()).isEqualTo(SETTINGS_PACKAGE_NAME);
        assertThat(intent.getComponent().getClassName()).isEqualTo(
                ConfirmDeviceCredentialActivity.InternalActivity.class.getName());
    }

    @Test
    public void testIsPrivateProfile_nullUserInfo() {
        Context mockContext = mock(Context.class);
        UserInfo mockUserInfo = mock(UserInfo.class);
        int mockUserId = 12;
        when(mockContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getUserInfo(mockUserId)).thenReturn(null);

        assertThat(Utils.isPrivateProfile(mockUserId, mockContext)).isFalse();
    }

    @Test
    public void testIsPrivateProfile_validUserInfo() {
        Context mockContext = mock(Context.class);
        UserInfo mockUserInfo = mock(UserInfo.class);
        int mockUserId = 12;
        when(mockContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mockUserInfo.isPrivateProfile()).thenReturn(true);
        when(mMockUserManager.getUserInfo(mockUserId)).thenReturn(mockUserInfo);

        assertThat(Utils.isPrivateProfile(mockUserId, mockContext)).isTrue();
    }

    @Test
    public void enforceSameOwner_sameUser_returnsUserId() {
        final int currentUserId = 0;
        final int profileUserId = 10;
        ShadowBinder.setCallingUid(UserHandle.getUid(currentUserId, 12345));
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getProfileIdsWithDisabled(currentUserId))
                .thenReturn(new int[]{currentUserId, profileUserId});

        assertThat(Utils.enforceSameOwner(mContext, currentUserId)).isEqualTo(currentUserId);
    }

    @Test
    public void enforceSameOwner_profileOfCurrentUser_returnsUserId() {
        final int currentUserId = 0;
        final int profileUserId = 10;
        ShadowBinder.setCallingUid(UserHandle.getUid(currentUserId, 12345));
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getProfileIdsWithDisabled(currentUserId))
                .thenReturn(new int[]{currentUserId, profileUserId});

        assertThat(Utils.enforceSameOwner(mContext, profileUserId)).isEqualTo(profileUserId);
    }

    @Test
    public void enforceSameOwner_supervisingProfile_returnsUserId() {
        final int currentUserId = 0;
        final int profileUserId = 10;
        final int supervisingUserId = 12;
        ShadowBinder.setCallingUid(UserHandle.getUid(currentUserId, 12345));
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getProfileIdsWithDisabled(currentUserId))
                .thenReturn(new int[]{currentUserId, profileUserId});
        UserInfo supervisingUserInfo = new UserInfo(supervisingUserId, "supervising", 0);
        supervisingUserInfo.userType = UserManager.USER_TYPE_PROFILE_SUPERVISING;
        when(mMockUserManager.getUsers()).thenReturn(List.of(supervisingUserInfo));

        assertThat(Utils.enforceSameOwner(mContext, supervisingUserId))
                .isEqualTo(supervisingUserId);
    }

    @Test
    public void enforceSameOwner_unrelatedUser_throwsSecurityException() {
        final int currentUserId = 0;
        final int profileUserId = 10;
        final int unrelatedUserId = 15;
        ShadowBinder.setCallingUid(UserHandle.getUid(currentUserId, 12345));
        when(mContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockUserManager.getProfileIdsWithDisabled(currentUserId))
                .thenReturn(new int[]{currentUserId, profileUserId});
        UserInfo unrelatedUserInfo = new UserInfo(unrelatedUserId, "unrelated", 0);
        // Make sure supervising user is not in the list of users.
        when(mMockUserManager.getUsers()).thenReturn(List.of(unrelatedUserInfo));

        assertThrows(SecurityException.class,
                () -> Utils.enforceSameOwner(mContext, unrelatedUserId));
    }

    @Test
    public void getSecureTargetUser_noExtras_returnsCurrentUser() throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, null, true);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_launchedFromOtherUser_returnsOtherUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        when(mMockActivityManager.getLaunchedFromUid(mMockActivityToken)).thenReturn(OTHER_UID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, null, true);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_intentExtraUser_returnsOtherUser() throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        Bundle intentExtras = new Bundle();
        intentExtras.putParcelable(EXTRA_USER, mOtherUserHandle);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, true);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_intentExtraUserId_returnsOtherUser() throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        Bundle intentExtras = new Bundle();
        intentExtras.putInt(EXTRA_USER_ID, OTHER_USER_ID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, true);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_argsExtraUser_returnsOtherUser() throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        Bundle arguments = new Bundle();
        arguments.putParcelable(EXTRA_USER, mOtherUserHandle);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, arguments, null, true);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_launchedFromOtherPackage_extrasIgnored()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        when(mMockActivityManager.getLaunchedFromPackage(mMockActivityToken)).thenReturn(
                "com.other.package");

        Bundle intentExtras = new Bundle();
        intentExtras.putParcelable(EXTRA_USER, mOtherUserHandle);
        Bundle arguments = new Bundle();
        arguments.putInt(EXTRA_USER_ID, OTHER_USER_ID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, arguments, intentExtras, true);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_remoteException_returnsCurrentUser() throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        when(mMockActivityManager.getLaunchedFromPackage(mMockActivityToken))
                .thenThrow(new RemoteException());

        Bundle intentExtras = new Bundle();
        intentExtras.putParcelable(EXTRA_USER, mOtherUserHandle);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, true);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_noExtras_includeDisabled_returnsCurrentUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, null, false);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_launchedFromOtherUser_includeDisabled_returnsOtherUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        when(mMockActivityManager.getLaunchedFromUid(mMockActivityToken)).thenReturn(OTHER_UID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, null, false);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_intentExtraUser_includeDisabled_returnsOtherUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        Bundle intentExtras = new Bundle();
        intentExtras.putParcelable(EXTRA_USER, mOtherUserHandle);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, false);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_intentExtraUserId_includeDisabled_returnsOtherUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        Bundle intentExtras = new Bundle();
        intentExtras.putInt(EXTRA_USER_ID, OTHER_USER_ID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, false);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_argsExtraUser_includeDisabled_returnsOtherUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        Bundle arguments = new Bundle();
        arguments.putParcelable(EXTRA_USER, mOtherUserHandle);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, arguments, null, false);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_extrasIgnored_includeDisabled_returnsCurrentUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        when(mMockActivityManager.getLaunchedFromPackage(mMockActivityToken)).thenReturn(
                "com.other.package");

        Bundle intentExtras = new Bundle();
        intentExtras.putParcelable(EXTRA_USER, mOtherUserHandle);
        Bundle arguments = new Bundle();
        arguments.putInt(EXTRA_USER_ID, OTHER_USER_ID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, arguments, intentExtras, false);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_remoteException_includeDisabled_returnsCurrentUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        when(mMockActivityManager.getLaunchedFromPackage(mMockActivityToken))
                .thenThrow(new RemoteException());

        Bundle intentExtras = new Bundle();
        intentExtras.putParcelable(EXTRA_USER, mOtherUserHandle);
        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, false);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_otherUserIsDisabledProfile_includeDisabled_returnsOtherUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(false);
        when(mMockUserManager.getUserProfiles()).thenReturn(Arrays.asList(mCurrentUserHandle));

        Bundle intentExtras = new Bundle();
        intentExtras.putInt(EXTRA_USER_ID, OTHER_USER_ID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, false);
        assertThat(targetUser).isEqualTo(mOtherUserHandle);
    }

    @Test
    public void getSecureTargetUser_otherUserIsDisabledProfile_enabledOnly_returnsCurrentUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        when(mMockUserManager.getUserProfiles()).thenReturn(Arrays.asList(mCurrentUserHandle));

        Bundle intentExtras = new Bundle();
        intentExtras.putInt(EXTRA_USER_ID, OTHER_USER_ID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, intentExtras, true);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }

    @Test
    public void getSecureTargetUser_launchedFromUidIsInvalid_returnsCurrentUser()
            throws RemoteException {
        setUpForGetSecureTargetUserTests(true);
        when(mMockActivityManager.getLaunchedFromUid(mMockActivityToken)).thenReturn(
                android.os.Process.INVALID_UID);

        UserHandle targetUser = Utils.getSecureTargetUser(
                mMockActivityToken, mMockUserManager, null, null, true);
        assertThat(targetUser).isEqualTo(mCurrentUserHandle);
    }
    private void setUpForConfirmCredentialString(boolean isEffectiveUserManagedProfile) {
        when(mContext.getSystemService(Context.USER_SERVICE)).thenReturn(mMockUserManager);
        when(mMockUserManager.getCredentialOwnerProfile(USER_ID)).thenReturn(USER_ID);
        when(mMockUserManager.isManagedProfile(USER_ID)).thenReturn(isEffectiveUserManagedProfile);
    }

    private void verifyshouldDisableKeyboardSettingsInDemoMode(
            int isDemoMode, boolean configDisableInDemo, boolean expectedResult) {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_disable_keyboard_settings_in_demo_mode))
                .thenReturn(configDisableInDemo);

        // Mock demo mode:
        SettingsGlobalStore.get(mContext).setInt(Settings.Global.DEVICE_DEMO_MODE, isDemoMode);

        assertThat(Utils.shouldDisableKeyboardSettingsInDemoMode(mContext))
                .isEqualTo(expectedResult);

        // Clean up to the default value.
        SettingsGlobalStore.get(mContext).setInt(Settings.Global.DEVICE_DEMO_MODE, 0);
    }

    private void verifyshouldHideModesInDemoMode(
            int isDemoMode, boolean configHideInDemo, boolean expectedResult) {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_modes_setting_in_demo_mode))
                .thenReturn(configHideInDemo);

        // Mock demo mode:
        SettingsGlobalStore.get(mContext).setInt(Settings.Global.DEVICE_DEMO_MODE, isDemoMode);

        assertThat(Utils.shouldHideModesInDemoMode(mContext)).isEqualTo(expectedResult);

        // Clean up to the default value.
        SettingsGlobalStore.get(mContext).setInt(Settings.Global.DEVICE_DEMO_MODE, 0);
    }

    private void verifyshouldHideSupervisionInDemoMode(
            int isDemoMode, boolean configHideInDemo, boolean expectedResult) {
        Resources mockResources = mock(Resources.class);
        when(mContext.getResources()).thenReturn(mockResources);
        when(mockResources.getBoolean(R.bool.config_hide_supervision_setting_in_demo_mode))
                .thenReturn(configHideInDemo);

        // Mock demo mode:
        SettingsGlobalStore.get(mContext).setInt(Settings.Global.DEVICE_DEMO_MODE, isDemoMode);

        assertThat(Utils.shouldHideSupervisionInDemoMode(mContext)).isEqualTo(expectedResult);

        // Clean up to default value:
        SettingsGlobalStore.get(mContext).setInt(Settings.Global.DEVICE_DEMO_MODE, 0);
    }

    @Test
    public void checkIfLockTaskFeatureDisabled_restricted_returnsAdmin() {
        Context context = mContext;
        ShadowDevicePolicyManager shadowDpm = ShadowDevicePolicyManager.getShadow();
        DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);

        ComponentName adminComponent = new ComponentName(
                "com.android.frameworks.servicestests", "Receiver");
        int userId = 10;

        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                adminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(userId),
                adminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));

        shadowDpm.setPolicyEnforcementInfoForPolicy(
                DevicePolicyIdentifiers.LOCK_TASK_POLICY, info);
        dpm.setLockTaskFeatures(null, 0); // Restricted (no features enabled)

        EnforcingAdmin resolvedAdmin = Utils.checkIfLockTaskFeatureDisabled(context,
                DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO, userId);

        assertThat(resolvedAdmin).isNotNull();
        assertThat(resolvedAdmin.getPackageName()).isEqualTo(adminComponent.getPackageName());
        assertThat(resolvedAdmin.getUserHandle().getIdentifier()).isEqualTo(userId);
    }

    @Test
    public void checkIfLockTaskFeatureDisabled_notRestricted_returnsNull() {
        Context context = mContext;
        ShadowDevicePolicyManager shadowDpm = ShadowDevicePolicyManager.getShadow();
        DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);

        ComponentName adminComponent = new ComponentName(
                "com.android.frameworks.servicestests", "Receiver");
        int userId = 10;

        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                adminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(userId),
                adminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));

        shadowDpm.setPolicyEnforcementInfoForPolicy(
                DevicePolicyIdentifiers.LOCK_TASK_POLICY, info);
        dpm.setLockTaskFeatures(null, DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO);

        EnforcingAdmin resolvedAdmin = Utils.checkIfLockTaskFeatureDisabled(context,
                DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO, userId);

        assertThat(resolvedAdmin).isNull();
    }

    @Test
    public void checkIfLockTaskFeatureDisabled_noAdmins_returnsNull() {
        Context context = mContext;
        ShadowDevicePolicyManager shadowDpm = ShadowDevicePolicyManager.getShadow();
        DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);

        dpm.setLockTaskFeatures(null, 0); // Restricted by default, but no admin

        EnforcingAdmin resolvedAdmin = Utils.checkIfLockTaskFeatureDisabled(context,
                DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO, 10);

        assertThat(resolvedAdmin).isNull();
    }
}
