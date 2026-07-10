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
import android.net.MacAddress;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.core.BasePreferenceController;
import com.android.settings.core.SubSettingLauncher;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.overlay.FeatureFactory;
import com.android.settingslib.core.instrumentation.MetricsFeatureProvider;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.UntitledPreferenceCategory;

import java.util.List;

/** Controller to manage the list of associated devices. */
public class AssociatedDeviceListController extends BasePreferenceController {

    private static final String TAG = "AssociatedDeviceListController";

    private final CompanionDeviceManager mCompanionDeviceManager;
    private final MetricsFeatureProvider mMetricsFeatureProvider;
    @Nullable
    private UntitledPreferenceCategory mPreferenceGroup;
    @Nullable
    private DashboardFragment mFragment;

    public AssociatedDeviceListController(@NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mCompanionDeviceManager = context.getSystemService(CompanionDeviceManager.class);
        mMetricsFeatureProvider = FeatureFactory.getFeatureFactory().getMetricsFeatureProvider();
    }

    public void setFragment(@NonNull DashboardFragment fragment) {
        mFragment = fragment;
    }

    @Override
    public int getAvailabilityStatus() {
        return Flags.trustPairing() ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreferenceGroup = screen.findPreference(getPreferenceKey());
    }

    @Override
    public void updateState(@NonNull Preference preference) {
        super.updateState(preference);
        loadAssociatedDevices();
    }

    private void loadAssociatedDevices() {
        var unused = ThreadUtils.postOnBackgroundThread(() -> {
            final List<AssociationInfo> associations = mCompanionDeviceManager.getAllAssociations();
            mContext.getMainExecutor().execute(() -> {
                final List<AssociationInfo> trustedAssociations = associations.stream()
                        .filter(AssociationInfo::isTrusted)
                        .toList();

                if (trustedAssociations.isEmpty()) {
                    if (mFragment != null && mFragment.getActivity() != null) {
                        mFragment.getActivity().finish();
                        return;
                    }
                }

                if (mPreferenceGroup != null) {
                    mPreferenceGroup.removeAll();
                    for (AssociationInfo association : trustedAssociations) {
                        addDevicePreference(association);
                    }
                }
            });
        });
    }

    private void addDevicePreference(@NonNull AssociationInfo association) {
        if (mPreferenceGroup == null) {
            return;
        }
        Preference preference = new Preference(mContext);
        CharSequence displayName = association.getDisplayName();
        String deviceProfile = association.getDeviceProfile();
        MacAddress macAddress = association.getDeviceMacAddress();

        if (displayName != null) {
            preference.setTitle(displayName);
        } else if (macAddress != null) {
            preference.setTitle(macAddress.toString());
        }

        preference.setIcon(AssociatedDeviceUtil.getIcon(deviceProfile));

        preference.setKey(Integer.toString(association.getId()));
        preference.setOnPreferenceClickListener(p -> {
            mMetricsFeatureProvider.logClickedPreference(p, getMetricsCategory());
            final Bundle args = new Bundle();
            args.putInt(AssociatedDeviceDetailsFragment.ASSOCIATION_ID_ARG, association.getId());

            if (mFragment != null) {
                new SubSettingLauncher(mFragment.getContext())
                        .setDestination(AssociatedDeviceDetailsFragment.class.getName())
                        .setTitleText(displayName)
                        .setArguments(args)
                        .setSourceMetricsCategory(getMetricsCategory())
                        .launch();
            }
            return true;
        });

        mPreferenceGroup.addPreference(preference);
    }
}
