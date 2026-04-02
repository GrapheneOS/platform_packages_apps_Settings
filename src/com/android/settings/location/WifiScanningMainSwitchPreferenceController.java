/*
 * Copyright 2021 The Android Open Source Project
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
package com.android.settings.location;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.UserManager;
import android.widget.CompoundButton;
import android.widget.CompoundButton.OnCheckedChangeListener;

import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;
import com.android.settings.flags.Flags;
import com.android.settingslib.widget.MainSwitchPreference;

/**
 * Preference controller for Wi-Fi scanning main switch.
 */
// LINT.IfChange
public class WifiScanningMainSwitchPreferenceController extends TogglePreferenceController
        implements OnCheckedChangeListener {

    private static final String KEY_WIFI_SCANNING_SWITCH = "wifi_always_scanning_switch";
    private final WifiManager mWifiManager;
    private final UserManager mUserManager;

    public WifiScanningMainSwitchPreferenceController(Context context, String key) {
        super(context, key);
        mWifiManager = context.getSystemService(WifiManager.class);
        mUserManager = UserManager.get(context);
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);

        androidx.preference.Preference pref = screen.findPreference(getPreferenceKey());
        if (pref instanceof MainSwitchPreference) {
            MainSwitchPreference mainPref = (MainSwitchPreference) pref;
            mainPref.addOnSwitchChangeListener(this);
            mainPref.setChecked(isChecked());
        } else if (pref instanceof com.android.settings.widget.SettingsMainSwitchPreference) {
            com.android.settings.widget.SettingsMainSwitchPreference mainPref =
                    (com.android.settings.widget.SettingsMainSwitchPreference) pref;
            mainPref.addOnSwitchChangeListener(this);
            mainPref.setChecked(isChecked());
        }
    }

    @Override
    public int getAvailabilityStatus() {
        if (android.text.TextUtils.equals(getPreferenceKey(), KEY_WIFI_SCANNING_SWITCH)) {
            if (!android.location.flags.Flags.useSettingsMainSwitchForScanning()) {
                return CONDITIONALLY_UNAVAILABLE;
            }
        } else {
            if (android.location.flags.Flags.useSettingsMainSwitchForScanning()) {
                return CONDITIONALLY_UNAVAILABLE;
            }
        }

        return mContext.getResources().getBoolean(R.bool.config_show_location_scanning)
                ? (mUserManager.hasUserRestriction(UserManager.DISALLOW_CONFIG_LOCATION)
                        ? DISABLED_DEPENDENT_SETTING
                        : AVAILABLE)
                : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public boolean isChecked() {
        return mWifiManager.isScanAlwaysAvailable();
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        mWifiManager.setScanAlwaysAvailable(isChecked);
        // Returning true means the underlying setting is updated.
        return true;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_location;
    }

    @Override
    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
        if (isChecked != isChecked()) {
            setChecked(isChecked);
        }
    }
}
// LINT.ThenChange(WifiScanningApiScreen.kt)
