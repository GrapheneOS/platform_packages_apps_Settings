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

package com.android.settings.network.telephony;

import android.annotation.Nullable;
import android.content.Context;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.NetworkTemplate;
import android.net.Uri;
import android.os.PersistableBundle;
import android.provider.DeviceConfig;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.CarrierConfigManager;
import android.telephony.RadioAccessFamily;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.annotation.NonNull;

import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settings.datausage.DataUsageUtils;
import com.android.settings.datausage.lib.AppDataUsageRepository;
import com.android.settings.datausage.lib.DataUsageLib;
import com.android.settings.datausage.lib.NetworkCycleDataRepository;
import com.android.settings.datausage.lib.NetworkStatsRepository;
import com.android.settings.datausage.lib.NetworkUsageData;
import com.android.settingslib.AppItem;
import com.android.settingslib.net.UidDetail;
import com.android.settingslib.net.UidDetailProvider;

import kotlin.Pair;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** A repository for Telephony feature with application context. */
public class TelephonySettingsRepository {

    private static final String EMERGENCY_ACCOUNT_HANDLE_ID = "E";

    private final Context mContext;
    @Nullable
    private TelephonyManager mTelephonyManager;

    public TelephonySettingsRepository(Context appContext) {
        mContext = appContext;
    }

    @Nullable
    private TelephonyManager getTelephonyManagerForSubId(int subId) {
        if (mTelephonyManager == null) {
            mTelephonyManager = mContext.getSystemService(TelephonyManager.class);
        }
        return (mTelephonyManager == null) ? null
                : mTelephonyManager.createForSubscriptionId(subId);
    }

    /** Checks mobile data cable is connected */
    public boolean isMobileDataCable() {
        return Utils.isMobileDataCapable(mContext);
    }

    /** Checks mobile data switch policy is enabled */
    public boolean isMobileDataSwitchPolicyEnabled(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        return tm != null && tm.isMobileDataPolicyEnabled(
                TelephonyManager.MOBILE_DATA_POLICY_AUTO_DATA_SWITCH
        );
    }

    /** Sets mobile data switch policy enabled or not */
    public void setMobileDataSwitchPolicyEnabled(int subId, boolean isEnabled) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm != null) {
            tm.setMobileDataPolicyEnabled(
                    TelephonyManager.MOBILE_DATA_POLICY_AUTO_DATA_SWITCH,
                    isEnabled
            );
        }
    }
    /** Checks data roaming is enabled */
    public boolean isDataRoamingEnabled(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        return tm != null && tm.isDataRoamingEnabled();
    }

    /** Sets data roaming enabled or not */
    public void setDataRoamingEnabled(int subId, boolean isEnabled) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm != null) {
            tm.setDataRoamingEnabled(isEnabled);
        }
    }

    /** Checks whether 2G network protection is enabled (2G disabled in modem). */
    public boolean is2gProtectionEnabled(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return false;
        }
        long allowed = tm.getAllowedNetworkTypesForReason(
                TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G);
        return (allowed & TelephonyManager.NETWORK_CLASS_BITMASK_2G) == 0;
    }

    /** Sets 2G network protection enabled or not. */
    public void set2gProtectionEnabled(int subId, boolean isEnabled) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm != null) {
            long currentlyAllowed = tm.getAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G);
            long newAllowed = isEnabled
                    ? (currentlyAllowed & ~TelephonyManager.NETWORK_CLASS_BITMASK_2G)
                    : (currentlyAllowed | TelephonyManager.NETWORK_CLASS_BITMASK_2G);
            tm.setAllowedNetworkTypesForReason(
                    TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_ENABLE_2G,
                    newAllowed);
        }
    }

    /** Checks whether 2G is supported on this device hardware and modem capabilities. */
    public boolean is2gSupportedOnDevice(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return false;
        }
        if ((tm.getSupportedRadioAccessFamily() & TelephonyManager.NETWORK_CLASS_BITMASK_2G) == 0) {
            return false;
        }
        return tm.isRadioInterfaceCapabilitySupported(
                TelephonyManager.CAPABILITY_USES_ALLOWED_NETWORK_TYPES_BITMASK);
    }

    /** Checks whether 2G is available for the given subscription. */
    public boolean is2gAvailable(int subId) {
        return is2gSupportedOnDevice(subId) && SubscriptionManager.isUsableSubscriptionId(subId);
    }

    /**
     * Checks whether the user's preferred network mode is 2G only.
     *
     * @param subId The subscription id.
     * @return {@code true} if preferred network mode is GSM only.
     */
    public boolean is2gOnlyPreferredNetworkMode(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return false;
        }
        int networkMode = RadioAccessFamily.getNetworkTypeFromRaf(
                (int) tm.getAllowedNetworkTypesForReason(
                        TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER));
        return networkMode == TelephonyManager.NETWORK_MODE_GSM_ONLY;
    }

    /** Checks whether cellular encryption is required (null cipher and integrity disabled). */
    public boolean isCellularEncryptionRequired(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return true;
        }
        try {
            return !tm.isNullCipherAndIntegrityPreferenceEnabled();
        } catch (Exception e) {
            return true;
        }
    }

    /** Sets whether cellular encryption is required or not. */
    public void setCellularEncryptionRequired(int subId, boolean isRequired) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm != null) {
            try {
                tm.setNullCipherAndIntegrityEnabled(!isRequired);
            } catch (Exception e) {
                // Logged in controller
            }
        }
    }

    /** Checks whether cellular encryption controls are supported on this device. */
    public boolean isCellularEncryptionSupportedOnDevice(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return false;
        }
        try {
            tm.isNullCipherAndIntegrityPreferenceEnabled();
            return true;
        } catch (UnsupportedOperationException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** Checks whether cellular encryption toggle is enabled by device configuration. */
    public boolean isCellularEncryptionAvailable(int subId) {
        if (!isCellularEncryptionSupportedOnDevice(subId)) {
            return false;
        }
        return DeviceConfig.getBoolean(DeviceConfig.NAMESPACE_CELLULAR_SECURITY,
                TelephonyManager.PROPERTY_ENABLE_NULL_CIPHER_TOGGLE, true);
    }

    /** Checks whether Voice over 5G (Vo5G / VoNR) is supported on this device hardware/radio. */
    public boolean isVo5gSupportedOnDevice(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return false;
        }
        return (tm.getSupportedRadioAccessFamily() & TelephonyManager.NETWORK_TYPE_BITMASK_NR) > 0;
    }

    /** Checks whether Voice over 5G (Vo5G / VoNR) is available for the given subscription. */
    public boolean isVo5gAvailable(int subId) {
        if (!isVo5gSupportedOnDevice(subId) || !SubscriptionManager.isUsableSubscriptionId(subId)) {
            return false;
        }
        CarrierConfigManager carrierConfigManager =
                mContext.getSystemService(CarrierConfigManager.class);
        if (carrierConfigManager == null) {
            return false;
        }
        PersistableBundle config = carrierConfigManager.getConfigForSubId(subId,
                CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY,
                CarrierConfigManager.KEY_VONR_ENABLED_BOOL,
                CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL);
        if (config == null) {
            return false;
        }
        int[] nrAvailabilities =
                config.getIntArray(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY);
        if (nrAvailabilities == null || nrAvailabilities.length == 0) {
            return false;
        }
        return config.getBoolean(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, false)
                && config.getBoolean(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL, false);
    }

    /** Checks whether Voice over 5G (Vo5G / VoNR) is enabled for the given subscription. */
    public boolean isVo5gEnabled(int subId) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm == null) {
            return false;
        }
        try {
            return tm.isVoNrEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    /** Sets Voice over 5G (Vo5G / VoNR) enabled or not. */
    public void setVo5gEnabled(int subId, boolean isEnabled) {
        TelephonyManager tm = getTelephonyManagerForSubId(subId);
        if (tm != null && SubscriptionManager.isUsableSubscriptionId(subId)) {
            try {
                tm.setVoNrEnabled(isEnabled);
            } catch (Exception e) {
                // Logged in controller
            }
        }
    }

    /** Checks whether there is an ongoing call. */
    public boolean isInCall() {
        TelecomManager telecomManager = mContext.getSystemService(TelecomManager.class);
        return telecomManager != null && telecomManager.isInCall();
    }

    /** Checks whether mobile data usage is available for the given subscription. */
    public boolean isDataUsageAvailable(int subId) {
        return SubscriptionManager.isUsableSubscriptionId(subId)
                && DataUsageUtils.hasMobileData(mContext);
    }

    /**
     * Gets the map of package name to data usage bytes in the current billing cycle for the given
     * subscription id.
     *
     * @param subId The subscription id.
     * @return Map of package name to usage bytes.
     */
    public Map<String, Long> getAppDataUsage(int subId) {
        if (!isDataUsageAvailable(subId)) {
            return Collections.emptyMap();
        }
        NetworkTemplate template = DataUsageLib.getMobileTemplate(mContext, subId);
        if (template == null) {
            return Collections.emptyMap();
        }
        NetworkCycleDataRepository cycleRepository = new NetworkCycleDataRepository(
                mContext, template, new NetworkStatsRepository(mContext, template));
        NetworkUsageData firstCycle = cycleRepository.loadFirstCycle();
        long startTime = firstCycle != null ? firstCycle.getStartTime() : 0L;
        long endTime = firstCycle != null ? firstCycle.getEndTime() : System.currentTimeMillis();

        SubscriptionManager subscriptionManager =
                mContext.getSystemService(SubscriptionManager.class);
        Integer carrierId = null;
        if (subscriptionManager != null && SubscriptionManager.isUsableSubscriptionId(subId)) {
            SubscriptionInfo info = subscriptionManager.getActiveSubscriptionInfo(subId);
            if (info != null) {
                carrierId = info.getCarrierId();
            }
        }

        UidDetailProvider uidDetailProvider = new UidDetailProvider(mContext);
        AppDataUsageRepository appDataUsageRepository = new AppDataUsageRepository(
                mContext,
                mContext.getUserId(),
                template,
                appItem -> {
                    UidDetail detail = uidDetailProvider.getUidDetail(appItem.key, true);
                    return detail != null ? detail.packageName : null;
                });

        List<Pair<AppItem, Integer>> appPercents =
                appDataUsageRepository.getAppPercent(carrierId, startTime, endTime);
        Map<String, Long> usageMap = new LinkedHashMap<>();
        for (Pair<AppItem, Integer> pair : appPercents) {
            AppItem appItem = pair.getFirst();
            if (appItem != null && appItem.total > 0) {
                UidDetail detail = uidDetailProvider.getUidDetail(appItem.key, true);
                if (detail != null && detail.packageName != null && !detail.packageName.isEmpty()) {
                    usageMap.put(detail.packageName, appItem.total);
                }
            }
        }
        return usageMap;
    }

    /**
     * Get Sim Operator Name for the given subscription id.
     *
     * @param subId The subscription id.
     * @return The sim operator name.
     */
    public String getSimOperatorName(int subId) {
        if (mTelephonyManager == null) {
            mTelephonyManager = mContext.getSystemService(TelephonyManager.class);
        }
        if (mTelephonyManager == null) {
            return "";
        }
        return mTelephonyManager.getSimOperatorName(subId);
    }

    /**
     * Get the ringtone name for the given subscription id.
     *
     * @param subId The subscription id.
     * @return The ringtone name.
     */
    @NonNull
    public String getRingtoneName(int subId) {
        PhoneAccountHandle phoneAccountHandle = getPhoneAccountHandleForSubscriptionId(subId);
        Uri ringtoneUri =
                RingtoneManager.getRingtoneUriForPhoneAccountHandle(mContext, phoneAccountHandle);

        if (ringtoneUri != null) {
            Ringtone ringtone = RingtoneManager.getRingtone(mContext, ringtoneUri);
            if (ringtone != null) {
                return ringtone.getTitle(mContext);
            }
        }
        return mContext.getString(R.string.owner_info_settings_summary);
    }

    @Nullable
    public PhoneAccountHandle getPhoneAccountHandleForSubscriptionId(int subId) {
        TelecomManager telecomManager = mContext.getSystemService(TelecomManager.class);
        if (telecomManager == null) {
            return null;
        }

        List<PhoneAccountHandle> accountHandles = telecomManager.getCallCapablePhoneAccounts(true);
        for (PhoneAccountHandle handle : accountHandles) {
            PhoneAccount phoneAccount = telecomManager.getPhoneAccount(handle);
            if (phoneAccount != null
                    && phoneAccount.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)
                    && !Objects.equals(handle.getId(), EMERGENCY_ACCOUNT_HANDLE_ID)
                    && Objects.equals(handle.getId(), String.valueOf(subId))) {
                return handle;
            }
        }
        return null;
    }
}
