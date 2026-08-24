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

package com.android.settings.applications.appinfo;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.permission.flags.Flags;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.widget.FooterPreference;

/** Preference controller for the Registered App Store description footer in App Info. */
public class RegisteredAppStoreFooterPreferenceController extends BasePreferenceController {
    private static final String TAG = "RegisteredAppStoreFooterPref";

    @Nullable
    private String mPackageName;

    public RegisteredAppStoreFooterPreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        if (Flags.registeredAppStore()
                && mPackageName != null
                && mContext.getPackageManager().isQualifiedRegisteredAppStore(mPackageName)) {
            return AVAILABLE;
        }
        return CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        FooterPreference preference = screen.findPreference(getPreferenceKey());
        setupFooter(preference);
    }

    @Override
    public void updateState(@NonNull Preference preference) {
        super.updateState(preference);
        if (preference instanceof FooterPreference) {
            setupFooter((FooterPreference) preference);
        }
    }

    @VisibleForTesting
    void setupFooter(@Nullable FooterPreference preference) {
        if (preference == null) {
            return;
        }
        final String helpUri = mContext.getString(
                com.android.internal.R.string.config_registeredAppStoreHelpUrl);
        if (!TextUtils.isEmpty(helpUri)) {
            preference.setLearnMoreText(mContext.getText(R.string.ras_store_learn_more_text));
            preference.setLearnMoreAction(v -> {
                final Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(helpUri));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    mContext.startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Log.e(TAG, "No activity found to handle learn more intent", e);
                }
            });
        }
    }

    /** Sets the target package name for the registered app store footer. */
    public void setPackageName(@NonNull String packageName) {
        mPackageName = packageName;
    }

    @VisibleForTesting
    @Nullable
    String getPackageName() {
        return mPackageName;
    }
}
