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

package com.android.settings.security;

import static android.app.admin.DevicePolicyManager.PASSWORD_QUALITY_MANAGED;
import static android.app.admin.DevicePolicyManager.PASSWORD_QUALITY_UNSPECIFIED;
import static android.app.admin.DpcAuthority.DPC_AUTHORITY;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.os.UserHandle;
import android.os.UserManager;
import android.os.storage.StorageManager;
import android.platform.test.annotations.RequiresFlagsDisabled;
import android.platform.test.annotations.RequiresFlagsEnabled;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.SettingsActivity;
import com.android.settings.password.ChooseLockGeneric;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.ResourcesUtils;
import com.android.settingslib.RestrictedLockUtils;
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.List;

@RunWith(AndroidJUnit4.class)
public class ScreenLockPreferenceDetailsUtilsTest {

    private static final int SOURCE_METRICS_CATEGORY = 10;
    private static final int USER_ID = 11;

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    @Rule
    public final CheckFlagsRule mCheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();
    @Mock
    private LockPatternUtils mLockPatternUtils;
    @Mock
    private UserManager mUserManager;
    @Mock
    private DevicePolicyManager mDevicePolicyManager;
    @Mock
    private Resources mResources;
    @Mock
    private StorageManager mStorageManager;

    private Context mContext;
    private FakeFeatureFactory mFeatureFactory;

    private ScreenLockPreferenceDetailsUtils mScreenLockPreferenceDetailsUtils;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        mContext = spy(ApplicationProvider.getApplicationContext());
        when(mContext.getSystemService(UserManager.class)).thenReturn(mUserManager);
        when(mContext.getResources()).thenReturn(mResources);
        when(mContext.getSystemService(StorageManager.class)).thenReturn(mStorageManager);
        when(mContext.getSystemService(Context.DEVICE_POLICY_SERVICE))
                .thenReturn(mDevicePolicyManager);
        when(mContext.getSystemService(DevicePolicyManager.class)).thenReturn(mDevicePolicyManager);
        when(mContext.getSystemService(Context.USER_SERVICE)).thenReturn(mUserManager);
        doNothing().when(mContext).startActivity(any());
        when(mUserManager.getProfileIdsWithDisabled(anyInt())).thenReturn(new int[]{});

        mFeatureFactory = FakeFeatureFactory.setupForTest();
        when(mFeatureFactory.securityFeatureProvider.getLockPatternUtils(mContext))
                .thenReturn(mLockPatternUtils);

        mScreenLockPreferenceDetailsUtils = new ScreenLockPreferenceDetailsUtils(mContext);
    }

    @Test
    public void isAvailable_whenEnabled_shouldReturnTrue() {
        whenConfigShowUnlockSetOrChangeIsEnabled(true);

        assertThat(mScreenLockPreferenceDetailsUtils.isAvailable()).isTrue();
    }

    @Test
    public void isAvailable_whenDisabled_shouldReturnFalse() {
        whenConfigShowUnlockSetOrChangeIsEnabled(false);

        assertThat(mScreenLockPreferenceDetailsUtils.isAvailable()).isFalse();
    }

    @Test
    public void getSummary_unsecureAndDisabledPattern_flagOn_shouldReturnUnlockModeOff() {
        final String summary = prepareString("unlock_set_unlock_mode_off_new", "unlockModeOff");
        whenConfigHidePatternSecurityOptionIsEnabled(false);

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        when(mLockPatternUtils.isLockScreenDisabled(anyInt())).thenReturn(true);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_unsecureAndDisabledPattern_patternUnsupported_hasCorrectSummary() {
        final String summary = prepareString("unlock_set_unlock_mode_off_new_without_pattern",
                "unlockModeOffWithoutPattern");
        whenConfigHidePatternSecurityOptionIsEnabled(true);

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        when(mLockPatternUtils.isLockScreenDisabled(anyInt())).thenReturn(true);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_unsecurePattern_shouldReturnUnlockModeNone() {
        final String summary =
                prepareString("unlock_set_unlock_mode_none", "unlockModeNone");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        when(mLockPatternUtils.isLockScreenDisabled(anyInt())).thenReturn(false);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualitySomething_shouldUnlockModePattern() {
        final String summary =
                prepareString("unlock_set_unlock_mode_pattern", "unlockModePattern");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_SOMETHING);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualityNumeric_shouldUnlockModePin() {
        final String summary =
                prepareString("unlock_set_unlock_mode_pin", "unlockModePin");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_NUMERIC);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualityNumericComplex_shouldUnlockModePin() {
        final String summary = prepareString("unlock_set_unlock_mode_pin", "unlockModePin");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_NUMERIC_COMPLEX);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualityAlphabetic_shouldUnlockModePassword() {
        final String summary =
                prepareString("unlock_set_unlock_mode_password", "unlockModePassword");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_ALPHABETIC);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualityAlphanumeric_shouldUnlockModePassword() {
        final String summary =
                prepareString("unlock_set_unlock_mode_password", "unlockModePassword");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_ALPHANUMERIC);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualityComplex_shouldUnlockModePassword() {
        final String summary =
                prepareString("unlock_set_unlock_mode_password", "unlockModePassword");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_COMPLEX);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }

    @Test
    public void getSummary_passwordQualityManaged_shouldUnlockModePassword() {
        final String summary =
                prepareString("unlock_set_unlock_mode_password", "unlockModePassword");

        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_MANAGED);

        assertThat(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID)).isEqualTo(summary);
    }


    @Test
    public void getSummary_unsupportedPasswordQuality_shouldReturnNull() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mLockPatternUtils.getKeyguardStoredPasswordQuality(USER_ID))
                .thenReturn(PASSWORD_QUALITY_UNSPECIFIED);

        assertNull(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID));
    }

    @Test
    public void getSummary_noLockPatternUtils_shouldReturnNull() {
        when(mFeatureFactory.securityFeatureProvider.getLockPatternUtils(mContext))
                .thenReturn(null);
        mScreenLockPreferenceDetailsUtils = new ScreenLockPreferenceDetailsUtils(mContext);

        assertNull(mScreenLockPreferenceDetailsUtils.getSummary(USER_ID));
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isPasswordQualityManaged_withoutAdmin_shouldReturnFalse() {
        final RestrictedLockUtils.EnforcedAdmin admin = null;

        assertThat(mScreenLockPreferenceDetailsUtils.isPasswordQualityManaged(USER_ID, admin))
                .isFalse();
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isPasswordQualityManaged_passwordQualityIsManaged_shouldReturnTrue() {
        final RestrictedLockUtils.EnforcedAdmin admin = new RestrictedLockUtils.EnforcedAdmin();

        when(mDevicePolicyManager.getPasswordQuality(admin.component, USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_MANAGED);

        assertThat(mScreenLockPreferenceDetailsUtils.isPasswordQualityManaged(USER_ID, admin))
                .isTrue();
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isPasswordQualityManaged_passwordQualityIsNotManaged_shouldReturnFalse() {
        final RestrictedLockUtils.EnforcedAdmin admin = new RestrictedLockUtils.EnforcedAdmin();

        when(mDevicePolicyManager.getPasswordQuality(admin.component, USER_ID))
                .thenReturn(PASSWORD_QUALITY_UNSPECIFIED);

        assertThat(mScreenLockPreferenceDetailsUtils.isPasswordQualityManaged(USER_ID, admin))
                .isFalse();
    }

    @Test
    @RequiresFlagsEnabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getPasswordQualityManagedEnforcingAdmin_passwordQualityUnset_shouldReturnNull() {
        when(mDevicePolicyManager.getPasswordQuality(/* component= */ null, USER_ID)).thenReturn(
                PASSWORD_QUALITY_UNSPECIFIED);

        assertThat(mScreenLockPreferenceDetailsUtils.getPasswordQualityManagedEnforcingAdmin(
                USER_ID)).isNull();
    }

    @Test
    @RequiresFlagsEnabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void getPasswordQualityManagedEnforcingAdmin_passwordQualityManaged_shouldReturnAdmin() {
        when(mDevicePolicyManager.getPasswordQuality(/* component= */ null, USER_ID)).thenReturn(
                PASSWORD_QUALITY_MANAGED);
        final EnforcingAdmin expectedAdmin = new EnforcingAdmin("package", DPC_AUTHORITY,
                UserHandle.of(USER_ID), new ComponentName("package", "component"));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PASSWORD_QUALITY_POLICY, USER_ID)).thenReturn(
                    new PolicyEnforcementInfo(List.of(expectedAdmin)));

        assertThat(mScreenLockPreferenceDetailsUtils.getPasswordQualityManagedEnforcingAdmin(
                USER_ID)).isEqualTo(expectedAdmin);
    }

    @Test
    public void isLockPatternSecure_patternIsSecure_shouldReturnTrue() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);

        assertThat(mScreenLockPreferenceDetailsUtils.isLockPatternSecure(USER_ID)).isTrue();
    }

    @Test
    public void isLockPatternSecure_patternIsNotSecure_shouldReturnFalse() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);

        assertThat(mScreenLockPreferenceDetailsUtils.isLockPatternSecure(USER_ID)).isFalse();
    }

    @Test
    public void isLockPatternSecure_noLockPatternUtils_shouldReturnFalse() {
        when(mFeatureFactory.securityFeatureProvider.getLockPatternUtils(mContext))
                .thenReturn(null);
        mScreenLockPreferenceDetailsUtils = new ScreenLockPreferenceDetailsUtils(mContext);

        assertThat(mScreenLockPreferenceDetailsUtils.isLockPatternSecure(USER_ID)).isFalse();
    }

    @Test
    public void openChooseLockGenericFragment_noQuietMode_shouldSendIntent_shouldReturnTrue() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        assertThat(mScreenLockPreferenceDetailsUtils
                .openChooseLockGenericFragment(SOURCE_METRICS_CATEGORY)).isTrue();
        assertFragmentLaunchRequested(ChooseLockGeneric.ChooseLockGenericFragment.class.getName());
    }

    @Test
    public void getLaunchChooseLockGenericFragmentIntent_noQuietMode_returnsIntent() {
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        final Intent intent = mScreenLockPreferenceDetailsUtils
                .getLaunchChooseLockGenericFragmentIntent(SOURCE_METRICS_CATEGORY);

        assertFragmentLaunchIntent(intent,
                ChooseLockGeneric.ChooseLockGenericFragment.class.getName());
    }

    @Test
    public void getLaunchChooseLockGenericFragmentIntent_noLockPatternUtils_returnsIntent() {
        when(mFeatureFactory.securityFeatureProvider.getLockPatternUtils(mContext))
                .thenReturn(null);
        mScreenLockPreferenceDetailsUtils = new ScreenLockPreferenceDetailsUtils(mContext);
        when(mUserManager.isQuietModeEnabled(any())).thenReturn(false);

        final Intent intent = mScreenLockPreferenceDetailsUtils
                .getLaunchChooseLockGenericFragmentIntent(SOURCE_METRICS_CATEGORY);

        assertFragmentLaunchIntent(intent,
                ChooseLockGeneric.ChooseLockGenericFragment.class.getName());
    }

    private void whenConfigShowUnlockSetOrChangeIsEnabled(boolean enabled) {
        final int resId = ResourcesUtils.getResourcesId(
                ApplicationProvider.getApplicationContext(), "bool",
                "config_show_unlock_set_or_change");
        when(mResources.getBoolean(resId)).thenReturn(enabled);
    }

    private void whenConfigHidePatternSecurityOptionIsEnabled(boolean enabled) {
        final int resId = ResourcesUtils.getResourcesId(
                ApplicationProvider.getApplicationContext(), "bool",
                "config_hide_pattern_security_option");
        when(mResources.getBoolean(resId)).thenReturn(enabled);
    }

    private String prepareString(String stringResName, String string) {
        final int stringResId = ResourcesUtils.getResourcesId(
                ApplicationProvider.getApplicationContext(), "string", stringResName);
        when(mResources.getString(stringResId)).thenReturn(string);
        return string;
    }

    private void assertFragmentLaunchRequested(String fragmentClassName) {
        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(mContext).startActivity(intentCaptor.capture());

        Intent intent = intentCaptor.getValue();
        assertFragmentLaunchIntent(intent, fragmentClassName);
    }

    private void assertFragmentLaunchIntent(Intent intent, String fragmentClassName) {
        assertThat(intent.getStringExtra(SettingsActivity.EXTRA_SHOW_FRAGMENT))
                .isEqualTo(fragmentClassName);
        assertThat(intent.getIntExtra(
                MetricsFeatureProvider.EXTRA_SOURCE_METRICS_CATEGORY, -1 /* defaultValue */))
                .isEqualTo(SOURCE_METRICS_CATEGORY);
    }

    @Test
    @RequiresFlagsEnabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isEligibleForScreenLockSafetyIssue_flagEnabled_insecure_shouldReturnTrue() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        when(mDevicePolicyManager.getPasswordQuality(null, USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_UNSPECIFIED);

        assertThat(mScreenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(USER_ID))
                .isTrue();
    }

    @Test
    @RequiresFlagsEnabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isEligibleForScreenLockSafetyIssue_flagEnabled_restricted_shouldReturnFalse() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        when(mDevicePolicyManager.getPasswordQuality(null, USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_MANAGED);
        final EnforcingAdmin enforcingAdmin = new EnforcingAdmin("package", DPC_AUTHORITY,
                UserHandle.of(USER_ID), new ComponentName("package", "component"));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PASSWORD_QUALITY_POLICY, USER_ID)).thenReturn(
                    new PolicyEnforcementInfo(List.of(enforcingAdmin)));

        assertThat(mScreenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(USER_ID))
                .isFalse();
    }

    @Test
    @RequiresFlagsEnabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isEligibleForScreenLockSafetyIssue_flagEnabled_secure_shouldReturnFalse() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(true);
        when(mDevicePolicyManager.getPasswordQuality(null, USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_UNSPECIFIED);

        assertThat(mScreenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(USER_ID))
                .isFalse();
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isEligibleForScreenLockSafetyIssue_flagDisabled_insecure_shouldReturnTrue() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        when(mDevicePolicyManager.getActiveAdminsAsUser(USER_ID)).thenReturn(null);

        assertThat(mScreenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(USER_ID))
                .isTrue();
    }

    @Test
    @RequiresFlagsDisabled(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void isEligibleForScreenLockSafetyIssue_flagDisabled_restricted_shouldReturnFalse() {
        when(mLockPatternUtils.isSecure(USER_ID)).thenReturn(false);
        ComponentName adminComponent = new ComponentName("package", "class");
        when(mDevicePolicyManager.getActiveAdminsAsUser(USER_ID))
                .thenReturn(List.of(adminComponent));
        when(mDevicePolicyManager.getPasswordQuality(adminComponent, USER_ID))
                .thenReturn(DevicePolicyManager.PASSWORD_QUALITY_MANAGED);

        assertThat(mScreenLockPreferenceDetailsUtils.isEligibleForScreenLockSafetyIssue(USER_ID))
                .isFalse();
    }
}
