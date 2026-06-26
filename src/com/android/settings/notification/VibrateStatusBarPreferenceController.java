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
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;

import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settings.core.TogglePreferenceController;
import com.android.settingslib.RestrictedLockUtils.EnforcedAdmin;
import com.android.settingslib.RestrictedSwitchPreference;

public class VibrateStatusBarPreferenceController extends TogglePreferenceController {

    private final boolean mHasVibrator;

    public VibrateStatusBarPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
        VibratorManager vibratorManager = context.getSystemService(VibratorManager.class);
        Vibrator vibrator = vibratorManager != null ? vibratorManager.getDefaultVibrator() : null;
        mHasVibrator = vibrator != null && vibrator.hasVibrator();
    }

    @Override
    public int getAvailabilityStatus() {
        if (!Flags.statusBarSettings()) {
            return CONDITIONALLY_UNAVAILABLE;
        }
        boolean showSetting = mContext.getResources().getBoolean(
                R.bool.config_statusbar_ringer_icon_supported);
        if (!showSetting) {
            return UNSUPPORTED_ON_DEVICE;
        }
        return mHasVibrator ? AVAILABLE : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public boolean isChecked() {
        return Settings.Secure.getInt(
                mContext.getContentResolver(), Settings.Secure.STATUS_BAR_SHOW_VIBRATE_ICON, 1)
            != 0;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        return Settings.Secure.putInt(
                mContext.getContentResolver(),
                Settings.Secure.STATUS_BAR_SHOW_VIBRATE_ICON,
                isChecked ? 1 : 0);
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        if (preference instanceof RestrictedSwitchPreference) {
            RestrictedSwitchPreference restrictedPref = (RestrictedSwitchPreference) preference;
            EnforcedAdmin admin = Utils
                    .checkIfLockTaskFeatureDisabled(mContext,
                            DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO,
                            mContext.getUserId());
            if (admin != null) {
                restrictedPref.setDisabledByAdmin(admin);
            } else {
                restrictedPref.setDisabledByAdmin((EnforcedAdmin) null);
                restrictedPref.setSummary(R.string.vibrate_icon_summary_status_bar);
            }
        }
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return 0;
    }
}
