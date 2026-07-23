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

import android.os.OutcomeReceiver;
import android.telephony.PinResult;
import android.telephony.TelephonyManager;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.RealObject;
import org.robolectric.shadows.ShadowTelephonyManager;

import java.util.concurrent.Executor;

/**
 * Custom shadow for {@link TelephonyManager} to control SIM PIN management states, enrollment,
 * unenrollment, and PIN retrieval in Robolectric tests.
 */
@Implements(value = TelephonyManager.class)
public class CustomShadowTelephonyManager extends ShadowTelephonyManager {

    private static final String UNUSED_PIN = "0000";

    public static boolean sIccLockEnabled = false;
    public static int sEnrollmentStatus =
            TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
    public static int sIccLockResultCode = PinResult.PIN_RESULT_TYPE_SUCCESS;
    public static int sIccLockAttemptsRemaining = 3;
    public static String sPlatformManagedPin;
    public static TelephonyManager.SimAutoPinManagementException sGetPinException = null;
    public static TelephonyManager.SimAutoPinManagementException sEnrollException = null;
    public static RuntimeException sSupplyIccLockPinException = null;

    @RealObject TelephonyManager mRealTelephonyManager;

    @Implementation
    protected TelephonyManager createForSubscriptionId(int subId) {
        return mRealTelephonyManager;
    }

    @Implementation
    protected int getSimAutoPinManagementEnrollmentStatus() {
        return sEnrollmentStatus;
    }

    @Implementation
    protected void enrollSimInAutoPinManagement(
            String pin, Executor executor, OutcomeReceiver<String, ?> receiver) {
        if (sEnrollException != null) {
            if (executor != null && receiver != null) {
                executor.execute(() -> ((OutcomeReceiver) receiver).onError(sEnrollException));
            }
            return;
        }
        sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_PLATFORM_MANAGED;
        setIccLockEnabled(true, pin);
        if (executor != null && receiver != null) {
            executor.execute(() -> receiver.onResult(sPlatformManagedPin));
        }
    }

    @Implementation
    protected void unenrollSimFromAutoPinManagement(
            Executor executor, OutcomeReceiver<Void, ?> receiver) {
        sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        setIccLockEnabled(false, UNUSED_PIN);
        if (executor != null && receiver != null) {
            executor.execute(() -> receiver.onResult(null));
        }
    }

    @Implementation
    protected void unenrollSimFromAutoPinManagement(
            String newPin, Executor executor, OutcomeReceiver<Void, ?> receiver) {
        sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        setIccLockEnabled(false, newPin);
        if (executor != null && receiver != null) {
            executor.execute(() -> receiver.onResult(null));
        }
    }

    @Implementation
    protected boolean isIccLockEnabled() {
        return sIccLockEnabled;
    }

    @Implementation
    protected PinResult setIccLockEnabled(boolean enable, String pin) {
        PinResult result = new PinResult(sIccLockResultCode, sIccLockAttemptsRemaining);
        if (result.getResult() == PinResult.PIN_RESULT_TYPE_SUCCESS) {
            sIccLockEnabled = enable;
        }
        return result;
    }

    @Implementation
    protected PinResult changeIccLockPin(String oldPin, String newPin) {
        return new PinResult(sIccLockResultCode, sIccLockAttemptsRemaining);
    }

    @Implementation
    protected PinResult supplyIccLockPin(String pin) {
        if (sSupplyIccLockPinException != null) {
            throw sSupplyIccLockPinException;
        }
        return new PinResult(sIccLockResultCode, sIccLockAttemptsRemaining);
    }

    @Implementation
    protected void getAutoManagedPinForSim(Executor executor, OutcomeReceiver<String, ?> receiver) {
        if (sGetPinException != null) {
            if (executor != null && receiver != null) {
                executor.execute(() -> ((OutcomeReceiver) receiver).onError(sGetPinException));
            }
        } else {
            if (executor != null && receiver != null) {
                executor.execute(() -> ((OutcomeReceiver) receiver).onResult(sPlatformManagedPin));
            }
        }
    }

    /** Resets the static states of this shadow. */
    public static void reset() {
        sIccLockEnabled = false;
        sEnrollmentStatus = TelephonyManager.SIM_PIN_ENROLLMENT_STATUS_MANUALLY_MANAGED;
        sIccLockResultCode = PinResult.PIN_RESULT_TYPE_SUCCESS;
        sIccLockAttemptsRemaining = 3;
        sPlatformManagedPin = null;
        sGetPinException = null;
        sEnrollException = null;
        sSupplyIccLockPinException = null;
    }
}
