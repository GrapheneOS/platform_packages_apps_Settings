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
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Flags;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;

import com.android.settings.testutils.shadow.ShadowUtils;
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;
import com.android.settingslib.RestrictedSwitchPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowUtils.class)
// LINT.IfChange
public class BatteryPercentagePreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private static final String PREF_KEY = "status_bar_show_battery_percent";

    private Context mContext;
    private BatteryPercentagePreferenceController mController;
    private DevicePolicyManager mDpm;

    @Before
    public void setup() {
        mContext = spy(RuntimeEnvironment.application);
        mDpm = mock(DevicePolicyManager.class);
        when(mContext.getSystemService(Context.DEVICE_POLICY_SERVICE)).thenReturn(mDpm);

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
        when(mDpm.getLockTaskFeatures(any())).thenReturn(0); // Disable all features

        ComponentName admin = new ComponentName("com.android.settings", "FakeAdmin");
        when(mDpm.getDeviceOwnerComponentOnAnyUser()).thenReturn(admin);
        when(mDpm.getDeviceOwnerUser()).thenReturn(UserHandle.of(UserHandle.myUserId()));

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin(any(EnforcedAdmin.class));
    }

    @Test
    @EnableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void updateState_notRestricted_enablesPreference() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        when(mDpm.getLockTaskFeatures(any()))
                .thenReturn(DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO);

        mController.updateState(pref);

        verify(pref).setDisabledByAdmin((EnforcedAdmin) null);
    }

    @Test
    @DisableFlags(Flags.FLAG_STATUS_BAR_SETTINGS)
    public void updateState_restricted_flagOff_keepsPreferenceEnabled() {
        RestrictedSwitchPreference pref = mock(RestrictedSwitchPreference.class);
        when(mDpm.getLockTaskFeatures(any())).thenReturn(0); // Disable all features

        ComponentName admin = new ComponentName("com.android.settings", "FakeAdmin");
        when(mDpm.getDeviceOwnerComponentOnAnyUser()).thenReturn(admin);
        when(mDpm.getDeviceOwnerUser()).thenReturn(UserHandle.of(UserHandle.myUserId()));

        mController.updateState(pref);

        verify(pref, never()).setDisabledByAdmin(any(EnforcedAdmin.class));
    }
}
// LINT.ThenChange(BatteryPercentageSwitchPreferenceTest.kt)
