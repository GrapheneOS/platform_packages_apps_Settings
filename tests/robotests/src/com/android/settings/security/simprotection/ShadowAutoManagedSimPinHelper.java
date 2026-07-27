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

import android.hardware.biometrics.BiometricPrompt;
import android.telephony.PinResult;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import androidx.test.core.app.ApplicationProvider;

import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Custom shadow for {@link AutoManagedSimPinHelper} to capture biometric callbacks and simulate ICC
 * lock state updates in Robolectric tests.
 */
@Implements(AutoManagedSimPinHelper.class)
public class ShadowAutoManagedSimPinHelper {
    public static BiometricPrompt.AuthenticationCallback sAuthCallback;
    public static int sActiveSimCount = 1;
    public static String sPhoneNumber = "";
    public static String sDefaultPin = "";
    public static boolean sIsPinAttemptsBelowMin = true;

    /** Resets the static states of this shadow. */
    public static void reset() {
        sAuthCallback = null;
        sActiveSimCount = 1;
        sPhoneNumber = "";
        sDefaultPin = "";
        sIsPinAttemptsBelowMin = true;
    }

    @Implementation
    protected int getSlotIndexForSubscriptionId(int subId) {
        if (SubscriptionManager.isValidSubscriptionId(subId) && subId <= sActiveSimCount) {
            return subId - 1;
        }
        return SubscriptionManager.INVALID_SIM_SLOT_INDEX;
    }

    @Implementation
    protected int getSubscriptionIdForSlot(int slotIndex) {
        if (slotIndex < sActiveSimCount) {
            return slotIndex + 1;
        }
        return SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    }

    @Implementation
    protected void showAuthenticationPromptForCallback(
            BiometricPrompt.AuthenticationCallback callback) {
        sAuthCallback = callback;
    }

    @Implementation
    protected void getCarrierPresetSimPin(int subId, Executor executor, Consumer<String> callback) {
        executor.execute(() -> callback.accept(sDefaultPin));
    }

    @Implementation
    protected ListenableFuture<Boolean> isNumberOfPinEntryAttemptsBelowMinimum(int subId) {
        if (CustomShadowTelephonyManager.sSupplyIccLockPinException != null) {
            return Futures.immediateFailedFuture(
                    CustomShadowTelephonyManager.sSupplyIccLockPinException);
        }
        return Futures.immediateFuture(sIsPinAttemptsBelowMin);
    }

    @Implementation
    protected ListenableFuture<PinResult> setIccLockState(String pin, boolean enabled, int subId) {
        TelephonyManager tm =
                ApplicationProvider.getApplicationContext()
                        .getSystemService(TelephonyManager.class);

        PinResult result = tm.setIccLockEnabled(enabled, pin);
        return Futures.immediateFuture(result);
    }

    @Implementation
    protected String getPhoneNumber(int subId) {
        return sPhoneNumber;
    }
}
