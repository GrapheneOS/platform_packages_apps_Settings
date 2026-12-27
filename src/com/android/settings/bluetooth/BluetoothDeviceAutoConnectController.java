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

package com.android.settings.bluetooth;

import android.content.Context;

import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.bluetooth.CachedBluetoothDevice;
import com.android.settingslib.core.lifecycle.Lifecycle;

/** Controls automatic connections for a single Bluetooth device. */
public class BluetoothDeviceAutoConnectController extends BluetoothDetailsController
        implements Preference.OnPreferenceChangeListener {

    public static final String KEY_AUTO_CONNECT = "bluetooth_device_auto_connect";

    private SwitchPreferenceCompat mPreference;

    public BluetoothDeviceAutoConnectController(
            Context context,
            PreferenceFragmentCompat fragment,
            CachedBluetoothDevice device,
            Lifecycle lifecycle) {
        super(context, fragment, device, lifecycle);
    }

    @Override
    public String getPreferenceKey() {
        return KEY_AUTO_CONNECT;
    }

    @Override
    protected void init(PreferenceScreen screen) {
        mPreference = screen.findPreference(getPreferenceKey());
        if (mPreference != null) {
            mPreference.setOnPreferenceChangeListener(this);
        }
        refresh();
    }

    @Override
    protected void refresh() {
        if (mPreference != null) {
            mPreference.setChecked(mCachedDevice.isAutoConnectAllowed());
        }
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (!(newValue instanceof Boolean)) {
            return false;
        }
        boolean updated = mCachedDevice.setAutoConnectAllowed((Boolean) newValue);
        if (!updated) {
            refresh();
        }
        return updated;
    }
}
