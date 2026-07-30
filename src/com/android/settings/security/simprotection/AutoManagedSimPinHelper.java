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

package com.android.settings.security.simprotection;

import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.telephony.CarrierConfigManager;
import android.telephony.PinResult;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import com.android.settings.R;
import com.android.settings.network.SubscriptionUtil;
import com.android.settingslib.utils.ThreadUtils;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * A class for functionality used by various controllers of the automatic SIM card PIN management
 * feature.
 *
 * <p>As the controllers cannot share a base class, this class contains the common functionality.
 */
public class AutoManagedSimPinHelper {
    // When enrolling into automatic SIM PIN management, if the number of remaining SIM PIN entry
    // attempts is at or below this number, do not try to enter the carrier-default SIM PIN on
    // behalf of the user.
    private static final int MINIMAL_NUM_ATTEMPTS_REMAINING = 2;

    private final Context mContext;
    private final TelephonyManager mTelephonyManager;
    private final SubscriptionManager mSubscriptionManager;

    public AutoManagedSimPinHelper(Context context) {
        mContext = context;
        mTelephonyManager = mContext.getSystemService(TelephonyManager.class);
        mSubscriptionManager = mContext.getSystemService(SubscriptionManager.class);
    }

    /**
     * Displays an authentication prompt that accepts strong biometric authenticators as well as
     * device lock.
     *
     * @param authenticationCallback The callback for authentication success/failure.
     */
    public void showAuthenticationPromptForCallback(
            BiometricPrompt.AuthenticationCallback authenticationCallback) {
        final BiometricPrompt.Builder builder =
                new BiometricPrompt.Builder(mContext).setUseDefaultTitle();

        final BiometricManager bm = mContext.getSystemService(BiometricManager.class);
        int authenticators =
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        | BiometricManager.Authenticators.BIOMETRIC_STRONG;
        if (bm.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            authenticators = BiometricManager.Authenticators.DEVICE_CREDENTIAL;
        }
        builder.setAllowedAuthenticators(authenticators);
        builder.setSubtitle(bm.getStrings(authenticators).getPromptMessage());

        final BiometricPrompt bp = builder.build();
        final Handler handler = new Handler(Looper.getMainLooper());
        bp.authenticate(
                new CancellationSignal(),
                runnable -> handler.post(runnable),
                authenticationCallback);
    }

    /**
     * Returns true if the carrier allows automatic SIM PIN management for the provided subscription
     * ID.
     *
     * @param subId subscription identifying the SIM card.
     * @return true if the carrier config does not hide the automatic SIM PIN management settings.
     */
    public boolean isAutoPinAllowed(int subId) {
        CarrierConfigManager ccm = mContext.getSystemService(CarrierConfigManager.class);
        PersistableBundle b = ccm != null ? ccm.getConfigForSubId(subId) : null;
        if (b == null) {
            return true;
        }
        return !b.getBoolean(CarrierConfigManager.KEY_HIDE_AUTOMATIC_SIM_PIN_MANAGEMENT_BOOL);
    }

    /** Returns whether automatic PIN management is available for the subscription ID. */
    public boolean isAutoPinManagementAvailable(int subId) {
        if (!android.security.Flags.enableAutoSimPinUi()) {
            return false;
        }

        SubscriptionInfo subInfo = mSubscriptionManager.getActiveSubscriptionInfo(subId);
        boolean isEmbeddedSim = subInfo != null && subInfo.isEmbedded();

        KeyguardManager keyguardManager = mContext.getSystemService(KeyguardManager.class);
        boolean isDeviceSecure = keyguardManager != null && keyguardManager.isDeviceSecure();

        boolean isAutoPinAllowed = isAutoPinAllowed(subId);

        return isAutoPinAllowed && !isEmbeddedSim && isDeviceSecure;
    }

    /** Returns whether any SIM protection is enabled, manual or automatic. */
    public boolean isAnySimProtectionEnabled(int subId) {
        return isPinAutoManagedForSubscription(subId) || isIccLockEnabled(subId);
    }

    public boolean isPinAutoManagedForSubscription(int subscriptionId) {
        if (!android.telephony.SubscriptionManager.isValidSubscriptionId(subscriptionId)) {
            return false;
        }

        return mTelephonyManager
                        .createForSubscriptionId(subscriptionId)
                        .getSimAutoPinManagementEnrollmentStatus()
                == TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
    }

    public boolean isIccLockEnabled(int subscriptionId) {
        return mTelephonyManager.createForSubscriptionId(subscriptionId).isIccLockEnabled();
    }

    /**
     * Returns true if the provided PIN is valid. Assumes the string is numeric only since that's
     * the input field type.
     *
     * @param pin String to check.
     * @return true if it is between 4 and 8 characters, false otherwise.
     */
    public static boolean isPinValid(@Nullable String pin) {
        if (pin == null) {
            return false;
        }

        if (pin.length() < 4 || pin.length() > 8) {
            return false;
        }

        return true;
    }

    public int getFirstPhysicalSimSlot() {
        final List<SubscriptionInfo> subInfoList =
                mSubscriptionManager.getActiveSubscriptionInfoList();
        if (subInfoList == null) {
            return SubscriptionManager.DEFAULT_SIM_SLOT_INDEX;
        }

        for (SubscriptionInfo subInfo : subInfoList) {
            if (subInfo.isActive() && !subInfo.isEmbedded()) {
                return subInfo.getSimSlotIndex();
            }
        }

        return SubscriptionManager.DEFAULT_SIM_SLOT_INDEX;
    }

    /**
     * Returns an array of active slots, without duplicates, ordered by priority: Physical SIMs
     * (sorted by slot index), followed by eSIMs.
     *
     * @return an array of active slots.
     */
    public int[] getActiveSlots() {
        final List<SubscriptionInfo> subInfoList =
                SubscriptionUtil.getActiveSubscriptions(mSubscriptionManager);
        if (subInfoList == null || subInfoList.isEmpty()) {
            return new int[0];
        }

        // Sort: Physical SIMs first, then eSIMs. Tie-breaker is the physical slot index.
        subInfoList.sort(
                (info1, info2) -> {
                    // If both pSIM or both eSIM
                    if (info1.isEmbedded() == info2.isEmbedded()) {
                        return Integer.compare(info1.getSimSlotIndex(), info2.getSimSlotIndex());
                    }
                    return info1.isEmbedded() ? 1 : -1;
                });

        return subInfoList.stream()
                .mapToInt(SubscriptionInfo::getSimSlotIndex)
                .distinct()
                .toArray();
    }

    /**
     * Returns the slot index for the given subscription ID in the active slots array, or 0 if not
     * found / invalid.
     *
     * @param subId subscription ID to look up.
     * @return matching index in active slots array, or 0 as fallback.
     */
    public int getSlotIndexForSubscriptionId(int subId) {
        if (!SubscriptionManager.isValidSubscriptionId(subId)) {
            return SubscriptionManager.INVALID_SIM_SLOT_INDEX;
        }
        int[] activeSlots = getActiveSlots();
        for (int i = 0; i < activeSlots.length; i++) {
            SubscriptionInfo info =
                    mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(activeSlots[i]);
            if (info != null && info.getSubscriptionId() == subId) {
                return i;
            }
        }
        return SubscriptionManager.INVALID_SIM_SLOT_INDEX;
    }

    public int getSubscriptionIdForSlot(int slotIndex) {
        int[] activeSlots = getActiveSlots();

        if (slotIndex < 0 || activeSlots.length < (slotIndex + 1)) {
            return SubscriptionManager.INVALID_SUBSCRIPTION_ID;
        }

        int activeSlot = activeSlots[slotIndex];

        SubscriptionInfo info =
                mSubscriptionManager.getActiveSubscriptionInfoForSimSlotIndex(activeSlot);
        if (info == null) {
            return SubscriptionManager.INVALID_SUBSCRIPTION_ID;
        }

        return info.getSubscriptionId();
    }

    /** Gets the display name for the given subscription, and includes fallback logic if empty. */
    public CharSequence getSubscriptionName(@Nullable SubscriptionInfo info, int slotIndex) {
        if (info != null) {
            // 1. Try getDisplayName
            CharSequence displayName = info.getDisplayName();
            if (!TextUtils.isEmpty(displayName)) {
                return displayName;
            }

            // 2. Try getCarrierName
            CharSequence carrierName = info.getCarrierName();
            if (!TextUtils.isEmpty(carrierName)) {
                return carrierName;
            }
        }

        // 3. Fallback title if info is null, or both names are unavailable
        return mContext.getString(R.string.sim_editor_title, slotIndex + 1);
    }

    /**
     * Returns the phone number associated with the subscription.
     *
     * @param subId the Subscription ID.
     * @return the phone number.
     */
    public String getPhoneNumber(int subId) {
        return mSubscriptionManager.getPhoneNumber(subId);
    }

    /**
     * Callable for setting the ICC Lock state. Needed as this should not be called on the UI thread
     * (as opposed to API related to automatic SIM PIN management, which takes an outcome receiver
     * and calls it).
     */
    private static final class SetIccLockState implements Callable<PinResult> {
        private final String mPin;
        private final boolean mEnabled;
        private final int mSubId;
        private final TelephonyManager mTelephonyManager;

        SetIccLockState(String pin, boolean enabled, int subId, TelephonyManager telephonyManager) {
            mPin = pin;
            mEnabled = enabled;
            mSubId = subId;
            mTelephonyManager = telephonyManager;
        }

        @Override
        public PinResult call() throws Exception {
            TelephonyManager tm = mTelephonyManager.createForSubscriptionId(mSubId);
            return tm.setIccLockEnabled(mEnabled, mPin);
        }
    }

    public ListenableFuture<PinResult> setIccLockState(String pin, boolean enabled, int subId) {
        Callable<PinResult> setIccLockState =
                new SetIccLockState(pin, enabled, subId, mTelephonyManager);
        return ThreadUtils.postOnBackgroundThread(setIccLockState);
    }

    private static int getIccPinAttemptsRemainingInternal(
            int subId, TelephonyManager telephonyManager) {
        TelephonyManager tm = telephonyManager.createForSubscriptionId(subId);
        if (tm == null) {
            return -1;
        }
        return tm.supplyIccLockPin("").getAttemptsRemaining();
    }

    /**
     * Returns a future which will return the number of PIN entries left, or -1 if the
     * TelephonyManager is unavailable.
     *
     * @param subId The subscription ID of the SIM card to check.
     * @return Listenable future that will be called with the number of PIN entries left, or -1 if
     *     the TelephonyManager is unavailable.
     */
    public ListenableFuture<Integer> getPinAttemptsRemaining(int subId) {
        TelephonyManager telephonyManager = mTelephonyManager;
        return ThreadUtils.postOnBackgroundThread(
                () -> getIccPinAttemptsRemainingInternal(subId, telephonyManager));
    }

    /**
     * Returns a future which will return true if the number of PIN entries left is below {@code
     * MINIMAL_NUM_ATTEMPTS_REMAINING}. During enrollment into automatic SIM PIN management, if the
     * number of remaining PIN entry attempts is at or below the minimum (the listenable future will
     * be called with true), the system should not try the carrier-default SIM PIN on behalf of the
     * user.
     *
     * @param subId The subscription ID of the SIM card to check.
     * @return Listenable future that will be called with true if the number of PIN entries left is
     *     below the minimum, false otherwise.
     */
    public ListenableFuture<Boolean> isNumberOfPinEntryAttemptsBelowMinimum(int subId) {
        TelephonyManager telephonyManager = mTelephonyManager;
        return ThreadUtils.postOnBackgroundThread(
                () -> {
                    // Check evaluates to true when TelephonyManager is unavailable (-1 attempts
                    // returned)
                    return getIccPinAttemptsRemainingInternal(subId, telephonyManager)
                            <= MINIMAL_NUM_ATTEMPTS_REMAINING;
                });
    }

    /**
     * Provides the carrier-default SIM PIN for the SIM card identified by the subscription ID, or
     * an empty string/null if not known.
     *
     * @param subscriptionId The subscription ID of the SIM card.
     * @param executor The executor for the callback.
     * @param callback The callback to provide the default SIM PIN to, or null if not known.
     */
    public void getCarrierPresetSimPin(
            int subscriptionId, Executor executor, Consumer<String> callback) {
        mSubscriptionManager.getCarrierPresetSimPin(subscriptionId, executor, callback);
    }
}
