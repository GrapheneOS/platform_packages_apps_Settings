/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.users;

import static android.os.UserManager.DISALLOW_ADD_USER;
import static android.os.UserManager.DISALLOW_REMOVE_USER;

import static com.android.settings.testutils.DevicePolicyUtils.DPC_ADMIN;
import static com.android.settings.testutils.DevicePolicyUtils.SUPERVISION_SYSTEM_ADMIN;
import static com.android.settings.testutils.DevicePolicyUtils.SYSTEM_ADMIN;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assume.assumeTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.admin.PolicyEnforcementInfo;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.SystemProperties;
import android.os.UserManager;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.preference.PreferenceScreen;

import com.android.settings.testutils.shadow.ShadowDevicePolicyManager;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settingslib.RestrictedSwitchPreference;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {
        ShadowUserManager.class,
        ShadowDevicePolicyManager.class
})
public class GuestTelephonyPreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock(answer = RETURNS_DEEP_STUBS)
    private PreferenceScreen mScreen;

    @Mock(answer = RETURNS_DEEP_STUBS)
    private Context mContext;
    private ShadowUserManager mUserManager;
    private ShadowDevicePolicyManager mDpm;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = RuntimeEnvironment.application;
        mUserManager = ShadowUserManager.getShadow();
        mUserManager.setSupportsMultipleUsers(true);
        mDpm = ShadowDevicePolicyManager.getShadow();
    }

    @After
    public void tearDown() {
        ShadowUserManager.reset();
    }

    @Test
    public void displayPref_NotAdmin_shouldNotDisplay() {
        mUserManager.setIsAdminUser(false);

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        when(preference.getKey()).thenReturn(controller.getPreferenceKey());
        when(mScreen.findPreference(preference.getKey())).thenReturn(preference);

        controller.displayPreference(mScreen);

        verify(preference).setVisible(false);
    }

    @Test
    public void updateState_NotAdmin_shouldNotDisplayPreference() {
        mUserManager.setIsAdminUser(false);

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(false);
    }

    @Test
    public void updateState_Admin_shouldDisplayPreference() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mDpm.setDeviceOwner(null);
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
    }

    @Test
    public void setChecked_Guest_hasNoCallRestriction() {
        mUserManager.setIsAdminUser(true);

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");

        controller.setChecked(true);

        assertThat(mUserManager.hasGuestUserRestriction("no_outgoing_calls", false)).isTrue();
    }

    @Test
    public void setUnchecked_Guest_hasCallRestriction() {
        mUserManager.setIsAdminUser(true);

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");

        controller.setChecked(false);

        assertThat(mUserManager.hasGuestUserRestriction("no_outgoing_calls", true)).isTrue();
    }

    @Test
    @EnableFlags(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @DisableFlags(
            android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void updateState_removeUserRestricted_shouldDisplayPreference_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(List.of(SUPERVISION_SYSTEM_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setDisabledByAdmin(SUPERVISION_SYSTEM_ADMIN);
    }

    @Test
    @EnableFlags({android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES})
    public void updateState_removeUserRestricted_supervisionEnabled_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(List.of(SUPERVISION_SYSTEM_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setUserRestriction(DISALLOW_REMOVE_USER);
    }

    @Test
    @EnableFlags(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @DisableFlags(
            android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void updateState_addUserRestricted_shouldDisplayPreference_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(Collections.EMPTY_LIST));
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_ADD_USER,
                new PolicyEnforcementInfo(List.of(SUPERVISION_SYSTEM_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setDisabledByAdmin(SUPERVISION_SYSTEM_ADMIN);
    }

    @Test
    @EnableFlags({android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES})
    public void updateState_addUserRestricted_supervisionEnabled_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(Collections.EMPTY_LIST));
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_ADD_USER,
                new PolicyEnforcementInfo(List.of(SUPERVISION_SYSTEM_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setUserRestriction(DISALLOW_ADD_USER);
    }

    @Test
    @EnableFlags({
            android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES
    })
    public void updateState_removeUserRestrictedByDpc_supervisionEnabled_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(List.of(DPC_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setUserRestriction(DISALLOW_REMOVE_USER);
    }

    @Test
    @EnableFlags(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void updateState_removeUserRestrictedByDpc_shouldDisplayPreference_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(List.of(DPC_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setDisabledByAdmin(DPC_ADMIN);
    }

    @Test
    @EnableFlags({
            android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES
    })
    public void updateState_removeUserRestrictedBySystem_supervisionEnabled_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(List.of(SYSTEM_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setUserRestriction(DISALLOW_REMOVE_USER);
    }

    @Test
    @EnableFlags(android.app.admin.flags.Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @DisableFlags(android.app.supervision.flags.Flags.FLAG_ENABLE_SUPERVISION_SETTINGS_SESSION_UPDATES)
    public void updateState_removeUserRestrictedBySystem_shouldDisplayPreference_disabledByAdmin() {
        assumeTrue("Device does not have telephony feature ",
                mContext.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY));
        SystemProperties.set("fw.max_users", Long.toBinaryString(4));
        mUserManager.setIsAdminUser(true);
        mUserManager.setUserSwitcherEnabled(true);
        mUserManager.setSupportsMultipleUsers(true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_RESTRICTED, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_SYSTEM, true);
        mUserManager.setUserTypeSupported(UserManager.USER_TYPE_FULL_GUEST, true);
        mDpm.setPolicyEnforcementInfoForUserRestriction(DISALLOW_REMOVE_USER,
                new PolicyEnforcementInfo(List.of(SYSTEM_ADMIN)));

        final GuestTelephonyPreferenceController controller =
                new GuestTelephonyPreferenceController(mContext, "fake_key");
        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);

        controller.updateState(preference);

        verify(preference).setVisible(true);
        verify(preference).setDisabledByAdmin(SYSTEM_ADMIN);
    }

}
