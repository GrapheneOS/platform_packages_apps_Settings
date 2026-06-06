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
package com.android.settings.testutils.shadow;

import static android.app.admin.DpcAuthority.DPC_AUTHORITY;

import android.annotation.NonNull;
import android.annotation.UserIdInt;
import android.app.admin.DevicePolicyManager;
import android.app.admin.EnforcingAdmin;
import android.app.admin.PolicyEnforcementInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;

import com.android.internal.util.ArrayUtils;
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;
import com.android.settingslib.RestrictedLockUtilsInternal;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Resetter;

import java.util.List;

/**
 * Shadow of {@link RestrictedLockUtilsInternal} to allow testing restricted states.
 */
@Implements(RestrictedLockUtilsInternal.class)
public class ShadowRestrictedLockUtilsInternal {

    private static boolean sHasBaseRestriction;
    private static boolean sIsRestrictedByAdmin;
    private static boolean sHasSystemFeature;
    private static boolean sMaximumTimeToLockIsSet;
    private static boolean sMteOverridden;
    private static String[] sRestrictedPkgs;
    private static DevicePolicyManager sDevicePolicyManager;
    private static String[] sDisabledTypes;
    private static int sKeyguardDisabledFeatures;
    private static String[] sEcmRestrictedPkgs;
    private static boolean sAccessibilityServiceRestricted;
    private static EnforcedAdmin sUninstallBlockedAdmin;
    private static PolicyEnforcementInfo sUninstallBlockedPolicy;

    /**
     * Resets the shadow state.
     */
    @Resetter
    public static void reset() {
        sHasBaseRestriction = false;
        sIsRestrictedByAdmin = false;
        sRestrictedPkgs = null;
        sKeyguardDisabledFeatures = 0;
        sDisabledTypes = new String[0];
        sMaximumTimeToLockIsSet = false;
        sMteOverridden = false;
        sEcmRestrictedPkgs = new String[0];
        sAccessibilityServiceRestricted = false;
        sUninstallBlockedAdmin = null;
        sUninstallBlockedPolicy = null;
    }

    @Implementation
    protected static EnforcedAdmin checkIfMeteredDataUsageUserControlDisabled(Context context,
            String packageName, int userId) {
        if (sIsRestrictedByAdmin) {
            return new EnforcedAdmin();
        }
        if (ArrayUtils.contains(sRestrictedPkgs, packageName)) {
            return new EnforcedAdmin();
        }
        return null;
    }

    @Implementation
    protected static EnforcedAdmin checkIfAccountManagementDisabled(Context context,
            String accountType, int userId) {
        if (accountType == null) {
            return null;
        }
        if (!sHasSystemFeature || sDevicePolicyManager == null) {
            return null;
        }
        boolean isAccountTypeDisabled = false;
        if (ArrayUtils.contains(sDisabledTypes, accountType)) {
            isAccountTypeDisabled = true;
        }
        if (!isAccountTypeDisabled) {
            return null;
        }
        return new EnforcedAdmin();
    }

    @Implementation
    protected static EnforcedAdmin checkIfKeyguardFeaturesDisabled(Context context,
            int features, final @UserIdInt int userId) {
        return (sKeyguardDisabledFeatures & features) == 0 ? null : new EnforcedAdmin();
    }

    @Implementation
    protected static PolicyEnforcementInfo getEnforcingAdminsForKeyguardFeatures(Context context,
            int features, final @UserIdInt int userId) {
        return (sKeyguardDisabledFeatures & features) == 0 ? null : new PolicyEnforcementInfo(
                List.of(new EnforcingAdmin("test", DPC_AUTHORITY, UserHandle.of(userId),
                        new ComponentName("test", "test.class"))));
    }

    @Implementation
    protected static boolean hasBaseUserRestriction(Context context,
            String userRestriction, int userId) {
        return sHasBaseRestriction;
    }

    @Implementation
    protected static EnforcedAdmin checkIfRestrictionEnforced(Context context,
            String userRestriction, int userId) {
        return sIsRestrictedByAdmin ? new EnforcedAdmin() : null;
    }

    @Implementation
    protected static EnforcedAdmin checkIfMaximumTimeToLockIsSet(Context context) {
        return sMaximumTimeToLockIsSet ? new EnforcedAdmin() : null;
    }

    @Implementation
    public static EnforcedAdmin checkIfMteIsDisabled(Context context) {
        return sMteOverridden ? new EnforcedAdmin() : null;
    }

    /**
     * Shadow of {@link RestrictedLockUtilsInternal#checkIfAccessibilityServiceDisallowed}.
     */
    @Implementation
    public static EnforcedAdmin checkIfAccessibilityServiceDisallowed(Context context,
            String packageName, int userId) {
        return sAccessibilityServiceRestricted ? new EnforcedAdmin() : null;
    }

    /**
     * Shadow of {@link RestrictedLockUtilsInternal#checkIfRequiresEnhancedConfirmation}.
     */
    @Implementation
    public static Intent checkIfRequiresEnhancedConfirmation(@NonNull Context context,
            @NonNull String settingIdentifier, @NonNull String packageName) {
        if (ArrayUtils.contains(sEcmRestrictedPkgs, packageName)) {
            return new Intent();
        }

        return null;
    }

    /**
     * Shadow of {@link RestrictedLockUtilsInternal#isEnhancedConfirmationRestricted}.
     */
    @Implementation
    public static boolean isEnhancedConfirmationRestricted(@NonNull Context context,
            @NonNull String settingIdentifier, @NonNull String packageName) {
        if (ArrayUtils.contains(sEcmRestrictedPkgs, packageName)) {
            return true;
        }
        return false;
    }

    /**
     * Sets whether accessibility services are restricted.
     */
    public static void setAccessibilityServiceRestricted(boolean restricted) {
        sAccessibilityServiceRestricted = restricted;
    }

    /**
     * Sets whether the device is restricted by an admin.
     */
    public static void setRestrictedByAdmin(boolean restricted) {
        sIsRestrictedByAdmin = restricted;
    }

    /**
     * Sets whether the user has a base restriction.
     */
    public static void setHasBaseRestriction(boolean hasBaseRestriction) {
        sHasBaseRestriction = hasBaseRestriction;
    }

    /**
     * Sets the list of packages restricted by ECM.
     */
    public static void setEcmRestrictedPkgs(String... pkgs) {
        sEcmRestrictedPkgs = pkgs;
    }

    /**
     * Sets the list of restricted packages.
     */
    public static void setRestrictedPkgs(String... pkgs) {
        sRestrictedPkgs = pkgs;
    }

    /**
     * Sets whether the device has a specific system feature.
     */
    public static void setHasSystemFeature(boolean hasSystemFeature) {
        sHasSystemFeature = hasSystemFeature;
    }

    /**
     * Sets the DevicePolicyManager instance.
     */
    public static void setDevicePolicyManager(DevicePolicyManager dpm) {
        sDevicePolicyManager = dpm;
    }

    /**
     * Sets the list of disabled account types.
     */
    public static void setDisabledTypes(String[] disabledTypes) {
        sDisabledTypes = disabledTypes;
    }

    /**
     * Clears the list of disabled account types.
     */
    public static void clearDisabledTypes() {
        sDisabledTypes = new String[0];
    }

    /**
     * Sets the keyguard disabled features.
     */
    public static void setKeyguardDisabledFeatures(int features) {
        sKeyguardDisabledFeatures = features;
    }

    /**
     * Sets whether the maximum time to lock is set.
     */
    public static void setMaximumTimeToLockIsSet(boolean isSet) {
        sMaximumTimeToLockIsSet = isSet;
    }

    /**
     * Sets whether MTE is disabled.
     */
    public static void setMteIsDisabled(boolean isSet) {
        sMteOverridden = isSet;
    }

    @Implementation
    protected static EnforcedAdmin checkIfUninstallBlocked(Context context,
            String packageName, int userId) {
        return sUninstallBlockedAdmin;
    }

    @Implementation
    protected static PolicyEnforcementInfo checkIfUninstallBlockedByAdminOrSystem(Context context,
            String packageName, int userId) {
        return sUninstallBlockedPolicy;
    }

    public static void setUninstallBlockedAdmin(EnforcedAdmin admin) {
        sUninstallBlockedAdmin = admin;
    }

    public static void setUninstallBlockedPolicy(PolicyEnforcementInfo policy) {
        sUninstallBlockedPolicy = policy;
    }
}
