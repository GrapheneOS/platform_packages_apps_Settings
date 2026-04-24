/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.fuelgauge.batteryusage;

import android.content.Context;
import android.content.pm.UserInfo;
import android.os.UserManager;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

class UserIdsSeries {
    private final UserManager mUserManager;
    private final int mCurrentUserId;
    private final List<Integer> mVisibleUserIds = new ArrayList<>();

    @Nullable private UserInfo mPrivateUser = null;
    @Nullable private UserInfo mManagedProfileUser = null;

    public static final int FLAG_MAIN_USER        = 1 << 0;         // 1
    public static final int FLAG_PRIVATE_PROFILE  = 1 << 1;         // 2
    public static final int FLAG_PRIVATE_PROFILE_LOCKED = 1 << 2;   // 4
    public static final int FLAG_MANAGED_PROFILE  = 1 << 3;         // 8
    public static final int FLAG_MANAGED_PROFILE_LOCKED = 1 << 4;   // 16

    UserIdsSeries(final Context context, final boolean isNonUIRequest,
            final boolean excludeProfiles) {
        mUserManager = context.getSystemService(UserManager.class);
        mCurrentUserId = context.getUserId();

        if (excludeProfiles) {
            mVisibleUserIds.add(mCurrentUserId);
            return;
        }

        List<UserInfo> aliveUsers =
                mUserManager != null ? mUserManager.getAliveUsers() : new ArrayList<>();

        for (UserInfo userInfo : aliveUsers) {
            if (!mUserManager.isSameProfileGroup(mCurrentUserId, userInfo.id)) {
                continue;
            }
            if (userInfo.isManagedProfile()) {
                // Load data for WorkProfile mode
                mManagedProfileUser = userInfo;
                mVisibleUserIds.add(userInfo.id);
            } else if (userInfo.isPrivateProfile()) {
                mPrivateUser = userInfo;
                // Load data for PrivateProfile if it is from UI caller and PS is unlocked.
                if (!isNonUIRequest && !userInfo.isQuietModeEnabled()) {
                    mVisibleUserIds.add(userInfo.id);
                }
            } else if (!userInfo.isQuietModeEnabled()) {
                // Load data for other profiles if it is not in quiet mode
                mVisibleUserIds.add(userInfo.id);
            }
        }
        Collections.sort(mVisibleUserIds);
    }

    UserIdsSeries(final Context context, final boolean isNonUIRequest) {
        this(context, isNonUIRequest, false);
    }

    int getCurrentUserId() {
        return mCurrentUserId;
    }

    List<Integer> getVisibleUserIds() {
        return mVisibleUserIds;
    }

    boolean isCurrentUserLocked() {
        return isUserLocked(mCurrentUserId);
    }

    boolean isUserLocked(int userId) {
        return mUserManager == null || !mUserManager.isUserUnlocked(userId);
    }

    boolean isFromOtherUsers(long userId) {
        return !mVisibleUserIds.contains((int) userId);
    }

    /** Returns whether periodic job can obtain the historical data from BatteryUsageSlot database
     *  based on the current users and profile status:
     *  1. For multi-users, only the data from MainUser is persisted and available.
     *  2. For multi-profiles of main user, slots contains app usage data from private space
     *  (the sensitive data) is excluded from the database.
     */
    boolean canLoadFromUsageSlotDatabase() {
        return mUserManager != null
                && mUserManager.isMainUser()
                && (mPrivateUser == null || mPrivateUser.isQuietModeEnabled());
    }

    /** Checks whether periodic job can store the calculated slot data to BatteryUsageSlot database
     *  based on the current users and profile status:
     *  1. Consists with {@link #canStoreInUsageSlotDatabase()}, data from non-main user and from
     *  private space should not store in the database.
     *  2. For work-profile of main user, the screen usage data is available only when the work apps
     *  are not paused.
     */
    boolean canStoreInUsageSlotDatabase() {
        return canLoadFromUsageSlotDatabase()
                && (mManagedProfileUser == null || !mManagedProfileUser.isQuietModeEnabled());
    }

    int getUserProfileStatus() {
        if (mUserManager == null) {
            return -1;
        }
        int encodedStatus = 0;
        if (mUserManager.isMainUser()) {
            encodedStatus |= FLAG_MAIN_USER;
        }
        if (mManagedProfileUser != null) {
            encodedStatus |= FLAG_MANAGED_PROFILE;
            if (mManagedProfileUser.isQuietModeEnabled()) {
                encodedStatus |= FLAG_MANAGED_PROFILE_LOCKED;
            }
        }
        if (mPrivateUser != null) {
            encodedStatus |= FLAG_PRIVATE_PROFILE;
            if (mPrivateUser.isQuietModeEnabled()) {
                encodedStatus |= FLAG_PRIVATE_PROFILE_LOCKED;
            }
        }
        return encodedStatus;
    }
}
