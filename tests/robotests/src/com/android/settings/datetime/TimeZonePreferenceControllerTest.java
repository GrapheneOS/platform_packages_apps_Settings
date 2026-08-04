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

package com.android.settings.datetime;

import static android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES;
import static android.os.UserManager.DISALLOW_CONFIG_DATE_TIME;
import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.admin.flags.Flags;
import android.app.admin.policy.DateTime;
import android.app.time.Capabilities;
import android.app.time.LocationTimeZoneAlgorithmStatus;
import android.app.time.TelephonyTimeZoneAlgorithmStatus;
import android.app.time.TimeManager;
import android.app.time.TimeZoneCapabilitiesAndConfig;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import com.google.testing.junit.testparameterinjector.TestParameters;

import com.android.settingslib.RestrictedLockUtils;
import com.android.settingslib.RestrictedPreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.robolectric.RobolectricTestParameterInjector;

@RunWith(RobolectricTestParameterInjector.class)
public class TimeZonePreferenceControllerTest extends PreferenceControllerTest {

    @Mock
    private TimeManager mTimeManager;

    private TimeZonePreferenceController mController;
    private RestrictedPreference mPreference;

    @Before
    public void setUp() {
        doReturn(mTimeManager).when(mContext).getSystemService(TimeManager.class);

        mPreference = spy(new RestrictedPreference(mContext));

        mController = spy(new TimeZonePreferenceController(mContext, "test_key"));
        doReturn("test timezone").when(mController).getTimeZoneOffsetAndName();
    }

    @Test
    public void updateState_suggestManualNotAllowed_shouldDisablePref() {
        // Make sure not disabled by admin.
        mPreference.setDisabledByAdmin((RestrictedLockUtils.EnforcedAdmin) null);

        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
            /* suggestManualAllowed= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isFalse();
    }

    @Test
    public void updateState_suggestManualAllowed_shouldEnablePref() {
        // Make sure not disabled by admin.
        mPreference.setDisabledByAdmin((RestrictedLockUtils.EnforcedAdmin) null);

        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
            /* suggestManualAllowed= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isTrue();
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void updateState_disabledBySupervisionOverridable_autoTimeZoneOff_shouldEnablePref() {
        mPreference.setDisabledByAdmin((RestrictedLockUtils.EnforcedAdmin) null);
        doReturn(true).when(mPreference).isDisabledBySupervisionOverridable();

        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* suggestManualAllowed= */true); // autoEnabled = false
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isTrue();
    }

    @Test
    @EnableFlags(FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void updateState_disabledBySupervisionOverridable_autoTimeZoneOn_shouldDisablePref() {
        mPreference.setDisabledByAdmin((RestrictedLockUtils.EnforcedAdmin) null);
        doReturn(true).when(mPreference).isDisabledBySupervisionOverridable();

        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* suggestManualAllowed= */false); // autoEnabled = true
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.updateState(mPreference);

        assertThat(mPreference.isEnabled()).isFalse();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_DISABLED +"}",
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_ENABLED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void updateState_autoTimeZonePolicyForcedValues_shouldDisableSetting(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig =
                createTimeZoneCapabilitiesAndConfig(/* suggestManualAllowed= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                DateTime.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        assertThat(mPreference.isDisabledByAdmin()).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_DISABLED +"}",
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_ENABLED +"}"
    })
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void updateState_autoTimeZonePolicyForcedValues_shouldNotDisableSetting_flagDisabled(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig =
                createTimeZoneCapabilitiesAndConfig(/* suggestManualAllowed= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                DateTime.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        assertThat(mPreference.isDisabledByAdmin()).isFalse();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_USER_CHOICE +"}",
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_DISABLED_UNENFORCED +"}",
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void updateState_autoTimeZoneUnenforced_settingDisabled_userRestrictionChecked(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig =
                createTimeZoneCapabilitiesAndConfig(/* suggestManualAllowed= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mPreference.getRestrictedPreferenceHelper()).thenReturn(mPreferenceHelper);
        when(mDpm.getResolvedDeviceWidePolicy(
                DateTime.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        verify(mPreferenceHelper).setDisabledByEnforcingAdmin(null);
        verify(mPreferenceHelper).checkRestrictionAndSetDisabled(
                DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId());
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_USER_CHOICE +"}",
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_DISABLED_UNENFORCED +"}",
        "{autoTimeZonePolicyValue: " + DateTime.AUTO_TIME_ZONE_ENABLED_UNENFORCED +"}"
    })
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void
        updateState_autoTimeZoneUnenforced_settingDisabled_userRestrictionSkipped_flagDisabled(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig =
            createTimeZoneCapabilitiesAndConfig(/* suggestManualAllowed= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mPreference.getRestrictedPreferenceHelper()).thenReturn(mPreferenceHelper);
        when(mDpm.getResolvedDeviceWidePolicy(
                DateTime.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        verify(mPreferenceHelper, never()).setDisabledByEnforcingAdmin(null);
        verify(mPreferenceHelper, never()).checkRestrictionAndSetDisabled(
                DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId());
    }

    static TimeZoneCapabilitiesAndConfig createTimeZoneCapabilitiesAndConfig(
            boolean suggestManualAllowed) {
        return createTimeZoneCapabilitiesAndConfig(
            /*autoSupported=*/true, /*autoEnabled=*/!suggestManualAllowed,
            /*telephonySupported=*/ true, /*locationSupported=*/ false, suggestManualAllowed);
    }
}
