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

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.method.LinkMovementMethod;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.android.settings.R;
import com.android.settingslib.Utils;
import com.android.settingslib.utils.StringUtil;

/**
 * Dialog for entering the current or new SIM card PIN. Used when the user wants to change the SIM
 * card's PIN.
 */
public class EnterSimPinDialogFragment extends DialogFragment {
    private static final String KEY_TITLE = "dialog_title";
    private static final String KEY_MESSAGE = "dialog_message";
    private static final String KEY_REMAINING_ATTEMPTS = "remaining_attempts";
    private static final String KEY_REQUEST_KEY = "request_key";
    private static final String KEY_HINT = "dialog_hint";
    private static final String KEY_POSITIVE_BUTTON = "positive_button";
    private static final String KEY_IS_ERROR = "is_error";
    private static final String KEY_SHOW_HELP_LINK = "show_help_link";

    /** Bundle key for returning the entered PIN. */
    public static final String BUNDLE_KEY_PIN = "entered_pin";

    /** Bundle key for returning a cancelled state. */
    public static final String BUNDLE_KEY_CANCELLED = "entry_cancelled";

    private static final String TAG = "SimPinDialog";

    public EnterSimPinDialogFragment() {
        super();
    }

    private static EnterSimPinDialogFragment createFragmentWithArgs(
            int dialogTitleResource,
            @Nullable Integer dialogMessageResource,
            @Nullable Integer dialogHintResource,
            @Nullable Integer positiveButtonResource,
            String requestKey) {
        return createFragmentWithArgs(
                dialogTitleResource,
                dialogMessageResource,
                dialogHintResource,
                positiveButtonResource,
                /* attemptsRemaining= */ 0,
                /* isError= */ false,
                /* showHelpLink= */ false,
                requestKey);
    }

    private static EnterSimPinDialogFragment createFragmentWithArgs(
            int dialogTitleResource,
            @Nullable Integer dialogMessageResource,
            @Nullable Integer dialogHintResource,
            @Nullable Integer positiveButtonResource,
            int attemptsRemaining,
            boolean isError,
            boolean showHelpLink,
            @Nullable String requestKey) {
        Bundle args = new Bundle();
        args.putInt(KEY_TITLE, dialogTitleResource);
        if (dialogMessageResource != null) {
            args.putInt(KEY_MESSAGE, dialogMessageResource);
        }
        if (dialogHintResource != null) {
            args.putInt(KEY_HINT, dialogHintResource);
        }
        if (positiveButtonResource != null) {
            args.putInt(KEY_POSITIVE_BUTTON, positiveButtonResource);
        }
        args.putInt(KEY_REMAINING_ATTEMPTS, attemptsRemaining);
        args.putBoolean(KEY_IS_ERROR, isError);
        args.putBoolean(KEY_SHOW_HELP_LINK, showHelpLink);
        if (requestKey != null) {
            args.putString(KEY_REQUEST_KEY, requestKey);
        }

        EnterSimPinDialogFragment fragment = new EnterSimPinDialogFragment();
        fragment.setArguments(args);
        return fragment;
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user initiates
     * turning off the manual SIM PIN protection.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToTurnOff(
            int attemptsRemaining, String requestKey) {
        Integer messageResId = attemptsRemaining > 0 ? R.string.sim_pin_attempts_left : null;
        return createFragmentWithArgs(
                R.string.turn_off_manual_sim_pin_title,
                messageResId,
                R.string.enter_current_sim_pin_hint,
                R.string.sim_enter_continue,
                attemptsRemaining,
                /* isError= */ false,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Same as {@code newEnterCurrentPinToTurnOff} but with a hint about the correct format of the
     * PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToTurnOffWithHint(String requestKey) {
        return createFragmentWithArgs(
                R.string.turn_off_manual_sim_pin_title,
                R.string.invalid_sim_pin_length_hint,
                R.string.enter_current_sim_pin_hint,
                R.string.sim_enter_continue,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user has already
     * tried entering a PIN to turn off manual SIM PIN protection, but the PIN provided is wrong.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToTurnOffAfterMismatch(
            int numAttemptsRemaining, String requestKey) {
        return createFragmentWithArgs(
                R.string.turn_off_manual_sim_pin_title,
                R.string.enter_current_sim_pin_after_mismatch,
                R.string.enter_current_sim_pin_hint,
                R.string.sim_enter_continue,
                numAttemptsRemaining,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user starts the
     * journey to protect the SIM with a PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPin(int attemptsRemaining, String requestKey) {
        Integer messageResId = attemptsRemaining > 0 ? R.string.sim_pin_attempts_left : null;
        return createFragmentWithArgs(
                R.string.provide_current_sim_pin_title,
                messageResId,
                R.string.enter_current_sim_pin_hint,
                R.string.sim_enter_continue,
                attemptsRemaining,
                /* isError= */ false,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Same as {@code newEnterCurrentPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinWithHint(String requestKey) {
        return createFragmentWithArgs(
                R.string.provide_current_sim_pin_title,
                R.string.invalid_sim_pin_length_hint,
                R.string.enter_current_sim_pin_hint,
                R.string.sim_enter_continue,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user has already
     * tried entering a PIN but the PIN provided is wrong.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinAfterMismatch(
            int numAttemptsRemaining, String requestKey) {
        return createFragmentWithArgs(
                R.string.provide_current_sim_pin_title,
                R.string.enter_current_sim_pin_after_mismatch,
                R.string.enter_current_sim_pin_hint,
                R.string.sim_enter_continue,
                numAttemptsRemaining,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when switching to automatic
     * SIM PIN protection.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToAutomatic(
            int attemptsRemaining, String requestKey) {
        int messageResId =
                attemptsRemaining > 0
                        ? R.string.enter_sim_pin_to_continue_attempts_left
                        : R.string.enter_sim_pin_to_continue_message;
        return createFragmentWithArgs(
                R.string.change_to_automatic_unlock_title,
                messageResId,
                R.string.sim_enter_pin,
                R.string.sim_enter_continue,
                attemptsRemaining,
                /* isError= */ false,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Same as {@code newEnterCurrentPinToAutomatic} but with a hint about the correct format of the
     * PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToAutomaticWithHint(String requestKey) {
        return createFragmentWithArgs(
                R.string.change_to_automatic_unlock_title,
                R.string.invalid_sim_pin_length_hint,
                R.string.sim_enter_pin,
                R.string.sim_enter_continue,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when switching to automatic
     * SIM PIN protection after a mismatch.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterCurrentPinToAutomaticAfterMismatch(
            int numAttemptsRemaining, String requestKey) {
        return createFragmentWithArgs(
                R.string.change_to_automatic_unlock_title,
                R.string.enter_current_sim_pin_after_mismatch,
                R.string.sim_enter_pin,
                R.string.sim_enter_continue,
                numAttemptsRemaining,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog requesting the user to enter the current SIM PIN when the user the process
     * of changing the SIM card's PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newChangeCurrentPin(int attemptsRemaining, String requestKey) {
        Integer messageResId = attemptsRemaining > 0 ? R.string.sim_pin_attempts_left : null;
        return createFragmentWithArgs(
                R.string.sim_pin_change,
                messageResId,
                R.string.enter_current_sim_pin_hint_when_changing,
                R.string.sim_enter_continue,
                attemptsRemaining,
                /* isError= */ false,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Same as {@code newChangeCurrentPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newChangeCurrentPinWithHint(String requestKey) {
        return createFragmentWithArgs(
                R.string.sim_pin_change,
                R.string.invalid_sim_pin_length_hint,
                R.string.enter_current_sim_pin_hint_when_changing,
                R.string.sim_enter_continue,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Same as {@code newEnterCurrentPin} but with a hint about the correct format of the PIN, for
     * the flow when the user tries to change the SIM PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newChangeCurrentPinAfterMismatch(
            int numAttemptsRemaining, String requestKey) {
        return createFragmentWithArgs(
                R.string.sim_pin_change,
                R.string.enter_current_sim_pin_after_mismatch,
                R.string.enter_current_sim_pin_hint_when_changing,
                R.string.sim_enter_continue,
                numAttemptsRemaining,
                /* isError= */ true,
                /* showHelpLink= */ true,
                requestKey);
    }

    /**
     * Returns a dialog asking the user to enter the new SIM PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterNewPin(String requestKey) {
        return createFragmentWithArgs(
                R.string.provide_new_sim_pin_title,
                R.string.provide_new_sim_pin,
                R.string.enter_new_sim_pin_hint,
                R.string.sim_enter_continue,
                requestKey);
    }

    /**
     * Same as {@code newEnterNewPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newEnterNewPinWithHint(String requestKey) {
        return createFragmentWithArgs(
                R.string.provide_new_sim_pin_title,
                R.string.invalid_sim_pin_length_hint,
                R.string.enter_new_sim_pin_hint,
                R.string.sim_enter_continue,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ false,
                requestKey);
    }

    /**
     * Returns a dialog asking the user to confirm the new SIM PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newConfirmNewPin(String requestKey) {
        return createFragmentWithArgs(
                R.string.confirm_new_sim_pin_title,
                /* dialogMessageResource= */ null,
                R.string.confirm_enter_new_sim_pin_hint,
                R.string.sim_enter_confirm,
                requestKey);
    }

    /**
     * Same as {@code newConfirmNewPin} but informing the user there is a mismatch between the two
     * PINs they have provided as the new PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newConfirmNewPinAfterMismatch(String requestKey) {
        return createFragmentWithArgs(
                R.string.confirm_new_sim_pin_title,
                R.string.confirm_new_sim_pin_after_mismatch,
                R.string.confirm_enter_new_sim_pin_hint,
                R.string.sim_enter_confirm,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ false,
                requestKey);
    }

    /**
     * Same as {@code newConfirmNewPin} but with a hint about the correct format of the PIN.
     *
     * @return a dialog instance.
     */
    static EnterSimPinDialogFragment newConfirmNewPinInstanceWithHint(String requestKey) {
        return createFragmentWithArgs(
                R.string.confirm_new_sim_pin_title,
                R.string.invalid_sim_pin_length_hint,
                R.string.confirm_enter_new_sim_pin_hint,
                R.string.sim_enter_confirm,
                /* attemptsRemaining= */ 0,
                /* isError= */ true,
                /* showHelpLink= */ false,
                requestKey);
    }

    @Override
    public @NonNull Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle args = requireArguments();
        int dialogTitleResource = args.getInt(KEY_TITLE);
        int dialogMessageResource = args.getInt(KEY_MESSAGE);
        int attemptsRemaining = args.getInt(KEY_REMAINING_ATTEMPTS);
        int positiveButtonResource = args.getInt(KEY_POSITIVE_BUTTON);
        boolean isError = args.getBoolean(KEY_IS_ERROR, false);
        boolean showHelpLink = args.getBoolean(KEY_SHOW_HELP_LINK, false);

        AlertDialog.Builder builder =
                new AlertDialog.Builder(getActivity())
                        .setTitle(dialogTitleResource)
                        .setCancelable(true)
                        .setPositiveButton(
                                positiveButtonResource != 0
                                        ? positiveButtonResource
                                        : R.string.sim_enter_continue,
                                (dialog, which) -> invokePinEnteredCallback())
                        .setNegativeButton(
                                com.android.internal.R.string.cancel,
                                (dialog, which) -> invokeCancelCallback());

        int hintResource = args.getInt(KEY_HINT);
        LayoutInflater inflater = LayoutInflater.from(builder.getContext());
        View customView = inflater.inflate(R.layout.dialog_provide_sim_pin_entry, null);
        if (hintResource != 0) {
            EditText pinInput = customView.findViewById(R.id.current_sim_pin);
            pinInput.setHint(hintResource);
        }

        if (showHelpLink || dialogMessageResource != 0) {
            CharSequence message = getDialogMessage(
                    builder.getContext(),
                    dialogMessageResource,
                    attemptsRemaining,
                    isError,
                    showHelpLink);
            builder.setMessage(message);
        }

        builder.setView(customView);
        return builder.create();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() == null) {
            return;
        }
        TextView messageView = getDialog().findViewById(android.R.id.message);
        if (messageView != null) {
            messageView.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }

    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        invokeCancelCallback();
    }

    private boolean sendFragmentResult(Bundle result) {
        Bundle args = getArguments();
        if (args == null) {
            return false;
        }

        String requestKey = args.getString(KEY_REQUEST_KEY);
        if (requestKey == null) {
            return false;
        }

        getParentFragmentManager().setFragmentResult(requestKey, result);
        return true;
    }

    private void invokePinEnteredCallback() {
        EditText pinInput = getDialog().findViewById(R.id.current_sim_pin);
        String pin = pinInput.getText().toString();

        Bundle result = new Bundle();
        result.putString(BUNDLE_KEY_PIN, pin);

        if (!sendFragmentResult(result)) {
            Log.w(TAG, "No request key provided; entered PIN will have no impact.");
        }

        dismiss();
    }

    private void invokeCancelCallback() {
        Bundle result = new Bundle();
        result.putBoolean(BUNDLE_KEY_CANCELLED, true);

        sendFragmentResult(result);
        dismiss();
    }

    private CharSequence getDialogMessage(
            Context context,
            int dialogMessageResource,
            int attemptsRemaining,
            boolean isError,
            boolean showHelpLink) {
        SpannableStringBuilder builder = new SpannableStringBuilder();
        if (showHelpLink) {
            builder.append(context.getText(R.string.where_to_find_sim_pin));
            if (dialogMessageResource != 0) {
                builder.append("\n\n");
            }
        }

        if (dialogMessageResource != 0) {
            CharSequence messageText;
            if (attemptsRemaining <= 0) {
                // A value of 0 or negative represents a fallback state where the attempts remaining
                // are unknown or locked. The factory ensures a non-plural resource ID was injected.
                messageText = context.getString(dialogMessageResource);
            } else {
                messageText =
                        StringUtil.getIcuPluralsString(
                                context, attemptsRemaining, dialogMessageResource);
            }

            if (isError) {
                SpannableString spannable = new SpannableString(messageText);
                int colorError = Utils.getColorErrorDefaultColor(context);
                spannable.setSpan(
                        new ForegroundColorSpan(colorError),
                        0,
                        messageText.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                builder.append(spannable);
            } else {
                builder.append(messageText);
            }
        }

        return builder;
    }
}
