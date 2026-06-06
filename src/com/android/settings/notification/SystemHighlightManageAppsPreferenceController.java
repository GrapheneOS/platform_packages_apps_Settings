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

package com.android.settings.notification;

import static android.app.Flags.nmContextualDisplayLaunch;
import static android.app.NotificationRule.RESERVED_ID_IMPORTANT_NOTIFICATIONS;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

public class SystemHighlightManageAppsPreferenceController extends
        BasePreferenceController {

    NotificationBackend mBackend;
    private Context mContext;

    public SystemHighlightManageAppsPreferenceController(@NonNull Context context,
            @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mContext = context;
        mBackend = new NotificationBackend();
    }

    @Override
    public int getAvailabilityStatus() {
        if (nmContextualDisplayLaunch()
                && mBackend.isNotificationRulesKeySupported()
                && mBackend.isNotificationRulesKeyEnabled(mContext.getUserId())
                && mBackend.isNotificationRuleEnabled(
                        mContext.getUserId(), RESERVED_ID_IMPORTANT_NOTIFICATIONS)) {
            return AVAILABLE;
        }
        return CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);

        // If there are no apps that are currently excluded from rule, add help text clarifying;
        // otherwise, no summary text needed
        boolean hasDeniedPackages = !mBackend.getNotificationRuleExemptPackages(
                mContext.getUserId(), RESERVED_ID_IMPORTANT_NOTIFICATIONS).isEmpty();
        if (!hasDeniedPackages) {
            preference.setSummary(mContext.getString(
                    R.string.notification_system_highlight_no_apps_desc));
        } else {
            preference.setSummary("");
        }
    }
}
