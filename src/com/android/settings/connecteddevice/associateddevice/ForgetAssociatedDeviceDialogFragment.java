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

package com.android.settings.connecteddevice.associateddevice;

import android.app.Dialog;
import android.app.settings.SettingsEnums;
import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.android.settings.R;
import com.android.settings.core.instrumentation.InstrumentedDialogFragment;

/** Implements an AlertDialog for confirming that a user wishes to forget an associated device. */
public class ForgetAssociatedDeviceDialogFragment extends InstrumentedDialogFragment {
    public static final String TAG = "ForgetAssociatedDevice";
    public static final String REQUEST_KEY = "ForgetAssociatedDeviceRequest";
    private static final String KEY_ASSOCIATION_INFO = "association_info";

    private CompanionDeviceManager mCompanionDeviceManager;
    private PackageManager mPackageManager;

    /**
     * Create a new instance for forget associated device dialog.
     */
    @NonNull
    public static ForgetAssociatedDeviceDialogFragment newInstance(
            @NonNull AssociationInfo associationInfo) {
        Bundle args = new Bundle(1);
        args.putParcelable(KEY_ASSOCIATION_INFO, associationInfo);
        ForgetAssociatedDeviceDialogFragment dialog = new ForgetAssociatedDeviceDialogFragment();
        dialog.setArguments(args);
        return dialog;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        mCompanionDeviceManager = context.getSystemService(CompanionDeviceManager.class);
        mPackageManager = context.getPackageManager();
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DIALOG_FORGET_ASSOCIATED_DEVICE;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle inState) {
        final AssociationInfo associationInfo = getArguments() != null
                ? getArguments().getParcelable(KEY_ASSOCIATION_INFO) : null;
        final String deviceName = associationInfo != null
                ? associationInfo.getDisplayName().toString() : "";
        final String packageName = associationInfo != null
                ? associationInfo.getPackageName() : "";
        final CharSequence appLabel = associationInfo != null
                ? AssociatedDeviceUtil.getAppLabel(mPackageManager, packageName) : "";
        final CharSequence displayedAppName = appLabel.length() > 0 ? appLabel : packageName;

        DialogInterface.OnClickListener onConfirm = (dialog, which) -> {
            if (mCompanionDeviceManager != null && associationInfo != null) {
                mCompanionDeviceManager.disassociate(associationInfo.getId());
                final android.app.Activity activity = getActivity();
                if (activity != null) {
                    activity.finish();
                }
            }
        };

        return new AlertDialog.Builder(getActivity())
                .setTitle(R.string.forget)
                .setMessage(getString(R.string.associated_device_unpair_dialog_body,
                        displayedAppName, deviceName))
                .setPositiveButton(R.string.forget, onConfirm)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
    }
}
