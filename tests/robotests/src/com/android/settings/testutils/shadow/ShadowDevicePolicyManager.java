/*
 * Copyright (C) 2023 The Android Open Source Project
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

import static android.app.admin.DevicePolicyManager.PASSWORD_QUALITY_UNSPECIFIED;
import static android.os.Build.VERSION_CODES.O;
import static android.os.Build.VERSION_CODES.Q;

import android.annotation.UserIdInt;
import android.app.admin.DevicePolicyIdentifiers;
import android.app.admin.DevicePolicyManager;
import android.app.admin.IDevicePolicyManager;
import android.app.admin.LockTaskPolicy;
import android.app.admin.ManagedSubscriptionsPolicy;
import android.app.admin.PasswordMetrics;
import android.app.admin.PasswordPolicy;
import android.app.admin.PolicyEnforcementInfo;
import android.app.admin.PolicyIdentifier;
import android.content.ComponentName;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.test.core.app.ApplicationProvider;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Implements(DevicePolicyManager.class)
public class ShadowDevicePolicyManager extends org.robolectric.shadows.ShadowDevicePolicyManager {

    private static final PolicyEnforcementInfo EMPTY_POLICY_ENFORCEMENT_INFO =
            new PolicyEnforcementInfo(Collections.emptyList());

    private final Map<Integer, Long> mProfileTimeouts = new HashMap<>();
    private boolean mIsFinancedDevice;
    private Map<Integer, CharSequence> mSupportMessagesMap = new HashMap<>();
    private boolean mIsAdminActiveAsUser = false;
    private ManagedSubscriptionsPolicy mManagedSubscriptionsPolicy;
    private int mDeviceOwnerUserId = -1;
    private int mPasswordMinQuality = PASSWORD_QUALITY_UNSPECIFIED;
    private int mPasswordMinLength = 0;
    private int mPasswordMinSymbols = 0;
    private Set<String> mCrossProfileCalendarPackages = Collections.emptySet();
    private static final Map<Integer, ComponentName> sProfileOwners = new HashMap<>();
    private static final Map<ComponentName, Integer> sLockTaskFeatures = new HashMap<>();

    private List<String> mPermittedAccessibilityServices = null;

    private Map<String, PolicyEnforcementInfo> mPolicyEnforcementInfoMap = new HashMap<>();

    @Implementation(minSdk = O)
    protected void __constructor__(Context context, IDevicePolicyManager service) {
        super.__constructor__(ApplicationProvider.getApplicationContext(), service);
    }

    public void setShortSupportMessageForUser(ComponentName admin, int userHandle, String message) {
        mSupportMessagesMap.put(Objects.hash(admin, userHandle), message);
    }

    @Implementation
    protected @Nullable CharSequence getShortSupportMessageForUser(@NonNull ComponentName admin,
            int userHandle) {
        return mSupportMessagesMap.get(Objects.hash(admin, userHandle));
    }

    @Implementation
    protected boolean isAdminActiveAsUser(@NonNull ComponentName admin, int userId) {
        return mIsAdminActiveAsUser;
    }

    @Implementation
    protected void setLockTaskFeatures(ComponentName admin, int flags) {
        sLockTaskFeatures.put(admin, flags);
    }

    @Implementation
    protected int getLockTaskFeatures(ComponentName admin) {
        return sLockTaskFeatures.getOrDefault(admin, 0);
    }

    @Implementation
    protected int getDeviceOwnerUserId() {
        return mDeviceOwnerUserId;
    }

    @Implementation
    protected long getMaximumTimeToLock(ComponentName admin, @UserIdInt int userHandle) {
        return mProfileTimeouts.getOrDefault(userHandle, 0L);
    }

    @Implementation
    protected ComponentName getDeviceOwnerComponentOnAnyUser() {
        try {
            // Test if super has it. If it doesn't, this will fail to compile.
            return super.getDeviceOwnerComponentOnAnyUser();
        } catch (NoSuchMethodError e) {
            return null;
        }
    }

    public void setIsAdminActiveAsUser(boolean active) {
        mIsAdminActiveAsUser = active;
    }

    public void setDeviceOwnerUserId(int id) {
        mDeviceOwnerUserId = id;
    }

    public void setMaximumTimeToLock(@UserIdInt int userHandle, Long timeout) {
        mProfileTimeouts.put(userHandle, timeout);
    }

    public void setDeviceOwnerComponentOnAnyUser(ComponentName admin) {
        setDeviceOwner(admin);
    }

    /** Sets the profile owner for a specific user ID. */
    public void setProfileOwnerAsUser(int userId, ComponentName admin) {
        sProfileOwners.put(userId, admin);
        setActiveAdmin(admin);
    }

    @Implementation
    @Nullable
    protected ComponentName getProfileOwnerAsUser(int userId) {
        return sProfileOwners.get(userId);
    }

    public void setIsFinancedDevice(boolean financed) {
        mIsFinancedDevice = financed;
    }

    public void setManagedSubscriptionsPolicy(ManagedSubscriptionsPolicy policy) {
        mManagedSubscriptionsPolicy = policy;
    }

    public boolean isFinancedDevice() {
        return mIsFinancedDevice;
    }

    @Implementation
    public PasswordMetrics getPasswordMinimumMetrics(int userHandle) {
        PasswordPolicy policy = new PasswordPolicy();
        policy.quality = mPasswordMinQuality;
        policy.length = mPasswordMinLength;
        policy.symbols = mPasswordMinSymbols;
        return policy.getMinMetrics();
    }

    @Implementation
    public ManagedSubscriptionsPolicy getManagedSubscriptionsPolicy() {
        return mManagedSubscriptionsPolicy;
    }

    public void setPasswordQuality(int quality) {
        mPasswordMinQuality = quality;
    }

    public void setPasswordMinimumLength(int length) {
        mPasswordMinLength = length;
    }

    public void setPasswordMinimumSymbols(int numOfSymbols) {
        mPasswordMinSymbols = numOfSymbols;
    }

    public void setPermittedAccessibilityServices(List<String> permittedAccessibilityServices) {
        mPermittedAccessibilityServices = permittedAccessibilityServices;
    }

    @Implementation
    @Nullable
    public List<String> getPermittedAccessibilityServices(int userId) {
        return mPermittedAccessibilityServices;
    }

    public static ShadowDevicePolicyManager getShadow() {
        return (ShadowDevicePolicyManager) Shadow.extract(
                ApplicationProvider.getApplicationContext()
                        .getSystemService(DevicePolicyManager.class));
    }

    // BEGIN-INTERNAL
    @Implementation(minSdk = Q)
    protected Set<String> getCrossProfileCalendarPackages() {
        return mCrossProfileCalendarPackages;
    }

    @Implementation(minSdk = Q)
    public void setCrossProfileCalendarPackages(ComponentName admin, Set<String> packageNames) {
        enforceProfileOwner(admin);
        mCrossProfileCalendarPackages = packageNames;
    }

    private void enforceProfileOwner(ComponentName admin) {
        if (!admin.equals(getProfileOwner())) {
            throw new SecurityException("[" + admin + "] is not a profile owner");
        }
    }

    /**
     * Sets the {@link PolicyEnforcementInfo} for a policy.
     */
    public void setPolicyEnforcementInfoForPolicy(String policy, PolicyEnforcementInfo info) {
        mPolicyEnforcementInfoMap.put(policy, info);
    }

    /**
     * Sets the {@link PolicyEnforcementInfo} for a user restriction.
     */
    public void setPolicyEnforcementInfoForUserRestriction(String userRestriction,
            PolicyEnforcementInfo info) {
        mPolicyEnforcementInfoMap.put(
                DevicePolicyIdentifiers.getIdentifierForUserRestriction(userRestriction), info);
    }

    /**
     * Returns the {@link PolicyEnforcementInfo} that's set by
     * {@link #setPolicyEnforcementInfoForPolicy} and
     * {@link #setPolicyEnforcementInfoForUserRestriction}.
     * If it's not set before, returns empty {@link PolicyEnforcementInfo}.
     */
    @Implementation
    public PolicyEnforcementInfo getEnforcingAdminsForPolicy(String policyIdentifier,
            int userHandle) {
        if (!mPolicyEnforcementInfoMap.containsKey(policyIdentifier)) {
            return EMPTY_POLICY_ENFORCEMENT_INFO;
        }
        return mPolicyEnforcementInfoMap.get(policyIdentifier);
    }

    @Implementation
    @Nullable
    protected <T> T getResolvedPerUserPolicy(@NonNull PolicyIdentifier<T> id) {
        if (id.getId().equals(DevicePolicyIdentifiers.LOCK_TASK_POLICY)) {
            ComponentName admin = getDeviceOwnerComponentOnAnyUser();
            if (admin == null) {
                admin = getProfileOwner();
            }
            if (admin == null && !sProfileOwners.isEmpty()) {
                admin = sProfileOwners.values().iterator().next();
            }
            if (admin != null) {
                int flags = getLockTaskFeatures(admin);
                return (T) new LockTaskPolicy(flags);
            }
        }
        return null;
    }

    /** Resets the static state of this shadow. */
    public static void reset() {
        sProfileOwners.clear();
        sLockTaskFeatures.clear();
    }
}
