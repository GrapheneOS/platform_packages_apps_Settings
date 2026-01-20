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

package com.android.settings.display;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyInt;

import android.content.ContentResolver;
import android.content.Context;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import com.android.internal.widget.LockPatternUtils;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settingslib.flags.Flags;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public class LockscreenTileAccessPreferenceControllerTest {

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    @Mock
    private LockPatternUtils mLockPatternUtils;

    private static final String SETTING_KEY = Settings.Secure.QS_TILES_DISALLOW_LOCKED;
    private Context mContext;
    private ContentResolver mContentResolver;
    private LockscreenTileAccessPreferenceController mController;


    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);

        mContext = spy(ApplicationProvider.getApplicationContext());
        mContentResolver = spy(mContext.getContentResolver());
        when(mContext.getContentResolver()).thenReturn(mContentResolver);

        when(mLockPatternUtils.isSecure(anyInt())).thenReturn(true);
        FakeFeatureFactory featureFactory = FakeFeatureFactory.setupForTest();
        when(featureFactory.securityFeatureProvider.getLockPatternUtils(mContext))
                .thenReturn(mLockPatternUtils);

        mController = new LockscreenTileAccessPreferenceController(mContext, SETTING_KEY);
    }

    @DisableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void availability_whenFlagDisabled_unsupported() {
        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.UNSUPPORTED_ON_DEVICE);
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void isCheckedWhenSettingIsTrue() {
        Settings.Secure.putInt(mContentResolver, SETTING_KEY, 1);

        assertThat(mController.isChecked()).isTrue();
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void isCheckedWhenSettingIsFalse() {
        Settings.Secure.putInt(mContentResolver, SETTING_KEY, 0);

        assertThat(mController.isChecked()).isFalse();
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void isCheckedWhenSettingIsNull() {
        Settings.Secure.putString(mContentResolver, SETTING_KEY, null);

        assertThat(mController.isChecked()).isFalse();
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void checkedMeansSettingIsTrue() {
        mController.setChecked(true);

        assertThat(Settings.Secure.getInt(mContentResolver, SETTING_KEY, 0)).isNotEqualTo(0);
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void uncheckedMeansSettingIsFalse() {
        mController.setChecked(false);

        assertThat(Settings.Secure.getInt(mContentResolver, SETTING_KEY, 0)).isEqualTo(0);
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void availability_whenUserIsNotSecure_disabledDependent() {
        when(mLockPatternUtils.isSecure(anyInt())).thenReturn(false);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.DISABLED_DEPENDENT_SETTING);
    }

    @EnableFlags(Flags.FLAG_QS_GLOBAL_LOCK)
    @Test
    public void availability_whenUserIsSecure_isAvailable() {
        // is secure by default
        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.AVAILABLE);
    }
}
