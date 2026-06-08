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

package com.android.settings.security.simprotection;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;

/**
 * Fragment for SIM PIN management features (starting with automatic SIM PIN management, manual SIM
 * PIN management will be migrated to this fragment as well).
 *
 * <p>This is the container fragment for showing the automatically-generated SIM PIN.
 */
public class ControlAutoSimPinManagementFragment extends DashboardFragment {

    private static final String TAG = "ControlAutoSimPinFrag";
    private static final String PREF_KEY_RADIOBUTTON_GROUP = "radiobutton_group";

    private int mSlotIndex = 0;
    private AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.AUTOMATIC_SIM_PIN_MANAGEMENT;
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);

        mAutoManagedSimPinHelper = new AutoManagedSimPinHelper(context);

        Bundle args = getArguments();
        if (args != null) {
            mSlotIndex = args.getInt("slot_index", 0);
        }

        use(ShowAutoManagedSimPinController.class).init(mSlotIndex, this);
        use(ManualSimProtectionModePreferenceController.class).init(mSlotIndex, this);
        use(AutomaticSimProtectionModePreferenceController.class).init(mSlotIndex, this);
        use(ChangeSimPinPreferenceController.class).init(mSlotIndex, this);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        use(ManualSimProtectionModePreferenceController.class).obtainViewModel();
        use(AutomaticSimProtectionModePreferenceController.class).obtainViewModel();
        use(ChangeSimPinPreferenceController.class).obtainViewModel();

        updateSubscriptionTitle();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        use(ChangeSimPinPreferenceController.class).setupObservers(getViewLifecycleOwner());
        use(ManualSimProtectionModePreferenceController.class)
                .setupObservers(getViewLifecycleOwner());
        use(AutomaticSimProtectionModePreferenceController.class)
                .setupObservers(getViewLifecycleOwner());
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.sim_protection_settings;
    }

    private void updateSubscriptionTitle() {
        PreferenceCategory category = findPreference(PREF_KEY_RADIOBUTTON_GROUP);
        if (category == null) {
            return;
        }

        int subId = mAutoManagedSimPinHelper.getSubscriptionIdForSlot(mSlotIndex);
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return;
        }

        SubscriptionManager subscriptionManager =
                getContext().getSystemService(SubscriptionManager.class);

        if (subscriptionManager != null) {
            SubscriptionInfo info = subscriptionManager.getActiveSubscriptionInfo(subId);
            category.setTitle(
                    AutoManagedSimPinHelper.getSubscriptionName(getContext(), info, mSlotIndex));
        }
    }
}
