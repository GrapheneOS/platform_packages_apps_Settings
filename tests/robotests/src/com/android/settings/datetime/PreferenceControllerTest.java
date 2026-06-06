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

package com.android.settings.datetime;

import static android.app.time.Capabilities.CAPABILITY_NOT_SUPPORTED;
import static android.app.time.Capabilities.CAPABILITY_POSSESSED;
import static android.app.time.DetectorStatusTypes.DETECTION_ALGORITHM_STATUS_NOT_SUPPORTED;
import static android.app.time.DetectorStatusTypes.DETECTION_ALGORITHM_STATUS_RUNNING;
import static android.app.time.DetectorStatusTypes.DETECTOR_STATUS_RUNNING;
import static android.app.time.LocationTimeZoneAlgorithmStatus.PROVIDER_STATUS_NOT_PRESENT;
import static android.app.time.LocationTimeZoneAlgorithmStatus.PROVIDER_STATUS_NOT_READY;

import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.DevicePolicyResourcesManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.app.time.LocationTimeZoneAlgorithmStatus;
import android.app.time.TelephonyTimeZoneAlgorithmStatus;
import android.app.time.TimeCapabilities;
import android.app.time.TimeCapabilitiesAndConfig;
import android.app.time.TimeConfiguration;
import android.app.time.TimeZoneCapabilities;
import android.app.time.TimeZoneCapabilitiesAndConfig;
import android.app.time.TimeZoneConfiguration;
import android.app.time.TimeZoneDetectorStatus;
import android.content.Context;
import android.os.UserHandle;
import android.platform.test.flag.junit.SetFlagsRule;
import com.android.settings.testutils.DevicePolicyUtils;

import com.android.settingslib.RestrictedPreferenceHelper;

import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RuntimeEnvironment;

abstract class PreferenceControllerTest {

    @Mock
    protected DevicePolicyManager mDpm;
    @Mock
    protected DevicePolicyResourcesManager mResources;
    @Mock
    protected  RestrictedPreferenceHelper mPreferenceHelper;

    protected Context mContext;

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    public PreferenceControllerTest() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getSystemService(DevicePolicyManager.class)).thenReturn(mDpm);
        when(mDpm.getResources()).thenReturn(mResources);
    }

    public static TimeCapabilitiesAndConfig createTimeCapabilitiesAndConfig(boolean autoSupported,
            boolean autoEnabled) {
        TimeCapabilities capabilities = new TimeCapabilities.Builder(UserHandle.SYSTEM)
                .setConfigureAutoDetectionEnabledCapability(
                    autoSupported ? CAPABILITY_POSSESSED : CAPABILITY_NOT_SUPPORTED)
                .setSetManualTimeCapability(CAPABILITY_POSSESSED)
                .build();
        TimeConfiguration config = new TimeConfiguration.Builder()
                .setAutoDetectionEnabled(autoEnabled)
                .build();
        return new TimeCapabilitiesAndConfig(capabilities, config);
    }

    static TimeCapabilitiesAndConfig createTimeCapabilitiesAndConfig(
            boolean suggestManualAllowed) {
        TimeCapabilities capabilities = new TimeCapabilities.Builder(UserHandle.SYSTEM)
                .setConfigureAutoDetectionEnabledCapability(CAPABILITY_POSSESSED)
                .setSetManualTimeCapability(
                    suggestManualAllowed ? CAPABILITY_POSSESSED : CAPABILITY_NOT_SUPPORTED)
                .build();
        TimeConfiguration config = new TimeConfiguration.Builder()
                .setAutoDetectionEnabled(!suggestManualAllowed)
                .build();
        return new TimeCapabilitiesAndConfig(capabilities, config);
    }

    static TimeZoneCapabilitiesAndConfig createTimeZoneCapabilitiesAndConfig(
            boolean autoSupported, boolean autoEnabled, boolean telephonySupported,
            boolean locationSupported, boolean manualSupported) {
        TimeZoneDetectorStatus status = new TimeZoneDetectorStatus(DETECTOR_STATUS_RUNNING,
                new TelephonyTimeZoneAlgorithmStatus(
                        telephonySupported ? DETECTION_ALGORITHM_STATUS_RUNNING
                                : DETECTION_ALGORITHM_STATUS_NOT_SUPPORTED),
                new LocationTimeZoneAlgorithmStatus(DETECTION_ALGORITHM_STATUS_RUNNING,
                        PROVIDER_STATUS_NOT_READY, null,
                        PROVIDER_STATUS_NOT_PRESENT, null));
        TimeZoneCapabilities capabilities = new TimeZoneCapabilities.Builder(UserHandle.SYSTEM)
                .setConfigureAutoDetectionEnabledCapability(
                    autoSupported ? CAPABILITY_POSSESSED : CAPABILITY_NOT_SUPPORTED)
                .setConfigureGeoDetectionEnabledCapability(
                        locationSupported ? CAPABILITY_POSSESSED : CAPABILITY_NOT_SUPPORTED)
                .setSetManualTimeZoneCapability(
                    manualSupported ? CAPABILITY_POSSESSED : CAPABILITY_NOT_SUPPORTED)
                .setUseLocationEnabled(true)
                .setConfigureNotificationsEnabledCapability(CAPABILITY_POSSESSED)
                .setConfigureTimeZoneOffsetChangeNotificationsEnabledCapability(
                        CAPABILITY_POSSESSED)
                .build();
        TimeZoneConfiguration config = new TimeZoneConfiguration.Builder()
                .setAutoDetectionEnabled(autoEnabled)
                .setGeoDetectionEnabled(locationSupported)
                .setNotificationsEnabled(true)
                .build();
        return new TimeZoneCapabilitiesAndConfig(status, capabilities, config);
    }

    public EnforcingAdmin setupEnforcingAdminForAutoTimePolicy() {
        return setupEnforcingAdminForPolicy(DevicePolicyIdentifiers.AUTO_TIME_POLICY);
    }

    public EnforcingAdmin setupEnforcingAdminForAutoTimeZonePolicy() {
        return setupEnforcingAdminForPolicy(DevicePolicyIdentifiers.AUTO_TIMEZONE_POLICY);
    }

    public void setupEnforcingAdminForUserRestriction(String userRestriction,
            boolean enforcedByAdmin) {
        List<EnforcingAdmin> enforcingAdmins = enforcedByAdmin ?
                List.of(DevicePolicyUtils.DPC_ADMIN) : new ArrayList<>();
        when(mDpm.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.getIdentifierForUserRestriction(userRestriction),
                UserHandle.myUserId()))
                .thenReturn(new PolicyEnforcementInfo(enforcingAdmins));
    }

    private EnforcingAdmin setupEnforcingAdminForPolicy(String policyIdentifier) {
        EnforcingAdmin admin = DevicePolicyUtils.DPC_ADMIN;
        when(mDpm.getEnforcingAdminsForPolicy(
                policyIdentifier,
                UserHandle.myUserId())).thenReturn(new PolicyEnforcementInfo(List.of(admin)));
        return admin;
    }
}