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

package com.android.settings.connecteddevice.usb;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.util.Log;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.core.AbstractPreferenceController;

import java.util.ArrayList;
import java.util.List;

// TODO(b/494204336): Return to the previous page when the currently viewed UsbDevice is
// disconnected.
/** Displays details and management options for a specific {@link UsbDevice}. */
public class UsbDeviceDetailsFragment extends DashboardFragment {
    public static final String EXTRA_USB_DEVICE = "usb_device";

    // Must be <= 23 characters.
    private static final String TAG = "UsbDeviceDetailsFrag";

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.USB_DEVICE_DETAILS_PAGE;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.usb_device_details_fragment;
    }

    @Override
    protected List<AbstractPreferenceController> createPreferenceControllers(Context context) {
        final List<AbstractPreferenceController> controllers = new ArrayList<>();

        if (getArguments() == null) {
            Log.e(TAG, "createPreferenceControllers: No arguments provided to fragment.");
            return controllers;
        }

        final UsbDevice usbDevice = getArguments().getParcelable(EXTRA_USB_DEVICE, UsbDevice.class);

        if (usbDevice == null) {
            Log.e(
                    TAG,
                    "createPreferenceControllers: "
                            + EXTRA_USB_DEVICE
                            + " is missing from arguments.");
            return controllers;
        }

        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(
                    TAG,
                    "createPreferenceControllers: initializing for device: "
                            + usbDevice.getDeviceName());
        }

        final UsbBackend usbBackend = new UsbBackend(context);
        controllers.add(new UsbDeviceDetailsHeaderController(context, this, usbBackend, usbDevice));
        controllers.add(
                new UsbDeviceDetailsAppsWithPermissionController(
                        context, this, usbBackend, usbDevice));

        return controllers;
    }
}
