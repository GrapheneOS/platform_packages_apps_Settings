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

package com.android.settings.biometrics;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyManager;
import android.app.admin.DpcAuthority;
import android.app.admin.EnforcingAdmin;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.annotations.RequiresFlagsDisabled;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.activity.result.ActivityResultLauncher;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

@RunWith(AndroidJUnit4.class)
public class BiometricNavigationUtilsTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String SETTINGS_CLASS_NAME = "SettingsClassName";
    private static final String EXTRA_KEY = "EXTRA_KEY";
    private static final ComponentName COMPONENT_NAME = new ComponentName("package", "class");
    private static final int ADMIN_USER_ID = 2;

    @Mock
    private UserManager mUserManager;
    @Mock
    private ActivityResultLauncher<Intent> mLauncher;
    private Context mContext;
    private BiometricNavigationUtils mBiometricNavigationUtils;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(ApplicationProvider.getApplicationContext());
        when(mContext.getSystemService(UserManager.class)).thenReturn(mUserManager);
        doNothing().when(mContext).startActivity(any());
        mBiometricNavigationUtils = new BiometricNavigationUtils(UserHandle.myUserId());
    }

    @Test
    public void launchBiometricSettings_quietMode_launchesQuiteModeDialog() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(true);

        mBiometricNavigationUtils.launchBiometricSettings(mContext, SETTINGS_CLASS_NAME,
                Bundle.EMPTY, null);

        assertQuietModeDialogLaunchRequested();
    }

    @Test
    public void launchBiometricSettings_quietMode_returnsFalse() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(true);

        assertThat(mBiometricNavigationUtils.launchBiometricSettings(
                mContext, SETTINGS_CLASS_NAME, Bundle.EMPTY, null)).isFalse();
    }

    @Test
    public void launchBiometricSettings_quietMode_withLauncher_notThroughLauncher() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(true);

        mBiometricNavigationUtils.launchBiometricSettings(mContext, SETTINGS_CLASS_NAME,
                Bundle.EMPTY, mLauncher);

        verify(mLauncher, never()).launch(any(Intent.class));
    }

    @Test
    public void launchBiometricSettings_noQuietMode_emptyExtras_launchesFragmentWithoutExtras() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        mBiometricNavigationUtils.launchBiometricSettings(
                mContext, SETTINGS_CLASS_NAME, Bundle.EMPTY, null);

        assertSettingsPageLaunchRequested(false /* shouldContainExtras */);
    }

    @Test
    public void launchBiometricSettings_noQuietMode_emptyExtras_returnsTrue() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        assertThat(mBiometricNavigationUtils.launchBiometricSettings(
                mContext, SETTINGS_CLASS_NAME, Bundle.EMPTY, null)).isTrue();
    }

    @Test
    public void launchBiometricSettings_noQuietMode_withExtras_launchesFragmentWithExtras() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        final Bundle extras = createNotEmptyExtras();
        mBiometricNavigationUtils.launchBiometricSettings(
                mContext, SETTINGS_CLASS_NAME, extras, null);

        assertSettingsPageLaunchRequested(true /* shouldContainExtras */);
    }

    @Test
    public void launchBiometricSettings_noQuietMode_withLauncher_launchesThroughLauncher() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        final Bundle extras = createNotEmptyExtras();
        mBiometricNavigationUtils.launchBiometricSettings(
                mContext, SETTINGS_CLASS_NAME, extras, mLauncher);

        verify(mLauncher).launch(any(Intent.class));
    }

    @Test
    public void launchBiometricSettings_noQuietMode_withExtras_returnsTrue() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        assertThat(mBiometricNavigationUtils.launchBiometricSettings(
                mContext, SETTINGS_CLASS_NAME, createNotEmptyExtras(), null)).isTrue();
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getBiometricSettingsIntent_quietMode_returnsQuiteModeDialogIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(true);

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(mContext,
                SETTINGS_CLASS_NAME, (EnforcedAdmin) null, Bundle.EMPTY);

        assertQuietModeDialogIntent(intent);
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getBiometricSettingsIntent_noQuietMode_emptyExtras_returnsSettingsIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(mContext,
                SETTINGS_CLASS_NAME, (EnforcedAdmin) null, Bundle.EMPTY);

        assertSettingsPageIntent(intent, false /* shouldContainExtras */);
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getBiometricSettingsIntent_noQuietMode_withExtras_returnsSettingsIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(
                mContext, SETTINGS_CLASS_NAME, (EnforcedAdmin) null, createNotEmptyExtras());

        assertSettingsPageIntent(intent, true /* shouldContainExtras */);
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getBiometricSettingsIntent_whenDisabledByAdmin_quietMode_returnsBlockedIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(true);
        final EnforcedAdmin enforcedAdmin = new EnforcedAdmin(
                COMPONENT_NAME, UserHandle.of(ADMIN_USER_ID));

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(
                mContext, SETTINGS_CLASS_NAME, enforcedAdmin, Bundle.EMPTY);

        assertBlockedByAdminDialogIntent(intent);
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getBiometricSettingsIntent_whenDisabledByAdmin_emptyExtras_returnsBlockedIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);
        final EnforcedAdmin enforcedAdmin = new EnforcedAdmin(
                COMPONENT_NAME, UserHandle.of(ADMIN_USER_ID));

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(
                mContext, SETTINGS_CLASS_NAME, enforcedAdmin, Bundle.EMPTY);

        assertBlockedByAdminDialogIntent(intent);
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getBiometricSettingsIntent_whenDisabledByAdmin_withExtras_returnsBlockedIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);
        final EnforcedAdmin enforcedAdmin = new EnforcedAdmin(
                COMPONENT_NAME, UserHandle.of(ADMIN_USER_ID));

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(
                mContext, SETTINGS_CLASS_NAME, enforcedAdmin, Bundle.EMPTY);

        assertBlockedByAdminDialogIntent(intent);
    }

    @Test
    @EnableFlags({android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    public void getBiometricSettingsIntent_whenDisabledByEnforcingAdmin_quietMode_returnsBlockedIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(true);
        final EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                COMPONENT_NAME.getPackageName(), DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(ADMIN_USER_ID), COMPONENT_NAME);

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(mContext,
                SETTINGS_CLASS_NAME, enforcingAdmin, Bundle.EMPTY);

        assertBlockedByEnforcingAdminDialogIntent(intent, enforcingAdmin);
    }

    @Test
    @EnableFlags({android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    public void getBiometricSettingsIntent_whenDisabledByEnforcingAdmin_emptyExtras_returnsBlockedIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);
        final EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                COMPONENT_NAME.getPackageName(), DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(ADMIN_USER_ID), COMPONENT_NAME);

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(mContext,
                SETTINGS_CLASS_NAME, enforcingAdmin, Bundle.EMPTY);

        assertBlockedByEnforcingAdminDialogIntent(intent, enforcingAdmin);
    }

    @Test
    @EnableFlags({android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    public void getBiometricSettingsIntent_whenDisabledByEnforcingAdmin_withExtras_returnsBlockedIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);
        final EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                COMPONENT_NAME.getPackageName(), DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(ADMIN_USER_ID), COMPONENT_NAME);

        final Intent intent = mBiometricNavigationUtils.getBiometricSettingsIntent(mContext,
                SETTINGS_CLASS_NAME, enforcingAdmin, createNotEmptyExtras());

        assertBlockedByEnforcingAdminDialogIntent(intent, enforcingAdmin);
    }

    private Bundle createNotEmptyExtras() {
        final Bundle bundle = new Bundle();
        bundle.putInt(EXTRA_KEY, 0);
        return bundle;
    }

    private void assertQuietModeDialogLaunchRequested() {
        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(mContext).startActivity(intentCaptor.capture());

        Intent intent = intentCaptor.getValue();
        assertQuietModeDialogIntent(intent);
    }

    private void assertQuietModeDialogIntent(Intent intent) {
        assertThat(intent.getComponent().getPackageName())
                .isEqualTo("android");
        assertThat(intent.getComponent().getClassName())
                .isEqualTo("com.android.internal.app.UnlaunchableAppActivity");
    }

    private void assertBlockedByAdminDialogIntent(Intent intent) {
        assertThat(intent.getAction()).isEqualTo(Settings.ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        assertThat(
                intent.getParcelableExtra(
                        DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName.class))
                .isEqualTo(COMPONENT_NAME);
    }

    private void assertBlockedByEnforcingAdminDialogIntent(Intent intent,
            EnforcingAdmin enforcingAdmin) {
        assertThat(intent.getAction()).isEqualTo(Settings.ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        assertThat(
                intent.getParcelableExtra(
                        DevicePolicyManager.EXTRA_ENFORCING_ADMIN, EnforcingAdmin.class))
                .isEqualTo(enforcingAdmin);
        assertThat(intent.getStringExtra(DevicePolicyManager.EXTRA_RESTRICTION))
                .isEqualTo(UserManager.DISALLOW_BIOMETRIC);
    }

    private void assertSettingsPageLaunchRequested(boolean shouldContainExtras) {
        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(mContext).startActivity(intentCaptor.capture());

        Intent intent = intentCaptor.getValue();
        assertSettingsPageIntent(intent, shouldContainExtras);
    }

    private void assertSettingsPageIntent(Intent intent, boolean shouldContainExtras) {
        assertThat(intent.getComponent().getPackageName())
                .isEqualTo("com.android.settings");
        assertThat(intent.getComponent().getClassName())
                .isEqualTo(SETTINGS_CLASS_NAME);
        assertThat(intent.getExtras().containsKey(EXTRA_KEY)).isEqualTo(shouldContainExtras);
    }

}
