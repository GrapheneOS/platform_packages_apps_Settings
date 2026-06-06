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

package com.android.settings.deviceinfo;

import android.content.Context;
import android.os.UserManager;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

/**
 * Preference controller for Wi-Fi MAC address that redirects to saved access points.
 */
public class SavedAccessPointsWifiMacAddressPreferenceController extends BasePreferenceController {

    public SavedAccessPointsWifiMacAddressPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        return (mContext.getResources().getBoolean(R.bool.config_show_wifi_mac_address)
                && !isGuestUser()) ? AVAILABLE : CONDITIONALLY_UNAVAILABLE;
    }

    private boolean isGuestUser() {
        UserManager userManager = mContext.getSystemService(UserManager.class);
        return userManager != null && userManager.isGuestUser();
    }
}
