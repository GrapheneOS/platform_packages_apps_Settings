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

import android.content.Context;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.security.simprotection.model.ActionRequest;
import com.android.settings.security.simprotection.model.ShowAutoManagedSimPinViewModel;
import com.android.settings.security.simprotection.model.SimPinViewModelEvent;

/**
 * Controller for showing the automatically-generated SIM PIN. Ensures that the user is
 * authenticated before calling into the TelephonyManager for retrieving the SIM PIN.
 */
public class ShowAutoManagedSimPinController extends BasePreferenceController
        implements Preference.OnPreferenceClickListener {
    private static final String TAG = "AutoManagedSimPin";
    // The tag used for the DialogFragment's showNow method.
    private static final String FRAGMENT_TAG = "PinShow";

    private SubscriptionManager mSubscriptionManager;

    private int mSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    private int mSlotIndex = 0;

    @Nullable private Fragment mFragment;

    private AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    @Nullable private String mRequestKey;
    @Nullable private ShowAutoManagedSimPinViewModel mViewModel;

    public ShowAutoManagedSimPinController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
        mAutoManagedSimPinHelper = new AutoManagedSimPinHelper(mContext);
    }

    @Override
    public int getAvailabilityStatus() {
        boolean isMainToggleOn = mAutoManagedSimPinHelper.isAnySimProtectionEnabled(mSubId);

        if (!isMainToggleOn) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        if (!mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId)) {
            return DISABLED_DEPENDENT_SETTING;
        }

        return AVAILABLE;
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
    public void updateState(Preference preference) {
        super.updateState(preference);

        preference.setEnabled(mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId));
    }

    @Override
    public boolean onPreferenceClick(@NonNull Preference preference) {
        if (mViewModel != null) {
            mViewModel.startFlow();
        }
        return true;
    }

    /** Initializes the controller with the sim slot and the parent fragment. */
    public void init(int slotIndex, Fragment fragment) {
        mSlotIndex = slotIndex;
        mSubId = mAutoManagedSimPinHelper.getSubscriptionIdForSlot(slotIndex);
        mFragment = fragment;
        mRequestKey = getClass().getSimpleName() + "_" + getPreferenceKey() + "_" + slotIndex;
    }

    /** Obtains the view model for use, recommended to be called during onCreate. */
    public void obtainViewModel() {
        if (mFragment != null && mRequestKey != null) {
            mViewModel =
                    new ViewModelProvider(mFragment)
                            .get(mRequestKey, ShowAutoManagedSimPinViewModel.class);
        }
    }

    /** Attaches observers to the ViewModel state. Called from the Fragment's onViewCreated. */
    public void setupObservers(LifecycleOwner viewLifecycleOwner) {
        if (mViewModel == null) {
            return;
        }
        mViewModel.getActionRequest().observe(viewLifecycleOwner, this::handleActionRequest);
    }

    private void handleActionRequest(@Nullable SimPinViewModelEvent<ActionRequest> event) {
        if (event == null || mViewModel == null) {
            return;
        }
        ActionRequest request = event.getContentIfNotHandled();
        if (request == null) {
            return;
        }

        switch (request) {
            case ActionRequest.PromptBiometrics biometrics -> showAuthenticationDialog();
            case ActionRequest.ShowGeneratedPin showGeneratedPin ->
                    showPinDialogInternal(showGeneratedPin.getGeneratedPin());
            case ActionRequest.ShowFetchPinErrorDialog error -> showPinDialogInternal(null);
            default -> Log.e(TAG, "Unknown action request received");
        }
    }

    /** Shows the authentication dialog (and if successful, the PIN). */
    public void showPinDialog(int subId) {
        mSubId = subId;
        if (mViewModel != null) {
            mViewModel.startFlow();
        }
    }

    private void showAuthenticationDialog() {
        if (!SubscriptionManager.isValidSubscriptionId(mSubId)) {
            Log.w(TAG, "Invalid subscription ID.");
            return;
        }
        final BiometricPrompt.AuthenticationCallback authenticationCallback =
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {
                        Log.d(TAG, "Authentication succeeded, asking for PIN.");
                        if (mViewModel != null) {
                            mViewModel.handleAuthenticationSuccess(mSubId);
                        }
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        Log.w(
                                TAG,
                                "Authentication error for showing PIN, error code "
                                        + errorCode
                                        + " message: "
                                        + errString);
                        if (isShowPinDialogRequested()
                                && mFragment != null
                                && mFragment.getActivity() != null
                                && !mFragment.getActivity().isFinishing()) {
                            mFragment.getActivity().finish();
                        }
                    }
                };

        mAutoManagedSimPinHelper.showAuthenticationPromptForCallback(authenticationCallback);
    }

    private boolean isShowPinDialogRequested() {
        if (mFragment == null) {
            return false;
        }
        Bundle args = mFragment.getArguments();
        return args != null && args.getBoolean(TelephonyManager.EXTRA_SHOW_PIN_DIALOG, false);
    }

    private String getCarrierName() {
        if (isShowPinDialogRequested()) {
            Bundle args = mFragment != null ? mFragment.getArguments() : null;
            if (args != null && args.containsKey(TelephonyManager.EXTRA_SIM_NAME)) {
                CharSequence simName = args.getCharSequence(TelephonyManager.EXTRA_SIM_NAME);
                if (!TextUtils.isEmpty(simName)) {
                    return simName.toString();
                }
            }
        }
        SubscriptionInfo info = mSubscriptionManager.getActiveSubscriptionInfo(mSubId);
        CharSequence displayName = mAutoManagedSimPinHelper.getSubscriptionName(info, mSlotIndex);
        return displayName != null ? displayName.toString() : "";
    }

    private void showPinDialogInternal(@Nullable String pin) {
        if (mFragment == null) {
            return;
        }
        String title =
                mContext.getString(R.string.sim_view_platform_managed_pin_title, getCarrierName());
        String message;
        if (pin != null) {
            message = mContext.getString(R.string.sim_view_platform_managed_pin_value, pin);
        } else {
            message = mContext.getString(R.string.sim_platform_managed_pin_failure);
        }
        boolean showSaveButton = !isShowPinDialogRequested();
        DisplaySimPinDialogFragment df =
                DisplaySimPinDialogFragment.newInstance(
                        title, message, pin, mSubId, showSaveButton);
        df.showNow(mFragment.getChildFragmentManager(), FRAGMENT_TAG);
    }
}
