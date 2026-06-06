/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.android.settings.notification;

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.when;

import android.app.ActivityManager;
import android.content.Context;

import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settingslib.testutils.shadow.ShadowInteractionJankMonitor;
import com.android.settingslib.widget.MainSwitchPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivityManager;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowInteractionJankMonitor.class,
        ShadowActivityManager.class,
})
public class BubbleNotificationPreferenceControllerTest {
    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();

    private static final String KEY_NOTIFICATION_BUBBLES = "notification_bubbles";
    private Context mContext;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private PreferenceScreen mScreen;

    private BubbleNotificationPreferenceController mController;
    private MainSwitchPreference mPreference;

    private ShadowActivityManager mActivityManager;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mController = new BubbleNotificationPreferenceController(mContext,
                KEY_NOTIFICATION_BUBBLES);
        mPreference = new MainSwitchPreference(mContext);
        mPreference.setKey(mController.getPreferenceKey());
        when(mScreen.findPreference(mPreference.getKey())).thenReturn(mPreference);
        mController.displayPreference(mScreen);
        mActivityManager = Shadow.extract(mContext.getSystemService(ActivityManager.class));
    }

    @Test
    public void isAvailable_lowRam_returnsUnsupported() {
        mActivityManager.setIsLowRamDevice(true);
        assertEquals(UNSUPPORTED_ON_DEVICE, mController.getAvailabilityStatus());
    }

    @Test
    public void isAvailable_notLowRam_returnsAvailable() {
        mActivityManager.setIsLowRamDevice(false);
        assertEquals(AVAILABLE, mController.getAvailabilityStatus());
    }

    @Test
    public void updateState_settingIsOff_preferenceSetUnchecked() {
        BubbleHelper.setEnabledUserWide(mContext, false);
        assertThat(BubbleHelper.isEnabledUserWide(mContext)).isFalse();

        mPreference.setChecked(false);

        assertThat(mPreference.isChecked()).isFalse();
    }

    @Test
    public void onSwitchChanged_true_settingIsOff_flagShouldOn() {
        BubbleHelper.setEnabledUserWide(mContext, false);

        mController.setChecked(true);

        assertThat(BubbleHelper.isEnabledUserWide(mContext)).isTrue();
    }

    @Test
    public void onSwitchChanged_false_settingIsOn_flagShouldOff() {
        BubbleHelper.setEnabledUserWide(mContext, true);

        mController.setChecked(false);

        assertThat(BubbleHelper.isEnabledUserWide(mContext)).isFalse();
    }

    @Test
    public void setChecked_setFalse_disablesSetting() {
        BubbleHelper.setEnabledUserWide(mContext, true);

        mController.setChecked(false);

        assertThat(BubbleHelper.isEnabledUserWide(mContext)).isFalse();
    }

    @Test
    public void setChecked_setTrue_enablesSetting() {
        BubbleHelper.setEnabledUserWide(mContext, false);

        mController.setChecked(true);

        assertThat(BubbleHelper.isEnabledUserWide(mContext)).isTrue();
    }

    @Test
    public void isSliceable_returnsFalse() {
        assertThat(mController.isSliceable()).isFalse();
    }
}
