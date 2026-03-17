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

import androidx.annotation.NonNull;

import com.android.settings.core.PreferenceControllerMixin;
import com.android.settingslib.core.AbstractPreferenceController;

/** This class provides common members for usb device details controllers. */
public abstract class UsbDeviceDetailsController extends AbstractPreferenceController
        implements PreferenceControllerMixin {
    protected final UsbDeviceDetailsFragment mFragment;
    protected final UsbBackend mUsbBackend;
    protected final UsbDevice mUsbDevice;

    public UsbDeviceDetailsController(
            @NonNull Context context,
            @NonNull UsbDeviceDetailsFragment fragment,
            @NonNull UsbBackend usbBackend,
            @NonNull UsbDevice usbDevice) {
        super(context);
        mFragment = fragment;
        mUsbBackend = usbBackend;
        mUsbDevice = usbDevice;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }
}
