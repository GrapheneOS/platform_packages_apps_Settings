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
import static android.app.Flags.highlightsSectionUi;

import android.content.Context;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;

/**
 * Controller for the (toggable) link to the bundled notifications settings from the intelligence >
 * organizer page.
 */
public class IntelligenceOrganizerBundlePreferenceController extends TogglePreferenceController {

    NotificationBackend mBackend;

    public IntelligenceOrganizerBundlePreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
        mBackend = new NotificationBackend();
    }

    @Override
    public int getAvailabilityStatus() {
        boolean areAllOrganizerFeaturesDisabled =
                !mBackend.isNotificationBundlingEnabled(mContext.getUserId())
                        && !mBackend.isNotificationRulesKeyEnabled(mContext.getUserId());
        return nmContextualDisplayLaunch() && highlightsSectionUi()
                && mBackend.isNotificationBundlingSupported()
                && !areAllOrganizerFeaturesDisabled
                ? AVAILABLE
                : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public boolean isChecked() {
        return mBackend.isNotificationBundlingEnabled(mContext.getUserId());
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        mBackend.setNotificationBundlingEnabled(mContext.getUserId(), isChecked);
        return true;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return 0;
    }

    @Override
    public CharSequence getSummary() {
        return mContext.getString(R.string.notification_bundle_summary);
    }
}
