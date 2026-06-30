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

package com.android.settings.network.telephony.satellite;

import static android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_UNKNOWN;
import static android.telephony.CarrierConfigManager.KEY_SATELLITE_ESOS_SUPPORTED_BOOL;

import android.annotation.Nullable;
import androidx.annotation.NonNull;
import android.content.Context;
import android.content.pm.PackageManager;
import android.telephony.SubscriptionManager;
import android.telephony.satellite.SatelliteManager;
import android.telephony.satellite.SatelliteModemStateCallback;
import android.util.Log;

import java.util.concurrent.Executor;

import com.android.settings.overlay.FeatureFactory;

/** A repository class for interacting with the SatelliteManager API. */
public class SatelliteSettingsRepository {
    private static final String TAG = SatelliteSettingsRepository.class.getSimpleName();

    private final Context mContext;
    @Nullable
    private SatelliteManager mSatelliteManager;

    @Nullable
    private SatelliteManager getSatelliteManager() {
        if (mSatelliteManager == null) {
            mSatelliteManager = mContext.getSystemService(SatelliteManager.class);
        }
        return mSatelliteManager;
    }

    public SatelliteSettingsRepository(Context appContext) {
        mContext = appContext;
    }

    /** Refers to {@link SatelliteManager#isSatelliteAttachSupported} */
    public boolean isSatelliteAttachSupported(int subId) {
        if (!SubscriptionManager.isValidSubscriptionId(subId)) {
            return false;
        }
        SatelliteManager sm = getSatelliteManager();
        if (sm != null) {
            try {
                boolean result = sm.isSatelliteAttachSupported(subId);
                Log.d(TAG, "isSatelliteAttachSupported: framework returned " + result
                        + " for subId=" + subId);
                return result;
            } catch (IllegalStateException e) {
                Log.e(TAG, "isSatelliteAttachSupported: IllegalStateException", e);
            } catch (IllegalArgumentException e) {
                Log.e(TAG, "isSatelliteAttachSupported: IllegalArgumentException", e);
            } catch (SecurityException e) {
                Log.e(TAG, "isSatelliteAttachSupported: SecurityException", e);
            }
        }
        return false;
    }

    /** Refers to {@link SatelliteManager#getSatelliteNtnConnectType} */
    public int getSatelliteNtnConnectType(int subId) {
        if (!SubscriptionManager.isValidSubscriptionId(subId)) {
            Log.d(TAG, "getSatelliteNtnConnectType: isValidSubscriptionId=false for subId="
                + subId);
            return CARRIER_ROAMING_NTN_CONNECT_UNKNOWN;
        }
        SatelliteManager sm = getSatelliteManager();
        if (sm != null) {
            try {
                int result = sm.getSatelliteNtnConnectType(subId);
                Log.d(TAG, "getSatelliteNtnConnectType: framework returned " + result
                        + " for subId=" + subId);
                return result;
            } catch (IllegalStateException e) {
                Log.e(TAG, "getSatelliteNtnConnectType: IllegalStateException", e);
            } catch (IllegalArgumentException e) {
                Log.e(TAG, "getSatelliteNtnConnectType: IllegalArgumentException", e);
            } catch (SecurityException e) {
                Log.e(TAG, "getSatelliteNtnConnectType: SecurityException", e);
            }
        }
        return CARRIER_ROAMING_NTN_CONNECT_UNKNOWN;
    }

    /** Refers to {@link SatelliteManager#isSatelliteEntitlementSupported} */
    public boolean isSatelliteEntitlementSupported(int subId) {
        if (!SubscriptionManager.isValidSubscriptionId(subId)) {
            Log.d(TAG, "isSatelliteEntitlementSupported: isValidSubscriptionId=false for subId="
                + subId);
            return false;
        }
        SatelliteManager sm = getSatelliteManager();
        if (sm != null) {
            try {
                boolean result = sm.isSatelliteEntitlementSupported(subId);
                Log.d(TAG, "isSatelliteEntitlementSupported: framework returned " + result
                        + " for subId=" + subId);
                return result;
            } catch (IllegalStateException e) {
                Log.e(TAG, "isSatelliteEntitlementSupported: IllegalStateException", e);
            } catch (IllegalArgumentException e) {
                Log.e(TAG, "isSatelliteEntitlementSupported: IllegalArgumentException", e);
            } catch (SecurityException e) {
                Log.e(TAG, "isSatelliteEntitlementSupported: SecurityException", e);
            }
        }
        return false;
    }

    /** Returns the value of {@link CarrierConfigManager#KEY_SATELLITE_ESOS_SUPPORTED_BOOL} */
    public boolean isSatelliteSosSupported(int subId) {
        return FeatureFactory.getFeatureFactory().getTelephonyFeatureProvider()
                .getCarrierConfigRepository()
                .getBoolean(
                        subId,
                        KEY_SATELLITE_ESOS_SUPPORTED_BOOL
                );
    }

    /** Returns true if the satellite connectivity UI should be shown on this device. */
    public boolean isSatelliteConnectivityUiEnabled() {
        int resId = mContext.getResources().getIdentifier(
                "config_show_satellite_connectivity_toggle", "bool", mContext.getPackageName());
        boolean isEnabled = resId > 0 && mContext.getResources().getBoolean(resId);
        Log.d(TAG, "isSatelliteConnectivityUiEnabled: " + isEnabled);
        return isEnabled;
    }

    /** Returns true if the device has satellite hardware support. */
    public boolean isSatelliteHardwareSupported() {
        boolean res = mContext.getPackageManager().hasSystemFeature(
                PackageManager.FEATURE_TELEPHONY_SATELLITE);
        Log.d(TAG, "isSatelliteHardwareSupported: " + res);
        return res;
    }

    /**
     * Helper method to check if the modem state indicates satellite is enabled or
     * being enabled.
     */
    public boolean isSatelliteEnabledOrBeingEnabled(int state) {
        boolean enabled = state != SatelliteManager.SATELLITE_MODEM_STATE_OFF
                && state != SatelliteManager.SATELLITE_MODEM_STATE_UNAVAILABLE
                && state != SatelliteManager.SATELLITE_MODEM_STATE_UNKNOWN;
        Log.d(TAG, "isSatelliteEnabledOrBeingEnabled: state=" + state + ", enabled=" + enabled);
        return enabled;
    }

    /** Register for modem state changed via SatelliteManager. */
    public void registerForModemStateChanged(
            @NonNull Executor executor, @NonNull SatelliteModemStateCallback callback) {
        SatelliteManager sm = getSatelliteManager();
        if (sm != null) {
            try {
                sm.registerForModemStateChanged(executor, callback);
            } catch (IllegalStateException e) {
                Log.e(TAG, "registerForModemStateChanged: IllegalStateException", e);
            }
        }
    }

    /** Unregister for modem state changed via SatelliteManager. */
    public void unregisterForModemStateChanged(@NonNull SatelliteModemStateCallback callback) {
        SatelliteManager sm = getSatelliteManager();
        if (sm != null) {
            try {
                sm.unregisterForModemStateChanged(callback);
            } catch (IllegalStateException e) {
                Log.e(TAG, "unregisterForModemStateChanged: IllegalStateException", e);
            }
        }
    }
}
