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

package com.android.settings.network.telephony;

import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.network.SubscriptionUtil;
import com.android.settings.network.telephony.cellularsecurity.SecurityInformationFragment;
import com.android.settingslib.RestrictedPreference;
import com.android.settingslib.RestrictedSwitchPreference;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public class Enable2gToggleListController extends BasePreferenceController
        implements AirplaneModeChangedCallback {

    private static final String LOG_TAG = "Enable2gToggleListController";
    public static final String RESTRICTED_SWITCH_KEY = "restrictedSwitchKey";
    private final SubscriptionManager mSubscriptionManager;
    private TelephonyManager mTelephonyManager;
    private final Map<Preference, Enable2gPreferenceController> mPreferencesMap = new HashMap<>();
    private Fragment mFragment;

    public Enable2gToggleListController(@NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
        mTelephonyManager = mContext.getSystemService(TelephonyManager.class);
    }

    /**
     * Initialization based on a given subscription id and preference summary.
     *
     * @param host is the current Fragment object
     * @return this instance after initialization
     */
    public @NonNull Enable2gToggleListController init(@NonNull Fragment host) {
        mFragment = host;
        return this;
    }

    @Override
    public void displayPreference(@NonNull PreferenceScreen screen) {
        update(screen);
        super.displayPreference(screen);
    }

    @Override
    public int getAvailabilityStatus() {
        for (Enable2gPreferenceController controller : mPreferencesMap.values()) {
            if (controller.getAvailabilityStatus() == AVAILABLE) {
                return AVAILABLE;
            }
        }
        return CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void notifyAirplaneModeChanged(boolean isAirplaneModeOn) {
        for (Entry<Preference, Enable2gPreferenceController> entry : mPreferencesMap.entrySet()) {
            entry.getValue().notifyAirplaneModeChanged(isAirplaneModeOn);
            entry.getValue().updateState(entry.getKey());
        }
    }

    private void update(PreferenceScreen screen) {
        PreferenceCategory preferenceCategory = screen.findPreference(getPreferenceKey());
        if (preferenceCategory == null) {
            Log.d(LOG_TAG, "preferenceCategory is null!");
            return;
        }

        final List<SubscriptionInfo> subInfos = mSubscriptionManager
                .getActiveSubscriptionInfoList();
        Log.d(LOG_TAG, "Number of active subscriptions is " + subInfos.size());
        for (SubscriptionInfo info : subInfos) {
            addTogglePreference(info.getSubscriptionId(), screen, preferenceCategory);
        }
    }

    private void addTogglePreference(final int subId, PreferenceScreen screen,
                                     PreferenceCategory preferenceCategory) {
        if (mTelephonyManager == null) {
            Log.w(LOG_TAG, "Telephony manager not yet initialized");
            mTelephonyManager = mContext.getSystemService(TelephonyManager.class);
        }
        if (MobileNetworkUtils.isCellularSecurityAlgorithmSupported(mContext, mTelephonyManager)) {
            PreferenceCategory preference = new PreferenceCategory(preferenceCategory.getContext());
            screen.addPreference(preference);
            preference.addPreference(getSecurityInfoPreference(subId));
            preferenceCategory = preference;
        }
        RestrictedSwitchPreference pref =
                new RestrictedSwitchPreference(preferenceCategory.getContext());
        String title = mContext.getString(R.string.enable_2g_title);
        String key = RESTRICTED_SWITCH_KEY + subId;
        pref.setKey(key);
        pref.setTitle(title);
        preferenceCategory.addPreference(pref);
        Enable2gPreferenceController enable2gPreferenceController =
                new Enable2gPreferenceController(mContext, key);
        enable2gPreferenceController.init(mFragment, subId, true);
        enable2gPreferenceController.displayPreference(screen);
        enable2gPreferenceController.updateState(pref);
        mPreferencesMap.put(pref, enable2gPreferenceController);
    }

    private Preference getSecurityInfoPreference(int subId) {
        final String simCardName = getSimCardName(subId);
        RestrictedPreference securityInfoPreference = new RestrictedPreference(mContext);
        securityInfoPreference.setTitle(simCardName);
        securityInfoPreference.setSummary(
                mContext.getString(R.string.cellular_security_information_item_summary,
                        simCardName));
        securityInfoPreference.setFragment(SecurityInformationFragment.class.getName());
        Bundle extras = securityInfoPreference.getExtras();
        extras.putInt(Settings.EXTRA_SUB_ID, subId);
        extras.putString(SecurityInformationFragment.CARRIER_DISPLAY_NAME, simCardName);
        return securityInfoPreference;
    }

    private String getSimCardName(int subId) {
        SubscriptionInfo subInfo = SubscriptionUtil.getSubById(mSubscriptionManager, subId);
        if (subInfo == null) {
            return "";
        }
        // It is the sim card name, and it should be the same name as the sim page.
        CharSequence simCardName = subInfo.getDisplayName();
        return TextUtils.isEmpty(simCardName) ? "" : simCardName.toString();
    }
}
