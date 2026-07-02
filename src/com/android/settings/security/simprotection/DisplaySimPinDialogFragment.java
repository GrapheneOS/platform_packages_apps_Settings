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
import android.os.Bundle;
import android.os.CancellationSignal;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.credentials.CreateCredentialResponse;
import androidx.credentials.CreatePasswordRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.CreateCredentialException;
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException;

import com.android.settings.R;
import com.android.settings.core.instrumentation.InstrumentedDialogFragment;

/**
 * Dialog fragment for showing the generated SIM PIN to the user (the user needs this PIN to use the
 * SIM on other devices).
 */
public class DisplaySimPinDialogFragment extends InstrumentedDialogFragment {
    private static final String TAG = "DisplaySimPinDialog";

    private static final String ARG_TITLE = "title";
    private static final String ARG_MESSAGE = "message";
    private static final String ARG_PIN = "pin";
    private static final String ARG_SUBSCRIPTION_ID = "subscription_id";

    /**
     * The number of characters to extract from the end of the phone number
     * to append to the generated username.
     */
    private static final int PHONE_NUMBER_SUFFIX_LENGTH = 4;

    /**
     * The number of characters to extract from the end of the SIM's ICCID
     * to append to the generated username.
     */
    private static final int ICCID_SUFFIX_LENGTH = 4;

    private String mTitle;
    private String mMessage;
    private String mPin;
    private int mSubscriptionId;

    private AutoManagedSimPinHelper mAutoManagedSimPinHelper;

    static DisplaySimPinDialogFragment newInstance(String title, String message,
                                                   @Nullable String pin,
                                                   int subscriptionId) {
        DisplaySimPinDialogFragment f = new DisplaySimPinDialogFragment();

        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_MESSAGE, message);
        args.putString(ARG_PIN, pin);
        args.putInt(ARG_SUBSCRIPTION_ID, subscriptionId);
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
        mSubscriptionId = args.getInt(ARG_SUBSCRIPTION_ID,
                SubscriptionManager.INVALID_SUBSCRIPTION_ID);

        mAutoManagedSimPinHelper = new AutoManagedSimPinHelper(requireContext());
    }

    @Override
    public @NonNull Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_sim_pin_display, null);
        TextView titleView = view.findViewById(R.id.dialog_title);
        TextView messageView = view.findViewById(R.id.dialog_message);
        Button okButton = view.findViewById(R.id.ok_button);

        titleView.setText(mTitle);
        messageView.setText(mMessage);
        okButton.setOnClickListener(v -> dismiss());

        Button saveToCredManButton = view.findViewById(R.id.save_to_credential_manager_button);
        if (!TextUtils.isEmpty(mPin)) {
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

        CredentialManager credentialManager = CredentialManager.create(requireContext());

        String username = getSimUsername(requireContext(), mSubscriptionId);
        CreatePasswordRequest createPasswordRequest = new CreatePasswordRequest(username, mPin);

        credentialManager.createCredentialAsync(
                getActivity(),
                createPasswordRequest,
                new CancellationSignal(),
                ContextCompat.getMainExecutor(requireContext()),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(CreateCredentialResponse result) {
                        Log.d(TAG, "Successfully saved SIM PIN to Credential Manager.");
                        dismissSafely();
                    }

                    @Override
                    public void onError(CreateCredentialException e) {
                        if (e instanceof CreateCredentialNoCreateOptionException) {
                            Log.w(TAG, "No credential manager available to save the PIN.");
                        } else {
                            Log.e(TAG, "Failed to save SIM PIN to Credential Manager.", e);
                        }
                        dismissSafely();
                    }
                }
        );
    }

    private void dismissSafely() {
        if (isAdded()) {
            dismissAllowingStateLoss();
        }
    }

    private String getSubscriptionName(@Nullable SubscriptionInfo info) {
        if (info == null) {
            return "";
        }

        return mAutoManagedSimPinHelper.getSubscriptionName(info,
                info.getSimSlotIndex()).toString();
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

    private String getPhoneNumberSuffix(int subscriptionId) {
        if (subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return "";
        }

        String phoneNumber = mAutoManagedSimPinHelper.getPhoneNumber(subscriptionId);
        if (TextUtils.isEmpty(phoneNumber)) {
            return "";
        }

        if (phoneNumber.length() <= PHONE_NUMBER_SUFFIX_LENGTH) {
            return phoneNumber;
        }

        return phoneNumber.substring(phoneNumber.length() - PHONE_NUMBER_SUFFIX_LENGTH);
    }

    @VisibleForTesting
    String getSimUsername(Context context, int subscriptionId) {
        SubscriptionManager subscriptionManager = context.getSystemService(
                SubscriptionManager.class);
        if (subscriptionManager == null) {
            return context.getString(R.string.sim_enter_pin);
        }

        SubscriptionInfo info = subscriptionManager.getActiveSubscriptionInfo(subscriptionId);

        String usernameSuffix = context.getString(R.string.sim_credential_manager_username_suffix);
        String phoneNumberSuffix = getPhoneNumberSuffix(subscriptionId);
        String subscriptionName = getSubscriptionName(info);
        String iccidSuffix = getIccidSuffix(info);

        if (!TextUtils.isEmpty(subscriptionName)) {
            // TODO(b/530504565): Distinguish between phone number suffix and ICCID suffix.
            if (!TextUtils.isEmpty(phoneNumberSuffix)) {
                return subscriptionName + " - #" + phoneNumberSuffix + " " + usernameSuffix;
            } else {
                return subscriptionName + " " + (TextUtils.isEmpty(iccidSuffix) ? ""
                        : "- " + iccidSuffix + " ") + usernameSuffix;
            }
        } else {
            if (!TextUtils.isEmpty(phoneNumberSuffix)) {
                return "#" + phoneNumberSuffix + " " + usernameSuffix;
            } else {
                return (TextUtils.isEmpty(iccidSuffix) ? ""
                        : iccidSuffix + " ") + usernameSuffix;
            }
        }
    }

}
