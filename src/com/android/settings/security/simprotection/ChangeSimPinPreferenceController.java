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

import static com.android.settings.security.simprotection.model.ChangeSimPinViewModel.ErrorType.INVALID_FORMAT;

import android.content.Context;
import android.os.Bundle;
import android.telephony.PinResult;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.security.simprotection.model.ChangeSimPinViewModel;
import com.android.settings.security.simprotection.model.SimPinViewModelEvent;

/**
 * Controller for changing the SIM card's PIN when it's managed by the user. This controller can be
 * used for the preference on the main "SIM lock protection mode" screen or in the inner screen
 * (when the UI for automatic SIM PIN management is turned on).
 *
 * <p>To differentiate between the two, the controller checks if its preference key starts with
 * PREFERENCE_ON_PRIMARY_SCREEN. On the primary screen, it will mark the preference as unavailable
 * if automatic SIM PIN management is available. Furthermore, if the UI for automatic SIM PIN
 * management is enabled overall, it will also remain hidden when the PIN cannot be changed (instead
 * of being shown as disabled).
 */
public class ChangeSimPinPreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceClickListener {
    protected static final String TAG = "SimPinController";

    private static final String PREFERENCE_ON_PRIMARY_SCREEN =
            "change_manually_managed_sim_pin_primary_screen";

    private final AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    private final SubscriptionManager mSubscriptionManager;

    private int mSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    private String mRequestKey;

    @Nullable private DashboardFragment mFragment;
    @Nullable private ChangeSimPinViewModel mViewModel;

    public ChangeSimPinPreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        this(context, preferenceKey, new AutoManagedSimPinHelper(context));
    }

    @VisibleForTesting
    public ChangeSimPinPreferenceController(
            @NonNull Context context,
            @NonNull String preferenceKey,
            AutoManagedSimPinHelper helper) {
        super(context, preferenceKey);
        mAutoManagedSimPinHelper = helper;
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
    }

    /** Initializes the controller with the sim slot and the parent fragment. */
    public void init(int slotIndex, DashboardFragment fragment) {
        mSubId = mAutoManagedSimPinHelper.getSubscriptionIdForSlot(slotIndex);
        mFragment = fragment;
        mRequestKey = getClass().getSimpleName() + "_" + getPreferenceKey() + "_" + slotIndex;
    }

    /** Obtains the view model for use, recommended to be called during onCreate. */
    public void obtainViewModel() {
        // Bind the ViewModel explicitly using this controller's unique key
        mViewModel = new ViewModelProvider(mFragment).get(mRequestKey, ChangeSimPinViewModel.class);
    }

    /** Attaches observers to the ViewModel state. Called from the Fragment's onViewCreated. */
    public void setupObservers(LifecycleOwner viewLifecycleOwner) {
        if (mViewModel == null) {
            return;
        }

        mViewModel.getDialogRequest().observe(viewLifecycleOwner, this::handleDialogRequest);
        mViewModel.getPinChangeResult().observe(viewLifecycleOwner, this::handlePinChangeResult);
        mViewModel.getCancelEvent().observe(viewLifecycleOwner, this::handleCancelEvent);

        if (mFragment != null) {
            mFragment
                    .getChildFragmentManager()
                    .setFragmentResultListener(
                            mRequestKey, viewLifecycleOwner, this::handleFragmentResult);
        }
    }

    private void handleFragmentResult(String requestKey, Bundle bundle) {
        if (mViewModel == null) {
            return;
        }

        if (bundle.getBoolean(EnterSimPinDialogFragment.BUNDLE_KEY_CANCELLED, false)) {
            mViewModel.handleEntryCancelled();
        } else if (bundle.containsKey(EnterSimPinDialogFragment.BUNDLE_KEY_PIN)) {
            String pin = bundle.getString(EnterSimPinDialogFragment.BUNDLE_KEY_PIN);
            mViewModel.handlePinEntered(pin);
        }
    }

    private void handleDialogRequest(
            @Nullable SimPinViewModelEvent<ChangeSimPinViewModel.DialogRequest> event) {
        if (event == null || mViewModel == null) {
            return;
        }

        ChangeSimPinViewModel.DialogRequest request = event.getContentIfNotHandled();
        if (request != null) {
            showPinEntryDialog(getDialogForRequest(request));
        }
    }

    private void handlePinChangeResult(@Nullable SimPinViewModelEvent<PinResult> event) {
        if (event == null || mViewModel == null) {
            return;
        }

        PinResult result = event.getContentIfNotHandled();
        if (result != null) {
            Toast.makeText(
                            mContext,
                            mContext.getResources().getString(R.string.sim_change_succeeded),
                            Toast.LENGTH_SHORT)
                    .show();
        }
    }

    private void handleCancelEvent(@Nullable SimPinViewModelEvent<Boolean> event) {
        if (event == null || mViewModel == null) {
            return;
        }

        Boolean cancelled = event.getContentIfNotHandled();
        if (Boolean.TRUE.equals(cancelled) && mFragment != null) {
            mFragment.forceUpdatePreferences();
        }
    }

    /**
     * @return true if the user may change the SIM card PIN: If the PIN requirement is on and the
     *     SIM is not enrolled into automatic PIN management.
     */
    @VisibleForTesting
    public boolean mayChangeSimPin() {
        return mAutoManagedSimPinHelper.isIccLockEnabled(mSubId)
                && !mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!mSubscriptionManager.isValidSubscriptionId(mSubId)) {
            Log.d(TAG, "Invalid subscription for " + getPreferenceKey());
            return CONDITIONALLY_UNAVAILABLE;
        }

        boolean isMainToggleOn = mAutoManagedSimPinHelper.isAnySimProtectionEnabled(mSubId);
        boolean isPrimaryScreen = getPreferenceKey().startsWith(PREFERENCE_ON_PRIMARY_SCREEN);

        // Hide entirely on the inner screen if the master toggle is OFF
        if (!isPrimaryScreen && !isMainToggleOn) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        if (isPrimaryScreen && mAutoManagedSimPinHelper.isAutoPinManagementAvailable(mSubId)) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        if (mayChangeSimPin()) {
            return AVAILABLE;
        }

        // See class documentation for an explanation of this behaviour.
        if (isPrimaryScreen && android.security.Flags.enableAutoSimPinUi()) {
            return CONDITIONALLY_UNAVAILABLE;
        }
        return DISABLED_DEPENDENT_SETTING;
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);
        preference.setEnabled(mayChangeSimPin());
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        Preference preference = screen.findPreference(getPreferenceKey());
        if (preference != null) {
            preference.setOnPreferenceClickListener(this);
        }
    }

    @Override
    public boolean onPreferenceClick(@NonNull Preference preference) {
        if (mViewModel != null) {
            mViewModel.startChangePinFlow(mSubId);
        }
        return true;
    }

    private void showPinEntryDialog(@Nullable EnterSimPinDialogFragment df) {
        if (df == null || mFragment == null) {
            return;
        }
        df.showNow(mFragment.getChildFragmentManager(), "CurrentPin");
    }

    @NonNull
    private EnterSimPinDialogFragment getDialogForRequest(
            ChangeSimPinViewModel.DialogRequest request) {
        return switch (request.state) {
            case ENTER_CURRENT_PIN -> getDialogForEnterCurrentPin(request, mRequestKey);
            case ENTER_NEW_PIN -> getDialogForEnterNewPin(request, mRequestKey);
            case CONFIRM_NEW_PIN -> getDialogForConfirmNewPin(request, mRequestKey);
            default -> throw new AssertionError("Unknown DialogRequest state");
        };
    }

    @NonNull
    private EnterSimPinDialogFragment getDialogForEnterCurrentPin(
            ChangeSimPinViewModel.DialogRequest request, String key) {
        return switch (request.errorType) {
            case INCORRECT_PIN ->
                    EnterSimPinDialogFragment.newChangeCurrentPinAfterMismatch(
                            request.attemptsRemaining, key);
            case INVALID_FORMAT -> EnterSimPinDialogFragment.newChangeCurrentPinWithHint(key);
            default ->
                    EnterSimPinDialogFragment.newChangeCurrentPin(request.attemptsRemaining, key);
        };
    }

    @NonNull
    private EnterSimPinDialogFragment getDialogForEnterNewPin(
            ChangeSimPinViewModel.DialogRequest request, String key) {
        if (request.errorType == INVALID_FORMAT) {
            return EnterSimPinDialogFragment.newEnterNewPinWithHint(key);
        }

        return EnterSimPinDialogFragment.newEnterNewPin(key);
    }

    @NonNull
    private EnterSimPinDialogFragment getDialogForConfirmNewPin(
            ChangeSimPinViewModel.DialogRequest request, String key) {
        return switch (request.errorType) {
            case MISMATCH -> EnterSimPinDialogFragment.newConfirmNewPinAfterMismatch(key);
            case INVALID_FORMAT -> EnterSimPinDialogFragment.newConfirmNewPinInstanceWithHint(key);
            default -> EnterSimPinDialogFragment.newConfirmNewPin(key);
        };
    }
}
