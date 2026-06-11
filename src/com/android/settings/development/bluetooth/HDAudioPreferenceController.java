/*
 * Copyright (C) 2019 The Android Open Source Project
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

package com.android.settings.development.bluetooth;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothCodecStatus;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.TwoStatePreference;

import com.android.settingslib.core.lifecycle.Lifecycle;

/** Switch preference controller for HD audio(optional codec) */
public class HDAudioPreferenceController extends AbstractBluetoothPreferenceController
        implements Preference.OnPreferenceChangeListener {

    private static final String KEY = "bluetooth_hd_audio_settings";
    private static final String TAG = "BtHDAudioCtr";
    private static final long DEBOUNCE_INTERVAL_MS = 1000;

    @Nullable private final Callback mCallback;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private long mLastClickTime = -DEBOUNCE_INTERVAL_MS;
    @Nullable private Runnable mDebounceRunnable = null;

    public HDAudioPreferenceController(
            Context context,
            Lifecycle lifecycle,
            A2dpConfigStore store,
            @Nullable Callback callback) {
        super(context, lifecycle, store);
        mCallback = callback;
    }

    @Override
    public void updateState(Preference preference) {
        final BluetoothA2dp bluetoothA2dp = mBluetoothA2dp;
        if (bluetoothA2dp == null) {
            mHandler.removeCallbacksAndMessages(null);
            mDebounceRunnable = null;
            mPreference.setEnabled(false);
            return;
        }
        final BluetoothDevice activeDevice = getA2dpActiveDevice();
        if (activeDevice == null) {
            Log.e(TAG, "Active device is null. To disable HD audio button");
            mPreference.setEnabled(false);
            return;
        }

        if (mDebounceRunnable != null) {
            mPreference.setEnabled(false);
            return;
        }

        final long timeSinceLastClick = SystemClock.elapsedRealtime() - mLastClickTime;
        if (timeSinceLastClick < DEBOUNCE_INTERVAL_MS) {
            mPreference.setEnabled(false);
            final long delay = DEBOUNCE_INTERVAL_MS - timeSinceLastClick;
            mDebounceRunnable =
                    () -> {
                        mDebounceRunnable = null;
                        if (mPreference != null) {
                            updateState(mPreference);
                        }
                    };
            mHandler.postDelayed(mDebounceRunnable, delay);
            return;
        }

        final boolean supported =
                (bluetoothA2dp.isOptionalCodecsSupported(activeDevice)
                        == BluetoothA2dp.OPTIONAL_CODECS_SUPPORTED);
        mPreference.setEnabled(supported);
        if (supported) {
            final boolean isEnabled =
                    bluetoothA2dp.isOptionalCodecsEnabled(activeDevice)
                            == BluetoothA2dp.OPTIONAL_CODECS_PREF_ENABLED;
            ((TwoStatePreference) mPreference).setChecked(isEnabled);
        }
    }

    @Override
    public String getPreferenceKey() {
        return KEY;
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        final BluetoothA2dp bluetoothA2dp = mBluetoothA2dp;
        if (bluetoothA2dp == null) {
            mPreference.setEnabled(false);
            return true;
        }
        final boolean enabled = (Boolean) newValue;
        final int prefValue =
                enabled
                        ? BluetoothA2dp.OPTIONAL_CODECS_PREF_ENABLED
                        : BluetoothA2dp.OPTIONAL_CODECS_PREF_DISABLED;
        BluetoothDevice activeDevice = getA2dpActiveDevice();
        if (activeDevice == null) {
            mPreference.setEnabled(false);
            return true;
        }
        mLastClickTime = SystemClock.elapsedRealtime();
        bluetoothA2dp.setOptionalCodecsEnabled(activeDevice, prefValue);
        if (enabled) {
            bluetoothA2dp.enableOptionalCodecs(activeDevice);
        } else {
            bluetoothA2dp.disableOptionalCodecs(activeDevice);
        }
        mCallback.onBluetoothHDAudioEnabled(enabled);
        BluetoothCodecStatus codecStatus = bluetoothA2dp.getCodecStatus(activeDevice);
        boolean isCurrentCodecMandatory =
                codecStatus != null
                        && codecStatus.getCodecConfig() != null
                        && codecStatus.getCodecConfig().isMandatoryCodec();
        // Disable the preference during codec reconfiguration to prevent double clicks.
        // The preference will be re-enabled once the codec configuration updates.
        // If the active codec is already SBC, we keep it enabled since the transition is a no-op.
        if (enabled || !isCurrentCodecMandatory) {
            preference.setEnabled(false);
        }
        return true;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mHandler.removeCallbacksAndMessages(null);
        mDebounceRunnable = null;
    }
}
