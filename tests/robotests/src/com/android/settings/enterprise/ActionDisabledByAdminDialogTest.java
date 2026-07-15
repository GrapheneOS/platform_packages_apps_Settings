/*
 * Copyright (C) 2018 The Android Open Source Project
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

package com.android.settings.enterprise;

import static android.content.Intent.FLAG_ACTIVITY_NEW_TASK;
import static android.provider.Settings.ACTION_SHOW_ADMIN_SUPPORT_DETAILS;
import static android.provider.Settings.ACTION_SHOW_SUSPENDED_PACKAGE_ADMIN_SUPPORT_DETAILS;
import static android.security.advancedprotection.AdvancedProtectionManager.ACTION_SHOW_ADVANCED_PROTECTION_SUPPORT_DIALOG;
import static android.security.advancedprotection.AdvancedProtectionManager.ADVANCED_PROTECTION_SYSTEM_ENTITY;
import static android.security.advancedprotection.AdvancedProtectionManager.EXTRA_SUPPORT_DIALOG_FEATURE;
import static android.security.advancedprotection.AdvancedProtectionManager.EXTRA_SUPPORT_DIALOG_TYPE;
import static android.security.advancedprotection.AdvancedProtectionManager.FEATURE_ID_DISALLOW_INSTALL_UNKNOWN_SOURCES;
import static android.security.advancedprotection.AdvancedProtectionManager.SUPPORT_DIALOG_TYPE_UNKNOWN;

import static com.android.settings.testutils.DevicePolicyUtils.DPC_ADMIN;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import android.app.admin.Authority;
import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.DpcAuthority;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.app.admin.SystemAuthority;
import android.app.admin.UnknownAuthority;
import android.app.admin.flags.Flags;
import android.content.ComponentName;
import android.content.Intent;
import android.os.UserHandle;
import android.os.UserManager;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.annotations.RequiresFlagsDisabled;
import android.platform.test.annotations.RequiresFlagsEnabled;
import android.platform.test.flag.junit.CheckFlagsRule;
import android.platform.test.flag.junit.DeviceFlagsValueProvider;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;

import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ActionDisabledByAdminDialogTest {
    @Rule
    public final CheckFlagsRule mCheckFlagsRule = DeviceFlagsValueProvider.createCheckFlagsRule();

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private DevicePolicyManager mDevicePolicyManager;

    @Mock
    private UserManager mUserManager;

    private ActionDisabledByAdminDialog mDialog;
    private final ComponentName mAdminComponent = new ComponentName("admin", "adminclass");

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mDialog = spy(new ActionDisabledByAdminDialog());
        doReturn(mDevicePolicyManager).when(mDialog).getSystemService(DevicePolicyManager.class);
        doReturn(mUserManager).when(mDialog).getSystemService(UserManager.class);
    }

    @Test
    public void testGetAdminDetailsFromIntent() {
        final int userId = 123;
        final EnforcedAdmin expectedAdmin = new EnforcedAdmin(mAdminComponent, UserHandle.of(
                userId));

        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, mAdminComponent);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);
        assertEquals(expectedAdmin, mDialog.getAdminDetailsFromIntent(intent));
    }

    @Test
    public void testGetAdminDetailsFromNullIntent() {
        final int userId = UserHandle.myUserId();
        final EnforcedAdmin expectedAdmin = new EnforcedAdmin(null, UserHandle.of(userId));

        assertEquals(expectedAdmin, mDialog.getAdminDetailsFromIntent(null));
    }

    // TODO(b/414733570): When the flag is fully rolled out and ready for clean-up, use the
    // testcase with the feature flag enabled instead.
    @RequiresFlagsDisabled(Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @EnableFlags(Flags.FLAG_ENFORCING_ADMIN_EXTRA_ENABLED)
    @Test
    public void testGetEnforcingAdmin() {
        final int userId = 123;
        final String restriction = "someRestriction";
        final EnforcingAdmin expectedAdmin =
                new EnforcingAdmin("test.pkg", new UnknownAuthority(), UserHandle.of(userId));
        when(mDevicePolicyManager.getEnforcingAdmin(userId, restriction)).thenReturn(expectedAdmin);

        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);
        intent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, restriction);

        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    // TODO(b/414733570): When the flag is fully rolled out and ready for clean-up, use the
    // testcase with the feature flag enabled instead.
    @RequiresFlagsDisabled(Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @EnableFlags(Flags.FLAG_ENFORCING_ADMIN_EXTRA_ENABLED)
    @Test
    public void testGetEnforcingAdmin_withExtraUser() {
        final int userId = 123;
        final UserHandle userHandle = UserHandle.of(userId);
        final String restriction = "someRestriction";
        final EnforcingAdmin expectedAdmin =
                new EnforcingAdmin("test.pkg", new UnknownAuthority(), userHandle);
        when(mDevicePolicyManager.getEnforcingAdmin(userId, restriction)).thenReturn(expectedAdmin);

        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER, userHandle);
        intent.putExtra(Intent.EXTRA_USER_ID, 456);
        intent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, restriction);

        // Verify EXTRA_USER should take precedence.
        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @EnableFlags({Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            Flags.FLAG_ENFORCING_ADMIN_EXTRA_ENABLED})
    @Test
    public void testGetEnforcingAdmin_dpmPolicyTransparencyRefactorEnabled_intentWithoutAdminExtra() {
        final int userId = 123;
        final String restriction = "someRestriction";
        final EnforcingAdmin expectedAdmin = new EnforcingAdmin("test.pkg", new UnknownAuthority(),
                UserHandle.of(userId));
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(expectedAdmin));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.getIdentifierForUserRestriction(restriction),
                userId)).thenReturn(policyEnforcementInfo);
        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);
        intent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, restriction);

        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @EnableFlags({Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED,
            Flags.FLAG_ENFORCING_ADMIN_EXTRA_ENABLED})
    @Test
    public void testGetEnforcingAdmin_dpmPolicyTransparencyRefactorEnabled_policyIdentifierRestriction() {
        final int userId = 123;
        final String restriction = DevicePolicyIdentifiers.MAX_TIME_TO_LOCK_POLICY;
        final EnforcingAdmin expectedAdmin = new EnforcingAdmin("test.pkg", new UnknownAuthority(),
                UserHandle.of(userId));
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(expectedAdmin));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.getIdentifierForUserRestriction(restriction),
                userId)).thenThrow(new IllegalArgumentException());
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                restriction, userId)).thenReturn(policyEnforcementInfo);
        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);
        intent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, restriction);
        intent.putExtra(DevicePolicyManager.EXTRA_ENFORCING_ADMIN, expectedAdmin);

        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @Test
    public void testGetEnforcingAdmin_fromNullRestriction_isNull() {
        assertEquals(null,
                mDialog.getEnforcingAdmin(new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS)));
    }

    @RequiresFlagsEnabled(Flags.FLAG_ENFORCING_ADMIN_EXTRA_ENABLED)
    @Test
    public void testGetEnforcingAdmin_enforcingAdminExtraEnabled() {
        final EnforcingAdmin expectedAdmin = new EnforcingAdmin("test.pkg", new UnknownAuthority(),
                UserHandle.CURRENT_OR_SELF);
        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(DevicePolicyManager.EXTRA_ENFORCING_ADMIN, expectedAdmin);

        verifyNoMoreInteractions(mDevicePolicyManager);
        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @EnableFlags({Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    @Test
    public void testGetEnforcingAdmin_appsSuspendedDialog_appSuspendedOnCurrentUser() {
        final int userId = 123;
        final EnforcingAdmin expectedAdmin = DPC_ADMIN;
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(expectedAdmin));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PACKAGES_SUSPENDED_POLICY,
                userId)).thenReturn(policyEnforcementInfo);
        final Intent intent = new Intent(ACTION_SHOW_SUSPENDED_PACKAGE_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);

        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @EnableFlags({Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    @Test
    public void testGetEnforcingAdmin_appsSuspendedDialog_appSuspendedOnParentUserByProfile() {
        final int userId = 123;
        final int parentUserId = 456;
        when(mUserManager.getProfileParent(UserHandle.of(userId))).thenReturn(
                UserHandle.of(parentUserId));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PACKAGES_SUSPENDED_POLICY,
                userId)).thenReturn(new PolicyEnforcementInfo(Collections.emptyList()));
        final EnforcingAdmin expectedAdmin = DPC_ADMIN;
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(expectedAdmin));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PERSONAL_APPS_SUSPENDED_POLICY, parentUserId)).thenReturn(
                policyEnforcementInfo);
        final Intent intent = new Intent(ACTION_SHOW_SUSPENDED_PACKAGE_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);

        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @EnableFlags({Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED})
    @Test
    public void testGetEnforcingAdmin_appsSuspendedDialog_appSuspendedOnParentUser() {
        final int userId = 123;
        // The user is not a profile.
        when(mUserManager.getProfileParent(UserHandle.of(userId))).thenReturn(null);
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PACKAGES_SUSPENDED_POLICY,
                userId)).thenReturn(new PolicyEnforcementInfo(Collections.emptyList()));
        final EnforcingAdmin expectedAdmin = DPC_ADMIN;
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(expectedAdmin));
        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.PERSONAL_APPS_SUSPENDED_POLICY, userId)).thenReturn(
                policyEnforcementInfo);
        final Intent intent = new Intent(ACTION_SHOW_SUSPENDED_PACKAGE_ADMIN_SUPPORT_DETAILS);
        intent.putExtra(Intent.EXTRA_USER_ID, userId);

        assertEquals(expectedAdmin, mDialog.getEnforcingAdmin(intent));
    }

    @Test
    public void testGetRestrictionFromIntent() {
        final String restriction = "someRestriction";
        final Intent intent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);

        intent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, restriction);
        assertEquals(restriction, mDialog.getRestrictionFromIntent(intent));
    }

    @Test
    public void testGetRestrictionFromNullIntent() {
        assertEquals(null, mDialog.getRestrictionFromIntent(null));
    }

    // TODO(b/414733570): When the flag is fully rolled out and ready for clean-up, use the
    //  testcase with the feature flag enabled instead and delete this one.
    @RequiresFlagsDisabled(Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @Test
    public void testGetAdminDetailsFromIntent_nullComponent_advancedProtection_launchesNewDialog() {
        final int userId = UserHandle.myUserId();
        final Authority advancedProtectionAuthority = new SystemAuthority(
                ADVANCED_PROTECTION_SYSTEM_ENTITY);
        final EnforcingAdmin advancedProtectionEnforcingAdmin = new EnforcingAdmin("test.pkg",
                advancedProtectionAuthority, UserHandle.of(userId), mAdminComponent);
        final String userRestriction = UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY;

        final Intent dialogIntent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        dialogIntent.putExtra(Intent.EXTRA_USER_ID, userId);
        dialogIntent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, userRestriction);

        when(mDevicePolicyManager.getEnforcingAdmin(userId, userRestriction))
                .thenReturn(advancedProtectionEnforcingAdmin);
        doNothing().when(mDialog).startActivityAsUser(any(), eq(UserHandle.of(userId)));

        mDialog.getAdminDetailsFromIntent(dialogIntent);

        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(mDialog).startActivityAsUser(intentCaptor.capture(), eq(UserHandle.of(userId)));
        assertTrue(mDialog.isFinishing());

        Intent launchedIntent = intentCaptor.getValue();
        assertEquals("Intent action is incorrect", ACTION_SHOW_ADVANCED_PROTECTION_SUPPORT_DIALOG,
                launchedIntent.getAction());
        assertEquals("Feature ID extra is incorrect", FEATURE_ID_DISALLOW_INSTALL_UNKNOWN_SOURCES,
                launchedIntent.getIntExtra(EXTRA_SUPPORT_DIALOG_FEATURE, -1));
        assertEquals("Type is incorrect", SUPPORT_DIALOG_TYPE_UNKNOWN,
                launchedIntent.getIntExtra(EXTRA_SUPPORT_DIALOG_TYPE, -1));
        assertEquals(FLAG_ACTIVITY_NEW_TASK, launchedIntent.getFlags());
    }

    @EnableFlags(Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @Test
    public void testGetAdminDetailsFromIntent_policyTransparencyEnabled_aapm_launchesNewDialog() {
        final int userId = UserHandle.myUserId();
        final Authority advancedProtectionAuthority = new SystemAuthority(
                ADVANCED_PROTECTION_SYSTEM_ENTITY);
        final EnforcingAdmin advancedProtectionEnforcingAdmin = new EnforcingAdmin("test.pkg",
                advancedProtectionAuthority, UserHandle.of(userId), mAdminComponent);
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(advancedProtectionEnforcingAdmin));
        final String userRestriction = UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY;

        final Intent dialogIntent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        dialogIntent.putExtra(Intent.EXTRA_USER_ID, userId);
        dialogIntent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, userRestriction);

        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.getIdentifierForUserRestriction(userRestriction),
                userId))
                .thenReturn(policyEnforcementInfo);
        doNothing().when(mDialog).startActivityAsUser(any(), eq(UserHandle.of(userId)));

        mDialog.getAdminDetailsFromIntent(dialogIntent);

        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(mDialog).startActivityAsUser(intentCaptor.capture(), eq(UserHandle.of(userId)));
        assertTrue(mDialog.isFinishing());

        Intent launchedIntent = intentCaptor.getValue();
        assertEquals("Intent action is incorrect", ACTION_SHOW_ADVANCED_PROTECTION_SUPPORT_DIALOG,
                launchedIntent.getAction());
        assertEquals("Feature ID extra is incorrect", FEATURE_ID_DISALLOW_INSTALL_UNKNOWN_SOURCES,
                launchedIntent.getIntExtra(EXTRA_SUPPORT_DIALOG_FEATURE, -1));
        assertEquals("Type is incorrect", SUPPORT_DIALOG_TYPE_UNKNOWN,
                launchedIntent.getIntExtra(EXTRA_SUPPORT_DIALOG_TYPE, -1));
        assertEquals(FLAG_ACTIVITY_NEW_TASK, launchedIntent.getFlags());
    }

    @EnableFlags(Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @Test
    public void testGetAdminDetailsFromIntent_policyTransparencyRefactorEnabled_dpcAdmin() {
        final int userId = UserHandle.myUserId();
        final Authority advancedProtectionAuthority = new SystemAuthority(
                ADVANCED_PROTECTION_SYSTEM_ENTITY);
        final EnforcingAdmin advancedProtectionEnforcingAdmin = new EnforcingAdmin("test.pkg",
                advancedProtectionAuthority, UserHandle.of(userId), mAdminComponent);
        final ComponentName dpcAdminComponent = new ComponentName("dpc-admin", "dpc-adminclass");
        final EnforcingAdmin dpcAdmin = new EnforcingAdmin("test.dpc.package",
                DpcAuthority.DPC_AUTHORITY, UserHandle.of(userId), dpcAdminComponent);
        final PolicyEnforcementInfo policyEnforcementInfo = new PolicyEnforcementInfo(
                List.of(dpcAdmin, advancedProtectionEnforcingAdmin));
        final String userRestriction = UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY;

        final Intent dialogIntent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        dialogIntent.putExtra(Intent.EXTRA_USER_ID, userId);
        dialogIntent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, userRestriction);

        when(mDevicePolicyManager.getEnforcingAdminsForPolicy(
                DevicePolicyIdentifiers.getIdentifierForUserRestriction(userRestriction),
                userId))
                .thenReturn(policyEnforcementInfo);

        EnforcedAdmin admin = mDialog.getAdminDetailsFromIntent(dialogIntent);
        assertEquals(dpcAdminComponent, admin.component);
        // Advanced protection dialog should not be launched.
        verify(mDialog, never()).startActivityAsUser(any(), any());
    }

    // TODO(b/414733570): When the flag is fully rolled out and ready for clean-up, use the
    //  testcase with the feature flag enabled instead.
    @RequiresFlagsDisabled(Flags.FLAG_POLICY_TRANSPARENCY_REFACTOR_ENABLED)
    @Test
    public void testGetAdminDetailsFromIntent_nullComponent_notAdvancedProtection_retrievesAdmin() {
        final int userId = UserHandle.myUserId();
        final EnforcingAdmin nonAdvancedProtectionEnforcingAdmin = new EnforcingAdmin("test.pkg",
                UnknownAuthority.UNKNOWN_AUTHORITY, UserHandle.of(userId), mAdminComponent);
        final String userRestriction = UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY;

        final Intent dialogIntent = new Intent(ACTION_SHOW_ADMIN_SUPPORT_DETAILS);
        dialogIntent.putExtra(Intent.EXTRA_USER_ID, userId);
        dialogIntent.putExtra(DevicePolicyManager.EXTRA_RESTRICTION, userRestriction);

        when(mDevicePolicyManager.getEnforcingAdmin(userId, userRestriction))
                .thenReturn(nonAdvancedProtectionEnforcingAdmin);

        EnforcedAdmin admin = mDialog.getAdminDetailsFromIntent(dialogIntent);
        assertEquals(mAdminComponent, admin.component);
    }
}
