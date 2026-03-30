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

import android.content.Context;

import com.android.settings.core.TogglePreferenceController;

/**
 * Controller for the MainSwitchPreference for all notification organizer features
 */
public class OrganizerSwitchPreferenceController extends TogglePreferenceController  {

    NotificationBackend mBackend;
    RefreshableSettingsPage mRefreshableSettingsPage;

    public OrganizerSwitchPreferenceController(Context context,
            String preferenceKey) {
        super(context, preferenceKey);
        mBackend = new NotificationBackend();
    }

    public void setRefreshableSettingsPage(RefreshableSettingsPage refreshableSettingsPage) {
        mRefreshableSettingsPage = refreshableSettingsPage;
    }

    @Override
    public int getAvailabilityStatus() {
        return nmContextualDisplayLaunch()
                ? AVAILABLE
                : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public boolean isChecked() {
        return nmContextualDisplayLaunch()
                && (mBackend.isNotificationBundlingEnabled(mContext.getUserId())
                || mBackend.isNotificationRulesKeyEnabled(mContext.getUserId()));
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        mBackend.setNotificationRulesKeyEnabled(mContext.getUserId(), isChecked);
        mBackend.setNotificationBundlingEnabled(mContext.getUserId(), isChecked);
        if (mRefreshableSettingsPage != null) {
            mRefreshableSettingsPage.refreshSettings();
        }
        return true;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return 0;
    }
}
