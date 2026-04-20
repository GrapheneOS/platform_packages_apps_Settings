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

import static com.android.settings.core.BasePreferenceController.DISABLED_DEPENDENT_SETTING;

import static android.os.UserManager.DISALLOW_CONFIG_DATE_TIME;
import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

import android.app.admin.flags.Flags;
import android.app.time.TimeCapabilitiesAndConfig;
import android.app.time.TimeConfiguration;
import android.app.admin.PolicyIdentifier;
import android.app.time.TimeManager;
import android.os.UserHandle;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import com.google.testing.junit.testparameterinjector.TestParameters;

import com.android.settings.R;
import com.android.settingslib.RestrictedSwitchPreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestParameterInjector;

@RunWith(RobolectricTestParameterInjector.class)
public class AutoTimePreferenceControllerTest extends PreferenceControllerTest {

    @Mock
    private UpdateTimeAndDateCallback mCallback;
    @Mock
    private TimeManager mTimeManager;

    private AutoTimePreferenceController mController;
    private RestrictedSwitchPreference mPreference;

    @Before
    public void setUp() {
        mPreference = spy(new RestrictedSwitchPreference(mContext));
        when(mContext.getSystemService(TimeManager.class)).thenReturn(mTimeManager);

        mController = new AutoTimePreferenceController(mContext, "test_key");
        mController.setDateAndTimeCallback(mCallback);
    }

    @Test
    public void autoTimeNotSupported_notAvailable() {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */false, /* autoEnabled= */false);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    public void autoTimeNotSupported_notEnable() {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */false, /* autoEnabled= */false);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.isEnabled()).isFalse();
    }

    @Test
    public void isEnabled_autoEnabledIsFalse_shouldReadFromTimeManagerConfig() {
        // Disabled
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.isEnabled()).isFalse();
    }

    @Test
    public void isEnabled_autoEnabledIsTrue_shouldReadFromTimeManagerConfig() {
        // Enabled
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.isEnabled()).isTrue();
    }

    @Test
    public void updatePreferenceChange_prefIsChecked_shouldUpdatePreferenceAndNotifyCallback() {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mTimeManager.updateTimeConfiguration(Mockito.any())).thenReturn(true);

        assertThat(mController.onPreferenceChange(mPreference, true)).isTrue();
        verify(mCallback).updateTimeAndDateDisplay(mContext);

        // Check the service was asked to change the configuration correctly.
        TimeConfiguration timeConfiguration = new TimeConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .build();
        verify(mTimeManager).updateTimeConfiguration(timeConfiguration);

        // Update the mTimeManager mock so that it now returns the expected updated config.
        TimeCapabilitiesAndConfig capabilitiesAndConfigAfterUpdate =
                createTimeCapabilitiesAndConfig(/* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(
                capabilitiesAndConfigAfterUpdate);

        assertThat(mController.isEnabled()).isTrue();
    }

    @Test
    public void updatePreferenceChange_prefIsUnchecked_shouldUpdatePreferenceAndNotifyCallback() {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mTimeManager.updateTimeConfiguration(Mockito.any())).thenReturn(true);

        assertThat(mController.onPreferenceChange(mPreference, false)).isTrue();
        verify(mCallback).updateTimeAndDateDisplay(mContext);

        // Check the service was asked to change the configuration correctly.
        TimeConfiguration timeConfiguration = new TimeConfiguration.Builder()
                .setAutoDetectionEnabled(false)
                .build();
        verify(mTimeManager).updateTimeConfiguration(timeConfiguration);

        // Update the mTimeManager mock so that it now returns the expected updated config.
        TimeCapabilitiesAndConfig capabilitiesAndConfigAfterUpdate =
                createTimeCapabilitiesAndConfig(/* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(
                capabilitiesAndConfigAfterUpdate);

        assertThat(mController.isEnabled()).isFalse();
    }

    @Test
    public void getSummary() {
        assertThat(mController.getSummary().toString()).isEqualTo(
                mContext.getString(R.string.date_time_auto_summary));
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void updateState_autoTimePolicyForcedValues_shouldDisableSetting(
            int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);
        setupEnforcingAdminForAutoTimePolicy();

        mController.updateState(mPreference);

        assertThat(mPreference.isDisabledByAdmin()).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED +"}"
    })
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void updateState_autoTimePolicyForcedValues_shouldNotDisableSetting_flagDisabled(
            int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);
        setupEnforcingAdminForAutoTimePolicy();

        mController.updateState(mPreference);

        assertThat(mPreference.isDisabledByAdmin()).isFalse();
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_USER_CHOICE +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED_UNENFORCED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void updateState_autoTimeUnenforced_settingDisabled_userRestrictionChecked(
            int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mPreference.getRestrictedPreferenceHelper()).thenReturn(mPreferenceHelper);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);
        setupEnforcingAdminForAutoTimePolicy();

        mController.updateState(mPreference);

        verify(mPreferenceHelper).setDisabledByEnforcingAdmin(null);
        verify(mPreferenceHelper).checkRestrictionAndSetDisabled(
                DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId());
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_USER_CHOICE +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED_UNENFORCED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED_UNENFORCED +"}"
    })
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void updateState_autoTimeUnenforced_settingDisabled_userRestrictionSkipped_flagDisabled(
            int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mPreference.getRestrictedPreferenceHelper()).thenReturn(mPreferenceHelper);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);
        setupEnforcingAdminForAutoTimePolicy();

        mController.updateState(mPreference);

        verify(mPreferenceHelper, never()).setDisabledByEnforcingAdmin(null);
        verify(mPreferenceHelper, never()).checkRestrictionAndSetDisabled(
                DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId());
    }

    @Test
    public void isPolicyEnforcedByAdmin_returnTrue_ifUserRestrictionSet() {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/true);

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void isPolicyEnforcedByAdmin_returnTrue_ifEnforcedByPolicyValues(
        int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/false);
        setupEnforcingAdminForAutoTimePolicy();

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_USER_CHOICE +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED_UNENFORCED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void isPolicyEnforcedByAdmin_returnFalse_ifUnEnforcedByPolicyValues(
        int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/false);
        setupEnforcingAdminForAutoTimePolicy();

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isFalse();
    }

    @Test
    @TestParameters({
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_USER_CHOICE +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_DISABLED_UNENFORCED +"}",
        "{autoTimePolicyValue: " + PolicyIdentifier.AUTO_TIME_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME)
    public void isPolicyEnforcedByAdmin_returnTrue_ifUnEnforcedByPolicyValues_userRestrictionSet(
        int autoTimePolicyValue) {
        TimeCapabilitiesAndConfig capabilitiesAndConfig = createTimeCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME)).thenReturn(autoTimePolicyValue);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/true);
        setupEnforcingAdminForAutoTimePolicy();

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isTrue();
    }
}
