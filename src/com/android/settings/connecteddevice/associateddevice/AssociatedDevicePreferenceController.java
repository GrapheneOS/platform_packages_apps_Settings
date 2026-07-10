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
package com.android.settings.connecteddevice.associateddevice;

import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.companion.Flags;
import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.utils.ThreadUtils;

import java.util.List;

public class AssociatedDevicePreferenceController extends BasePreferenceController {

    private static final String TAG = "AssociatedDevicePreferenceController";

    private final CompanionDeviceManager mCompanionDeviceManager;

    public AssociatedDevicePreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mCompanionDeviceManager = context.getSystemService(CompanionDeviceManager.class);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!Flags.trustPairing()) {
            return UNSUPPORTED_ON_DEVICE;
        }

        List<AssociationInfo> associations = mCompanionDeviceManager.getAllAssociations();
        for (AssociationInfo association : associations) {
            if (association.isTrusted()) {
                return AVAILABLE;
            }
        }
        return CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        Preference preference = screen.findPreference(getPreferenceKey());
        if (preference == null) {
            Log.e(TAG, "Could not find preference " + getPreferenceKey());
            return;
        }
        updateState(preference);
    }

    @Override
    public void updateState(@NonNull Preference preference) {
        if (!Flags.trustPairing()) {
            preference.setVisible(false);
            return;
        }
        var unused = ThreadUtils.postOnBackgroundThread(() -> {
            final List<AssociationInfo> associations =
                    mCompanionDeviceManager.getAllAssociations();
            mContext.getMainExecutor().execute(() -> {
                final boolean hasTrusted = associations.stream().anyMatch(
                        AssociationInfo::isTrusted);
                preference.setVisible(hasTrusted);
            });
        });
    }
}
