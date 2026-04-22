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

package com.android.settings.security;

import android.app.Dialog;
import android.os.Bundle;
import android.util.Log;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.android.settings.R;
import com.android.settingslib.utils.StringUtil;

/**
 * Dialog for entering the current or new SIM card PIN. Used when the user wants to change the SIM
 * card's PIN.
 */
public class EnterSimPinDialogFragment extends DialogFragment {
    private static final String KEY_TITLE = "dialog_title";
    private static final String KEY_MESSAGE = "dialog_message";
    private static final String KEY_REMAINING_ATTEMPTS = "remaining_attempts";
    private static final String KEY_VIEW_MODEL_KEY = "view_model_key";

    private static final String TAG = "SimPinDialog";

    public EnterSimPinDialogFragment() {
        super();
    }

    // TODO: b/487265436 - replace the need for this entirely
    public interface SimPinEntryListener {
        /**
         * Called when the user has entered a PIN and confirmed it.
         *
         * @param pin provided by the user.
         */
        void onPinEntered(String pin);

        /** Called when the user has cancelled PIN entry. */
        void onEntryCancelled();
    }

    private static EnterSimPinDialogFragment createFragmentWithArgs(
            int dialogTitleResource, int dialogMessageResource, @Nullable String viewModelKey) {
        return createFragmentWithArgs(
                dialogTitleResource,
                dialogMessageResource,
                /* attemptsRemaining= */ 0,
                viewModelKey);
    }

    private static EnterSimPinDialogFragment createFragmentWithArgs(
            int dialogTitleResource,
            int dialogMessageResource,
            int attemptsRemaining,
            @Nullable String viewModelKey) {
        Bundle args = new Bundle();
        args.putInt(KEY_TITLE, dialogTitleResource);
        args.putInt(KEY_MESSAGE, dialogMessageResource);
        args.putInt(KEY_REMAINING_ATTEMPTS, attemptsRemaining);
        if (viewModelKey != null) {
            args.putString(KEY_VIEW_MODEL_KEY, viewModelKey);
        }

        EnterSimPinDialogFragment fragment = new EnterSimPinDialogFragment();
        fragment.setArguments(args);
        return fragment;
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user starts the
     * journey to protect the SIM with a PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPin() {
        return createFragmentWithArgs(
                R.string.provide_current_sim_pin_title, R.string.provide_current_sim_pin, null);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user initiates
     * turning off the manual SIM PIN protection.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToTurnOff() {
        return createFragmentWithArgs(
                R.string.turn_off_manual_sim_pin_title, R.string.provide_current_sim_pin, null);
    }

    /**
     * Same as {@code newEnterCurrentPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinWithHint() {
        return createFragmentWithArgs(
                R.string.provide_current_sim_pin_title, R.string.sim_invalid_pin_hint, null);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user has already
     * tried entering a PIN but the PIN provided is wrong.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPin(int numAttemptsRemaining) {
        return createFragmentWithArgs(
                R.string.provide_current_sim_pin_title,
                R.string.enter_current_sim_pin_after_mismatch,
                numAttemptsRemaining,
                null);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user the process
     * of changing the SIM card's PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newChangeCurrentPin(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.sim_pin_change, R.string.provide_current_sim_pin, viewModelKey);
    }

    /**
     * Same as {@code newChangeCurrentPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newChangeCurrentPinWithHint(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.sim_pin_change, R.string.sim_invalid_pin_hint, viewModelKey);
    }

    /**
     * Same as {@code newEnterCurrentPin} but with a hint about the correct format of the PIN, for
     * the flow when the user tries to change the SIM PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newChangeCurrentPin(
            int numAttemptsRemaining, String viewModelKey) {
        return createFragmentWithArgs(
                R.string.sim_pin_change,
                R.string.enter_current_sim_pin_after_mismatch,
                numAttemptsRemaining,
                viewModelKey);
    }

    /**
     * Returns a dialog asking the user to enter the new SIM PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterNewPin(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.provide_new_sim_pin_title, R.string.provide_new_sim_pin, viewModelKey);
    }

    /**
     * Same as {@code newEnterNewPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterNewPinWithHint(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.provide_new_sim_pin_title, R.string.sim_invalid_pin_hint, viewModelKey);
    }

    /**
     * Returns a dialog asking the user to confirm the new SIM PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newConfirmNewPin(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.confirm_new_sim_pin_title, R.string.sim_reenter_new, viewModelKey);
    }

    /**
     * Same as {@code newConfirmNewPin} but informing the user there is a mismatch between the two
     * PINs they have provided as the new PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newConfirmNewPinAfterMismatch(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.provide_new_sim_pin_title,
                R.string.confirm_new_sim_pin_after_mismatch,
                viewModelKey);
    }

    /**
     * Same as {@code newConfirmNewPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newConfirmNewPinInstanceWithHint(String viewModelKey) {
        return createFragmentWithArgs(
                R.string.confirm_new_sim_pin_title, R.string.sim_invalid_pin_hint, viewModelKey);
    }

    @Override
    public @NonNull Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        int dialogTitleResource = args.getInt(KEY_TITLE);
        int dialogMessageResource = args.getInt(KEY_MESSAGE);
        int attemptsRemaining = args.getInt(KEY_REMAINING_ATTEMPTS);

        AlertDialog.Builder builder =
                new AlertDialog.Builder(getActivity())
                        .setTitle(dialogTitleResource)
                        .setCancelable(true)
                        .setPositiveButton(
                                R.string.sim_enter_ok,
                                (dialog, which) -> invokePinEnteredCallback())
                        .setNegativeButton(
                                com.android.internal.R.string.cancel,
                                (dialog, which) -> invokeCancelCallback());

        if (attemptsRemaining == 0) {
            builder.setMessage(dialogMessageResource);
        } else {
            builder.setMessage(
                    StringUtil.getIcuPluralsString(
                            getContext(), attemptsRemaining, dialogMessageResource));
        }

        builder.setView(R.layout.dialog_provide_sim_pin_entry);
        return builder.create();
    }

    @Nullable
    private SimPinEntryListener getPinEntryListener() {
        Fragment parent = getParentFragment();
        if (parent == null || !(parent instanceof SimPinEntryListener)) {
            return null;
        }
        return (SimPinEntryListener) parent;
    }

    @Nullable
    private ChangeSimPinViewModel getViewModel() {
        Fragment parent = getParentFragment();
        if (parent == null) {
            return null;
        }

        String viewModelKey = requireArguments().getString(KEY_VIEW_MODEL_KEY);
        if (viewModelKey != null) {
            return new ViewModelProvider(parent).get(viewModelKey, ChangeSimPinViewModel.class);
        }

        // If there's no key, it's a legacy flow. Do not instantiate a rogue ViewModel.
        return null;
    }

    private void invokePinEnteredCallback() {
        EditText pinInput = getDialog().findViewById(R.id.current_sim_pin);
        String pin = pinInput.getText().toString();

        ChangeSimPinViewModel vm = getViewModel();
        if (vm != null) {
            vm.handlePinEntered(pin);
            dismiss();
            return;
        }

        // TODO: b/487265436 - remove this block entirely once fully migrated
        SimPinEntryListener listener = getPinEntryListener();
        if (listener != null) {
            listener.onPinEntered(pin);
        } else {
            Log.w(
                    TAG,
                    "No parent listener and no ViewModel key provided; entered PIN will have no"
                            + " impact.");
        }
        dismiss();
    }

    private void invokeCancelCallback() {
        dismiss();

        ChangeSimPinViewModel vm = getViewModel();
        if (vm != null) {
            vm.handleEntryCancelled();
            return;
        }

        // TODO: b/487265436 - remove this block entirely once fully migrated
        SimPinEntryListener listener = getPinEntryListener();
        if (listener != null) {
            listener.onEntryCancelled();
        }
    }
}
