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

import static android.hardware.usb.flags.Flags.enablePersistentUsbDevicePermissions;

import static java.util.Objects.requireNonNull;

import android.annotation.NonNull;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

import com.android.internal.annotations.Initializer;
import com.android.settings.R;
import com.android.settings.core.SubSettingLauncher;
import com.android.settingslib.utils.StringUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** This class displays and controls connected {@link UsbDevice}s. */
public class UsbDetailsConnectedDevicesController extends UsbDetailsController
        implements DefaultLifecycleObserver {
    private static final String KEY_USB_DETAILS_CONNECTED_DEVICES = "usb_details_connected_devices";
    private static final String PREFERENCE_KEY_PREFIX = "usb_device_";

    @VisibleForTesting
    static String createDevicePreferenceKey(UsbDevice usbDevice) {
        return PREFERENCE_KEY_PREFIX + usbDevice.hashCode();
    }

    private class UsbPackageChangedReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }

            if (UsbManager.ACTION_USB_PERMISSION_CHANGED.equals(intent.getAction())) {
                final UsbDevice usbDevice =
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);

                if (usbDevice != null) {
                    final String devicePreferenceKey = createDevicePreferenceKey(usbDevice);
                    Preference preference = mKeyToDevicePreference.get(devicePreferenceKey);

                    // Due to bug b/499729294 in ConnectedUsbDeviceUpdater, this
                    // section might not display all devices.
                    if (preference == null) {
                        preference = createDevicePreference(usbDevice, null);
                        mKeyToDevicePreference.put(devicePreferenceKey, preference);

                        requireNonNull(mPreferenceCategory);

                        mPreferenceCategory.addPreference(preference);
                        mPreferenceCategory.setVisible(
                                mPreferenceCategory.getPreferenceCount() != 0);
                    } else {
                        setDevicePreferenceSummary(preference, usbDevice, null);
                    }
                }
            } else if (Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(intent.getAction())) {
                // The {@link UsbManager} state might not be fully updated yet, as a result
                // {@link UsbManager.getPackagesWithPermission()} could still return a list that
                // includes this package.
                final String removedPackage =
                        intent.getData() != null ? intent.getData().getSchemeSpecificPart() : null;
                updateDevicePreferences(removedPackage);
            }
        }
    }

    private HashMap<String, Preference> mKeyToDevicePreference = new HashMap<>();
    private @Nullable IntentFilter mUsbPermissionIntentFilter;
    private @Nullable IntentFilter mPackageRemovedIntentFilter;
    private @Nullable BroadcastReceiver mUsbPackageChangedReceiver;
    private @Nullable PreferenceCategory mPreferenceCategory;

    public UsbDetailsConnectedDevicesController(
            Context context, UsbDetailsFragment fragment, UsbBackend backend) {
        super(context, fragment, backend);

        if (isAvailable()) {
            mUsbPermissionIntentFilter = new IntentFilter(UsbManager.ACTION_USB_PERMISSION_CHANGED);
            mPackageRemovedIntentFilter = new IntentFilter(Intent.ACTION_PACKAGE_FULLY_REMOVED);
            mPackageRemovedIntentFilter.addDataScheme("package");

            mUsbPackageChangedReceiver = new UsbPackageChangedReceiver();
            mFragment.getSettingsLifecycle().addObserver(this);
        }
    }

    @Override
    @Initializer
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);

        if (!isAvailable()) {
            return;
        }

        mPreferenceCategory = screen.findPreference(getPreferenceKey());
        if (mPreferenceCategory == null) {
            return;
        }

        mPreferenceCategory.setOrderingAsAdded(false);

        updateDevicePreferences(null);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        if (mPreferenceCategory == null) {
            return;
        }

        mContext.registerReceiver(
                mUsbPackageChangedReceiver,
                mUsbPermissionIntentFilter,
                Context.RECEIVER_NOT_EXPORTED);
        mContext.registerReceiver(
                mUsbPackageChangedReceiver,
                mPackageRemovedIntentFilter,
                Context.RECEIVER_NOT_EXPORTED);
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        if (mPreferenceCategory == null) {
            return;
        }

        mContext.unregisterReceiver(mUsbPackageChangedReceiver);
    }

    @Override
    protected void refresh(boolean connected, long functions, int powerRole, int dataRole) {
        updateDevicePreferences(null);
    }

    @Override
    public boolean isAvailable() {
        return enablePersistentUsbDevicePermissions();
    }

    @Override
    public String getPreferenceKey() {
        return KEY_USB_DETAILS_CONNECTED_DEVICES;
    }

    private void setDevicePreferenceSummary(
            Preference preference, UsbDevice usbDevice, @Nullable String removedPackage) {
        final List<String> packagesWithPermission =
                mUsbBackend.getPackagesWithPermission(usbDevice);
        int packageCount = packagesWithPermission.size();
        if (removedPackage != null && packagesWithPermission.contains(removedPackage)) {
            packageCount--;
        }

        preference.setSummary(
                StringUtil.getIcuPluralsString(
                        mContext, packageCount, R.string.usb_connected_device_summary));
    }

    private Preference createDevicePreference(
            UsbDevice usbDevice, @Nullable String removedPackage) {
        final Preference preference = new Preference(mContext);
        preference.setTitle(mUsbBackend.getDeviceName(usbDevice));
        preference.setIcon(R.drawable.ic_usb);
        setDevicePreferenceSummary(preference, usbDevice, removedPackage);
        preference.setKey(createDevicePreferenceKey(usbDevice));
        preference.setOnPreferenceClickListener(
                (Preference p) -> {
                    final Bundle args = new Bundle();
                    args.putParcelable(UsbDeviceDetailsFragment.EXTRA_USB_DEVICE, usbDevice);

                    new SubSettingLauncher(mFragment.getContext())
                            .setDestination(UsbDeviceDetailsFragment.class.getName())
                            .setArguments(args)
                            .setSourceMetricsCategory(mFragment.getMetricsCategory())
                            .launch();
                    return true;
                });

        return preference;
    }

    private void updateDevicePreferences(@Nullable String removedPackage) {
        if (mPreferenceCategory == null) {
            return;
        }

        final HashMap<String, Preference> newKeyToDevicePreference = new HashMap<>();
        for (final UsbDevice usbDevice : mUsbBackend.getUsbDevices().values()) {
            final String devicePreferenceKey = createDevicePreferenceKey(usbDevice);

            Preference preference = mKeyToDevicePreference.get(devicePreferenceKey);
            if (preference == null) {
                preference = createDevicePreference(usbDevice, removedPackage);
                mPreferenceCategory.addPreference(preference);
            } else {
                setDevicePreferenceSummary(preference, usbDevice, removedPackage);
            }

            newKeyToDevicePreference.put(devicePreferenceKey, preference);
        }

        for (final Map.Entry<String, Preference> entry : mKeyToDevicePreference.entrySet()) {
            if (!newKeyToDevicePreference.containsKey(entry.getKey())) {
                mPreferenceCategory.removePreference(entry.getValue());
            }
        }

        mKeyToDevicePreference = newKeyToDevicePreference;
        mPreferenceCategory.setVisible(mPreferenceCategory.getPreferenceCount() != 0);
    }
}
