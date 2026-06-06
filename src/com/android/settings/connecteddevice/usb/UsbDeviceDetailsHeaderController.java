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

import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settingslib.widget.LayoutPreference;

/** Adds a header with icon and {@link UsbDevice}'s name. */
public class UsbDeviceDetailsHeaderController extends UsbDeviceDetailsController {
    private static final String KEY_USB_DEVICE_DETAILS_HEADER = "usb_device_details_header";

    public UsbDeviceDetailsHeaderController(
            @NonNull Context context,
            @NonNull UsbDeviceDetailsFragment fragment,
            @NonNull UsbBackend usbBackend,
            @NonNull UsbDevice usbDevice) {
        super(context, fragment, usbBackend, usbDevice);
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);

        final LayoutPreference headerPreference = screen.findPreference(getPreferenceKey());
        if (headerPreference != null) {
            final TextView titleView = headerPreference.findViewById(R.id.usb_device_header_title);
            if (titleView != null) {
                titleView.setText(mUsbBackend.getDeviceName(mUsbDevice));
            }
        }
    }

    @Override
    public String getPreferenceKey() {
        return KEY_USB_DEVICE_DETAILS_HEADER;
    }
}
