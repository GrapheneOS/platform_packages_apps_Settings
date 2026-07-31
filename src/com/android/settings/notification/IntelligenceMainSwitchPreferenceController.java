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
import static android.app.Flags.nmOldNasMigrationCleanup;

import android.content.ComponentName;
import android.content.Context;
import android.os.UserHandle;
import android.provider.Settings;

import androidx.fragment.app.Fragment;
import androidx.preference.Preference;

import com.android.settings.core.TogglePreferenceController;

/**
 * Controller for the MainSwitchPreference for all notification intelligence features
 */
public class IntelligenceMainSwitchPreferenceController
        extends TogglePreferenceController implements UpdateNotificationAssistant {

    private static final String TAG = "NASSwitchPreferenceController";
    ComponentName mCurrentNas;
    ComponentName mDefaultNas;
    private Fragment mFragment;

    private Preference mPreference;
    NotificationBackend mBackend;

    public IntelligenceMainSwitchPreferenceController(Context context,
            String preferenceKey) {
        super(context, preferenceKey);
        mBackend = new NotificationBackend();
    }

    @Override
    public int getAvailabilityStatus() {
        return nmContextualDisplayLaunch()
                ? AVAILABLE
                : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        mPreference = preference;
    }

    @Override
    public boolean isChecked() {
        mCurrentNas = mBackend.getAllowedNotificationAssistant();
        mDefaultNas = mBackend.getDefaultNotificationAssistant();
        return mCurrentNas != null;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        if (isChecked) {
            if (mCurrentNas == null) {
                if (mFragment == null) {
                    throw new IllegalStateException("No fragment to start activity");
                }
                showDialog(mDefaultNas);
                return false;
            }
        } else {
            mBackend.setNotificationAssistantGranted(null);
            if (mFragment instanceof RefreshableSettingsPage) {
                ((RefreshableSettingsPage) mFragment).refreshSettings();
            }
        }
        return true;
    }

    protected void showDialog(ComponentName cn) {
        NotificationAssistantDialogFragment dialogFragment =
                NotificationAssistantDialogFragment.newInstance(mFragment, cn);
        dialogFragment.show(mFragment.getFragmentManager(), TAG);
    }

    public void setNotificationAssistantGranted(ComponentName cn) {
        if (!nmOldNasMigrationCleanup()) {
            if (Settings.Secure.getIntForUser(mContext.getContentResolver(),
                    Settings.Secure.NAS_SETTINGS_UPDATED, 0, UserHandle.myUserId()) == 0) {
                mBackend.setNASMigrationDoneAndResetDefault(UserHandle.myUserId(), cn != null);
            }
        }
        mBackend.setNotificationAssistantGranted(cn);
        if (mPreference != null) {
            updateState(mPreference);
        }
        if (mFragment instanceof RefreshableSettingsPage) {
            ((RefreshableSettingsPage) mFragment).refreshSettings();
        }
    }

    public void setFragment(Fragment fragment) {
        mFragment = fragment;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return 0;
    }
}
