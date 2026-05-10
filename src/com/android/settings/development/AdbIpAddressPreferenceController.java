/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.android.settings.development;

import android.content.Context;
import android.debug.IAdbManager;
import android.icu.text.MessageFormat;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.ServiceManager;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;

import com.android.settingslib.R;
import com.android.settingslib.core.lifecycle.Lifecycle;
import com.android.settingslib.development.AdbUtils;
import com.android.settingslib.deviceinfo.AbstractConnectivityPreferenceController;
import com.android.settingslib.widget.ExpandablePreference;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller for the ip address preference in the Wireless debugging
 * fragment.
 */
public class AdbIpAddressPreferenceController extends AbstractConnectivityPreferenceController {
    private static final String TAG = AdbIpAddressPreferenceController.class.getSimpleName();

    private static final String[] CONNECTIVITY_INTENTS = {
            ConnectivityManager.CONNECTIVITY_ACTION,
            WifiManager.ACTION_LINK_CONFIGURATION_CHANGED,
            WifiManager.NETWORK_STATE_CHANGED_ACTION,
    };

    private static final String PREF_KEY = "adb_device_addr_category";
    private PreferenceCategory mDeviceAddressesCategory;
    private final ConnectivityManager mCM;
    private IAdbManager mAdbManager;

    public AdbIpAddressPreferenceController(Context context, Lifecycle lifecycle) {
        super(context, lifecycle);
        mCM = context.getSystemService(ConnectivityManager.class);
        mAdbManager = IAdbManager.Stub.asInterface(ServiceManager.getService(
                Context.ADB_SERVICE));
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String getPreferenceKey() {
        return PREF_KEY;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mDeviceAddressesCategory = screen.findPreference(PREF_KEY);
        updateConnectivity();
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        updateConnectivity();
    }

    @Override
    protected String[] getConnectivityIntents() {
        return CONNECTIVITY_INTENTS;
    }

    List<AdbUtils.AdbWirelessAddressInfo> getDeviceAddressesInfo() {
        return AdbUtils.getDeviceAddressesInfo(mAdbManager,
                mCM.getLinkProperties(mCM.getActiveNetwork()));
    }

    @Override
    protected void updateConnectivity() {
        if (mDeviceAddressesCategory == null) {
            return;
        }
        mDeviceAddressesCategory.removeAll();
        List<AdbUtils.AdbWirelessAddressInfo> addressesInfo = getDeviceAddressesInfo();
        int port = AdbUtils.getAdbWirelessPort(mAdbManager);

        if (!AdbWirelessDebuggingPreferenceController.isWifiConnected(mContext)
                || addressesInfo.isEmpty()) {
            addUnavailablePreference(
                    R.string.adb_wireless_unavailable_disconnected);
            return;
        }

        if (port <= 0) {
            addUnavailablePreference(
                    R.string.adb_wireless_unavailable_not_allowed);
            return;
        }

        if (addressesInfo.size() == 1) {
            addAddressPreference(mDeviceAddressesCategory, addressesInfo.get(0), port);
            return;
        }

        addCollapsibleAddressList(addressesInfo, port);
    }

    private void addUnavailablePreference(int messageId) {
        Preference pref = new Preference(mContext);
        pref.setTitle(messageId);
        mDeviceAddressesCategory.addPreference(pref);
    }

    private void addAddressPreference(PreferenceGroup preferenceGroup,
            AdbUtils.AdbWirelessAddressInfo info, int port) {
        Preference pref = new Preference(mContext);
        pref.setTitle(AdbUtils.getAddressTypeTitle(info.type));
        pref.setSummary(AdbUtils.formatAddressAndPort(info.address, port));
        pref.setCopyingEnabled(true);
        preferenceGroup.addPreference(pref);
    }

    private void addCollapsibleAddressList(List<AdbUtils.AdbWirelessAddressInfo> addressesInfo,
            int port) {
        ExpandablePreference expandablePreference = new ExpandablePreference(mContext);
        expandablePreference.setTitle(R.string.adb_wireless_device_addresses_title);
        String firstAddressWithPort = AdbUtils.formatAddressAndPort(
                addressesInfo.get(0).address, port);
        Map<String, Object> arguments = new HashMap<>();
        arguments.put("count", addressesInfo.size() - 1);
        arguments.put("first_address", firstAddressWithPort);
        expandablePreference.setSummary(MessageFormat.format(mContext.getString(
                        R.string.adb_wireless_device_addresses_summary_more),
                        arguments));

        mDeviceAddressesCategory.addPreference(expandablePreference);

        for (AdbUtils.AdbWirelessAddressInfo info : addressesInfo) {
            addAddressPreference(expandablePreference, info, port);
        }
    }
}
