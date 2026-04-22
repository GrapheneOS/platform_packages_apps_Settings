/*
 * Copyright (C) 2017 The Android Open Source Project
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

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Dialog;
import android.hardware.fingerprint.Fingerprint;
import android.hardware.fingerprint.FingerprintManager;

import androidx.fragment.app.Fragment;

import com.android.settings.biometrics.BiometricsOnboardingProto;
import com.android.settings.biometrics.fingerprint.FingerprintSettings.FingerprintSettingsFragment;
import com.android.settings.biometrics.fingerprint.FingerprintSettings
        .FingerprintSettingsFragment.DeleteFingerprintDialog;
import com.android.settings.biometrics.metrics.BiometricsLogger;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {DeleteFingerprintDialogTest.ShadowFragment.class, ShadowUtils.class})
public class DeleteFingerprintDialogTest {

    @Mock
    private Fingerprint mFingerprint;
    @Mock
    private FingerprintSettingsFragment mTarget;
    @Mock
    private BiometricsLogger mBiometricsLogger;
    @Mock
    private FingerprintManager mFingerprintManager;

    private DeleteFingerprintDialog mFragment;
    private FakeFeatureFactory mFakeFeatureFactory;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mFakeFeatureFactory = FakeFeatureFactory.setupForTest();
        when(mFakeFeatureFactory.mBiometricsFeatureProvider.getBiometricsLogger())
                .thenReturn(mBiometricsLogger);
        ShadowUtils.setFingerprintManager(mFingerprintManager);

        mFragment = spy(DeleteFingerprintDialog.newInstance(mFingerprint, mTarget));
        doReturn(RuntimeEnvironment.application).when(mFragment).getContext();
        org.robolectric.util.ReflectionHelpers.setField(mTarget, "mUserId", 0);
        org.robolectric.util.ReflectionHelpers.setField(mFragment, "mFp", mFingerprint);
        org.robolectric.util.ReflectionHelpers.setField(mFragment, "mMetricsFeatureProvider",
                mFakeFeatureFactory.getMetricsFeatureProvider());
        when(mFingerprintManager.getEnrolledFingerprints(anyInt()))
                .thenReturn(Collections.emptyList());
    }

    @After
    public void tearDown() {
        ShadowUtils.reset();
    }

    @Test
    public void launchDialog_clickPositive_shouldDeleteFingerprintAndLog() {
        mFragment.onClick(null, Dialog.BUTTON_POSITIVE);

        verify(mTarget).deleteFingerPrint(mFingerprint);
        verify(mBiometricsLogger).logUnenrollmentSuccess(
                eq(BiometricsOnboardingProto.Modality.MODALITY_FINGERPRINT_VALUE),
                eq(0),
                eq(0));
    }

    @Test
    public void launchDialog_clickNegative_shouldDoNothing() {
        mFragment.onClick(null, Dialog.BUTTON_NEGATIVE);

        verify(mTarget, never()).deleteFingerPrint(mFingerprint);
        verify(mBiometricsLogger, never()).logUnenrollmentSuccess(anyInt(), anyInt(), anyInt());
    }

    @Implements(Fragment.class)
    public static class ShadowFragment {
        private Fragment mTargetFragment;

        @Implementation
        protected void setTargetFragment(Fragment fragment, int requestCode) {
            mTargetFragment = fragment;
        }

        @Implementation
        protected Fragment getTargetFragment() {
            return mTargetFragment;
        }
    }
}
