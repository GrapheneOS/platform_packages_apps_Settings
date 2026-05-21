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

import androidx.annotation.NonNull;

import com.android.settings.core.BasePreferenceController;

/**
 * Controller for the link to the polite notifications settings page.
 */
// LINT.IfChange
public class CooldownPreferenceController extends BasePreferenceController {

    NotificationBackend mBackend;

    public CooldownPreferenceController(@NonNull Context context,
            @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mBackend = new NotificationBackend();
    }

    @Override
    public int getAvailabilityStatus() {
        return mBackend.getAllowedNotificationAssistant() != null
                && nmContextualDisplayLaunch()
                ? AVAILABLE
                : CONDITIONALLY_UNAVAILABLE;
    }

}
// LINT.ThenChange(PoliteNotificationsApiScreen.kt)
