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

package com.android.settings.biometrics.face;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.hardware.face.FaceManager;

import androidx.test.core.app.ApplicationProvider;


import com.android.settings.biometrics.BiometricsOnboardingProto;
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
import org.robolectric.annotation.Config;

import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowUtils.class})
public class FaceSettingsTest {

    @Mock
    private FaceManager mFaceManager;
    @Mock
    private BiometricsLogger mBiometricsLogger;

    private FaceSettings mFragment;
    private Context mContext;
    private FakeFeatureFactory mFakeFeatureFactory;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mFakeFeatureFactory = FakeFeatureFactory.setupForTest();
        when(mFakeFeatureFactory.mBiometricsFeatureProvider.getBiometricsLogger())
                .thenReturn(mBiometricsLogger);
        ShadowUtils.setFaceManager(mFaceManager);

        mContext = spy(ApplicationProvider.getApplicationContext());
        FaceSettings fragment = new FaceSettings();
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mTogglePreferences",
                Collections.emptyList());
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mFaceEnrolledCategory",
                mock(androidx.preference.PreferenceCategory.class));
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mFaceRemoveButton",
                mock(androidx.preference.Preference.class));
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mFaceEnrollButton",
                mock(androidx.preference.Preference.class));
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mRemoveButton",
                mock(androidx.preference.Preference.class));
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mEnrollButton",
                mock(androidx.preference.Preference.class));
        org.robolectric.util.ReflectionHelpers.setField(fragment, "mFaceManager",
                mFaceManager);

        mFragment = spy(fragment);
        doReturn(mContext).when(mFragment).getContext();
        when(mFaceManager.getEnrolledFaces(anyInt())).thenReturn(Collections.emptyList());
    }

    @After
    public void tearDown() {
        ShadowUtils.reset();
    }

    @Test
    public void onRemoved_shouldLogUnenrollmentSuccess() {
        // Trigger the removal listener
        org.robolectric.util.ReflectionHelpers.setField(mFragment, "mUserId", 0);
        FaceSettingsRemoveButtonPreferenceController.Listener removalListener =
                org.robolectric.util.ReflectionHelpers.getField(mFragment, "mRemovalListener");
        removalListener.onRemoved();

        verify(mBiometricsLogger).logUnenrollmentSuccess(
                eq(BiometricsOnboardingProto.Modality.MODALITY_FACE_VALUE),
                eq(0),
                eq(0));
    }
}
