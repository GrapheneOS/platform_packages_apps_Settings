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

package com.android.settings.security.simprotection;

import android.app.KeyguardManager;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.security.Flags;
import android.telephony.SubscriptionManager;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.security.ScreenLockPreferenceDetailsUtils;
import com.android.settingslib.widget.BannerMessagePreference;

/**
 * Preference controller for the banner shown when the device is not secure and a physical SIM is
 * present.
 */
public class ScreenLockMissingBannerPreferenceController extends BasePreferenceController {

    private final KeyguardManager mKeyguardManager;
    private final SubscriptionManager mSubscriptionManager;
    private final AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    public ScreenLockMissingBannerPreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mKeyguardManager = context.getSystemService(KeyguardManager.class);
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
        mAutoManagedSimPinHelper = new AutoManagedSimPinHelper(context);
    }

    @Override
    public int getAvailabilityStatus() {
        if (Flags.enableAutoSimPinUi() && !isDeviceSecure() && hasPhysicalSim()) {
            return AVAILABLE;
        }
        return CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        Preference preference = screen.findPreference(getPreferenceKey());
        if (!(preference instanceof BannerMessagePreference)) {
            return;
        }

        BannerMessagePreference banner = (BannerMessagePreference) preference;
        banner.setPositiveButtonText(
                R.string.security_settings_fingerprint_enroll_setup_screen_lock);
        banner.setPositiveButtonOnClickListener(
                v ->
                        new ScreenLockPreferenceDetailsUtils(mContext)
                                .openChooseLockGenericFragment(
                                        SettingsEnums.AUTOMATIC_SIM_PIN_MANAGEMENT));
    }

    private boolean isDeviceSecure() {
        return mKeyguardManager != null && mKeyguardManager.isDeviceSecure();
    }

    private boolean hasPhysicalSim() {
        return mAutoManagedSimPinHelper.getFirstPhysicalSimSlot()
                != SubscriptionManager.DEFAULT_SIM_SLOT_INDEX;
    }
}
