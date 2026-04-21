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

import android.app.admin.PolicyIdentifier;
import android.app.admin.flags.Flags;
import android.app.time.Capabilities;
import android.app.time.TimeManager;
import android.app.time.TimeZoneCapabilitiesAndConfig;
import android.app.time.TimeZoneConfiguration;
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
public class AutoTimeZonePreferenceControllerTest extends PreferenceControllerTest {

    @Mock
    private UpdateTimeAndDateCallback mCallback;
    @Mock
    private TimeManager mTimeManager;

    private AutoTimeZonePreferenceController mController;
    private RestrictedSwitchPreference mPreference;

    @Before
    public void setUp() {
        mPreference = spy(new RestrictedSwitchPreference(mContext));
        when(mContext.getSystemService(TimeManager.class)).thenReturn(mTimeManager);
        mController = new AutoTimeZonePreferenceController(mContext, "test_key");
        mController.setFromSUW(false);
    }

    @Test
    public void isFromSUW_notAvailable() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.setFromSUW(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    public void notFromSUW_isAvailable() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.setFromSUW(false);

        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void autoTimeZoneNotSupported_notAvailable() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */false, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    public void isFromSUW_notEnable() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */false, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.setFromSUW(true);

        assertThat(mController.getAvailabilityStatus()).isEqualTo(DISABLED_DEPENDENT_SETTING);
    }

    @Test
    public void isFromSUW_isEnable() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */false, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.setFromSUW(true);

        assertThat(mController.isAvailable()).isTrue();
    }

    @Test
    public void autoTimeZoneNotSupported_notEnable() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */false, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.isEnabled()).isFalse();
    }

    @Test
    public void isEnabled_autoEnabledIsFalse_shouldReadFromTimeManagerConfig() {
        // Disabled
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.isEnabled()).isFalse();
    }

    @Test
    public void isEnabled_autoEnabledIsTrue_shouldReadFromTimeManagerConfig() {
        // Enabled
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        assertThat(mController.isEnabled()).isTrue();
    }

    @Test
    public void updatePreferenceChange_prefIsChecked_shouldUpdatePreferenceAndNotifyCallback() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mTimeManager.updateTimeZoneConfiguration(Mockito.any())).thenReturn(true);

        mController.setTimeAndDateCallback(mCallback);

        assertThat(mController.onPreferenceChange(mPreference, true)).isTrue();
        verify(mCallback).updateTimeAndDateDisplay(mContext);

        // Check the service was asked to change the configuration correctly.
        TimeZoneConfiguration timeZoneConfiguration = new TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(true)
                .build();
        verify(mTimeManager).updateTimeZoneConfiguration(timeZoneConfiguration);

        // Update the mTimeManager mock so that it now returns the expected updated config.
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfigAfterUpdate =
                createTimeZoneCapabilitiesAndConfig(
                    /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig())
                .thenReturn(capabilitiesAndConfigAfterUpdate);

        assertThat(mController.isEnabled()).isTrue();
    }

    @Test
    public void updatePreferenceChange_prefIsUnchecked_shouldUpdatePreferenceAndNotifyCallback() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mTimeManager.updateTimeZoneConfiguration(Mockito.any())).thenReturn(true);

        mController.setTimeAndDateCallback(mCallback);

        assertThat(mController.onPreferenceChange(mPreference, false)).isTrue();
        verify(mCallback).updateTimeAndDateDisplay(mContext);

        // Check the service was asked to change the configuration correctly.
        TimeZoneConfiguration timeZoneConfiguration = new TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(false)
                .build();
        verify(mTimeManager).updateTimeZoneConfiguration(timeZoneConfiguration);

        // Update the mTimeManager mock so that it now returns the expected updated config.
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfigAfterUpdate =
                createTimeZoneCapabilitiesAndConfig(
                    /* autoSupported= */true, /* autoEnabled= */false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig())
                .thenReturn(capabilitiesAndConfigAfterUpdate);

        assertThat(mController.isEnabled()).isFalse();
    }

    @Test
    public void getSummary() {
        mController.setTimeAndDateCallback(mCallback);

        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true, /* telephonySupported= */
                true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mTimeManager.updateTimeZoneConfiguration(Mockito.any())).thenReturn(true);

        assertThat(mController.getSummary().toString()).isEqualTo(
                mContext.getString(R.string.zone_auto_title_summary));

        capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true, /* telephonySupported= */
                false);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mTimeManager.updateTimeZoneConfiguration(Mockito.any())).thenReturn(true);

        assertThat(mController.getSummary().toString()).isEqualTo(
                mContext.getString(R.string.auto_zone_requires_location_summary));
    }

    @Test
    public void toggleOff_revampFlagOn_shouldToggleOffUseLocation() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */ true,
                /* autoEnabled= */ true,
                /* telephonySupported= */ true,
                /* locationSupported= */ true,
                /* manualSupported= */ true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        mController.setChecked(false);

        TimeZoneConfiguration configuration = new TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(false)
                .setGeoDetectionEnabled(false)
                .build();

        verify(mTimeManager).updateTimeZoneConfiguration(configuration);
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void updateState_autoTimeZonePolicyForcedValues_shouldDisableSetting(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        assertThat(mPreference.isDisabledByAdmin()).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED +"}"
    })
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void updateState_autoTimeZonePolicyForcedValues_shouldNotDisableSetting_flagDisabled(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        assertThat(mPreference.isDisabledByAdmin()).isFalse();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_USER_CHOICE +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED_UNENFORCED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void updateState_autoTimeZoneUnenforced_settingDisabled_userRestrictionChecked(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mPreference.getRestrictedPreferenceHelper()).thenReturn(mPreferenceHelper);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        verify(mPreferenceHelper).setDisabledByEnforcingAdmin(null);
        verify(mPreferenceHelper).checkRestrictionAndSetDisabled(
                DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId());
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_USER_CHOICE +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED_UNENFORCED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED_UNENFORCED +"}"
    })
    @DisableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void
        updateState_autoTimeZoneUnenforced_settingDisabled_userRestrictionSkipped_flagDisabled(
            int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mPreference.getRestrictedPreferenceHelper()).thenReturn(mPreferenceHelper);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);
        setupEnforcingAdminForAutoTimeZonePolicy();

        mController.updateState(mPreference);

        verify(mPreferenceHelper, never()).setDisabledByEnforcingAdmin(null);
        verify(mPreferenceHelper, never()).checkRestrictionAndSetDisabled(
                DISALLOW_CONFIG_DATE_TIME, UserHandle.myUserId());
    }

    @Test
    public void isPolicyEnforcedByAdmin_returnTrue_ifUserRestrictionSet() {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/true);

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void isPolicyEnforcedByAdmin_returnTrue_ifEnforcedByPolicyValues(
        int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/false);
        setupEnforcingAdminForAutoTimeZonePolicy();

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isTrue();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_USER_CHOICE +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED_UNENFORCED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void isPolicyEnforcedByAdmin_returnFalse_ifUnEnforcedByPolicyValues(
        int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/false);
        setupEnforcingAdminForAutoTimeZonePolicy();

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isFalse();
    }

    @Test
    @TestParameters({
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_USER_CHOICE +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_DISABLED_UNENFORCED +"}",
        "{autoTimeZonePolicyValue: " + PolicyIdentifier.AUTO_TIME_ZONE_ENABLED_UNENFORCED +"}"
    })
    @EnableFlags(Flags.FLAG_POLICY_STREAMLINING_AUTO_TIME_ZONE)
    public void isPolicyEnforcedByAdmin_returnTrue_ifUnEnforcedByPolicyValues_userRestrictionSet(
        int autoTimeZonePolicyValue) {
        TimeZoneCapabilitiesAndConfig capabilitiesAndConfig = createTimeZoneCapabilitiesAndConfig(
                /* autoSupported= */true, /* autoEnabled= */true);
        when(mTimeManager.getTimeZoneCapabilitiesAndConfig()).thenReturn(capabilitiesAndConfig);
        when(mDpm.getResolvedDeviceWidePolicy(
                PolicyIdentifier.AUTO_TIME_ZONE)).thenReturn(autoTimeZonePolicyValue);

        setupEnforcingAdminForUserRestriction(DISALLOW_CONFIG_DATE_TIME, /*enforcedByAdmin=*/true);
        setupEnforcingAdminForAutoTimeZonePolicy();

        assertThat(mController.isPreferenceEnforcedByAdmin(DISALLOW_CONFIG_DATE_TIME,
                UserHandle.myUserId())).isTrue();
    }

    private static TimeZoneCapabilitiesAndConfig createTimeZoneCapabilitiesAndConfig(
            boolean autoSupported, boolean autoEnabled, boolean telephonySupported) {
        return createTimeZoneCapabilitiesAndConfig(
                autoSupported, autoEnabled, telephonySupported,
                /*locationSupported*/false, /*manualSupported=*/true);
    }

    private static TimeZoneCapabilitiesAndConfig createTimeZoneCapabilitiesAndConfig(
            boolean autoSupported, boolean autoEnabled) {
        return createTimeZoneCapabilitiesAndConfig(autoSupported, autoEnabled, false);
    }
}
