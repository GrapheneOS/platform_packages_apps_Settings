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

package com.android.settings.wifi;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.content.pm.UserInfo;
import android.os.UserManager;

import java.util.ArrayList;
import java.util.List;

public class WifiTestUtils {

    /**
     * Helper to mock UserManager's users and profiles count.
     */
    public static void createMockUsers(
            UserManager userManagerMock, int userCount, int profileCount) {
        List<UserInfo> users = new ArrayList<>();

        for (int i = 0; i < userCount; i++) {
            UserInfo user = mock(UserInfo.class);
            when(user.isProfile()).thenReturn(false);
            users.add(user);
        }

        for (int i = 0; i < profileCount; i++) {
            UserInfo profile = mock(UserInfo.class);
            when(profile.isProfile()).thenReturn(true);
            users.add(profile);
        }

        when(userManagerMock.getAliveUsers()).thenReturn(users);
        when(userManagerMock.getUserCount()).thenReturn(userCount + profileCount);
    }
}
