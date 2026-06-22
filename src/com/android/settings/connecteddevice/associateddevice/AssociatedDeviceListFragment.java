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

import android.app.settings.SettingsEnums;
import android.companion.Flags;
import android.content.Context;

import androidx.annotation.NonNull;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

/**
 * Screen displaying the list of all associated devices.
 */
@SearchIndexable
public class AssociatedDeviceListFragment extends DashboardFragment {

    private static final String TAG = AssociatedDeviceListFragment.class.getSimpleName();

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (!Flags.trustPairing()) {
            finish();
            return;
        }
        use(AssociatedDeviceListController.class).setFragment(this);
    }

    @Override
    public int getMetricsCategory() {
        // TODO(b/507024922): Placeholder until a specific enum is added
        return SettingsEnums.PAGE_UNKNOWN;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.associated_device_list_fragment;
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.associated_device_list_fragment) {
                @Override
                protected boolean isPageSearchEnabled(Context context) {
                    return Flags.trustPairing();
                }
            };
}
