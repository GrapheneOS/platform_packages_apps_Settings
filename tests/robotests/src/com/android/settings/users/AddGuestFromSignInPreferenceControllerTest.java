/*
 * Copyright (C) 2025 The Android Open Source Project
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

import static android.os.Flags.FLAG_DISALLOW_ADD_GUEST;
import static android.os.Flags.FLAG_LOGIN_ADD_USER_ENFORCEMENT;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.os.UserHandle;
import android.os.UserManager;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import androidx.preference.PreferenceScreen;

import com.android.settings.testutils.shadow.SettingsShadowResources;
import com.android.settings.testutils.shadow.ShadowUserManager;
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
@Config(shadows = {ShadowUserManager.class, SettingsShadowResources.class})
public class AddGuestFromSignInPreferenceControllerTest {

    private Context mContext;
    private PreferenceScreen mScreen;
    private ShadowUserManager mUserManager;
    private AddGuestFromSignInPreferenceController mController;
    private RestrictedSwitchPreference mPreference;

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.application;
        mScreen = mock(PreferenceScreen.class);
        mUserManager = ShadowUserManager.getShadow();
        mController = new AddGuestFromSignInPreferenceController(mContext, "fake_key");
        mUserManager.setSupportsMultipleUsers(true);
        mPreference = new RestrictedSwitchPreference(mContext);
        mPreference.setKey(mController.getPreferenceKey());
        when(mScreen.findPreference(mController.getPreferenceKey())).thenReturn(mPreference);
        SettingsShadowResources.overrideResource(
                com.android.internal.R.bool.config_userSwitchingMustGoThroughLoginScreen, true);
    }

    @After
    public void tearDown() {
        ShadowUserManager.reset();
        SettingsShadowResources.reset();
    }

    @Test
    @EnableFlags(FLAG_DISALLOW_ADD_GUEST)
    public void displayPref_admin_shouldDisplayPreference() {
        mUserManager.setIsAdminUser(true);

        mController.updateState(mPreference);
        mController.displayPreference(mScreen);

        assertThat(mPreference.isVisible()).isTrue();
        assertThat(mPreference.isEnabled()).isTrue();
    }

    @Test
    @EnableFlags(FLAG_DISALLOW_ADD_GUEST)
    public void displayPref_notAdmin_shouldNotDisplayPreference() {
        mUserManager.setIsAdminUser(false);

        mController.updateState(mPreference);
        mController.displayPreference(mScreen);

        assertThat(mPreference.isVisible()).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DISALLOW_ADD_GUEST)
    public void displayPref_admin_noLoginScreen_shouldNotDisplayPreference() {
        SettingsShadowResources.overrideResource(
                com.android.internal.R.bool.config_userSwitchingMustGoThroughLoginScreen, false);
        mUserManager.setIsAdminUser(true);

        mController.updateState(mPreference);
        mController.displayPreference(mScreen);

        assertThat(mPreference.isVisible()).isFalse();
    }

    @Test
    @DisableFlags(FLAG_DISALLOW_ADD_GUEST)
    public void displayPref_admin_flagDisabled_shouldNotDisplayPreference() {
        mUserManager.setIsAdminUser(true);

        mController.updateState(mPreference);
        mController.displayPreference(mScreen);

        assertThat(mPreference.isVisible()).isFalse();
    }

    @Test
    @EnableFlags(FLAG_DISALLOW_ADD_GUEST)
    public void updateState_admin_addUserRestricted_shouldDisablePreference() {
        mUserManager.setIsAdminUser(true);
        android.content.pm.UserInfo systemUser =
                new android.content.pm.UserInfo(UserHandle.USER_SYSTEM, "system", 0);
        systemUser.userType = UserManager.USER_TYPE_FULL_SYSTEM;
        mUserManager.addAliveUser(systemUser);
        mUserManager.setUserRestriction(UserHandle.SYSTEM, UserManager.DISALLOW_ADD_USER, true);

        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);
        when(preference.isDisabledByAdmin()).thenReturn(false);

        mController.updateState(preference);

        verify(preference)
                .checkRestrictionAndSetDisabled(
                        UserManager.DISALLOW_ADD_USER, UserHandle.USER_SYSTEM);
        verify(preference).setSupervisionOverridable(false);
        verify(preference).setEnabled(false);
        verify(preference).setChecked(false);
    }

    @Test
    @EnableFlags({FLAG_DISALLOW_ADD_GUEST, FLAG_LOGIN_ADD_USER_ENFORCEMENT})
    public void updateState_admin_secondaryUserRestricted_shouldDisablePreference() {
        mUserManager.setIsAdminUser(true);
        android.content.pm.UserInfo user = new android.content.pm.UserInfo(10, "secondary", 0);
        user.userType = UserManager.USER_TYPE_FULL_SECONDARY;
        mUserManager.addAliveUser(user);
        mUserManager.setUserRestriction(user.getUserHandle(), UserManager.DISALLOW_ADD_USER, true);

        final RestrictedSwitchPreference preference = mock(RestrictedSwitchPreference.class);
        when(preference.isDisabledByAdmin()).thenReturn(true);

        mController.updateState(preference);

        verify(preference).checkRestrictionAndSetDisabled(UserManager.DISALLOW_ADD_USER, 10);
        verify(preference).setSupervisionOverridable(false);
        verify(preference, never()).setEnabled(false);
        verify(preference).setChecked(false);
    }

    @Test
    public void updateState_preferenceSetCheckedWithNoGuestRestriction() {
        mUserManager.setUserRestriction(UserHandle.SYSTEM, UserManager.DISALLOW_ADD_GUEST, false);

        mController.updateState(mPreference);

        assertThat(mPreference.isChecked()).isTrue();
    }

    @Test
    public void updateState_preferenceSetUncheckedWithGuestRestriction() {
        mUserManager.setUserRestriction(UserHandle.SYSTEM, UserManager.DISALLOW_ADD_GUEST, true);

        mController.updateState(mPreference);

        assertThat(mPreference.isChecked()).isFalse();
    }

    @Test
    public void onPreferenceChange_noGuestRestrictionWhenPreferenceChecked() {
        mController.onPreferenceChange(mPreference, true);

        final UserManager userManager = mContext.getSystemService(UserManager.class);
        assertThat(
            userManager.hasUserRestrictionForUser(
                UserManager.DISALLOW_ADD_GUEST, UserHandle.SYSTEM)).isFalse();
    }

    @Test
    public void onPreferenceChange_hasGuestRestrictionWhenPreferenceNotChecked() {
        mController.onPreferenceChange(mPreference, false);

        final UserManager userManager = mContext.getSystemService(UserManager.class);
        assertThat(
            userManager.hasUserRestrictionForUser(
                UserManager.DISALLOW_ADD_GUEST, UserHandle.SYSTEM)).isTrue();
    }
}
