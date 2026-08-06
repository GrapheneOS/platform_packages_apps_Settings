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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.face.FaceManager;

import androidx.preference.Preference;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.biometrics.BiometricsOnboardingProto;
import com.android.settings.biometrics.metrics.BiometricsLogger;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settingslib.core.AbstractPreferenceController;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowUtils.class})
public class FaceSettingsTest {

    public static class TestFaceSettings extends FaceSettings {
        private final Map<CharSequence, Preference> mPreferences = new HashMap<>();

        @Override
        public <T extends Preference> T findPreference(CharSequence key) {
            if (mPreferences.containsKey(key)) {
                return (T) mPreferences.get(key);
            }
            return super.findPreference(key);
        }

        public void setPreference(CharSequence key, Preference pref) {
            mPreferences.put(key, pref);
        }

        @Override
        public void addPreferenceController(AbstractPreferenceController controller) {
            super.addPreferenceController(controller);
        }
    }

    @Mock
    private FaceManager mFaceManager;
    @Mock
    private BiometricsLogger mBiometricsLogger;

    private TestFaceSettings mFragment;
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
        shadowOf(mContext.getPackageManager()).setSystemFeature(PackageManager.FEATURE_FACE, true);
        shadowOf((Application) ApplicationProvider.getApplicationContext())
                .setSystemService(Context.FACE_SERVICE, mFaceManager);
        TestFaceSettings fragment = new TestFaceSettings();
        ReflectionHelpers.setField(fragment, "mFaceEnrolledCategory",
                mock(androidx.preference.PreferenceCategory.class));
        ReflectionHelpers.setField(fragment, "mFaceRemoveButton",
                mock(androidx.preference.Preference.class));
        ReflectionHelpers.setField(fragment, "mFaceEnrollButton",
                mock(androidx.preference.Preference.class));
        ReflectionHelpers.setField(fragment, "mRemoveButton",
                mock(androidx.preference.Preference.class));
        ReflectionHelpers.setField(fragment, "mEnrollButton",
                mock(androidx.preference.Preference.class));
        ReflectionHelpers.setField(fragment, "mFaceManager",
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
        ReflectionHelpers.setField(mFragment, "mUserId", 0);
        FaceSettingsRemoveButtonPreferenceController.Listener removalListener =
                ReflectionHelpers.getField(mFragment, "mRemovalListener");
        removalListener.onRemoved();

        verify(mBiometricsLogger).logUnenrollmentSuccess(
                eq(BiometricsOnboardingProto.Modality.MODALITY_FACE_VALUE),
                eq(0),
                eq(0));
    }

    @Test
    public void onRemoved_shouldDisableTogglePreferences() {
        FaceSettingsPreferenceController controller = mock(FaceSettingsPreferenceController.class);
        when(controller.getPreferenceKey()).thenReturn("pref_key");
        Preference pref = mock(Preference.class);
        mFragment.setPreference("pref_key", pref);
        mFragment.addPreferenceController(controller);
        ReflectionHelpers.setField(mFragment, "mUserId", 0);

        FaceSettingsRemoveButtonPreferenceController.Listener removalListener =
                ReflectionHelpers.getField(mFragment, "mRemovalListener");
        removalListener.onRemoved();

        verify(pref).setEnabled(false);
    }

    @Test
    public void attentionNotSupported_nonIndexableKeysContainsAttentionKey() {
        when(mFaceManager.isHardwareDetected()).thenReturn(true);
        when(mFaceManager.hasEnrolledTemplates(anyInt())).thenReturn(true);
        when(mFakeFeatureFactory.mFaceFeatureProvider.isAttentionSupported(mContext))
                .thenReturn(false);

        List<String> keys = FaceSettings.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(mContext);

        assertThat(keys).contains(FaceSettingsAttentionPreferenceController.KEY);
    }

    @Test
    public void attentionSupported_nonIndexableKeysDoesNotContainAttentionKey() {
        when(mFaceManager.isHardwareDetected()).thenReturn(true);
        when(mFaceManager.hasEnrolledTemplates(anyInt())).thenReturn(true);
        when(mFakeFeatureFactory.mFaceFeatureProvider.isAttentionSupported(mContext))
                .thenReturn(true);

        List<String> keys = FaceSettings.SEARCH_INDEX_DATA_PROVIDER.getNonIndexableKeys(mContext);

        assertThat(keys).doesNotContain(FaceSettingsAttentionPreferenceController.KEY);
    }
}
