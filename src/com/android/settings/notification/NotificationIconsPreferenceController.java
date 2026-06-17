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

import android.app.Flags;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;
import com.android.settingslib.RestrictedSelectorWithWidgetPreference;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

public class NotificationIconsPreferenceController extends BasePreferenceController
        implements SelectorWithWidgetPreference.OnClickListener {

    private static final String KEY_SHOW_ALL = "notification_icons_show_all";
    private static final String KEY_HIDE_SILENT = "notification_icons_hide_silent";
    private static final String KEY_SHOW_NONE = "notification_icons_show_none";

    @Nullable private RestrictedSelectorWithWidgetPreference mShowAllPref;
    @Nullable private RestrictedSelectorWithWidgetPreference mHideSilentPref;
    @Nullable private RestrictedSelectorWithWidgetPreference mShowNonePref;
    public NotificationIconsPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return Flags.statusBarSettings() ? AVAILABLE : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mShowAllPref = screen.findPreference(KEY_SHOW_ALL);
        mHideSilentPref = screen.findPreference(KEY_HIDE_SILENT);
        mShowNonePref = screen.findPreference(KEY_SHOW_NONE);

        if (mShowAllPref != null) mShowAllPref.setOnClickListener(this);
        if (mHideSilentPref != null) mHideSilentPref.setOnClickListener(this);
        if (mShowNonePref != null) mShowNonePref.setOnClickListener(this);
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        int state = Settings.Secure.getInt(
                mContext.getContentResolver(),
                Settings.Secure.NOTIFICATION_ICONS_STATUS,
                1 // Default hide silent
        );

        if (mShowAllPref != null) mShowAllPref.setChecked(state == 0);
        if (mHideSilentPref != null) mHideSilentPref.setChecked(state == 1);
        if (mShowNonePref != null) mShowNonePref.setChecked(state == 2);

        // Enterprise support
        EnforcedAdmin admin = Utils.checkIfLockTaskFeatureDisabled(
                mContext,
                DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS,
                mContext.getUserId());
        if (mShowAllPref != null) {
            mShowAllPref.setDisabledByAdmin(admin);
            if (admin == null) {
                mShowAllPref.setSummary(R.string.status_bar_notification_icons_show_all_summary);
            }
        }
        if (mHideSilentPref != null) {
            mHideSilentPref.setDisabledByAdmin(admin);
            if (admin == null) {
                mHideSilentPref.setSummary(
                        R.string.status_bar_notification_icons_hide_silent_summary);
            }
        }
        if (mShowNonePref != null) {
            mShowNonePref.setDisabledByAdmin(admin);
            if (admin == null) {
                mShowNonePref.setSummary(R.string.status_bar_notification_icons_show_none_summary);
            }
        }
    }

    @Override
    public void onRadioButtonClicked(@NonNull SelectorWithWidgetPreference preference) {
        int newState = -1;
        if (preference == mShowAllPref) {
            newState = 0;
        } else if (preference == mHideSilentPref) {
            newState = 1;
        } else if (preference == mShowNonePref) {
            newState = 2;
        }

        if (newState != -1) {
            Settings.Secure.putInt(
                    mContext.getContentResolver(),
                    Settings.Secure.NOTIFICATION_ICONS_STATUS,
                    newState
            );
            updateState(preference); // Refresh UI
        }
    }
}
