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

package com.android.settings.notification;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;
import com.android.settingslib.RestrictedSwitchPreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowDevicePolicyManager.class})
public class VibrateStatusBarPreferenceControllerTest {

    private Context mContext;
    private VibrateStatusBarPreferenceController mController;
    private DevicePolicyManager mDpm;
    private ShadowDevicePolicyManager mShadowDpm;
    private static final String KEY = "status_bar_vibrate_icon";

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mDpm = mContext.getSystemService(DevicePolicyManager.class);
        mShadowDpm = ShadowDevicePolicyManager.getShadow();

        mController = new VibrateStatusBarPreferenceController(mContext, KEY);
    }

    @Test
    public void isChecked_defaultValue_true() {
        assertThat(mController.isChecked()).isTrue();
    }

    @Test
    public void isChecked_settingOff_false() {
        Settings.Secure.putInt(mContext.getContentResolver(),
                Settings.Secure.STATUS_BAR_SHOW_VIBRATE_ICON, 0);
        assertThat(mController.isChecked()).isFalse();
    }

    @Test
    public void setChecked_true_updatesSetting() {
        mController.setChecked(true);
        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.STATUS_BAR_SHOW_VIBRATE_ICON, -1)).isEqualTo(1);
    }

    @Test
    public void setChecked_false_updatesSetting() {
        mController.setChecked(false);
        assertThat(Settings.Secure.getInt(mContext.getContentResolver(),
                Settings.Secure.STATUS_BAR_SHOW_VIBRATE_ICON, -1)).isEqualTo(0);
    }

    @Test
    public void updateState_restricted_disablesPreference() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        ComponentName componentName = new ComponentName("test", "test");
        mShadowDpm.setDeviceOwner(componentName);
        mShadowDpm.setDeviceOwnerComponentOnAnyUser(componentName);
        mShadowDpm.setDeviceOwnerUserId(10);
        mDpm.setLockTaskFeatures(componentName, 0); // Disable all features

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin(any(EnforcedAdmin.class));
    }

    @Test
    public void updateState_notRestricted_clearsRestriction() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        ComponentName componentName = new ComponentName("test", "test");
        mShadowDpm.setDeviceOwner(componentName);
        mShadowDpm.setDeviceOwnerComponentOnAnyUser(componentName);
        mShadowDpm.setDeviceOwnerUserId(10);
        mDpm.setLockTaskFeatures(componentName, DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO);

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin((EnforcedAdmin) null);
    }
}

