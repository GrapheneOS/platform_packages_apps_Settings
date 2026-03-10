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

package com.android.settings.development;

import android.annotation.Nullable;
import android.app.Dialog;
import android.app.settings.SettingsEnums;
import android.content.DialogInterface;
import android.os.Bundle;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.android.settings.core.instrumentation.InstrumentedDialogFragment;

/**
 * Dialog shown when the user attempts to enable wireless debugging.
 */
public class AdbWirelessEnableWarningDialog extends InstrumentedDialogFragment implements
        DialogInterface.OnClickListener, DialogInterface.OnDismissListener {

    public static final String TAG = AdbWirelessEnableWarningDialog.class.getSimpleName();

    /**
     * Shows the AdbWirelessEnableWarningDialog.
     *
     * @param host The Fragment hosting this dialog.
     */
    public static void show(@Nullable Fragment host) {
        if (host == null || host.getActivity() == null) {
            return;
        }
        final FragmentManager manager = host.getActivity().getSupportFragmentManager();
        if (manager.findFragmentByTag(TAG) == null) {
            final AdbWirelessEnableWarningDialog dialog = new AdbWirelessEnableWarningDialog();
            dialog.setTargetFragment(host, 0 /* requestCode */);
            dialog.show(manager, TAG);
        }
    }

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DIALOG_ENABLE_ADB;
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        return new AlertDialog.Builder(getActivity())
                .setTitle(com.android.settingslib.R.string.adbwifi_warning_title)
                .setMessage(com.android.settingslib.R.string.adbwifi_warning_message)
                .setPositiveButton(android.R.string.ok, this /* onClickListener */)
                .setNegativeButton(android.R.string.cancel, this /* onClickListener */)
                .create();
    }

    @Override
    public void onClick(DialogInterface dialog, int which) {
        final AdbWirelessDialogHost host = (AdbWirelessDialogHost) getTargetFragment();
        if (host == null) {
            return;
        }
        if (which == DialogInterface.BUTTON_POSITIVE) {
            host.onEnableAdbWirelessDialogConfirmed();
        } else {
            host.onEnableAdbWirelessDialogDismissed();
        }
    }

    @Override
    public void onDismiss(DialogInterface dialog) {
        super.onDismiss(dialog);
        final AdbWirelessDialogHost host = (AdbWirelessDialogHost) getTargetFragment();
        if (host == null) {
            return;
        }
        host.onEnableAdbWirelessDialogDismissed();
    }
}
