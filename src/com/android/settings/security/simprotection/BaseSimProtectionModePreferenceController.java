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
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;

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
import com.android.settings.security.simprotection.model.ActionRequest;
import com.android.settings.security.simprotection.model.SimProtectionModeViewModel;
import com.android.settings.security.simprotection.model.SimProtectionModeViewModel.RoutedSimPinViewModelEvent;
import com.android.settingslib.widget.SelectorWithWidgetPreference;

/** Base class for controllers of SIM protection-related preferences. */
public abstract class BaseSimProtectionModePreferenceController extends BasePreferenceController
        implements SelectorWithWidgetPreference.OnClickListener {
    protected static final String TAG = "SimPinController";

    @Nullable protected SelectorWithWidgetPreference mPreference;
    @Nullable protected DashboardFragment mFragment;

    protected int mSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    protected AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    protected TelephonyManager mTelephonyManager;
    protected SubscriptionManager mSubscriptionManager;

    protected String mRequestKey;
    protected SimProtectionModeViewModel mViewModel;

    public BaseSimProtectionModePreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        this(context, preferenceKey, new AutoManagedSimPinHelper(context));
    }

    @VisibleForTesting
    public BaseSimProtectionModePreferenceController(
            @NonNull Context context,
            @NonNull String preferenceKey,
            @NonNull AutoManagedSimPinHelper helper) {
        super(context, preferenceKey);
        mAutoManagedSimPinHelper = helper;
        mTelephonyManager = context.getSystemService(TelephonyManager.class);
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
    }

    /** Attaches observers to the ViewModel state. Called from the Fragment's onViewCreated. */
    public void setupObservers(LifecycleOwner viewLifecycleOwner) {
        if (mViewModel == null) {
            return;
        }
        mViewModel.getUiActionRequest().observe(viewLifecycleOwner, this::handleUiAction);
        mViewModel.getFlowResult().observe(viewLifecycleOwner, this::handleFlowResult);

        if (mFragment != null) {
            mFragment
                    .getChildFragmentManager()
                    .setFragmentResultListener(
                            mRequestKey, viewLifecycleOwner, this::handlePinEntryFragmentResult);
        }
    }

    private void handlePinEntryFragmentResult(String requestKey, Bundle bundle) {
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

    private void handleUiAction(@Nullable RoutedSimPinViewModelEvent<ActionRequest> event) {
        if (event == null || mViewModel == null || event.getTargetFlow() != getTargetFlow()) {
            return;
        }

        ActionRequest request = event.getContentIfNotHandled();
        if (request == null) {
            return;
        }

        switch (request) {
            case ActionRequest.PromptBiometrics promptBiometrics -> showAuthenticationDialog();
            case ActionRequest.ShowEnterCurrentPinDialog showPinDialog ->
                    showPinEntryDialog(
                            getEnterCurrentPinDialog(
                                    showPinDialog.getAttemptsRemaining(), mRequestKey));
            case ActionRequest.ShowInvalidPinFormatDialog showInvalidPinFormatDialog ->
                    showPinEntryDialog(getEnterCurrentPinWithHintDialog(mRequestKey));
            case ActionRequest.ShowIncorrectPinDialog incorrectPinReq ->
                    showPinEntryDialog(
                            getEnterCurrentPinDialogAfterMismatch(
                                    incorrectPinReq.getAttemptsRemaining(), mRequestKey));
            case ActionRequest.ShowGeneratedPin generatedReq ->
                    showGeneratedPinDialog(generatedReq.getGeneratedPin());
            case ActionRequest.ShowNewPinDialog showNewPinDialog ->
                    showPinEntryDialog(EnterSimPinDialogFragment.newEnterNewPin(mRequestKey));
            case ActionRequest.ShowNewPinWithHintDialog showNewPinWithHintDialog ->
                    showPinEntryDialog(
                            EnterSimPinDialogFragment.newEnterNewPinWithHint(mRequestKey));
            case ActionRequest.ShowConfirmNewPinDialog showConfirmNewPinDialog ->
                    showPinEntryDialog(EnterSimPinDialogFragment.newConfirmNewPin(mRequestKey));
            case ActionRequest.ShowConfirmNewPinAfterMismatchDialog mismatchDialog ->
                    showPinEntryDialog(
                            EnterSimPinDialogFragment.newConfirmNewPinAfterMismatch(mRequestKey));
            case ActionRequest.ShowConfirmNewPinWithHintDialog confirmWithHintDialog ->
                    showPinEntryDialog(
                            EnterSimPinDialogFragment.newConfirmNewPinInstanceWithHint(
                                    mRequestKey));
            default -> Log.e(TAG, "Unknown action request received");
        }
    }

    protected EnterSimPinDialogFragment getEnterCurrentPinWithHintDialog(String requestKey) {
        return EnterSimPinDialogFragment.newEnterCurrentPinWithHint(requestKey);
    }

    protected EnterSimPinDialogFragment getEnterCurrentPinDialog(
            int attemptsRemaining, String requestKey) {
        return EnterSimPinDialogFragment.newEnterCurrentPin(attemptsRemaining, requestKey);
    }

    protected EnterSimPinDialogFragment getEnterCurrentPinDialogAfterMismatch(
            int attemptsRemaining, String requestKey) {
        return EnterSimPinDialogFragment.newEnterCurrentPinAfterMismatch(
                attemptsRemaining, requestKey);
    }

    private void showGeneratedPinDialog(@Nullable String generatedPin) {
        if (mFragment != null && generatedPin != null) {
            String title = mContext.getString(R.string.sim_display_platform_managed_pin);
            String message =
                    mContext.getString(R.string.sim_platform_managed_pin_value, generatedPin);
            DisplaySimPinDialogFragment df =
                    DisplaySimPinDialogFragment.newInstance(title, message, generatedPin, mSubId);
            df.showNow(mFragment.getChildFragmentManager(), "PinShow");
        }
    }

    private void handleFlowResult(
            @Nullable RoutedSimPinViewModelEvent<SimProtectionModeViewModel.FlowResult> event) {
        if (event == null || event.getTargetFlow() != getTargetFlow()) {
            return;
        }

        SimProtectionModeViewModel.FlowResult result = event.getContentIfNotHandled();
        if (result != null) {
            // All existing flows result in enabling the target sim protection, so success will
            // always result in marking the target flow as checked, and failure as unchecked.
            boolean isChecked = result.isSuccess();
            setPreferenceCheckedAndRefresh(isChecked);
        }
    }

    @Override
    public void onRadioButtonClicked(SelectorWithWidgetPreference emiter) {
        if (isModeCurrentlyActive()) {
            // Already in this mode, return.
            return;
        }

        if (mViewModel != null) {
            startViewModelFlow(mSubId);
        }
    }

    private void showPinEntryDialog(EnterSimPinDialogFragment df) {
        if (mFragment != null) {
            df.showNow(mFragment.getChildFragmentManager(), "CurrentPin");
        }
    }

    private void showAuthenticationDialog() {
        BiometricPrompt.AuthenticationCallback authenticationCallback =
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {
                        if (mViewModel != null) {
                            mViewModel.handleAuthenticationSuccess();
                        }
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        Log.w(
                                TAG,
                                "Authentication error, error code "
                                        + errorCode
                                        + " message: "
                                        + errString);
                        if (mViewModel != null) {
                            mViewModel.handleAuthenticationError();
                        }
                    }
                };

        mAutoManagedSimPinHelper.showAuthenticationPromptForCallback(authenticationCallback);
    }

    @Override
    public int getAvailabilityStatus() {
        boolean isValidSubscription = mSubscriptionManager.isValidSubscriptionId(mSubId);
        if (!isValidSubscription) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        boolean isMainToggleOn = mAutoManagedSimPinHelper.isAnySimProtectionEnabled(mSubId);
        return isMainToggleOn ? AVAILABLE : CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mPreference = screen.findPreference(getPreferenceKey());
        mPreference.setOnClickListener(this);
        mPreference.setChecked(isModeCurrentlyActive());
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);

        if (preference instanceof SelectorWithWidgetPreference) {
            ((SelectorWithWidgetPreference) preference).setChecked(isModeCurrentlyActive());
        }
    }

    /**
     * Must be implemented by sub-classes to indicate whether the SIM protection mode is currently
     * active or not. Used to indicate whether the selector preference is checked.
     *
     * @return true if mode is currently active.
     */
    @VisibleForTesting
    public abstract boolean isModeCurrentlyActive();

    /**
     * Gets the target flow type for this controller.
     *
     * @return the ActiveFlow enum value corresponding to this controller.
     */
    @NonNull
    protected abstract SimProtectionModeViewModel.ActiveFlow getTargetFlow();

    /**
     * Starts the ViewModel flow associated with this controller.
     *
     * @param subId the subscription ID
     */
    protected abstract void startViewModelFlow(int subId);

    /** Initializes the controller with the sim slot and the parent fragment. */
    public void init(int slotIndex, DashboardFragment fragment) {
        mSubId = mAutoManagedSimPinHelper.getSubscriptionIdForSlot(slotIndex);
        mFragment = fragment;
        mRequestKey = getClass().getSimpleName() + "_" + getPreferenceKey() + "_" + slotIndex;
    }

    /** Obtains the view model for use, recommended to be called during onCreate. */
    public void obtainViewModel() {
        // Use a shared key so both Auto and Manual controllers bind to the same ViewModel
        String sharedViewModelKey = "SimProtectionModeViewModel_Slot_" + mSubId;
        mViewModel =
                new ViewModelProvider(mFragment)
                        .get(sharedViewModelKey, SimProtectionModeViewModel.class);
    }

    /**
     * Sets the state for the preference associated with the controller and forces a state update
     * for all preferences in the fragment. Requires all controllers in the fragment to implement
     * the {@code updateState} method.
     *
     * @param checked whether the preference is checked or not.
     */
    protected void setPreferenceCheckedAndRefresh(boolean checked) {
        if (mPreference == null) {
            return;
        }
        mPreference.setChecked(checked);
        if (mFragment != null) {
            mFragment.forceUpdatePreferences();
        }
    }
}
