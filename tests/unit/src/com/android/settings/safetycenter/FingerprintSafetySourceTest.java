/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.safetycenter;

import static android.provider.Settings.ACTION_SHOW_ADMIN_SUPPORT_DETAILS;
import static android.safetycenter.SafetyEvent.SAFETY_EVENT_TYPE_SOURCE_STATE_CHANGED;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.safetycenter.SafetySourceIssue;
import com.android.settings.biometrics.BiometricsFeatureProvider;
import android.app.supervision.SupervisionManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.face.FaceManager;
import android.hardware.fingerprint.Fingerprint;
import android.hardware.fingerprint.FingerprintManager;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.annotations.RequiresFlagsDisabled;
import android.platform.test.annotations.RequiresFlagsEnabled;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.SetFlagsRule;
import android.safetycenter.SafetyEvent;
import android.safetycenter.SafetySourceData;
import android.safetycenter.SafetySourceStatus;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.biometrics.BiometricEnrollActivity;
import com.android.settings.biometrics.fingerprint.FingerprintSettings;
import com.android.settings.flags.Flags;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.ResourcesUtils;
import com.android.settingslib.utils.StringUtil;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.ArrayList;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class FingerprintSafetySourceTest {

    private static final ComponentName COMPONENT_NAME = new ComponentName("package", "class");
    private static final int USER_ID = UserHandle.myUserId();
    private static final UserHandle USER_HANDLE = new UserHandle(USER_ID);
    private static final SafetyEvent EVENT_SOURCE_STATE_CHANGED = new SafetyEvent.Builder(
            SAFETY_EVENT_TYPE_SOURCE_STATE_CHANGED).build();

    @Rule
    public final CheckFlagsRule mCheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mApplicationContext;

    @Mock
    private PackageManager mPackageManager;
    @Mock
    private DevicePolicyManager mDevicePolicyManager;
    @Mock
    private FingerprintManager mFingerprintManager;
    @Mock
    private FaceManager mFaceManager;
    @Mock
    private LockPatternUtils mLockPatternUtils;
    @Mock
    private SafetyCenterManagerWrapper mSafetyCenterManagerWrapper;
    @Mock
    private SupervisionManager mSupervisionManager;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mApplicationContext = spy(ApplicationProvider.getApplicationContext());
        when(mApplicationContext.getPackageManager()).thenReturn(mPackageManager);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)).thenReturn(true);
        when(mPackageManager.hasSystemFeature(PackageManager.FEATURE_FACE)).thenReturn(true);
        when(mApplicationContext.getSystemService(Context.FINGERPRINT_SERVICE)).thenReturn(
                mFingerprintManager);
        when(mApplicationContext.getSystemService(Context.FACE_SERVICE)).thenReturn(mFaceManager);
        when(mApplicationContext.getSystemService(Context.DEVICE_POLICY_SERVICE)).thenReturn(
                mDevicePolicyManager);
        when(mApplicationContext.getSystemService(Context.SUPERVISION_SERVICE)).thenReturn(
                mSupervisionManager);
        FakeFeatureFactory featureFactory = FakeFeatureFactory.setupForTest();
        when(featureFactory.securityFeatureProvider.getLockPatternUtils(
                mApplicationContext)).thenReturn(mLockPatternUtils);
        doReturn(true).when(mLockPatternUtils).isSecure(anyInt());
        SafetyCenterManagerWrapper.sInstance = mSafetyCenterManagerWrapper;
    }

    @After
    public void tearDown() {
        SafetyCenterManagerWrapper.sInstance = null;
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetyData_whenSafetyCenterIsDisabled_doesNotSetData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(false);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        verify(mSafetyCenterManagerWrapper, never()).setSafetySourceData(any(), any(), any(),
                any());
    }

    @Test
    @RequiresFlagsDisabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_whenSeparateBiometricsFlagOff_setsNullData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), eq(null), any());
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_whenSafetyCenterIsEnabled_withoutFingerprint_setsNullData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(false);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), eq(null), any());
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_setsDataForFingerprintSource() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(0);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), any(), any());
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_setsDataWithCorrectSafetyEvent() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(0);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(), any(), any(),
                eq(EVENT_SOURCE_STATE_CHANGED));
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS)
    public void setSafetySourceData_withFingerprintNotEnrolled_whenDisabledByAdmin_setsData() {
        when(mDevicePolicyManager.getProfileOwnerOrDeviceOwnerSupervisionComponent(
                USER_HANDLE)).thenReturn(COMPONENT_NAME);
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithSingularSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary_none_new");
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS)
    public void setSafetySourceData_withFingerprintNotEnrolled_whenSupervisionIsOn_setsData() {
        when(mSupervisionManager.isSupervisionEnabledForUser(USER_ID)).thenReturn(true);
        when(mSupervisionManager.getActiveSupervisionAppPackage()).thenReturn("supervision.pkg");
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(null)).thenReturn(
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithSingularSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary_none_new");
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    @EnableFlags({android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            android.app.admin.flags.Flags.FLAG_SET_KEYGUARD_DISABLED_FEATURES_COEXISTENCE,
            android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS})
    public void setSafetySourceData_withFingerprintNotEnrolled_whenSupervisionIsOn_useEnforcingAdmin_setsData() {
        when(mSupervisionManager.isSupervisionEnabledForUser(USER_ID)).thenReturn(true);
        when(mSupervisionManager.getActiveSupervisionAppPackage()).thenReturn("supervision.pkg");
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(null)).thenReturn(
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithSingularSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary_none_new");
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_onlyFingerprintNotEnrolled_whenNotDisabledByAdmin_setsData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mFaceManager.isHardwareDetected()).thenReturn(true);
        when(mFaceManager.hasEnrolledTemplates(anyInt())).thenReturn(true);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(0);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceEnabledDataSetWithSingularSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary_none_new",
                FingerprintSettings.class.getName());
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_noBiometricEnrolled_whenNotDisabledByAdmin_setsData() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);
        when(mFaceManager.isHardwareDetected()).thenReturn(true);
        when(mFaceManager.hasEnrolledTemplates(anyInt())).thenReturn(false);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(0);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceEnabledDataSetWithSingularSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary_none_new",
                BiometricEnrollActivity.InternalActivity.class.getName());
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS)
    public void setSafetySourceData_withFingerprintsEnrolled_whenDisabledByAdmin_setsData() {
        int enrolledFingerprintsCount = 2;
        when(mDevicePolicyManager.getProfileOwnerOrDeviceOwnerSupervisionComponent(
                USER_HANDLE)).thenReturn(COMPONENT_NAME);
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);
        when(mFingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(
                createFingerprintList(enrolledFingerprintsCount));
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithPluralSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary", enrolledFingerprintsCount);
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    @EnableFlags(android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS)
    @DisableFlags(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    public void setSafetySourceData_withFingerprintsEnrolled_whenSupervisionIsOn_setsData() {
        int enrolledFingerprintsCount = 2;
        when(mSupervisionManager.isSupervisionEnabledForUser(USER_ID)).thenReturn(true);
        when(mSupervisionManager.getActiveSupervisionAppPackage()).thenReturn("supervision.pkg");
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);
        when(mFingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(
                createFingerprintList(enrolledFingerprintsCount));
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(null)).thenReturn(
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithPluralSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary", enrolledFingerprintsCount);
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    @EnableFlags({android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS,
            android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    public void setSafetySourceData_withFingerprintsEnrolled_whenSupervisionIsOn_dpmFlagEnabled_setsData() {
        int enrolledFingerprintsCount = 2;
        when(mSupervisionManager.isSupervisionEnabledForUser(USER_ID)).thenReturn(true);
        when(mSupervisionManager.getActiveSupervisionAppPackage()).thenReturn("supervision.pkg");
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);
        when(mFingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(
                createFingerprintList(enrolledFingerprintsCount));
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(null)).thenReturn(
                DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithPluralSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary", enrolledFingerprintsCount);
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_withFingerprintsEnrolled_whenNotDisabledByAdmin_setsData() {
        int enrolledFingerprintsCount = 2;
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);
        when(mFingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(
                createFingerprintList(enrolledFingerprintsCount));
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME)).thenReturn(0);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceEnabledDataSetWithPluralSummary("security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary", enrolledFingerprintsCount,
                FingerprintSettings.class.getName());
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_fingerprint_whenEnrolled_setsInfoSeverity() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        ArgumentCaptor<SafetySourceData> captor = ArgumentCaptor.forClass(SafetySourceData.class);
        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), captor.capture(), any());
        SafetySourceStatus safetySourceStatus = captor.getValue().getStatus();
        assertThat(safetySourceStatus.getSeverityLevel()).isEqualTo(
                SafetySourceData.SEVERITY_LEVEL_INFORMATION);
    }

    @Test
    @RequiresFlagsEnabled(Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION)
    public void setSafetySourceData_fingerprint_whenNotEnrolled_setsUnspSeverity() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(false);

        FingerprintSafetySource.setSafetySourceData(mApplicationContext,
                EVENT_SOURCE_STATE_CHANGED);

        ArgumentCaptor<SafetySourceData> captor = ArgumentCaptor.forClass(SafetySourceData.class);
        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), captor.capture(), any());
        SafetySourceStatus safetySourceStatus = captor.getValue().getStatus();
        assertThat(safetySourceStatus.getSeverityLevel()).isEqualTo(
                SafetySourceData.SEVERITY_LEVEL_UNSPECIFIED);
    }

    @Test
    @RequiresFlagsEnabled({Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION, Flags.FLAG_BIOMETRICS_NUDGE})
    public void setSafetySourceData_nudgeOn_userSecure_proactivelyClearsSnooze() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        // Mock fingerprint to be enrolled so that BiometricUtils.isBiometricsSecure returns true
        // (secure user)
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);

        // Mock provider to return null issue (user is secure)
        BiometricsFeatureProvider provider =
                FakeFeatureFactory.setupForTest().mBiometricsFeatureProvider;
        when(provider.getSafetySourceIssue(
                FingerprintSafetySource.SAFETY_SOURCE_ID)).thenReturn(null);

        FingerprintSafetySource.setSafetySourceData(
                mApplicationContext, EVENT_SOURCE_STATE_CHANGED);

        // Verify we proactively clear the snooze state!
        verify(provider).clearSnoozeState();
    }

    @Test
    @RequiresFlagsEnabled({Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION, Flags.FLAG_BIOMETRICS_NUDGE})
    public void setSafetySourceData_nudgeOn_userInsecure_snoozeActive_continuesSendingIssue() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);

        // Mock provider to return an active issue (must contain at least 1 action)
        BiometricsFeatureProvider provider =
                FakeFeatureFactory.setupForTest().mBiometricsFeatureProvider;
        PendingIntent pendingIntent = PendingIntent.getActivity(mApplicationContext, 0,
                new Intent(), PendingIntent.FLAG_IMMUTABLE);
        SafetySourceIssue.Action action = new SafetySourceIssue.Action.Builder(
                "action_id", "label", pendingIntent).build();
        SafetySourceIssue issue = new SafetySourceIssue.Builder("id", "title", "summary",
                SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION, "type")
                .addAction(action)
                .build();
        when(provider.getSafetySourceIssue(
                FingerprintSafetySource.SAFETY_SOURCE_ID)).thenReturn(issue);

        // Mock snooze is active (not expired)
        when(provider.isSnoozeExpired()).thenReturn(false);

        FingerprintSafetySource.setSafetySourceData(
                mApplicationContext, EVENT_SOURCE_STATE_CHANGED);

        // Verify we do NOT clear snooze or call reset, but we still send the active issue
        verify(provider, never()).clearSnoozeState();
        ArgumentCaptor<SafetySourceData> captor = ArgumentCaptor.forClass(SafetySourceData.class);
        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), captor.capture(), any());
        assertThat(captor.getValue().getIssues()).contains(issue);
    }

    @Test
    @RequiresFlagsEnabled({Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION, Flags.FLAG_BIOMETRICS_NUDGE})
    public void setSafetySourceData_nudgeOn_userInsecure_snoozeExpired_clearsSnoozeAndResetsSC() {
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);

        // Mock provider to return an active issue (must contain at least 1 action)
        BiometricsFeatureProvider provider =
                FakeFeatureFactory.setupForTest().mBiometricsFeatureProvider;
        PendingIntent pendingIntent = PendingIntent.getActivity(mApplicationContext, 0,
                new Intent(), PendingIntent.FLAG_IMMUTABLE);
        SafetySourceIssue.Action action = new SafetySourceIssue.Action.Builder(
                "action_id", "label", pendingIntent).build();
        SafetySourceIssue issue = new SafetySourceIssue.Builder("id", "title", "summary",
                SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION, "type")
                .addAction(action)
                .build();
        when(provider.getSafetySourceIssue(
                FingerprintSafetySource.SAFETY_SOURCE_ID)).thenReturn(issue);

        // Mock snooze is expired
        when(provider.isSnoozeExpired()).thenReturn(true);

        FingerprintSafetySource.setSafetySourceData(
                mApplicationContext, EVENT_SOURCE_STATE_CHANGED);

        // Verify we clear the current snooze timestamp (not entire snooze history)
        verify(provider).clearCurrentSnoozeState();
        verify(provider, never()).clearSnoozeState();

        // Verify we send a null data package FIRST to reset Safety Center memory
        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), eq(null), any());

        // Verify we still fall through and send the active issue
        // (total 2 calls to setSafetySourceData)
        ArgumentCaptor<SafetySourceData> captor = ArgumentCaptor.forClass(SafetySourceData.class);
        verify(mSafetyCenterManagerWrapper, times(2)).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), captor.capture(), any());
        assertThat(captor.getValue().getIssues()).contains(issue);
    }

    @Test
    @RequiresFlagsEnabled({Flags.FLAG_BIOMETRICS_ONBOARDING_EDUCATION, Flags.FLAG_BIOMETRICS_NUDGE})
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_DEPRECATE_DPM_SUPERVISION_APIS)
    public void setSafetySourceData_withIssue_whenDisabledByAdmin_setsUnspecifiedSeverity() {
        when(mDevicePolicyManager.getProfileOwnerOrDeviceOwnerSupervisionComponent(
                USER_HANDLE)).thenReturn(COMPONENT_NAME);
        when(mSafetyCenterManagerWrapper.isEnabled(mApplicationContext)).thenReturn(true);
        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mDevicePolicyManager.getKeyguardDisabledFeatures(COMPONENT_NAME))
                .thenReturn(DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT);

        BiometricsFeatureProvider provider =
                FakeFeatureFactory.setupForTest().mBiometricsFeatureProvider;
        PendingIntent pendingIntent = PendingIntent.getActivity(mApplicationContext, 0,
                new Intent(), PendingIntent.FLAG_IMMUTABLE);
        SafetySourceIssue.Action action = new SafetySourceIssue.Action.Builder(
                "action_id", "label", pendingIntent).build();
        SafetySourceIssue issue = new SafetySourceIssue.Builder("id", "title", "summary",
                SafetySourceData.SEVERITY_LEVEL_RECOMMENDATION, "type")
                .addAction(action)
                .build();
        when(provider.getSafetySourceIssue(
                FingerprintSafetySource.SAFETY_SOURCE_ID)).thenReturn(issue);

        FingerprintSafetySource.setSafetySourceData(
                mApplicationContext, EVENT_SOURCE_STATE_CHANGED);

        assertSafetySourceDisabledDataSetWithSingularSummary(
                "security_settings_fingerprint",
                "security_settings_fingerprint_preference_summary_none_new");
    }

    private void assertSafetySourceDisabledDataSetWithSingularSummary(String expectedTitleResName,
            String expectedSummaryResName) {
        assertSafetySourceDisabledDataSet(
                ResourcesUtils.getResourcesString(mApplicationContext, expectedTitleResName),
                ResourcesUtils.getResourcesString(mApplicationContext, expectedSummaryResName));
    }

    private void assertSafetySourceEnabledDataSetWithSingularSummary(String expectedTitleResName,
            String expectedSummaryResName, String expectedSettingsClassName) {
        assertSafetySourceEnabledDataSet(
                ResourcesUtils.getResourcesString(mApplicationContext, expectedTitleResName),
                ResourcesUtils.getResourcesString(mApplicationContext, expectedSummaryResName),
                expectedSettingsClassName);
    }

    private void assertSafetySourceDisabledDataSetWithPluralSummary(String expectedTitleResName,
            String expectedSummaryResName, int expectedSummaryQuantity) {
        int stringResId = ResourcesUtils.getResourcesId(ApplicationProvider.getApplicationContext(),
                "string", expectedSummaryResName);
        assertSafetySourceDisabledDataSet(
                ResourcesUtils.getResourcesString(mApplicationContext, expectedTitleResName),
                StringUtil.getIcuPluralsString(mApplicationContext, expectedSummaryQuantity,
                        stringResId));
    }

    private void assertSafetySourceEnabledDataSetWithPluralSummary(String expectedTitleResName,
            String expectedSummaryResName, int expectedSummaryQuantity,
            String expectedSettingsClassName) {
        int stringResId = ResourcesUtils.getResourcesId(ApplicationProvider.getApplicationContext(),
                "string", expectedSummaryResName);
        assertSafetySourceEnabledDataSet(
                ResourcesUtils.getResourcesString(mApplicationContext, expectedTitleResName),
                StringUtil.getIcuPluralsString(mApplicationContext, expectedSummaryQuantity,
                        stringResId), expectedSettingsClassName);
    }

    private void assertSafetySourceDisabledDataSet(String expectedTitle, String expectedSummary) {
        ArgumentCaptor<SafetySourceData> captor = ArgumentCaptor.forClass(SafetySourceData.class);
        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), captor.capture(), any());
        SafetySourceData safetySourceData = captor.getValue();
        SafetySourceStatus safetySourceStatus = safetySourceData.getStatus();

        assertThat(safetySourceStatus.getTitle().toString()).isEqualTo(expectedTitle);
        assertThat(safetySourceStatus.getSummary().toString()).isEqualTo(expectedSummary);
        assertThat(safetySourceStatus.isEnabled()).isFalse();
        assertThat(safetySourceStatus.getSeverityLevel()).isEqualTo(
                SafetySourceData.SEVERITY_LEVEL_UNSPECIFIED);
        assertThat(safetySourceData.getIssues()).isEmpty();

        Intent clickIntent = safetySourceStatus.getPendingIntent().getIntent();
        assertThat(clickIntent).isNotNull();
        assertThat(clickIntent.getAction()).isEqualTo(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
    }

    private void assertSafetySourceEnabledDataSet(String expectedTitle, String expectedSummary,
            String expectedSettingsClassName) {
        ArgumentCaptor<SafetySourceData> captor = ArgumentCaptor.forClass(SafetySourceData.class);
        verify(mSafetyCenterManagerWrapper).setSafetySourceData(any(),
                eq(FingerprintSafetySource.SAFETY_SOURCE_ID), captor.capture(), any());
        SafetySourceData safetySourceData = captor.getValue();
        SafetySourceStatus safetySourceStatus = safetySourceData.getStatus();

        assertThat(safetySourceStatus.getTitle().toString()).isEqualTo(expectedTitle);
        assertThat(safetySourceStatus.getSummary().toString()).isEqualTo(expectedSummary);
        assertThat(safetySourceStatus.isEnabled()).isTrue();
        Intent clickIntent = safetySourceStatus.getPendingIntent().getIntent();
        assertThat(clickIntent).isNotNull();
        assertThat(clickIntent.getComponent().getPackageName()).isEqualTo("com.android.settings");
        assertThat(clickIntent.getComponent().getClassName()).isEqualTo(expectedSettingsClassName);
    }

    private List<Fingerprint> createFingerprintList(int size) {
        List<Fingerprint> fingerprintList = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            fingerprintList.add(new Fingerprint("fingerprint" + i, 0, 0));
        }
        return fingerprintList;
    }
}
