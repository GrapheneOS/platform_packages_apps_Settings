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

import static com.google.common.base.Preconditions.checkNotNull;

import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.security.Flags;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;
import android.widget.CompoundButton;
import android.widget.CompoundButton.OnCheckedChangeListener;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.core.TogglePreferenceController;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.security.simprotection.model.ActionRequest;
import com.android.settings.security.simprotection.model.SimPinToggleViewModel;
import com.android.settings.security.simprotection.model.SimPinViewModelEvent;
import com.android.settings.widget.SettingsMainSwitchPreference;
import com.android.settingslib.PrimarySwitchPreference;

/**
 * Controller for the SIM card protection preference (automatic and manual PIN management).
 *
 * <p>It is responsible for enabling/disabling the preference (whether the SIM PIN is manually or
 * automatically managed), triggering the authentication dialog for enrollment/unenrollment and
 * reporting the correct status for the toggle.
 */
public class SimPinProtectionToggleController extends TogglePreferenceController
        implements OnCheckedChangeListener {
    private static final String TAG = "AutoManagedSimPin";
    private static final String MANUAL_PIN_ONLY_KEY = "sim_pin_manual_management_only_toggle";
    private static final String AUTO_PIN_KEY = "sim_pin_auto_management_toggle";
    private static final String INNER_TOGGLE_KEY = "sim_pin_auto_management_toggle_inner";

    private KeyguardManager mKeyguardManager;
    private SubscriptionManager mSubscriptionManager;

    private int mSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    @Nullable private String mRequestKey;

    // Used when android.security.Flags.enableAutoSimPinUi() is false or when auto mode unavailable,
    // in ProtectSimPrimaryScreenFragment.
    @Nullable private SwitchPreferenceCompat mSwitchPreference = null;

    // Used when android.security.Flags.enableAutoSimPinUi() is true and auto mode available, in
    // ProtectSimPrimaryScreenFragment.
    @Nullable private PrimarySwitchPreference mPrimarySwitchPreference = null;

    // Used in ControlAutoSimPinManagementFragment.
    @Nullable private SettingsMainSwitchPreference mSettingsMainSwitchPreference = null;
    @Nullable private DashboardFragment mFragment;
    private AutoManagedSimPinHelper mAutoManagedSimPinHelper;
    @Nullable private SimPinToggleViewModel mViewModel;

    public SimPinProtectionToggleController(
            @NonNull Context context, @NonNull String preferenceKey) {
        this(context, preferenceKey, new AutoManagedSimPinHelper(context));
    }

    @VisibleForTesting
    public SimPinProtectionToggleController(
            @NonNull Context context,
            @NonNull String preferenceKey,
            AutoManagedSimPinHelper autoManagedSimPinHelper) {
        super(context, preferenceKey);
        mSubscriptionManager = context.getSystemService(SubscriptionManager.class);
        mAutoManagedSimPinHelper = autoManagedSimPinHelper;
        mKeyguardManager = mContext.getSystemService(KeyguardManager.class);
    }

    /** Initializes the controller with the sim slot and the parent fragment. */
    public void init(int slotIndex, DashboardFragment fragment) {
        mFragment = fragment;
        mSubId = mAutoManagedSimPinHelper.getSubscriptionIdForSlot(slotIndex);
        mRequestKey = getClass().getSimpleName() + "_" + getPreferenceKey() + "_" + slotIndex;
    }

    /** Obtains the view model for use, recommended to be called during onCreate. */
    public void obtainViewModel() {
        if (mFragment != null && mRequestKey != null) {
            mViewModel =
                    new ViewModelProvider(mFragment).get(mRequestKey, SimPinToggleViewModel.class);
        }
    }

    @VisibleForTesting
    public void setViewModelForTesting(SimPinToggleViewModel viewModel) {
        mViewModel = viewModel;
    }

    /** Attaches observers to the ViewModel state. Called from the Fragment's onViewCreated. */
    public void setupObservers(LifecycleOwner viewLifecycleOwner) {
        if (mViewModel == null) {
            return;
        }

        mViewModel.getUiActionRequest().observe(viewLifecycleOwner, this::handleUiAction);
        mViewModel.getFlowResult().observe(viewLifecycleOwner, this::handleFlowResult);

        if (mFragment != null && mRequestKey != null) {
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

    private void handleUiAction(@Nullable SimPinViewModelEvent<ActionRequest> event) {
        if (event == null || mViewModel == null) {
            return;
        }

        ActionRequest request = event.getContentIfNotHandled();
        if (request == null) {
            return;
        }

        switch (request) {
            case ActionRequest.PromptBiometrics promptBiometrics -> showAuthenticationDialog();
            case ActionRequest.ShowEnterCurrentPinDialog showPinDialog ->
                    handleShowPinDialogRequest(showPinDialog.getAttemptsRemaining());
            case ActionRequest.ShowInvalidPinFormatDialog showInvalidPinFormatDialog ->
                    handleShowInvalidPinFormatDialogRequest();
            case ActionRequest.ShowIncorrectPinDialog incorrectPinReq ->
                    handleShowIncorrectPinDialogRequest(incorrectPinReq.getAttemptsRemaining());
            case ActionRequest.ShowGeneratedPin generatedReq ->
                    showGeneratedPinDialog(generatedReq.getGeneratedPin());
            default -> Log.e(TAG, "Unknown action request received");
        }
    }

    private void handleShowPinDialogRequest(int attemptsRemaining) {
        if (mViewModel == null || mRequestKey == null) {
            return;
        }

        EnterSimPinDialogFragment df =
                isTurningOffManualFlow()
                        ? EnterSimPinDialogFragment.newEnterCurrentPinToTurnOff(
                                attemptsRemaining, checkNotNull(mRequestKey))
                        : EnterSimPinDialogFragment.newEnterCurrentPin(
                                attemptsRemaining, checkNotNull(mRequestKey));
        showPinEntryDialog(df);
    }

    private void handleShowInvalidPinFormatDialogRequest() {
        if (mViewModel == null) {
            return;
        }

        String requestKey = checkNotNull(mRequestKey);
        EnterSimPinDialogFragment df =
                isTurningOffManualFlow()
                        ? EnterSimPinDialogFragment.newEnterCurrentPinToTurnOffWithHint(requestKey)
                        : EnterSimPinDialogFragment.newEnterCurrentPinWithHint(requestKey);

        showPinEntryDialog(df);
    }

    private void handleShowIncorrectPinDialogRequest(int attemptsRemaining) {
        if (mViewModel == null) {
            return;
        }

        String requestKey = checkNotNull(mRequestKey);
        EnterSimPinDialogFragment df =
                isTurningOffManualFlow()
                        ? EnterSimPinDialogFragment.newEnterCurrentPinToTurnOffAfterMismatch(
                                attemptsRemaining, requestKey)
                        : EnterSimPinDialogFragment.newEnterCurrentPinAfterMismatch(
                                attemptsRemaining, requestKey);

        showPinEntryDialog(df);
    }

    private boolean isTurningOffManualFlow() {
        return mViewModel != null
                && mViewModel.getActiveFlow()
                        == SimPinToggleViewModel.ToggleFlow.TURNING_OFF_MANUAL;
    }

    private void handleFlowResult(
            @Nullable SimPinViewModelEvent<SimPinToggleViewModel.ToggleFlowResult> event) {
        if (event == null || mViewModel == null) {
            return;
        }

        SimPinToggleViewModel.ToggleFlowResult result = event.getContentIfNotHandled();
        if (result == null) {
            return;
        }

        if (result.resultCode() == SimPinToggleViewModel.ResultCode.CANCELLED) {
            setPreferenceState(isChecked());
            return;
        }

        boolean success = result.resultCode() == SimPinToggleViewModel.ResultCode.SUCCESS;
        switch (result.flow()) {
            case TURNING_ON_MANUAL -> {
                if (success) {
                    setPreferenceState(true);
                } else {
                    setPreferenceState(false, mContext.getString(R.string.sim_pin_enable_failed));
                }
            }
            case TURNING_OFF_MANUAL -> {
                if (success) {
                    setPreferenceState(false);
                } else {
                    setPreferenceState(true, mContext.getString(R.string.sim_pin_disable_failed));
                }
            }
            case TURNING_ON_AUTOMATIC -> {
                if (success) {
                    setPreferenceState(true);
                } else {
                    setPreferenceState(false, mContext.getString(R.string.sim_enrollment_failed));
                }
            }
            case TURNING_OFF_AUTOMATIC -> {
                if (success) {
                    setPreferenceState(false);
                } else {
                    setPreferenceState(true, mContext.getString(R.string.sim_pin_disable_failed));
                }
            }
            default -> Log.e(TAG, "Unknown flow specified in flow result");
        }
    }

    @Override
    public boolean isChecked() {
        boolean isPlatformManaged =
                mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId);
        boolean isIccLockEnabled = mAutoManagedSimPinHelper.isIccLockEnabled(mSubId);

        return isPlatformManaged || isIccLockEnabled;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        if (mViewModel == null) {
            return false;
        }

        if (isChecked) {
            enableManualOrAutomaticSimPin();
        } else {
            disableManualOrAutomaticSimPin();
        }

        // The check state changes by default, so indicate that it was changed in case the user
        // cancels later and it has to be un-checked.
        return true;
    }

    private void enableManualOrAutomaticSimPin() {
        if (mViewModel == null) {
            return;
        }

        boolean useAuto = mAutoManagedSimPinHelper.isAutoPinManagementAvailable(mSubId);

        if (useAuto) {
            Log.i(TAG, "Enrolling into automatic PIN management.");
        } else {
            Log.i(TAG, "Enrolling into manual PIN management.");
        }
        mViewModel.startToggleOnFlow(mSubId, useAuto);
    }

    private void disableManualOrAutomaticSimPin() {
        if (mViewModel == null) {
            return;
        }

        if (mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId)) {
            mViewModel.startToggleOffFlow(mSubId, /* isAuto= */ true);
        } else if (mAutoManagedSimPinHelper.isIccLockEnabled(mSubId)) {
            mViewModel.startToggleOffFlow(mSubId, /* isAuto= */ false);
        } else {
            Log.e(TAG, "Error: SIM PIN not automatically or manually managed.");
        }
    }

    private boolean isEmbedded() {
        if (!SubscriptionManager.isValidSubscriptionId(mSubId)) {
            return false;
        }

        SubscriptionInfo subInfo = mSubscriptionManager.getActiveSubscriptionInfo(mSubId);
        return subInfo != null && subInfo.isEmbedded();
    }

    @Override
    public int getAvailabilityStatus() {
        if (!mSubscriptionManager.isValidSubscriptionId(mSubId)) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        boolean isAutoAvailable = mAutoManagedSimPinHelper.isAutoPinManagementAvailable(mSubId);

        // Manual PIN management only available: Show this preference as available but not
        // the other one.
        if (getPreferenceKey().startsWith(MANUAL_PIN_ONLY_KEY) && !isAutoAvailable) {
            return AVAILABLE;
        }

        // Automatic PIN management as well as manual PIN management: Show this preference as
        // available but not the other one.
        if (getPreferenceKey().startsWith(AUTO_PIN_KEY) && isAutoAvailable) {
            return AVAILABLE;
        }

        return CONDITIONALLY_UNAVAILABLE;
    }

    @Override
    public CharSequence getSummary() {
        if (INNER_TOGGLE_KEY.equals(getPreferenceKey())) {
            return null;
        }
        return mContext.getResources().getString(getSummaryResId());
    }

    private int getSummaryResId() {
        if (mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId)) {
            return R.string.sim_protection_mode_protected_by_platform;
        } else if (mAutoManagedSimPinHelper.isIccLockEnabled(mSubId)) {
            return R.string.sim_protection_mode_manually_managed;
        } else if (!isDeviceSecure() && Flags.enableAutoSimPinUi()) {
            return R.string.sim_protection_mode_lskf_required;
        }
        return R.string.sim_choose_protection_mode_title;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_security;
    }

    @Override
    public void updateState(Preference preference) {
        super.updateState(preference);

        // means it's about to become visible for the first time
        if (!preference.isVisible()
                && mFragment != null
                && mFragment.getPreferenceScreen() != null) {
            displayPreference(mFragment.getPreferenceScreen());
        }

        refreshSummary(preference);
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);

        Preference pref = screen.findPreference(getPreferenceKey());
        if (pref instanceof PrimarySwitchPreference) {
            mPrimarySwitchPreference = (PrimarySwitchPreference) pref;
        } else if (pref instanceof SettingsMainSwitchPreference) {
            mSettingsMainSwitchPreference = (SettingsMainSwitchPreference) pref;
            mSettingsMainSwitchPreference.addOnSwitchChangeListener(this);
        } else if (pref instanceof SwitchPreferenceCompat) {
            mSwitchPreference = (SwitchPreferenceCompat) pref;
        } else {
            Log.e(TAG, "No correct preference found for key: " + getPreferenceKey());
            return;
        }

        if (!mSubscriptionManager.isValidSubscriptionId(mSubId)) {
            Log.w(TAG, "invalid subscription, returning.");
            return;
        }

        pref.setTitle(
                isEmbedded()
                        ? R.string.esim_pin_management_toggle
                        : R.string.sim_auto_pin_management_toggle);

        setPreferenceSummary(getSummary());
    }

    @Override
    public void onCheckedChanged(@NonNull CompoundButton buttonView, boolean isChecked) {
        if (isChecked != isChecked()) {
            setChecked(isChecked);
        }
    }

    private boolean isDeviceSecure() {
        return mKeyguardManager != null ? mKeyguardManager.isDeviceSecure() : false;
    }

    private void setPreferenceSummary(CharSequence summary) {
        if (INNER_TOGGLE_KEY.equals(getPreferenceKey())) {
            summary = null;
        }

        if (mPrimarySwitchPreference != null) {
            mPrimarySwitchPreference.setSummary(summary);
        } else if (mSettingsMainSwitchPreference != null) {
            mSettingsMainSwitchPreference.setSummary(summary);
        } else if (mSwitchPreference != null) {
            mSwitchPreference.setSummary(summary);
        }
    }

    private void setPreferenceState(boolean isChecked) {
        setPreferenceState(isChecked, null);
    }

    private void setPreferenceState(boolean isChecked, @Nullable CharSequence tempSummary) {
        if (mPrimarySwitchPreference != null) {
            mPrimarySwitchPreference.setChecked(isChecked);
        } else if (mSettingsMainSwitchPreference != null) {
            mSettingsMainSwitchPreference.setChecked(isChecked);
        } else if (mSwitchPreference != null) {
            mSwitchPreference.setChecked(isChecked);
        }
        // Required to ensure that the checked state of the preference is updated.
        if (mFragment != null) {
            mFragment.forceUpdatePreferences();
        }

        if (tempSummary != null) {
            setPreferenceSummary(tempSummary);
        }
    }

    private void showPinEntryDialog(EnterSimPinDialogFragment df) {
        if (mFragment != null) {
            df.showNow(mFragment.getChildFragmentManager(), "PinDialog");
        }
    }

    private void showGeneratedPinDialog(String generatedPin) {
        if (mFragment != null && generatedPin != null) {
            String title = mContext.getString(R.string.sim_display_platform_managed_pin);
            String message =
                    mContext.getString(R.string.sim_platform_managed_pin_value, generatedPin);
            DisplaySimPinDialogFragment df =
                    DisplaySimPinDialogFragment.newInstance(title, message, generatedPin, mSubId);
            df.showNow(mFragment.getChildFragmentManager(), "PinShow");
        }
    }

    private void showAuthenticationDialog() {
        final BiometricPrompt.AuthenticationCallback authenticationCallback =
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
}
