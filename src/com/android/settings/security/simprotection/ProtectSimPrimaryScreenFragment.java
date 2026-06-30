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
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.network.telephony.ConvertToEsimPreferenceController;

import com.google.common.collect.ImmutableList;

import java.util.List;

/**
 * Fragment for showing the PrimarySwitchPreference toggle for toggling SIM protection (in general)
 * on/off.
 */
public class ProtectSimPrimaryScreenFragment extends DashboardFragment {

    private static final String TAG = "ProtectSimPrimaryFrag";

    // Must match the preference category IDs in res/xml/automatic_sim_lock_protection_settings.xml.
    private static final String SIM_PREFERENCE_CATEGORY_KEY = "category_sim_card_slot_";
    // There are multiple controllers for changing the SIM PIN preferences - one for each slot.
    private List<ChangeSimPinPreferenceController> mChangePinControllers;
    // There are multiple SIM PIN toggle controllers - one for each slot and potentially multiple
    // for a given slot, to handle manual and automatic PIN management modes.
    private List<SimPinProtectionToggleController> mControllers;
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
        onAttach(context, new AutoManagedSimPinHelper(context));
    }

    @VisibleForTesting
    void onAttach(Context context, AutoManagedSimPinHelper autoManagedSimPinHelper) {
        super.onAttach(context);

        mAutoManagedSimPinHelper = autoManagedSimPinHelper;

        getLifecycle()
                .addObserver(
                        new SimStateChangeObserver<>(
                                context,
                                /* stateSupplier= */ () ->
                                        ImmutableList.of(
                                                mAutoManagedSimPinHelper.getSubscriptionIdForSlot(
                                                        0),
                                                mAutoManagedSimPinHelper.getSubscriptionIdForSlot(
                                                        1)),
                                /* onStateChangedAction= */ this::finishActivityIfAlive));

        mControllers = useAll(SimPinProtectionToggleController.class);
        for (SimPinProtectionToggleController controller : mControllers) {
            // If the controller's preference key indicates it's for the first slot, set slot
            // index as 0. Otherwise, check if it's for the second slot, and set slot index as 1.
            if (controller.getPreferenceKey().endsWith("_0")) {
                controller.init(/* slotIndex= */ 0, this);
            } else if (controller.getPreferenceKey().endsWith("_1")) {
                controller.init(/* slotIndex= */ 1, this);
            }
        }

        mChangePinControllers = useAll(ChangeSimPinPreferenceController.class);
        for (ChangeSimPinPreferenceController controller : mChangePinControllers) {
            // If the controller's preference key indicates it's for the first slot, set slot
            // index as 0. Otherwise, check if it's for the second slot, and set slot index as 1.
            if (controller.getPreferenceKey().endsWith("_0")) {
                controller.init(/* slotIndex= */ 0, this);
            } else if (controller.getPreferenceKey().endsWith("_1")) {
                controller.init(/* slotIndex= */ 1, this);
            }
        }

        List<ConvertToEsimPreferenceController> convertToEsimControllers =
                useAll(ConvertToEsimPreferenceController.class);
        for (ConvertToEsimPreferenceController controller : convertToEsimControllers) {
            String prefKey = controller.getPreferenceKey();
            if (prefKey.endsWith("_0")) {
                controller.init(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(0), this);
            } else if (prefKey.endsWith("_1")) {
                controller.init(mAutoManagedSimPinHelper.getSubscriptionIdForSlot(1), this);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        for (SimPinProtectionToggleController controller : mControllers) {
            controller.setupObservers(getViewLifecycleOwner());
        }

        for (ChangeSimPinPreferenceController controller : mChangePinControllers) {
            controller.setupObservers(getViewLifecycleOwner());
        }
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.automatic_sim_lock_protection_settings;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);

        if (mAutoManagedSimPinHelper.getSubscriptionIdForSlot(0)
                        == SubscriptionManager.INVALID_SUBSCRIPTION_ID
                && mAutoManagedSimPinHelper.getSubscriptionIdForSlot(1)
                        == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            finishActivityIfAlive();
            return;
        }

        for (SimPinProtectionToggleController controller : mControllers) {
            controller.obtainViewModel();
        }

        for (ChangeSimPinPreferenceController controller : mChangePinControllers) {
            controller.obtainViewModel();
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        // 2 maximum UI categories
        for (int i = 0; i < 2; i++) {
            initSlotHeader(i);
        }

        forceUpdatePreferences();
    }

    private void initSlotHeader(int slotIndex) {
        String categoryKey = SIM_PREFERENCE_CATEGORY_KEY + slotIndex;
        PreferenceCategory category = findPreference(categoryKey);

        if (category == null) {
            Log.d(TAG, "Missing preference for category " + categoryKey);
            return;
        }

        int subId = mAutoManagedSimPinHelper.getSubscriptionIdForSlot(slotIndex);

        // If no SIM maps to this index, hide the category block completely
        if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            category.setVisible(false);
            return;
        }

        SubscriptionManager subscriptionManager =
                getContext().getSystemService(SubscriptionManager.class);
        SubscriptionInfo info = subscriptionManager.getActiveSubscriptionInfo(subId);

        category.setTitle(
                AutoManagedSimPinHelper.getSubscriptionName(getContext(), info, slotIndex));
        category.setVisible(true);
    }

    private void finishActivityIfAlive() {
        if (getActivity() != null && !getActivity().isFinishing()) {
            getActivity().finish();
        }
    }
}
