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

package com.android.settings.biometrics;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricAuthenticator;
import android.hardware.biometrics.SensorProperties;
import android.hardware.face.Face;
import android.hardware.face.FaceManager;
import android.hardware.face.FaceSensorProperties;
import android.hardware.face.FaceSensorPropertiesInternal;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.flags.Flags;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowLockPatternUtils;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowPackageManager;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowUtils.class,
        ShadowUserManager.class,
        ShadowLockPatternUtils.class,
        BiometricEnrollActivityRoboTest.ShadowParentalControlsUtils.class
})
public class BiometricEnrollActivityRoboTest {

    @Rule
    public final MockitoRule mockito = MockitoJUnit.rule();

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private FaceManager mFaceManager;

    private Application mApplication;
    private FakeFeatureFactory mFeatureFactory;

    /** Shadow of {@link ParentalControlsUtils} for testing parental consent requirement. */
    @Implements(ParentalControlsUtils.class)
    public static class ShadowParentalControlsUtils {
        private static EnforcedAdmin sFaceEnforcedAdmin;

        /** Shadow implementation of {@link ParentalControlsUtils#parentConsentRequired}. */
        @Implementation
        public static EnforcedAdmin parentConsentRequired(Context context,
                @BiometricAuthenticator.Modality int modality) {
            if (modality == BiometricAuthenticator.TYPE_FACE) {
                return sFaceEnforcedAdmin;
            }
            return null;
        }

        /** Sets whether face consent is required. */
        public static void setFaceConsentRequired(boolean required) {
            sFaceEnforcedAdmin = required ? new EnforcedAdmin() : null;
        }

        /** Resets the shadow state. */
        public static void reset() {
            sFaceEnforcedAdmin = null;
        }
    }

    @Before
    public void setUp() {
        ShadowParentalControlsUtils.reset();
        ShadowUtils.setFaceManager(mFaceManager);
        mApplication = ApplicationProvider.getApplicationContext();
        Shadows.shadowOf(mApplication).setSystemService(Context.FACE_SERVICE, mFaceManager);

        ShadowPackageManager shadowPackageManager = Shadows.shadowOf(
                mApplication.getPackageManager());
        shadowPackageManager.setSystemFeature(PackageManager.FEATURE_FACE, true);

        mFeatureFactory = FakeFeatureFactory.setupForTest();
        when(mFeatureFactory.mFaceFeatureProvider.getMaxEnrollableCount(any())).thenReturn(1);
        when(mFaceManager.getSensorPropertiesInternal()).thenReturn(
                List.of(new FaceSensorPropertiesInternal(
                        0 /* id */,
                        SensorProperties.STRENGTH_STRONG,
                        1 /* maxTemplatesAllowed */,
                        new ArrayList<>() /* componentInfo */,
                        FaceSensorProperties.TYPE_UNKNOWN,
                        true /* supportsFaceDetection */,
                        true /* supportsSelfIllumination */,
                        false /* resetLockoutRequiresChallenge */)));
    }

    private BiometricEnrollActivity createActivity() {
        Intent intent = new Intent();
        intent.putExtra(BiometricEnrollActivity.EXTRA_REQUIRE_PARENTAL_CONSENT, true);
        return Robolectric.buildActivity(BiometricEnrollActivity.class, intent).create().get();
    }

    @Test
    @EnableFlags(Flags.FLAG_REQUEST_FACE_CONSENT_IF_ENROLLED)
    public void onActivityResult_faceEnrollableFalse_hasEnrolledFaceTrue_flagOn_requiresConsent() {
        ShadowParentalControlsUtils.setFaceConsentRequired(true);
        when(mFaceManager.getEnrolledFaces(anyInt())).thenReturn(
                List.of(new Face("test", 1, 1L)));
        BiometricEnrollActivity activity = createActivity();

        activity.onActivityResult(0 /* requestCode */, 0 /* resultCode */, null /* data */);

        assertThat(activity.getParentalConsentHelper()).isNotNull();
        assertThat(activity.getParentalConsentHelper().isFaceConsentRequired()).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_REQUEST_FACE_CONSENT_IF_ENROLLED)
    public void onActivityResult_faceEnrollableFalse_hasEnrolledFaceTrue_flagOff_noConsent() {
        ShadowParentalControlsUtils.setFaceConsentRequired(true);
        when(mFaceManager.getEnrolledFaces(anyInt())).thenReturn(
                List.of(new Face("test", 1, 1L)));
        BiometricEnrollActivity activity = createActivity();

        activity.onActivityResult(0 /* requestCode */, 0 /* resultCode */, null /* data */);

        assertThat(activity.getParentalConsentHelper()).isNotNull();
        assertThat(activity.getParentalConsentHelper().isFaceConsentRequired()).isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_REQUEST_FACE_CONSENT_IF_ENROLLED)
    public void onActivityResult_faceEnrollableTrue_hasEnrolledFaceFalse_flagOn_requiresConsent() {
        ShadowParentalControlsUtils.setFaceConsentRequired(true);
        when(mFaceManager.getEnrolledFaces(anyInt())).thenReturn(List.of());
        BiometricEnrollActivity activity = createActivity();

        activity.onActivityResult(0 /* requestCode */, 0 /* resultCode */, null /* data */);

        assertThat(activity.getParentalConsentHelper()).isNotNull();
        assertThat(activity.getParentalConsentHelper().isFaceConsentRequired()).isTrue();
    }
}
