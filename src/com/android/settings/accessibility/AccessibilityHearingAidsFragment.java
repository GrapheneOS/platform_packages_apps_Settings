/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.accessibility;

import static android.os.UserManager.DISALLOW_CONFIG_BLUETOOTH;

import android.app.settings.SettingsEnums;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.R;
import com.android.settings.accessibility.hearingdevices.ui.HearingDevicesScreen;
import com.android.settings.bluetooth.Utils;
import com.android.settings.dashboard.RestrictedDashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.bluetooth.LocalBluetoothManager;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.search.SearchIndexableRaw;

import java.util.List;

/** Accessibility settings for hearing aids. */
@SearchIndexable(forTarget = SearchIndexable.ALL & ~SearchIndexable.ARC)
// TODO(b/445978289): Use CatalystFragment
public class AccessibilityHearingAidsFragment extends RestrictedDashboardFragment {
    private static final String TAG = "AccessibilityHearingAidsFragment";

    public AccessibilityHearingAidsFragment() {
        super(DISALLOW_CONFIG_BLUETOOTH);
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.ACCESSIBILITY_HEARING_AID_SETTINGS;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return 0;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public @Nullable String getPreferenceScreenBindingKey(@NonNull Context context) {
        return HearingDevicesScreen.KEY;
    }

    // TODO(b/532369989): Make Catalyst natively index these dynamic entries
    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider() {
                private @Nullable LocalBluetoothManager mLocalBluetoothManager;
                private @Nullable HearingAidHelper mHelper;

                @Override
                protected boolean isPageSearchEnabled(@NonNull Context context) {
                    HearingAidHelper helper = mHelper;
                    if (helper == null) {
                        helper = new HearingAidHelper(context.getApplicationContext());
                        mHelper = helper;
                    }
                    return helper.isHearingAidSupported();
                }

                @Override
                public @NonNull List<SearchIndexableRaw> getDynamicRawDataToIndex(
                        @NonNull Context context, boolean enabled) {
                    List<SearchIndexableRaw> rawData = super.getDynamicRawDataToIndex(context,
                            enabled);
                    if (!isPageSearchEnabled(context)) {
                        return rawData;
                    }

                    LocalBluetoothManager localBluetoothManager = mLocalBluetoothManager;
                    if (localBluetoothManager == null) {
                        localBluetoothManager = Utils.getLocalBluetoothManager(
                                context.getApplicationContext());
                        if (localBluetoothManager == null) {
                            return rawData;
                        }
                        mLocalBluetoothManager = localBluetoothManager;
                    }

                    for (CachedBluetoothDevice device :
                            localBluetoothManager.getCachedDeviceManager().getCachedDevicesCopy()) {

                        String keyPrefix = null;
                        if (AvailableHearingDeviceUpdater.isAvailableHearingDevice(device)) {
                            keyPrefix = "a11y_available_hearing_device";
                        } else if (SavedHearingDeviceUpdater.isSavedHearingAidDevice(device)) {
                            keyPrefix = "a11y_saved_hearing_device";
                        }

                        if (keyPrefix != null) {
                            SearchIndexableRaw data = new SearchIndexableRaw(context);
                            data.key = keyPrefix + device.getName() + device.getIdentityAddress();
                            data.title = device.getName();
                            data.summaryOn = context.getString(
                                    R.string.accessibility_hearingaid_title);
                            data.screenTitle = context.getString(
                                    R.string.accessibility_hearingaid_title);
                            rawData.add(data);
                        }
                    }
                    return rawData;
                }
            };
}
