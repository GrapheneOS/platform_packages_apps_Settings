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

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.android.settings.security.simprotection.model.SimProtectionModeViewModel;

/** Controller for the "Automatic (Android-managed)" sim protection mode preference. */
public class AutomaticSimProtectionModePreferenceController
        extends BaseSimProtectionModePreferenceController {

    public AutomaticSimProtectionModePreferenceController(
            @NonNull Context context, @NonNull String preferenceKey) {
        super(context, preferenceKey);
    }

    @VisibleForTesting
    public AutomaticSimProtectionModePreferenceController(
            @NonNull Context context,
            @NonNull String preferenceKey,
            @NonNull AutoManagedSimPinHelper helper) {
        super(context, preferenceKey, helper);
    }

    @Override
    @NonNull
    protected SimProtectionModeViewModel.ActiveFlow getTargetFlow() {
        return SimProtectionModeViewModel.ActiveFlow.ENABLING_AUTOMATIC;
    }

    @Override
    protected void startViewModelFlow(int subId) {
        if (mViewModel != null) {
            mViewModel.startAutomaticFlow(subId);
        }
    }

    @Override
    public int getAvailabilityStatus() {
        int status = super.getAvailabilityStatus();
        if (status != AVAILABLE) {
            return status;
        }

        // Gray out Automatic Mode for eSIMs
        if (mSubscriptionManager.getActiveSubscriptionInfo(mSubId).isEmbedded()) {
            return DISABLED_DEPENDENT_SETTING;
        }

        if (!mAutoManagedSimPinHelper.isAutoPinAllowed(mSubId)) {
            return CONDITIONALLY_UNAVAILABLE;
        }

        if (!isDeviceSecure()) {
            return DISABLED_DEPENDENT_SETTING;
        }

        return AVAILABLE;
    }

    @Override
    public boolean isModeCurrentlyActive() {
        return mAutoManagedSimPinHelper.isPinAutoManagedForSubscription(mSubId);
    }

    @Override
    protected EnterSimPinDialogFragment getEnterCurrentPinWithHintDialog(String requestKey) {
        return EnterSimPinDialogFragment.newEnterCurrentPinToAutomaticWithHint(requestKey);
    }

    @Override
    protected EnterSimPinDialogFragment getEnterCurrentPinDialog(
            int attemptsRemaining, String requestKey) {
        return EnterSimPinDialogFragment.newEnterCurrentPinToAutomatic(
                attemptsRemaining, requestKey);
    }

    @Override
    protected EnterSimPinDialogFragment getEnterCurrentPinDialogAfterMismatch(
            int attemptsRemaining, String requestKey) {
        return EnterSimPinDialogFragment.newEnterCurrentPinToAutomaticAfterMismatch(
                attemptsRemaining, requestKey);
    }

    private boolean isDeviceSecure() {
        KeyguardManager keyguardManager = mContext.getSystemService(KeyguardManager.class);
        return keyguardManager != null ? keyguardManager.isDeviceSecure() : false;
    }
}
