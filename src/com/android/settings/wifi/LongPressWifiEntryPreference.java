/*
 * Copyright (C) 2021 The Android Open Source Project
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
package com.android.settings.wifi;

import android.app.admin.policy.DeviceConnectivityManagement.Wifi;
import android.content.Context;
import android.os.UserManager;

import androidx.annotation.VisibleForTesting;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceViewHolder;

import com.android.settings.flags.Flags;
import com.android.settingslib.RestrictedLockUtils;
import com.android.wifitrackerlib.WifiEntry;

/**
 * WifiEntryPreference that can be long pressed.
 */
public class LongPressWifiEntryPreference extends WifiEntryPreference {

    private final Fragment mFragment;

    public LongPressWifiEntryPreference(Context context, WifiEntry wifiEntry, Fragment fragment) {
        super(context, wifiEntry);
        mFragment = fragment;
        checkRestrictionAndSetDisabled();
    }

    @Override
    public void onBindViewHolder(final PreferenceViewHolder view) {
        super.onBindViewHolder(view);
        if (mFragment != null) {
            view.itemView.setOnCreateContextMenuListener(mFragment);
            view.itemView.setTag(this);
            view.itemView.setLongClickable(true);
        }
    }

    @Override
    public void refresh() {
        super.refresh();
        setEnabled(shouldBeEnabled());
        // For unmanaged networks, re-evaluate policy restrictions on refresh if a managed network
        // selection policy is enforced, as managed network availability may have changed.
        if (Flags.enableWifiCommercialNetworking()) {
            WifiEntry wifiEntry = getWifiEntry();
            if (wifiEntry != null && !wifiEntry.isManaged()
                    && wifiEntry.hasWifiSelectionPolicyEnforced()) {
                checkRestrictionAndSetDisabled();
            }
        }
    }

    @VisibleForTesting
    boolean shouldBeEnabled() {
        WifiEntry wifiEntry = getWifiEntry();
        if (wifiEntry == null) return false;

        // If Wi-Fi can connect or connecting or connected, leave it enabled.
        if (wifiEntry.canConnect()
                || wifiEntry.canDisconnect()
                || wifiEntry.getConnectedState() == WifiEntry.CONNECTED_STATE_CONNECTING) {
            return true;
        }
        if (wifiEntry.isSaved()) {
            if (Flags.enableWifiCommercialNetworking()) {
                return !wifiEntry.hasAdminRestrictions();
            } else {
                return true;
            }
        }
        return false;
    }

    @VisibleForTesting
    void checkRestrictionAndSetDisabled() {
        WifiEntry wifiEntry = getWifiEntry();
        if (wifiEntry == null || !wifiEntry.hasAdminRestrictions()) {
            return;
        }

        if (Flags.enableWifiCommercialNetworking()) {
            if (!wifiEntry.isManaged() && wifiEntry.isForceManagedWifiOnly()) {
                getRestrictedPreferenceHelper()
                        .setAdminPolicyRestriction(Wifi.WIFI_NETWORK_SELECTION.getId());
                return;
            }
        }

        RestrictedLockUtils.EnforcedAdmin admin = null;
        Context context = getContext();
        if (context != null) {
            admin = RestrictedLockUtils.getProfileOrDeviceOwner(context, context.getUser());
        }
        if (admin == null) {
            // Use UserManager.DISALLOW_ADD_WIFI_CONFIG as default Wi-Fi network restriction.
            admin = RestrictedLockUtils.EnforcedAdmin.createDefaultEnforcedAdminWithRestriction(
                    UserManager.DISALLOW_ADD_WIFI_CONFIG);
        }
        setDisabledByAdmin(admin);
    }
}
