/*
 * Copyright (C) 2017 The Android Open Source Project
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
 * limitations under the License
 */

package com.android.settings.applications.appinfo;

import static android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES;
import static android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY;
import static android.security.advancedprotection.AdvancedProtectionManager.ADVANCED_PROTECTION_SYSTEM_ENTITY;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.SystemAuthority;
import android.app.admin.UnknownAuthority;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.content.pm.Flags;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.os.UserManager;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settings.applications.AppStateInstallAppsBridge;
import com.android.settings.applications.AppStateInstallAppsBridge.InstallAppsState;
import com.android.settings.testutils.shadow.ShadowUserManager;
import com.android.settingslib.RestrictedPreferenceHelper;
import com.android.settingslib.RestrictedSelectorWithWidgetPreference;
import com.android.settingslib.RestrictedSwitchPreference;
import com.android.settingslib.applications.ApplicationsState.AppEntry;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {ShadowUserManager.class})
public class ExternalSourcesDetailsTest {
    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();
    @Mock
    private Context mContext;
    @Mock
    private UserManager mUserManager;
    @Mock
    private DevicePolicyManager mDevicePolicyManager;
    @Mock
    private PackageManager mPackageManager;
    @Mock
    private RestrictedSwitchPreference mSwitchPref;
    @Mock
    private RestrictedSelectorWithWidgetPreference mAlwaysAllowPref;
    @Mock
    private RestrictedSelectorWithWidgetPreference mAskEveryTimePref;
    @Mock
    private RestrictedPreferenceHelper mHelper;
    @Mock
    private PackageInfo mPackageInfo;
    @Mock
    private AppEntry mAppEntry;

    private final int mAppUid = 10123;
    private final String mPackageName = "test.pkg";
    private final UserHandle mUserHandle = UserHandle.getUserHandleForUid(mAppUid);

    private ExternalSourcesDetails mFragment;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);

        doReturn(mDevicePolicyManager).when(mContext).getSystemService(DevicePolicyManager.class);
        doReturn(mUserManager).when(mContext).getSystemService(Context.USER_SERVICE);
        doReturn(mPackageManager).when(mContext).getPackageManager();

        mFragment = spy(new ExternalSourcesDetails());
        doReturn(mContext).when(mFragment).getContext();
        ReflectionHelpers.setField(mFragment, "mUserManager", mUserManager);
        ReflectionHelpers.setField(mFragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(mFragment, "mAlwaysAllowPref", mAlwaysAllowPref);
        ReflectionHelpers.setField(mFragment, "mAskEveryTimePref", mAskEveryTimePref);

        ApplicationInfo applicationInfo = new ApplicationInfo();
        applicationInfo.uid = mAppUid;
        applicationInfo.packageName = mPackageName;
        mAppEntry.info = applicationInfo;
    }

    @Test
    public void refreshUi_noPackageInfo_shouldReturnFalseAndNoCrash() {
        mFragment.refreshUi();

        assertThat(mFragment.refreshUi()).isFalse();
        // should not crash
    }

    @Test
    public void refreshUi_noApplicationInfo_shouldReturnFalseAndNoCrash() {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);

        mFragment.refreshUi();

        assertThat(mFragment.refreshUi()).isFalse();
        // should not crash
    }

    @Test
    @DisableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_hasApplicationInfo_shouldReturnTrue() {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(mFragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        mFragment.refreshUi();

        assertThat(mFragment.refreshUi()).isTrue();
        assertThat(mSwitchPref.isDisabledByAdmin()).isFalse();
    }

    @Test
    @EnableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_hasApplicationInfo_shouldReturnTrue_flagEnabled() {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(mFragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        mFragment.refreshUi();

        assertThat(mFragment.refreshUi()).isTrue();
        assertThat(mAlwaysAllowPref.isDisabledByAdmin()).isFalse();
        assertThat(mAskEveryTimePref.isDisabledByAdmin()).isFalse();
    }

    @Test
    @DisableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void refreshUi_qualifiedRas_disablesAndUnchecksSwitchPreference() {
        when(mPackageManager.isQualifiedRegisteredAppStore(mPackageName)).thenReturn(true);

        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);
        ReflectionHelpers.setField(mFragment, "mPackageName", mPackageName);
        mPackageInfo.applicationInfo = new ApplicationInfo();

        assertThat(mFragment.refreshUi()).isTrue();
        verify(mSwitchPref).setEnabled(false);
        verify(mSwitchPref).setChecked(false);
        verify(mSwitchPref).setSummary(com.android.settingslib.R.string.disabled);
    }

    @Test
    @EnableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void refreshUi_qualifiedRas_disablesAndUnchecksSwitchPreference_flagEnabled() {
        when(mPackageManager.isQualifiedRegisteredAppStore(mPackageName)).thenReturn(true);

        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);
        ReflectionHelpers.setField(mFragment, "mPackageName", mPackageName);
        mPackageInfo.applicationInfo = new ApplicationInfo();

        assertThat(mFragment.refreshUi()).isTrue();
        verify(mAlwaysAllowPref).setEnabled(false);
        verify(mAlwaysAllowPref).setChecked(false);
        verify(mAlwaysAllowPref).setSummary(com.android.settingslib.R.string.disabled);
        verify(mAskEveryTimePref).setEnabled(false);
        verify(mAskEveryTimePref).setChecked(true);
    }

    @Test
    @DisableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_hasApplicationInfo_checksEcmRestriction() {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        mPackageInfo.applicationInfo.uid = mAppUid;
        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(mFragment, "mAppBridge", appBridge);
        InstallAppsState mockInstallAppsState = mock(InstallAppsState.class);
        when(mockInstallAppsState.isPotentialAppSource()).thenReturn(true);
        boolean canInstall = true;
        when(mockInstallAppsState.canInstallApps()).thenReturn(canInstall);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mockInstallAppsState);
        ReflectionHelpers.setField(mFragment, "mPackageName", mPackageName);

        mFragment.refreshUi();

        verify(mSwitchPref).checkEcmRestrictionAndSetDisabled(
                AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES, mPackageName, canInstall);
    }

    @Test
    @EnableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_hasApplicationInfo_checksEcmRestriction_flagEnabled() {
        ReflectionHelpers.setField(mFragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        mPackageInfo.applicationInfo.uid = mAppUid;
        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(mFragment, "mAppBridge", appBridge);
        InstallAppsState mockInstallAppsState = mock(InstallAppsState.class);
        when(mockInstallAppsState.isPotentialAppSource()).thenReturn(true);
        boolean canInstall = true;
        when(mockInstallAppsState.canInstallApps()).thenReturn(canInstall);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mockInstallAppsState);
        ReflectionHelpers.setField(mFragment, "mPackageName", mPackageName);

        mFragment.refreshUi();

        verify(mAlwaysAllowPref).checkEcmRestrictionAndSetDisabled(
                AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES, mPackageName, canInstall);
        verify(mAskEveryTimePref).checkEcmRestrictionAndSetDisabled(
                AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES, mPackageName, canInstall);
    }

    @Test
    @DisableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_userRestrictionsUnknownSources_disablesSwitchPreference() {
        // Mocks set up
        final ExternalSourcesDetails fragment = new ExternalSourcesDetails();
        final ContextWrapper context = RuntimeEnvironment.application;
        final UserManager userManager = context.getSystemService(UserManager.class);
        final ShadowUserManager shadowUserManager = Shadow.extract(userManager);

        ReflectionHelpers.setField(fragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(fragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        ReflectionHelpers.setField(fragment, "mUserManager", userManager);
        ReflectionHelpers.setField(mSwitchPref, "mHelper", mHelper);

        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(fragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        // Test restriction set up
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, true);
        doAnswer((answer) -> {
            when(mSwitchPref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mSwitchPref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES);

        // Code execution
        assertThat(fragment.refreshUi()).isTrue();

        // Assertions
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(mSwitchPref.isDisabledByAdmin()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_userRestrictionsUnknownSources_disablesPreferences_flagEnabled() {
        // Mocks set up
        final ExternalSourcesDetails fragment = new ExternalSourcesDetails();
        final ContextWrapper context = RuntimeEnvironment.application;
        final UserManager userManager = context.getSystemService(UserManager.class);
        final ShadowUserManager shadowUserManager = Shadow.extract(userManager);

        ReflectionHelpers.setField(fragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(fragment, "mAlwaysAllowPref", mAlwaysAllowPref);
        ReflectionHelpers.setField(fragment, "mAskEveryTimePref", mAskEveryTimePref);
        ReflectionHelpers.setField(fragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        ReflectionHelpers.setField(fragment, "mUserManager", userManager);
        ReflectionHelpers.setField(mSwitchPref, "mHelper", mHelper);
        ReflectionHelpers.setField(mAlwaysAllowPref, "mHelper", mHelper);
        ReflectionHelpers.setField(mAskEveryTimePref, "mHelper", mHelper);

        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(fragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        // Test restriction set up
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, true);
        doAnswer((answer) -> {
            when(mAlwaysAllowPref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mAlwaysAllowPref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES);
        doAnswer((answer) -> {
            when(mAskEveryTimePref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mAskEveryTimePref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES);

        // Code execution
        assertThat(fragment.refreshUi()).isTrue();

        // Assertions
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(mAlwaysAllowPref.isDisabledByAdmin()).isTrue();
        assertThat(mAskEveryTimePref.isDisabledByAdmin()).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_userRestrictionsUnknownSourcesGlobally_disablesSwitchPreference() {
        // Mocks set up
        final ExternalSourcesDetails fragment = new ExternalSourcesDetails();
        final ContextWrapper context = RuntimeEnvironment.application;
        final UserManager userManager = context.getSystemService(UserManager.class);
        final ShadowUserManager shadowUserManager = Shadow.extract(userManager);

        ReflectionHelpers.setField(fragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(fragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        ReflectionHelpers.setField(fragment, "mUserManager", userManager);
        ReflectionHelpers.setField(mSwitchPref, "mHelper", mHelper);

        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(fragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        // Test restriction set up
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY, true);
        doAnswer((answer) -> {
            when(mSwitchPref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mSwitchPref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);

        // Code execution
        assertThat(fragment.refreshUi()).isTrue();

        // Assertions
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(mSwitchPref.isDisabledByAdmin()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_userRestrictionsUnknownSourcesGlobally_disablesPreferences_flagEnabled() {
        // Mocks set up
        final ExternalSourcesDetails fragment = new ExternalSourcesDetails();
        final ContextWrapper context = RuntimeEnvironment.application;
        final UserManager userManager = context.getSystemService(UserManager.class);
        final ShadowUserManager shadowUserManager = Shadow.extract(userManager);

        ReflectionHelpers.setField(fragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(fragment, "mAlwaysAllowPref", mAlwaysAllowPref);
        ReflectionHelpers.setField(fragment, "mAskEveryTimePref", mAskEveryTimePref);
        ReflectionHelpers.setField(fragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        ReflectionHelpers.setField(fragment, "mUserManager", userManager);
        ReflectionHelpers.setField(mSwitchPref, "mHelper", mHelper);
        ReflectionHelpers.setField(mAlwaysAllowPref, "mHelper", mHelper);
        ReflectionHelpers.setField(mAskEveryTimePref, "mHelper", mHelper);

        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(fragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        // Test restriction set up
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY, true);
        doAnswer((answer) -> {
            when(mAlwaysAllowPref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mAlwaysAllowPref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);
        doAnswer((answer) -> {
            when(mAskEveryTimePref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mAskEveryTimePref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);

        // Code execution
        assertThat(fragment.refreshUi()).isTrue();

        // Assertions
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(mAlwaysAllowPref.isDisabledByAdmin()).isTrue();
        assertThat(mAskEveryTimePref.isDisabledByAdmin()).isTrue();
    }

    @Test
    @DisableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_bothUnknownSourcesUserRestrictions_disableSwitchPreference() {
        // Mocks set up
        final ExternalSourcesDetails fragment = new ExternalSourcesDetails();
        final ContextWrapper context = RuntimeEnvironment.application;
        final UserManager userManager = context.getSystemService(UserManager.class);
        final ShadowUserManager shadowUserManager = Shadow.extract(userManager);

        ReflectionHelpers.setField(fragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(fragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        ReflectionHelpers.setField(fragment, "mUserManager", userManager);
        ReflectionHelpers.setField(mSwitchPref, "mHelper", mHelper);

        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(fragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        // Test restriction set up
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY, true);
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, true);
        doAnswer((answer) -> {
            when(mSwitchPref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mSwitchPref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);

        // Code execution
        assertThat(fragment.refreshUi()).isTrue();

        // Assertions
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(mSwitchPref.isDisabledByAdmin()).isTrue();
    }

    @Test
    @EnableFlags(Flags.FLAG_USE_THREE_BUTTON_SIDELOADING_APP_SCREEN)
    public void refreshUi_bothUnknownSourcesUserRestrictions_disablePreferences_flagEnabled() {
        // Mocks set up
        final ExternalSourcesDetails fragment = new ExternalSourcesDetails();
        final ContextWrapper context = RuntimeEnvironment.application;
        final UserManager userManager = context.getSystemService(UserManager.class);
        final ShadowUserManager shadowUserManager = Shadow.extract(userManager);

        ReflectionHelpers.setField(fragment, "mSwitchPref", mSwitchPref);
        ReflectionHelpers.setField(fragment, "mAlwaysAllowPref", mAlwaysAllowPref);
        ReflectionHelpers.setField(fragment, "mAskEveryTimePref", mAskEveryTimePref);
        ReflectionHelpers.setField(fragment, "mPackageInfo", mPackageInfo);
        mPackageInfo.applicationInfo = new ApplicationInfo();
        ReflectionHelpers.setField(fragment, "mUserManager", userManager);
        ReflectionHelpers.setField(mSwitchPref, "mHelper", mHelper);
        ReflectionHelpers.setField(mAlwaysAllowPref, "mHelper", mHelper);
        ReflectionHelpers.setField(mAskEveryTimePref, "mHelper", mHelper);

        final AppStateInstallAppsBridge appBridge = mock(AppStateInstallAppsBridge.class);
        ReflectionHelpers.setField(fragment, "mAppBridge", appBridge);
        when(appBridge.createInstallAppsStateFor(nullable(String.class), anyInt()))
                .thenReturn(mock(InstallAppsState.class));

        // Test restriction set up
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY, true);
        shadowUserManager.setUserRestriction(UserHandle.of(UserHandle.myUserId()),
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, true);
        doAnswer((answer) -> {
            when(mAlwaysAllowPref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mAlwaysAllowPref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);
        doAnswer((answer) -> {
            when(mAskEveryTimePref.isDisabledByAdmin()).thenReturn(true);
            return null;
        }).when(mAskEveryTimePref).checkRestrictionAndSetDisabled(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY);

        // Code execution
        assertThat(fragment.refreshUi()).isTrue();

        // Assertions
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(userManager.hasUserRestriction(
                UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
                UserHandle.of(UserHandle.myUserId()))).isTrue();
        assertThat(mAlwaysAllowPref.isDisabledByAdmin()).isTrue();
        assertThat(mAskEveryTimePref.isDisabledByAdmin()).isTrue();
    }

    @Test
    public void getPreferenceSummary_baseRestricted_disabledString() {
        when(mUserManager.hasBaseUserRestriction(DISALLOW_INSTALL_UNKNOWN_SOURCES, mUserHandle))
                .thenReturn(true);
        when(mContext.getString(com.android.settingslib.R.string.disabled)).thenReturn("disabled");

        CharSequence summary = ExternalSourcesDetails.getPreferenceSummary(mContext, mAppEntry);

        assertEquals("disabled", summary.toString());
    }

    @Test
    public void getPreferenceSummary_restrictedOnUser_adminString() {
        when(mUserManager.hasUserRestrictionForUser(DISALLOW_INSTALL_UNKNOWN_SOURCES, mUserHandle))
                .thenReturn(true);
        when(mContext
                .getString(com.android.settingslib.widget.restricted.R.string.disabled_by_admin))
                .thenReturn("disabled_by_admin");

        CharSequence summary = ExternalSourcesDetails.getPreferenceSummary(mContext, mAppEntry);

        assertEquals("disabled_by_admin", summary.toString());
    }

    @Test
    public void getPreferenceSummary_restrictedGloballyByAdmin_adminString() {
        final EnforcingAdmin nonAdvancedProtectionEnforcingAdmin = new EnforcingAdmin("test.pkg",
                UnknownAuthority.UNKNOWN_AUTHORITY, mUserHandle, new ComponentName("", ""));

        when(mDevicePolicyManager.getEnforcingAdmin(mUserHandle.getIdentifier(),
                DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)).thenReturn(
                        nonAdvancedProtectionEnforcingAdmin);
        when(mUserManager.hasUserRestrictionForUser(DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                mUserHandle)).thenReturn(true);
        when(mContext
                .getString(com.android.settingslib.widget.restricted.R.string.disabled_by_admin))
                .thenReturn("disabled_by_admin");

        CharSequence summary = ExternalSourcesDetails.getPreferenceSummary(mContext, mAppEntry);

        assertEquals("disabled_by_admin", summary.toString());
    }

    @Test
    public void getPreferenceSummary_restrictedGloballyByAdvancedProtection_disabledString() {
        final EnforcingAdmin advancedProtectionEnforcingAdmin = new EnforcingAdmin("test.pkg",
                new SystemAuthority(ADVANCED_PROTECTION_SYSTEM_ENTITY), mUserHandle,
                new ComponentName("", ""));

        when(mDevicePolicyManager.getEnforcingAdmin(mUserHandle.getIdentifier(),
                DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)).thenReturn(
                        advancedProtectionEnforcingAdmin);
        when(mUserManager.hasUserRestrictionForUser(DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY,
                mUserHandle)).thenReturn(true);
        when(mContext.getString(com.android.settingslib.R.string.disabled)).thenReturn("disabled");

        CharSequence summary = ExternalSourcesDetails.getPreferenceSummary(mContext, mAppEntry);

        assertEquals("disabled", summary.toString());
    }
}
