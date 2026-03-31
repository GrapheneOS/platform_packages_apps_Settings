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

package com.android.settings.privatespace;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.UserInfo;
import android.os.UserManager;
import android.safetycenter.SafetyEvent;
import android.safetycenter.SafetySourceData;
import android.safetycenter.SafetySourceStatus;
import android.util.Log;

import com.android.settings.R;
import com.android.settings.safetycenter.SafetyCenterManagerWrapper;

/** Private Space safety source for the Safety Center */
public final class PrivateSpaceSafetySource {
    public static final String SAFETY_SOURCE_ID = "AndroidPrivateSpace";
    private static final String TAG = "PrivateSpaceSafetySrc";

    private PrivateSpaceSafetySource() {}

    /** Sets lock screen safety data for Safety Center. */
    public static void setSafetySourceData(Context context,
            SafetyEvent safetyEvent) {
        if (!SafetyCenterManagerWrapper.get().isEnabled(context)) {
            Log.i(TAG, "Safety Center disabled");
            return;
        }

        UserManager userManager = context.getSystemService(UserManager.class);
        PrivateSpaceMaintainer privateSpaceMaintainer =
                PrivateSpaceMaintainer.getInstance(context);
        if (android.multiuser.Flags.blockPrivateSpaceCreation()) {
            // Do not add the entry point when
            // -Private Profile is not present and
            // -Private Profile cannot be added.
            if (!privateSpaceMaintainer.isPrivateSpaceEntryPointEnabled()) {
                Log.i(TAG, "Private Space not allowed for user " + context.getUser());
                return;
            }
        }

        if (android.multiuser.Flags.privateProfilesForAll() && userManager != null) {
            UserInfo user = userManager.getUserInfo(context.getUserId());
            if (user == null || !user.canHaveProfile(UserManager.USER_TYPE_PROFILE_PRIVATE)) {
                Log.i(TAG, "setSafetySourceData user cannot have private profile");
                return;
            }
        } else {
            // Check the profile type - we don't want to show this for anything other than primary
            // user.
            if (userManager != null && !userManager.isMainUser()) {
                Log.i(TAG, "setSafetySourceData not main user");
                return;
            }
        }

        PendingIntent pendingIntent = getPendingIntentForPsDashboard(context);

        SafetySourceStatus status = new SafetySourceStatus.Builder(
                context.getString(R.string.private_space_title),
                context.getString(R.string.private_space_summary),
                SafetySourceData.SEVERITY_LEVEL_UNSPECIFIED)
                .setPendingIntent(pendingIntent).build();
        SafetySourceData safetySourceData =
                new SafetySourceData.Builder().setStatus(status).build();

        Log.d(TAG, "Setting safety source data");
        SafetyCenterManagerWrapper.get().setSafetySourceData(
                context,
                SAFETY_SOURCE_ID,
                safetySourceData,
                safetyEvent
        );
    }

    private static PendingIntent getPendingIntentForPsDashboard(Context context) {
        Intent privateSpaceAuthenticationIntent =
                new Intent(context, PrivateSpaceAuthenticationActivity.class)
                        .setIdentifier(SAFETY_SOURCE_ID);

        return PendingIntent
                .getActivity(
                        context,
                        /* requestCode */ 0,
                        privateSpaceAuthenticationIntent,
                        PendingIntent.FLAG_IMMUTABLE);
    }
}
