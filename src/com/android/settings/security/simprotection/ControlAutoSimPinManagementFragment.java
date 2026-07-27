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
import android.telephony.TelephonyManager;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceCategory;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.widget.PreferenceCategoryController;

import java.util.Arrays;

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
            if (args.containsKey("slot_index")) {
                mSlotIndex = args.getInt("slot_index", 0);
            } else if (args.containsKey(android.provider.Settings.EXTRA_SUB_ID)) {
                int subId =
                        args.getInt(
                                android.provider.Settings.EXTRA_SUB_ID,
                                SubscriptionManager.INVALID_SUBSCRIPTION_ID);
                int slotIndex = mAutoManagedSimPinHelper.getSlotIndexForSubscriptionId(subId);
                mSlotIndex =
                        slotIndex != SubscriptionManager.INVALID_SIM_SLOT_INDEX ? slotIndex : 0;
            }
        }

        getLifecycle()
                .addObserver(
                        new SimStateChangeObserver<>(
                                context,
                                /* stateSupplier= */ () ->
                                        mAutoManagedSimPinHelper.getSubscriptionIdForSlot(
                                                mSlotIndex),
                                /* onStateChangedAction= */ this::finishActivityIfAlive));

        ManualSimProtectionModePreferenceController manualController =
                use(ManualSimProtectionModePreferenceController.class);
        AutomaticSimProtectionModePreferenceController automaticController =
                use(AutomaticSimProtectionModePreferenceController.class);

        use(SimPinProtectionToggleController.class).init(mSlotIndex, this);
        use(ShowAutoManagedSimPinController.class).init(mSlotIndex, this);
        manualController.init(mSlotIndex, this);
        automaticController.init(mSlotIndex, this);
        use(ChangeSimPinPreferenceController.class).init(mSlotIndex, this);
        use(PreferenceCategoryController.class)
                .setChildren(Arrays.asList(automaticController, manualController));
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getChildFragmentManager()
                .setFragmentResultListener(
                        DisplaySimPinDialogFragment.ACTION_DISPLAY_SIM_PIN_DISMISSED,
                        this,
                        (requestKey, bundle) -> {
                            if (isShowPinDialogRequested()) {
                                finishActivityIfAlive();
                            }
                        });

        if (!isShowPinDialogRequested()
                && mAutoManagedSimPinHelper.getSubscriptionIdForSlot(mSlotIndex)
                        == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            finishActivityIfAlive();
            return;
        }

        use(SimPinProtectionToggleController.class).obtainViewModel();
        use(ManualSimProtectionModePreferenceController.class).obtainViewModel();
        use(AutomaticSimProtectionModePreferenceController.class).obtainViewModel();
        use(ChangeSimPinPreferenceController.class).obtainViewModel();
        use(ShowAutoManagedSimPinController.class).obtainViewModel();

        updateSubscriptionTitle();

        if (savedInstanceState == null) {
            showPinDialogIfNeeded();
        }
    }

    private boolean isShowPinDialogRequested() {
        Bundle args = getArguments();
        return args != null && args.getBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, false);
    }

    private void showPinDialogIfNeeded() {
        if (!isShowPinDialogRequested()) {
            return;
        }

        int subId =
                getArguments()
                        .getInt(
                                android.provider.Settings.EXTRA_SUB_ID,
                                SubscriptionManager.INVALID_SUBSCRIPTION_ID);
        if (!SubscriptionManager.isValidSubscriptionId(subId)) {
            finishActivityIfAlive();
            return;
        }

        use(ShowAutoManagedSimPinController.class).showPinDialog(subId);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        use(SimPinProtectionToggleController.class).setupObservers(getViewLifecycleOwner());
        use(ChangeSimPinPreferenceController.class).setupObservers(getViewLifecycleOwner());
        use(ManualSimProtectionModePreferenceController.class)
                .setupObservers(getViewLifecycleOwner());
        use(AutomaticSimProtectionModePreferenceController.class)
                .setupObservers(getViewLifecycleOwner());
        use(ShowAutoManagedSimPinController.class).setupObservers(getViewLifecycleOwner());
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
            category.setTitle(mAutoManagedSimPinHelper.getSubscriptionName(info, mSlotIndex));
        }
    }

    private void finishActivityIfAlive() {
        if (getActivity() != null && !getActivity().isFinishing()) {
            getActivity().finish();
        }
    }
}
