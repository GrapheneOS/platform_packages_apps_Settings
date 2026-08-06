/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.biometrics.fingerprint;

import static android.app.Activity.RESULT_OK;

import static com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT;
import static com.android.settings.biometrics.fingerprint.FingerprintSettings.FingerprintSettingsFragment.CHOOSE_LOCK_GENERIC_REQUEST;
import static com.android.settings.biometrics.fingerprint.FingerprintSettings.FingerprintSettingsFragment.KEY_GK_PW_HANDLE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.Intent;
import android.hardware.fingerprint.Fingerprint;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Bundle;
import android.os.UserHandle;
import android.os.UserManager;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settings.biometrics.BiometricEnrollBase;
import com.android.settings.msds.MSDLPlayerWrapper;
import com.android.settings.password.ChooseLockSettingsHelper;
import com.android.settings.testutils.shadow.ShadowUtils;

import com.google.android.msdl.data.model.MSDLToken;
import com.google.android.msdl.domain.MSDLPlayer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;

@RunWith(AndroidJUnit4.class)
@Config(shadows = {ShadowUtils.class,
        com.android.settings.testutils.shadow.ShadowLockPatternUtils.class})
public class FingerprintSettingsTest {

    @Mock
    private FingerprintManager mFingerprintManager;
    @Mock
    private UserManager mUserManager;
    @Mock
    private MSDLPlayer mMSDLPlayer;

    private final long mExpectedGkPw = 123L;

    private Context mContext;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(ApplicationProvider.getApplicationContext());
        when(mContext.getSystemService(UserManager.class)).thenReturn(mUserManager);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);
        ShadowUtils.setFingerprintManager(mFingerprintManager);
        MSDLPlayerWrapper.INSTANCE.setPlayer(mMSDLPlayer);
    }

    @After
    public void tearDown() {
        ShadowUtils.reset();
        MSDLPlayerWrapper.INSTANCE.setPlayer(null);
    }

    @Test
    public void getIntent_shouldIncludeFingerprintSettingsFragment() {
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            scenario.onActivity(activity -> {
                Intent intent = activity.getIntent();

                assertThat(intent.getStringExtra(EXTRA_SHOW_FRAGMENT))
                        .isEqualTo(FingerprintSettings.FingerprintSettingsFragment.class.getName());
            });
        }
    }

    @Test
    public void isValidFragment_onlyFingerprintSettingsFragment_shouldBeValid() {
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            scenario.onActivity(activity -> {
                assertThat(activity.isValidFragment(
                        FingerprintSettings.FingerprintSettingsFragment.class.getName()))
                        .isTrue();
                assertThat(activity.isValidFragment("com.android.settings.SomeOtherFragment"))
                        .isFalse();
            });
        }
    }

    @Test
    public void onCreate_regularUser_shouldSetRegularTitle() {
        Context context = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(context, FingerprintSettings.class);
        intent.putExtra(Intent.EXTRA_USER_ID, UserHandle.myUserId());
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                assertThat(activity.getTitle().toString())
                        .isEqualTo(
                                context.getText(
                                        R.string.security_settings_fingerprint_preference_title)
                                        .toString());
            });
        }
    }

    @Test
    public void isFingerprintHardwareDetected_managerNull_shouldReturnFalse() {
        ShadowUtils.setFingerprintManager(null);

        assertThat(FingerprintSettings.isFingerprintHardwareDetected(mContext)).isFalse();
    }

    @Test
    public void isFingerprintHardwareDetected_hardwareNotDetected_shouldReturnFalse() {
        doReturn(false).when(mFingerprintManager).isHardwareDetected();

        assertThat(FingerprintSettings.isFingerprintHardwareDetected(mContext)).isFalse();
    }

    @Test
    public void isFingerprintHardwareDetected_hardwareDetected_shouldReturnTrue() {
        doReturn(true).when(mFingerprintManager).isHardwareDetected();

        assertThat(FingerprintSettings.isFingerprintHardwareDetected(mContext)).isTrue();
    }

    @Test
    public void onAuthenticationFailed_shouldPlayFailureToken() {
        Fingerprint fingerprint = mock(Fingerprint.class);
        when(fingerprint.getName()).thenReturn("Fingerprint 1");

        when(mFingerprintManager.isHardwareDetected()).thenReturn(true);
        when(mFingerprintManager.hasEnrolledFingerprints(anyInt())).thenReturn(true);
        when(mFingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(
                List.of(fingerprint));
        when(mFingerprintManager.getSensorPropertiesInternal()).thenReturn(List.of());

        byte[] token = new byte[64];
        Intent intent = new Intent(ApplicationProvider.getApplicationContext(),
                FingerprintSettings.class);
        intent.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_CHALLENGE_TOKEN, token);
        Bundle args = new Bundle();
        args.putByteArray(ChooseLockSettingsHelper.EXTRA_KEY_CHALLENGE_TOKEN, token);
        intent.putExtra(com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS, args);

        ArgumentCaptor<FingerprintManager.AuthenticationCallback> callbackCaptor =
                ArgumentCaptor.forClass(FingerprintManager.AuthenticationCallback.class);

        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                ShadowLooper.idleMainLooper();
                verify(mFingerprintManager).authenticate(any(), any(),
                        callbackCaptor.capture(), any(), anyInt());

                callbackCaptor.getValue().onAuthenticationFailed();
                ShadowLooper.idleMainLooper();

                verify(mMSDLPlayer).playToken(MSDLToken.FAILURE, null);
            });
        }
    }

    @Test
    public void onActivityResult_confirmedCredential_generatesChallenge() {
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            scenario.onActivity(activity -> {
                FingerprintSettings.FingerprintSettingsFragment fragment = null;
                for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
                    if (f instanceof FingerprintSettings.FingerprintSettingsFragment) {
                        fragment = (FingerprintSettings.FingerprintSettingsFragment) f;
                        break;
                    }
                }
                assertThat(fragment).isNotNull();

                Intent data = new Intent();
                data.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, mExpectedGkPw);

                fragment.onActivityResult(CHOOSE_LOCK_GENERIC_REQUEST, RESULT_OK, data);

                verify(mFingerprintManager).generateChallenge(anyInt(), any());
            });
        }
    }

    @Test
    public void onActivityResult_confirmedCredential_identityCheckActive_generatesChallengeOnBiometricAuthentication() {
        ShadowUtils.setBiometricStatus(Utils.BiometricStatus.OK);
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            scenario.onActivity(activity -> {
                FingerprintSettings.FingerprintSettingsFragment fragment = null;
                for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
                    if (f instanceof FingerprintSettings.FingerprintSettingsFragment) {
                        fragment = (FingerprintSettings.FingerprintSettingsFragment) f;
                        break;
                    }
                }
                assertThat(fragment).isNotNull();

                Intent data = new Intent();
                data.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, mExpectedGkPw);

                fragment.onActivityResult(CHOOSE_LOCK_GENERIC_REQUEST, RESULT_OK, data);

                verify(mFingerprintManager, never()).generateChallenge(anyInt(), any());

                fragment.onActivityResult(BiometricEnrollBase.BIOMETRIC_AUTH_REQUEST, RESULT_OK,
                        null);

                verify(mFingerprintManager).generateChallenge(anyInt(), any());
            });
        }
    }

    @Test
    public void onActivityResult_confirmedCredential_identityCheckActive_doesNotGenerateChallengeOnBiometricAuthentication() {
        ShadowUtils.setBiometricStatus(Utils.BiometricStatus.OK);
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            scenario.onActivity(activity -> {
                FingerprintSettings.FingerprintSettingsFragment fragment = null;
                for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
                    if (f instanceof FingerprintSettings.FingerprintSettingsFragment) {
                        fragment = (FingerprintSettings.FingerprintSettingsFragment) f;
                        break;
                    }
                }
                assertThat(fragment).isNotNull();

                Intent data = new Intent();
                data.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, 0L);

                fragment.onActivityResult(CHOOSE_LOCK_GENERIC_REQUEST, RESULT_OK, data);

                verify(mFingerprintManager, never()).generateChallenge(anyInt(), any());

                fragment.onActivityResult(BiometricEnrollBase.BIOMETRIC_AUTH_REQUEST, RESULT_OK,
                        null);

                verify(mFingerprintManager, never()).generateChallenge(anyInt(), any());
            });
        }
    }

    @Test
    public void onActivityResult_confirmedCredential_verifyGkPwOnSavedState() {
        ShadowUtils.setBiometricStatus(Utils.BiometricStatus.OK);
        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            scenario.onActivity(activity -> {
                FingerprintSettings.FingerprintSettingsFragment fragment = null;
                for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
                    if (f instanceof FingerprintSettings.FingerprintSettingsFragment) {
                        fragment = (FingerprintSettings.FingerprintSettingsFragment) f;
                        break;
                    }
                }
                assertThat(fragment).isNotNull();

                Intent data = new Intent();
                Bundle bundle = new Bundle();
                data.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, mExpectedGkPw);

                fragment.onActivityResult(CHOOSE_LOCK_GENERIC_REQUEST, RESULT_OK, data);
                fragment.onSaveInstanceState(bundle);

                assertThat(bundle.getLong(KEY_GK_PW_HANDLE)).isEqualTo(mExpectedGkPw);
            });
        }
    }

    @Test
    public void updatePreferences_lockoutResetFlagTrue_delaysFingerprintRetry() {
        Fingerprint fingerprint = mock(Fingerprint.class);
        when(fingerprint.getName()).thenReturn("Fingerprint 1");
        when(mFingerprintManager.getEnrolledFingerprints(anyInt())).thenReturn(
                List.of(fingerprint));

        long[] authTime = new long[1];
        doAnswer(invocation -> {
            authTime[0] = android.os.SystemClock.uptimeMillis();
            return null;
        }).when(mFingerprintManager).authenticate(any(), any(), any(), any(), anyInt());

        try (ActivityScenario<FingerprintSettings> scenario = ActivityScenario.launch(
                FingerprintSettings.class)) {
            final FingerprintSettings.FingerprintSettingsFragment[] fragmentHolder =
                    new FingerprintSettings.FingerprintSettingsFragment[1];

            scenario.onActivity(activity -> {
                for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
                    if (f instanceof FingerprintSettings.FingerprintSettingsFragment) {
                        fragmentHolder[0] = (FingerprintSettings.FingerprintSettingsFragment) f;
                        break;
                    }
                }
                assertThat(fragmentHolder[0]).isNotNull();
            });

            scenario.moveToState(Lifecycle.State.STARTED);

            Intent data = new Intent();
            data.putExtra(ChooseLockSettingsHelper.EXTRA_KEY_GK_PW_HANDLE, mExpectedGkPw);
            fragmentHolder[0].onActivityResult(CHOOSE_LOCK_GENERIC_REQUEST, RESULT_OK, data);

            authTime[0] = 0;

            long timeBeforeResume = android.os.SystemClock.uptimeMillis();

            scenario.moveToState(Lifecycle.State.RESUMED);

            verify(mFingerprintManager).authenticate(any(), any(), any(), any(), anyInt());

            long delay = authTime[0] - timeBeforeResume;
            assertThat(delay).isAtLeast(100);
            assertThat(delay).isLessThan(150);
        }
    }
}
