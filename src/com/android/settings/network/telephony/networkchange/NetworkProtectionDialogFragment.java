/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.network.telephony.networkchange;

import android.app.Dialog;
import android.app.settings.SettingsEnums;
import android.content.DialogInterface;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.android.settings.R;
import com.android.settings.core.instrumentation.InstrumentedDialogFragment;

public class NetworkProtectionDialogFragment extends InstrumentedDialogFragment {

    public static final String REQUEST_KEY = "request_key";
    public static final String BUTTON_ACTION_KEY = "button_action_key";
    private static final String TAG = "NetworkProtectionDialogFragment";
    private static final String DIALOG_DESC_BUNDLE_KEY = "arg_key_dialog_desc";
    private static final String DIALOG_TITLE_BUNDLE_KEY = "arg_key_dialog_title";
    private static final String DIALOG_POSITIVE_BTN_TXT_BUNDLE_KEY = "arg_key_dialog_positive_btn";
    private static final String REQUEST_KEY_BUNDLE_KEY = "arg_key_request_key";

    /**
     * Start the dialog and display it on screen.
     */
    public static void show(@NonNull Fragment host, @NonNull String requestKey,
                            @NonNull String dialogTitle, @NonNull String dialogDesc,
                            @NonNull String positiveBtnTxt) {
        show(host.getParentFragmentManager(), requestKey, dialogTitle, dialogDesc, positiveBtnTxt);
    }

    /**
     * Start the dialog and display it on screen.
     */
    public static void show(@NonNull FragmentManager childFragmentManager,
                            @NonNull String requestKey, @NonNull String dialogTitle,
                            @NonNull String dialogDesc, @NonNull String positiveBtnTxt) {
        if (childFragmentManager.findFragmentByTag(TAG) == null) {
            final Bundle bundle = new Bundle();
            bundle.putString(DIALOG_TITLE_BUNDLE_KEY, dialogTitle);
            bundle.putString(DIALOG_DESC_BUNDLE_KEY, dialogDesc);
            bundle.putString(DIALOG_POSITIVE_BTN_TXT_BUNDLE_KEY, positiveBtnTxt);
            bundle.putString(REQUEST_KEY_BUNDLE_KEY, requestKey);
            final NetworkProtectionDialogFragment dialog = new NetworkProtectionDialogFragment();
            dialog.setArguments(bundle);
            dialog.show(childFragmentManager, TAG);
        }
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DIALOG_NETWORK_PROTECTION;
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        final Bundle bundle = getArguments();
        final String dialogTitle = bundle.getString(DIALOG_TITLE_BUNDLE_KEY);
        final String dialogDesc = bundle.getString(DIALOG_DESC_BUNDLE_KEY);
        final String positiveBtnTxt = bundle.getString(DIALOG_POSITIVE_BTN_TXT_BUNDLE_KEY);
        final String requestKey = bundle.getString(REQUEST_KEY_BUNDLE_KEY);
        final AlertDialog.Builder builder = new AlertDialog.Builder(getActivity())
                .setTitle(dialogTitle)
                .setMessage(dialogDesc)
                .setPositiveButton(positiveBtnTxt, (dialog, id) -> onClick(dialog, id, requestKey))
                .setNegativeButton(R.string.cancel, (dialog, id) -> onClick(dialog, id,
                        requestKey));
        AlertDialog dialog = builder.create();
        setCancelable(false);
        return dialog;
    }

    private void onClick(DialogInterface dialog, int id, String requestKey) {
        Bundle bundle = new Bundle();
        bundle.putInt(BUTTON_ACTION_KEY, id);
        bundle.putString(REQUEST_KEY, requestKey);
        getParentFragmentManager().setFragmentResult(REQUEST_KEY, bundle);
        dialog.dismiss();
    }
}
