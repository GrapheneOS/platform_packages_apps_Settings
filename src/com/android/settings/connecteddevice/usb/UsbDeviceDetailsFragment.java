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

import static java.util.Objects.requireNonNull;

import android.annotation.Nullable;
import android.app.settings.SettingsEnums;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.util.Log;

import com.android.internal.annotations.VisibleForTesting;
import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.core.AbstractPreferenceController;

import java.util.ArrayList;
import java.util.List;

/** Displays details and management options for a specific {@link UsbDevice}. */
public class UsbDeviceDetailsFragment extends DashboardFragment {
    public static final String EXTRA_USB_DEVICE = "usb_device";

    // Must be <= 23 characters.
    private static final String TAG = "UsbDeviceDetailsFrag";

    private final IntentFilter mIntentFilter =
            new IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED);
    private final BroadcastReceiver mUsbReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (mIsFinishing || intent == null) {
                        return;
                    }

                    if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())) {
                        final UsbDevice detachedUsbDevice =
                                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);
                        if (detachedUsbDevice != null && detachedUsbDevice.equals(mUsbDevice)) {
                            mIsFinishing = true;
                            finish();
                        }
                    }
                }
            };
    private boolean mIsFinishing = false;
    private boolean mIsUsbReceiverRegistered = false;
    private @Nullable UsbDevice mUsbDevice = null;
    private @Nullable UsbBackend mUsbBackend = null;

    @Override
    public void onAttach(Context context) {
        // Initialize fields before super.onAttach(), so createPreferenceControllers()
        // can be called with proper values from super.onAttach().
        prepareFields(context);

        super.onAttach(context);
    }

    @Override
    public void onCreate(Bundle icicle) {
        super.onCreate(icicle);

        // Safe to call finish() since all required fields are initialized.
        if (mIsFinishing) {
            finish();
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        if (mIsFinishing) {
            return;
        }

        requireNonNull(mUsbBackend);
        requireNonNull(mUsbDevice);

        requireContext()
                .registerReceiver(mUsbReceiver, mIntentFilter, Context.RECEIVER_NOT_EXPORTED);
        mIsUsbReceiverRegistered = true;

        // This check is necessary because a disconnection could occur between the initial
        // connection check and the moment the listener is added.
        if (!mUsbBackend.isUsbDeviceConnected(mUsbDevice)) {
            mIsFinishing = true;
            finish();
        }
    }

    @Override
    public void onPause() {
        super.onPause();

        if (mIsUsbReceiverRegistered) {
            requireContext().unregisterReceiver(mUsbReceiver);
            mIsUsbReceiverRegistered = false;
        }
    }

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

        if (mIsFinishing) {
            return controllers;
        }

        requireNonNull(mUsbBackend);
        requireNonNull(mUsbDevice);

        controllers.add(
                new UsbDeviceDetailsHeaderController(context, this, mUsbBackend, mUsbDevice));
        controllers.add(
                new UsbDeviceDetailsAppsWithPermissionController(
                        context, this, mUsbBackend, mUsbDevice));

        return controllers;
    }

    private void prepareFields(Context context) {
        if (getArguments() == null) {
            Log.e(TAG, "prepareFields: No arguments provided to fragment.");
            mIsFinishing = true;
            return;
        }

        mUsbDevice = getArguments().getParcelable(EXTRA_USB_DEVICE, UsbDevice.class);
        if (mUsbDevice == null) {
            Log.e(TAG, "prepareFields: " + EXTRA_USB_DEVICE + " is missing from arguments.");
            mIsFinishing = true;
            return;
        }

        mUsbBackend = createUsbBackend(context);
        if (!mUsbBackend.isUsbDeviceConnected(mUsbDevice)) {
            Log.e(
                    TAG,
                    "prepareFields: " + mUsbDevice.getDeviceName() + " was already disconnected.");
            mIsFinishing = true;
            return;
        }

        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(
                    TAG,
                    "prepareFields: all fields for device "
                            + mUsbDevice.getDeviceName()
                            + " were initialized.");
        }
    }

    @VisibleForTesting(visibility = VisibleForTesting.Visibility.PRIVATE)
    UsbBackend createUsbBackend(Context context) {
        return new UsbBackend(context);
    }
}
