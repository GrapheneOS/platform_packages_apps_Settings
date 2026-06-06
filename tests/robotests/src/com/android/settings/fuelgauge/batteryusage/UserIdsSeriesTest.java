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

package com.android.settings.fuelgauge.batteryusage;

import static android.os.UserManager.USER_TYPE_PROFILE_MANAGED;
import static android.os.UserManager.USER_TYPE_PROFILE_PRIVATE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import android.content.Context;
import android.content.pm.UserInfo;
import android.os.UserManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowUserManager;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowUserManager.class)
public final class UserIdsSeriesTest {
    private static final int MAIN_USER_ID = 0;
    private static final int WORK_PROFILE_ID = 10;
    private static final int PRIVATE_PROFILE_ID = 11;
    private static final int SECONDARY_USER_ID = 12;
    private Context mContext;
    private ShadowUserManager mShadowUserManager;
    private UserManager mUserManager;
    private UserIdsSeries mUserIdsSeries;
    private List<UserInfo> mActiveUsers;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        mActiveUsers = new ArrayList<>();
        mShadowUserManager = Shadow.extract(mContext.getSystemService(UserManager.class));
        mShadowUserManager.addUser(MAIN_USER_ID, "Main", UserInfo.FLAG_MAIN);
        UserInfo mainUser = new UserInfo(MAIN_USER_ID, "Main", UserInfo.FLAG_MAIN);
        UserInfo secondaryUser = new UserInfo(SECONDARY_USER_ID, "Secondary", UserInfo.FLAG_FULL);
        mActiveUsers.add(mainUser);
        mActiveUsers.add(secondaryUser);
        mShadowUserManager.addUser(SECONDARY_USER_ID, "Secondary", UserInfo.FLAG_FULL);
        mShadowUserManager.switchUser(MAIN_USER_ID);
        mUserManager = spy(mContext.getSystemService(UserManager.class));
        doReturn(mUserManager).when(mContext).getSystemService(UserManager.class);
        doReturn(mActiveUsers).when(mUserManager).getAliveUsers();
        doReturn(true).when(mUserManager)
                .isSameProfileGroup(MAIN_USER_ID, MAIN_USER_ID);
        doReturn(true).when(mUserManager)
                .isSameProfileGroup(SECONDARY_USER_ID, SECONDARY_USER_ID);
    }

    @After
    public void tearDown() {
        ShadowUserManager.reset();
    }

    @Test
    public void getVisibleUserIds_excludeProfiles_currentUserOnly() {
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ false);
        addPrivateProfile(/*isQuietMode=*/ false);

        mUserIdsSeries = new UserIdsSeries(mContext,
                /* isNonUIRequest= */false, /* excludeProfiles= */ true);

        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(MAIN_USER_ID);
    }

    @Test
    public void getVisibleUserIds_secondaryUser_containsExpectedResult() {
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ false);
        addPrivateProfile(/*isQuietMode=*/ false);
        mShadowUserManager.switchUser(SECONDARY_USER_ID);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(SECONDARY_USER_ID);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(SECONDARY_USER_ID);
    }

    @Test
    public void getVisibleUserIds_multiProfiles_containsExpectedResult() {
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ false);
        addPrivateProfile(/*isQuietMode=*/ false);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(
                MAIN_USER_ID, WORK_PROFILE_ID, PRIVATE_PROFILE_ID);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(
                MAIN_USER_ID, WORK_PROFILE_ID);
    }

    @Test
    public void getVisibleUserIds_additionalProfileInQuietMode_containsExpectedResult() {
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ true);
        addPrivateProfile(/*isQuietMode=*/ true);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(
                MAIN_USER_ID, WORK_PROFILE_ID);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.getVisibleUserIds()).containsExactly(
                MAIN_USER_ID, WORK_PROFILE_ID);
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_noAdditionalProfiles_returnTrue() {
        // UI request only focused on the load check.
        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isTrue();

        // Periodic job only focused on the store-in check.
        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isTrue();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_secondaryUser_returnFalse() {
        mShadowUserManager.switchUser(SECONDARY_USER_ID);
        addManagedProfile(SECONDARY_USER_ID, /*isQuietMode=*/ true);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isFalse();

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isFalse();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_privateSpaceUnlocked_returnFalse() {
        addPrivateProfile(/*isQuietMode=*/ false);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isFalse();

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isFalse();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_privateSpaceLocked_returnTrue() {
        addPrivateProfile(/*isQuietMode=*/ true);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isTrue();

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isTrue();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_workProfileUnpaused_returnTrue() {
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ false);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isTrue();

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isTrue();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_workProfilePaused_returnExpectResult() {
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ true);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isTrue();

        // Skip store incorrect screen time of work apps in database.
        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isFalse();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_multiProfiles_returnTrue() {
        addPrivateProfile(/*isQuietMode=*/ true);
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ false);

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isTrue();

        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isTrue();
    }

    @Test
    public void canLoadFromOrStoreInUsageSlotDatabase_profilesBothUnlocked_returnFalse() {
        addPrivateProfile(/*isQuietMode=*/ false);
        addManagedProfile(MAIN_USER_ID, /*isQuietMode=*/ false);

        // Re-calculate slots with usage data from private space.
        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ false);
        assertThat(mUserIdsSeries.canLoadFromUsageSlotDatabase()).isFalse();

        // Skip store sensitive data from private space in database.
        mUserIdsSeries = new UserIdsSeries(mContext, /* isNonUIRequest= */ true);
        assertThat(mUserIdsSeries.canStoreInUsageSlotDatabase()).isFalse();
    }

    private void addManagedProfile(int rootUserId, boolean isQuietMode) {
        final UserInfo userInfo =
                new UserInfo(WORK_PROFILE_ID, "Work", null,
                        isQuietMode ? UserInfo.FLAG_QUIET_MODE : 0,
                        USER_TYPE_PROFILE_MANAGED);
        mShadowUserManager.addProfile(rootUserId, WORK_PROFILE_ID, userInfo);
        assertThat(userInfo.isManagedProfile()).isTrue();
        assertThat(userInfo.isQuietModeEnabled()).isEqualTo(isQuietMode);
        mActiveUsers.add(userInfo);
        doReturn(true).when(mUserManager)
                .isSameProfileGroup(rootUserId, WORK_PROFILE_ID);
    }

    private void addPrivateProfile(boolean isQuietMode) {
        final UserInfo userInfo =
                new UserInfo(PRIVATE_PROFILE_ID, "Private", null,
                        isQuietMode ? UserInfo.FLAG_QUIET_MODE : 0,
                        USER_TYPE_PROFILE_PRIVATE);
        mShadowUserManager.addProfile(MAIN_USER_ID, PRIVATE_PROFILE_ID, userInfo);
        assertThat(userInfo.isPrivateProfile()).isTrue();
        assertThat(userInfo.isQuietModeEnabled()).isEqualTo(isQuietMode);
        mActiveUsers.add(userInfo);
        doReturn(true).when(mUserManager)
                .isSameProfileGroup(MAIN_USER_ID, PRIVATE_PROFILE_ID);
    }
}
