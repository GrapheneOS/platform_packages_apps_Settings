/*
 * Copyright (C) 2019 The Android Open Source Project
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

package com.android.settings.password;

import static android.content.pm.PackageManager.PERMISSION_DENIED;
import static android.content.pm.PackageManager.PERMISSION_GRANTED;

import static com.android.settings.password.PasswordUtils.getCallingAppLabel;
import static com.android.settings.password.PasswordUtils.getCallingAppPackageName;
import static com.android.settings.password.PasswordUtils.getOtherScreenLockType;
import static com.android.settings.password.PasswordUtils.isCallingAppPermitted;
import static com.android.settings.password.PasswordUtils.shouldSkipLockSelectionDialog;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.app.IActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.os.IBinder;
import android.os.RemoteException;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settings.flags.Flags;
import com.android.settings.testutils.shadow.ShadowActivityManager;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowActivityManager.class})
public class PasswordUtilsTest {

    private static final String PACKAGE_NAME = "com.android.app";
    private static final String PERMISSION = "com.testing.permission";
    private static final int UID = 1234;

    @Mock
    private PackageManager mPackageManager;
    @Mock
    private ApplicationInfo mApplicationInfo;
    @Mock
    private IActivityManager mActivityService;
    @Mock
    private IBinder mActivityToken;

    private Context mContext;

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);
        ShadowActivityManager.setService(mActivityService);
    }

    @Test
    public void getCallingAppLabel_getCallingAppPackageNameReturnsNull_returnsNull()
            throws Exception {
        when(mActivityService.getLaunchedFromPackage(mActivityToken))
                .thenThrow(new RemoteException());

        assertThat(getCallingAppLabel(mContext, mActivityToken)).isNull();
    }

    @Test
    public void getCallingAppLabel_getCallingAppPackageNameReturnsSettingsApp_returnsNull()
            throws Exception {
        when(mActivityService.getLaunchedFromPackage(mActivityToken))
                .thenReturn("com.android.settings");

        assertThat(getCallingAppLabel(mContext, mActivityToken)).isNull();
    }

    @Test
    public void getCallingAppLabel_packageManagerThrowsNameNotFound_returnsNull() throws Exception {
        when(mActivityService.getLaunchedFromPackage(mActivityToken))
                .thenReturn(PACKAGE_NAME);
        when(mPackageManager.getApplicationInfo(eq(PACKAGE_NAME), anyInt()))
                .thenThrow(new NameNotFoundException());

        assertThat(getCallingAppLabel(mContext, mActivityToken)).isNull();
    }

    @Test
    public void getCallingAppLabel_returnsLabel() throws Exception {
        when(mActivityService.getLaunchedFromPackage(mActivityToken))
                .thenReturn(PACKAGE_NAME);
        when(mPackageManager.getApplicationInfo(eq(PACKAGE_NAME), anyInt()))
                .thenReturn(mApplicationInfo);
        when(mApplicationInfo.loadLabel(mPackageManager)).thenReturn("label");

        assertThat(getCallingAppLabel(mContext, mActivityToken)).isEqualTo("label");
    }

    @Test
    public void getCallingAppPackageName_activityServiceThrowsRemoteException_returnsNull()
            throws Exception {
        when(mActivityService.getLaunchedFromPackage(mActivityToken))
                .thenThrow(new RemoteException());

        assertThat(getCallingAppPackageName(mActivityToken)).isNull();
    }

    @Test
    public void getCallingAppPackageName_returnsPackageName() throws Exception {
        when(mActivityService.getLaunchedFromPackage(mActivityToken))
                .thenReturn(PACKAGE_NAME);

        assertThat(getCallingAppPackageName(mActivityToken)).isEqualTo(PACKAGE_NAME);
    }

    @Test
    public void isCallingAppPermitted_permissionGranted_returnsTrue() throws Exception {
        when(mActivityService.getLaunchedFromUid(mActivityToken)).thenReturn(UID);
        when(mContext.checkPermission(PERMISSION, -1, UID)).thenReturn(PERMISSION_GRANTED);

        assertThat(isCallingAppPermitted(mContext, mActivityToken, PERMISSION)).isTrue();
    }

    @Test
    public void isCallingAppPermitted_permissionDenied_returnsFalse() throws Exception {
        when(mActivityService.getLaunchedFromUid(mActivityToken)).thenReturn(UID);
        when(mContext.checkPermission(PERMISSION, -1, UID)).thenReturn(PERMISSION_DENIED);

        assertThat(isCallingAppPermitted(mContext, mActivityToken, PERMISSION)).isFalse();
    }

    @Test
    public void isCallingAppPermitted_throwsRemoteException_returnsFalse() throws Exception {
        when(mActivityService.getLaunchedFromUid(mActivityToken)).thenThrow(new RemoteException());

        assertThat(isCallingAppPermitted(mContext, mActivityToken, PERMISSION)).isFalse();
    }

    @Test
    @DisableFlags(Flags.FLAG_SKIP_LOCK_SELECTION_DIALOG)
    public void shouldSkipLockSelectionDialog_hasPcFeature_flagDisabled_returnsTrue() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PC)).thenReturn(true);

        assertThat(shouldSkipLockSelectionDialog(mContext)).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_SKIP_LOCK_SELECTION_DIALOG)
    public void shouldSkipLockSelectionDialog_noPcFeature_flagDisabled_returnsFalse() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PC)).thenReturn(false);

        assertThat(shouldSkipLockSelectionDialog(mContext)).isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_SKIP_LOCK_SELECTION_DIALOG)
    public void shouldSkipLockSelectionDialog_hasPcFeature_flagEnabled_returnsTrue() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PC)).thenReturn(true);

        assertThat(shouldSkipLockSelectionDialog(mContext)).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_SKIP_LOCK_SELECTION_DIALOG)
    public void shouldSkipLockSelectionDialog_noPcFeature_flagEnabled_returnsTrue() {
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_PC)).thenReturn(false);

        assertThat(shouldSkipLockSelectionDialog(mContext)).isTrue();
    }

    @Test
    public void getOtherScreenLockType_singleOption_returnsNull() {
        List<ScreenLockType> singleOption = Arrays.asList(ScreenLockType.PIN);

        assertThat(getOtherScreenLockType(singleOption, ScreenLockType.PASSWORD)).isNull();
    }

    @Test
    public void getOtherScreenLockType_threeOptions_returnsNull() {
        List<ScreenLockType> threeOptions = Arrays.asList(
                ScreenLockType.PIN, ScreenLockType.PASSWORD, ScreenLockType.PATTERN);

        assertThat(getOtherScreenLockType(threeOptions, ScreenLockType.PASSWORD)).isNull();
    }

    @Test
    public void getOtherScreenLockType_optionsSizeTwo_returnsOtherStandardType() {
        List<ScreenLockType> options = Arrays.asList(ScreenLockType.PIN, ScreenLockType.PASSWORD);

        assertThat(getOtherScreenLockType(options, ScreenLockType.PASSWORD)).isEqualTo(ScreenLockType.PIN);
    }

    @Test
    public void getOtherScreenLockType_optionsSizeTwo_reverseOrder_returnsOtherStandardType() {
        List<ScreenLockType> options = Arrays.asList(ScreenLockType.PIN, ScreenLockType.PASSWORD);

        assertThat(getOtherScreenLockType(options, ScreenLockType.PIN)).isEqualTo(ScreenLockType.PASSWORD);
    }

    @Test
    public void getOtherScreenLockType_optionsSizeTwo_otherTypeNotStandard_returnsNull() {
        List<ScreenLockType> options = Arrays.asList(ScreenLockType.PIN, ScreenLockType.NONE);

        assertThat(getOtherScreenLockType(options, ScreenLockType.PIN)).isNull();
    }
}
