/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.android.settings.network.telephony;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.LifecycleOwner;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.search.SearchIndexable;

import kotlin.Unit;

import java.util.ArrayList;
import java.util.List;

/**
 * Cellular Security features (insecure network notifications, network security controls, etc)
 */
// LINT.IfChange
@SearchIndexable(forTarget = SearchIndexable.ALL & ~SearchIndexable.ARC)
public class CellularSecuritySettingsFragment extends DashboardFragment {

    private static final String TAG = "CellularSecuritySettingsFragment";

    public static final String KEY_CELLULAR_SECURITY_PREFERENCE = "cellular_security";

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LifecycleOwner viewLifecycleOwner = getViewLifecycleOwner();
        new AirplaneModeRepository(requireContext()).collectAirplaneModeChanged(viewLifecycleOwner,
                (isAirplaneModeOn) -> {
                    notifyAirplaneModeForPreferences(isAirplaneModeOn);
                    return Unit.INSTANCE;
                });
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        use(Enable2gToggleListController.class).init(this);
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.CELLULAR_SECURITY_SETTINGS;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.cellular_security;
    }

    @VisibleForTesting
    void notifyAirplaneModeForPreferences(boolean isAirplaneModeOn) {
        // notify preferences' airplaneModeCallback
        List<AbstractPreferenceController> allPreferencesList = getPreferenceControllersAsList();
        for (AbstractPreferenceController subPreference : allPreferencesList) {
            if (subPreference instanceof AirplaneModeChangedCallback) {
                ((AirplaneModeChangedCallback) subPreference).notifyAirplaneModeChanged(
                        isAirplaneModeOn);

            }
        }
    }

    List<AbstractPreferenceController> getPreferenceControllersAsList() {
        final List<AbstractPreferenceController> result =
                new ArrayList<AbstractPreferenceController>();
        getPreferenceControllers().forEach(controllers -> result.addAll(controllers));
        return result;
    }

    /**
     * For Search.
     */
    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.cellular_security) {
                @Override
                protected boolean isPageSearchEnabled(@NonNull Context context) {
                    SubscriptionManager subscriptionManager =
                            context.getSystemService(SubscriptionManager.class);
                    if (subscriptionManager == null) {
                        return false;
                    }
                    final List<SubscriptionInfo> subInfos =
                            subscriptionManager.getActiveSubscriptionInfoList();
                    return subInfos != null && !subInfos.isEmpty();
                }
            };
}
// LINT.ThenChange(CellularSecurityScreenApi.kt)