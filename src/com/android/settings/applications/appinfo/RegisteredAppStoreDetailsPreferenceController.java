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

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.permission.flags.Flags;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.preference.Preference;

import com.android.settings.core.BasePreferenceController;

/** Preference controller for the Registered App Store details row in App Info. */
public class RegisteredAppStoreDetailsPreferenceController extends BasePreferenceController {
    private static final String TAG = "RegisteredAppStoreDetailsPref";

    @Nullable
    private String mPackageName;
    @Nullable
    private PackageInstaller.RegisteredAppStoreInfo mStoreInfo;

    public RegisteredAppStoreDetailsPreferenceController(
            @NonNull Context context, @NonNull String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        if (Flags.registeredAppStore()
                && mPackageName != null
                && mContext.getPackageManager().isQualifiedRegisteredAppStore(mPackageName)) {
            return AVAILABLE;
        }
        return DISABLED_FOR_USER;
    }

    @Override
    public void updateState(@NonNull Preference preference) {
        super.updateState(preference);
        if (mStoreInfo != null && mStoreInfo.getDeveloperUri() != null) {
            preference.setIntent(new Intent(Intent.ACTION_VIEW, mStoreInfo.getDeveloperUri()));
            preference.setEnabled(true);
        } else {
            preference.setEnabled(false);
        }
    }

    /** Sets the target package name and fetches registered app store info. */
    public void setPackageName(@NonNull String packageName) {
        mPackageName = packageName;
        if (Flags.registeredAppStore()) {
            mStoreInfo = fetchStoreInfo(packageName);
        }
    }

    @Nullable
    private PackageInstaller.RegisteredAppStoreInfo fetchStoreInfo(@NonNull String packageName) {
        try {
            final PackageInfo packageInfo = mContext.getPackageManager().getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES));
            return mContext.getPackageManager().getPackageInstaller().getRegisteredAppStoreInfo(
                    packageInfo);
        } catch (Exception e) {
            Log.e(TAG, "Failed to get registered app store info for " + packageName, e);
            return null;
        }
    }

    @VisibleForTesting
    @Nullable
    String getPackageName() {
        return mPackageName;
    }

    @VisibleForTesting
    @Nullable
    PackageInstaller.RegisteredAppStoreInfo getStoreInfo() {
        return mStoreInfo;
    }
}

