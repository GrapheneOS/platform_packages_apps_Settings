/*
 * Copyright (C) 2016 The Android Open Source Project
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

import static android.provider.Settings.System.SHOW_BATTERY_PERCENT;

import static com.android.settings.core.BasePreferenceController.CONDITIONALLY_UNAVAILABLE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyInt;

import android.app.Flags;
import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settingslib.RestrictedSwitchPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowUtils.class)
// LINT.IfChange
public class BatteryPercentagePreferenceControllerTest {

    private static final String PREF_KEY = "status_bar_show_battery_percent";

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mContext;
    private DevicePolicyManager mDpm;
    private BatteryPercentagePreferenceController mController;

    @Before
    public void setup() {
        Context baseContext = RuntimeEnvironment.application;
        mDpm = mock(DevicePolicyManager.class);

        mContext = new ContextWrapper(baseContext) {
            @Override
            public Context createContextAsUser(UserHandle user, int flags) {
                return new ContextWrapper(getBaseContext()) {
                    @Override
                    public int getUserId() {
                        return user.getIdentifier();
                    }
                    @Override
                    public Object getSystemService(String name) {
                        if (Context.DEVICE_POLICY_SERVICE.equals(name)) {
                            return mDpm;
                        }
                        return super.getSystemService(name);
                    }
                };
            }

            @Override
            public Object getSystemService(String name) {
                if (Context.DEVICE_POLICY_SERVICE.equals(name)) {
                    return mDpm;
                }
                return super.getSystemService(name);
            }
        };

        mController = new BatteryPercentagePreferenceController(mContext, PREF_KEY);
    }

    @After
    public void tearDown() {
        ShadowUtils.reset();
    }

    private int getPercentageSetting() {
        return Settings.System.getInt(mContext.getContentResolver(), SHOW_BATTERY_PERCENT, 0);
    }

    @Test
    public void testOnPreferenceChange_TurnOnPercentage_PercentageOn() {
        mController.onPreferenceChange(null, true);
        final int isOn = getPercentageSetting();
        assertThat(isOn).isEqualTo(1);
    }

    @Test
    public void testOnPreferenceChange_TurnOffPercentage_PercentageOff() {
        mController.onPreferenceChange(null, false);
        final int isOn = getPercentageSetting();
        assertThat(isOn).isEqualTo(0);
    }

    @Test
    public void getAvailabilityStatus_batteryNotPresent_shouldReturnConditionallyUnavailable() {
        ShadowUtils.setIsBatteryPresent(false);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void updateState_restricted_disablesPreference() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        when(mDpm.getLockTaskFeatures(null)).thenReturn(0); // Disable all features

        ComponentName adminComponent = new ComponentName("com.android.settings", "FakeAdmin");
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                adminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                adminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        when(mDpm.getEnforcingAdminsForPolicy(
                eq(DevicePolicyIdentifiers.LOCK_TASK_POLICY), anyInt())).thenReturn(info);

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin(any(EnforcingAdmin.class));
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void updateState_notRestricted_enablesPreference() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        ComponentName adminComponent = new ComponentName("com.android.settings", "FakeAdmin");
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                adminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                adminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        when(mDpm.getEnforcingAdminsForPolicy(
                eq(DevicePolicyIdentifiers.LOCK_TASK_POLICY), anyInt())).thenReturn(info);
        when(mDpm.getLockTaskFeatures(null))
                .thenReturn(DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO);

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin((EnforcingAdmin) null);
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void updateState_restricted_flagOff_keepsPreferenceEnabled() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        when(mDpm.getLockTaskFeatures(null)).thenReturn(0); // Disable all features

        ComponentName adminComponent = new ComponentName("com.android.settings", "FakeAdmin");
        EnforcingAdmin enforcingAdmin = new EnforcingAdmin(
                adminComponent.getPackageName(),
                android.app.admin.DpcAuthority.DPC_AUTHORITY,
                UserHandle.of(UserHandle.myUserId()),
                adminComponent
        );
        PolicyEnforcementInfo info = new PolicyEnforcementInfo(List.of(enforcingAdmin));
        when(mDpm.getEnforcingAdminsForPolicy(
                eq(DevicePolicyIdentifiers.LOCK_TASK_POLICY), anyInt())).thenReturn(info);

        mController.updateState(pref);

        verify(pref, never()).setDisabledByAdmin(any(EnforcingAdmin.class));
    }
}
// LINT.ThenChange(BatteryPercentageSwitchPreferenceTest.kt)
