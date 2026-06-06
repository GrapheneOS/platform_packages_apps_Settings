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

import static android.provider.Settings.System.NOTIFICATION_SOUND_ENABLED;

import static com.android.settings.notification.SettingPref.TYPE_SYSTEM;
import static com.android.systemui.shared.Flags.notificationSoundEnabledPreference;

import android.content.Context;

import com.android.settings.SettingsPreferenceFragment;
import com.android.settingslib.core.lifecycle.Lifecycle;

/**
 * Controller that mutes/unmutes notification sounds.
 */
// LINT.IfChange
public class NotificationSoundEnabledPreferenceController extends SettingPrefController {

    public NotificationSoundEnabledPreferenceController(Context context,
            SettingsPreferenceFragment parent, Lifecycle lifecycle) {
        super(context, parent, lifecycle);
        mPreference = new SettingPref(TYPE_SYSTEM, NOTIFICATION_SOUND_ENABLED,
                NOTIFICATION_SOUND_ENABLED, 0);
    }

    @Override
    public boolean isAvailable() {
        return notificationSoundEnabledPreference() && mContext.getResources().getBoolean(
                com.android.internal.R.bool.config_showNotificationSoundPreference);
    }
}
// LINT.ThenChange(NotificationSoundEnabledPreference.kt)
