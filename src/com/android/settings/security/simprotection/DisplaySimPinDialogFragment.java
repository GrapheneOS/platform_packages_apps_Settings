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
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.telephony.PhoneNumberUtils;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.credentials.CreateCredentialResponse;
import androidx.credentials.CreatePasswordRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.CreateCredentialCancellationException;
import androidx.credentials.exceptions.CreateCredentialException;
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException;

import com.android.settings.R;
import com.android.settings.core.instrumentation.InstrumentedDialogFragment;

import java.util.Locale;

/**
 * Dialog fragment for showing the generated SIM PIN to the user (the user needs this PIN to use the
 * SIM on other devices).
 */
public class DisplaySimPinDialogFragment extends InstrumentedDialogFragment {
    private static final String TAG = "DisplaySimPinDialog";

    public static final String ACTION_DISPLAY_SIM_PIN_DISMISSED =
            "action_display_sim_pin_dismissed";

    private static final String ARG_TITLE = "title";
    private static final String ARG_MESSAGE = "message";
    private static final String ARG_PIN = "pin";
    private static final String ARG_SUBSCRIPTION_ID = "subscription_id";
    private static final String ARG_SHOW_SAVE_BUTTON = "show_save_button";

    /**
     * The number of characters to extract from the end of the SIM's ICCID to append to the
     * generated username.
     */
    private static final int ICCID_SUFFIX_LENGTH = 4;

    private static final float A11Y_FONT_SCALE_THRESHOLD = 1.1f;
    private static final int MIN_HEIGHT_FOR_ICON_DP = 600;

    private String mTitle;
    private String mMessage;
    private String mPin;
    private int mSubscriptionId;
    private boolean mShowSaveButton;

    private AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    static DisplaySimPinDialogFragment newInstance(
            String title, String message, @Nullable String pin, int subscriptionId) {
        return newInstance(title, message, pin, subscriptionId, /* showSaveButton= */ true);
    }

    static DisplaySimPinDialogFragment newInstance(
            String title, String message, @Nullable String pin, int subscriptionId,
            boolean showSaveButton) {
        DisplaySimPinDialogFragment f = new DisplaySimPinDialogFragment();

        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_MESSAGE, message);
        args.putString(ARG_PIN, pin);
        args.putInt(ARG_SUBSCRIPTION_ID, subscriptionId);
        args.putBoolean(ARG_SHOW_SAVE_BUTTON, showSaveButton);
        f.setArguments(args);

        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle args = getArguments();
        mTitle = args.getString(ARG_TITLE);
        mMessage = args.getString(ARG_MESSAGE);
        mPin = args.getString(ARG_PIN);
        mSubscriptionId =
                args.getInt(ARG_SUBSCRIPTION_ID, SubscriptionManager.INVALID_SUBSCRIPTION_ID);
        mShowSaveButton = args.getBoolean(ARG_SHOW_SAVE_BUTTON, true);

        mAutoManagedSimPinHelper = new AutoManagedSimPinHelper(requireContext());
    }

    @Override
    public @NonNull Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View view =
                LayoutInflater.from(requireContext())
                        .inflate(R.layout.dialog_sim_pin_display, null);
        TextView titleView = view.findViewById(R.id.dialog_title);
        TextView messageView = view.findViewById(R.id.dialog_message);
        Button okButton = view.findViewById(R.id.ok_button);

        titleView.setText(mTitle);
        messageView.setText(mMessage);
        okButton.setOnClickListener(v -> dismiss());

        View iconView = view.findViewById(R.id.dialog_icon);
        if (iconView != null && !shouldShowIcon(getResources().getConfiguration())) {
            iconView.setVisibility(View.GONE);
        }

        Button saveToCredManButton = view.findViewById(R.id.save_to_credential_manager_button);
        if (!TextUtils.isEmpty(mPin) && mShowSaveButton) {
            saveToCredManButton.setOnClickListener(v -> savePinToCredentialManager());
            saveToCredManButton.setVisibility(View.VISIBLE);
        } else {
            saveToCredManButton.setVisibility(View.GONE);
        }

        return new AlertDialog.Builder(requireActivity())
                .setView(view)
                .setCancelable(false)
                .create();
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.AUTOMATIC_SIM_PIN_MANAGEMENT;
    }

    private void savePinToCredentialManager() {
        if (getActivity() == null) return;

        Context appContext = requireContext().getApplicationContext();
        CredentialManager credentialManager = CredentialManager.create(appContext);

        String username = getSimUsername(appContext, mSubscriptionId);
        CreatePasswordRequest createPasswordRequest = new CreatePasswordRequest(username, mPin);

        credentialManager.createCredentialAsync(
                getActivity(),
                createPasswordRequest,
                new CancellationSignal(),
                ContextCompat.getMainExecutor(appContext),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(CreateCredentialResponse result) {
                        Log.d(TAG, "Successfully saved SIM PIN to Credential Manager.");
                        Toast.makeText(appContext, R.string.sim_pin_saved_successfully,
                                Toast.LENGTH_SHORT).show();
                        dismissSafely();
                    }

                    @Override
                    public void onError(CreateCredentialException e) {
                        if (e instanceof CreateCredentialNoCreateOptionException) {
                            Log.w(TAG, "No credential manager available to save the PIN.");
                            Toast.makeText(appContext, R.string.sim_pin_saving_no_password_manager,
                                    Toast.LENGTH_SHORT).show();
                        } else if (e instanceof CreateCredentialCancellationException) {
                            Log.d(TAG, "User cancelled saving PIN to Credential Manager.");
                        } else {
                            Log.e(TAG, "Failed to save SIM PIN to Credential Manager.", e);
                            Toast.makeText(appContext, R.string.sim_pin_saving_generic_error,
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    private void dismissSafely() {
        if (isAdded()) {
            dismissAllowingStateLoss();
        }
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (isAdded()) {
            Bundle result = new Bundle();
            result.putBoolean(ACTION_DISPLAY_SIM_PIN_DISMISSED, true);
            getParentFragmentManager().setFragmentResult(ACTION_DISPLAY_SIM_PIN_DISMISSED, result);
        }
    }

    private String getIccidSuffix(@Nullable SubscriptionInfo info) {
        if (info == null) {
            return "";
        }

        String iccid = info.getIccId();
        if (TextUtils.isEmpty(iccid)) {
            return "";
        }

        if (iccid.length() <= ICCID_SUFFIX_LENGTH) {
            return iccid;
        }

        return iccid.substring(iccid.length() - ICCID_SUFFIX_LENGTH);
    }

    @Nullable
    private String formatPhoneNumberToE164(
            @Nullable String phoneNumber, @Nullable SubscriptionInfo info) {
        if (TextUtils.isEmpty(phoneNumber)) {
            return phoneNumber;
        }

        String countryIso =
                (info != null && !TextUtils.isEmpty(info.getCountryIso()))
                        ? info.getCountryIso().toUpperCase(Locale.ROOT)
                        : null;

        // If country ISO is missing, return the raw phone number directly
        if (TextUtils.isEmpty(countryIso)) {
            return phoneNumber;
        }

        String result = PhoneNumberUtils.formatNumberToE164(phoneNumber, countryIso);
        return !TextUtils.isEmpty(result) ? result : phoneNumber;
    }

    @VisibleForTesting
    String getSimUsername(Context context, int subscriptionId) {
        SubscriptionManager subscriptionManager =
                context.getSystemService(SubscriptionManager.class);
        if (subscriptionManager == null) {
            return context.getString(R.string.sim_credential_manager_username_suffix);
        }

        SubscriptionInfo info = subscriptionManager.getActiveSubscriptionInfo(subscriptionId);

        String carrier = null;
        if (info != null) {
            CharSequence name =
                    !TextUtils.isEmpty(info.getDisplayName())
                            ? info.getDisplayName()
                            : info.getCarrierName();
            if (!TextUtils.isEmpty(name)) {
                carrier = name.toString();
            }
        }

        String phoneNumber = null;
        if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            phoneNumber = mAutoManagedSimPinHelper.getPhoneNumber(subscriptionId);
        }

        String identifier = null;
        if (!TextUtils.isEmpty(phoneNumber)) {
            identifier = formatPhoneNumberToE164(phoneNumber, info);
        } else {
            String iccidSuffix = getIccidSuffix(info);
            if (!TextUtils.isEmpty(iccidSuffix)) {
                identifier = "#" + iccidSuffix;
            }
        }

        boolean hasCarrier = !TextUtils.isEmpty(carrier);
        boolean hasIdentifier = !TextUtils.isEmpty(identifier);

        if (hasCarrier && hasIdentifier) {
            return context.getString(R.string.sim_pin_username_dual_parameter, carrier, identifier);
        } else if (hasCarrier || hasIdentifier) {
            return context.getString(
                    R.string.sim_pin_username_single_parameter, hasCarrier ? carrier : identifier);
        } else {
            return context.getString(R.string.sim_credential_manager_username_suffix);
        }
    }

    @VisibleForTesting
    boolean shouldShowIcon(Configuration configuration) {
        boolean isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE;
        if (!isLandscape) {
            return true;
        }

        boolean isFontTooLarge = configuration.fontScale > A11Y_FONT_SCALE_THRESHOLD;
        boolean isScreenTooShort = configuration.screenHeightDp < MIN_HEIGHT_FOR_ICON_DP;

        return !(isFontTooLarge || isScreenTooShort);
    }
}
