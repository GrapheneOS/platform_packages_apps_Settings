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

import static com.android.settings.core.BasePreferenceController.AVAILABLE;
import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;
import static com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.os.UserHandle;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settingslib.RestrictedSwitchPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowDevicePolicyManager.class})
public class VibrateStatusBarPreferenceControllerTest {

    private Context mContext;
    private VibrateStatusBarPreferenceController mController;
    private DevicePolicyManager mDpm;
    private ShadowDevicePolicyManager mShadowDpm;
    private static final String KEY = "status_bar_vibrate_icon";

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Before
    public void setUp() {
        Context baseContext = ApplicationProvider.getApplicationContext();
        mContext = spy(new ContextWrapper(baseContext) {
            @Override
            public Context createContextAsUser(UserHandle user, int flags) {
                return new ContextWrapper(getBaseContext()) {
                    @Override
                    public int getUserId() {
                        return user.getIdentifier();
                    }
                };
            }
        });
        mDpm = baseContext.getSystemService(DevicePolicyManager.class);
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
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                componentName.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(10),
                componentName
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        mShadowDpm.setPolicyEnforcementInfoForPolicy(
                DevicePolicyIdentifiers.LOCK_TASK_POLICY, info);
        mDpm.setLockTaskFeatures(null, 0); // Disable all features

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin(any(EnforcingAdmin.class));
    }

    @Test
    public void updateState_notRestricted_clearsRestriction() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        ComponentName componentName = new ComponentName("test", "test");
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                componentName.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(10),
                componentName
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        mShadowDpm.setPolicyEnforcementInfoForPolicy(
                DevicePolicyIdentifiers.LOCK_TASK_POLICY, info);
        mDpm.setLockTaskFeatures(null, DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO);

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin((EnforcingAdmin) null);
    }

    @Test
    @DisableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    public void getAvailabilityStatus_flagOff_conditionallyUnavailable() {
        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    public void getAvailabilityStatus_flagOn_configTrue_hasVibrator_available() {
        Resources resources = spy(mContext.getResources());
        when(mContext.getResources()).thenReturn(resources);
        when(resources.getBoolean(R.bool.config_statusbar_ringer_icon_supported))
                .thenReturn(true);

        VibratorManager vibratorManager = mock(VibratorManager.class);
        Vibrator vibrator = mock(Vibrator.class);
        when(vibrator.hasVibrator()).thenReturn(true);
        when(vibratorManager.getDefaultVibrator()).thenReturn(vibrator);
        when(mContext.getSystemService(VibratorManager.class)).thenReturn(vibratorManager);

        VibrateStatusBarPreferenceController controller =
                new VibrateStatusBarPreferenceController(mContext, KEY);

        assertThat(controller.getAvailabilityStatus()).isEqualTo(AVAILABLE);
    }

    @Test
    @EnableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    public void getAvailabilityStatus_flagOn_configTrue_noVibrator_conditionallyUnavailable() {
        Resources resources = spy(mContext.getResources());
        when(mContext.getResources()).thenReturn(resources);
        when(resources.getBoolean(R.bool.config_statusbar_ringer_icon_supported))
                .thenReturn(true);

        VibratorManager vibratorManager = mock(VibratorManager.class);
        Vibrator vibrator = mock(Vibrator.class);
        when(vibrator.hasVibrator()).thenReturn(false);
        when(vibratorManager.getDefaultVibrator()).thenReturn(vibrator);
        when(mContext.getSystemService(VibratorManager.class)).thenReturn(vibratorManager);

        VibrateStatusBarPreferenceController controller =
                new VibrateStatusBarPreferenceController(mContext, KEY);

        assertThat(controller.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(android.app.Flags.FLAG_STATUS_BAR_SETTINGS)
    public void getAvailabilityStatus_flagOn_configFalse_unsupported() {
        Resources resources = spy(mContext.getResources());
        when(mContext.getResources()).thenReturn(resources);
        when(resources.getBoolean(R.bool.config_statusbar_ringer_icon_supported))
                .thenReturn(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(UNSUPPORTED_ON_DEVICE);
    }
}

