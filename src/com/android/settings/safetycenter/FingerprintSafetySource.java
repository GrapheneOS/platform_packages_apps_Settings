/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.safetycenter;

import static com.android.settings.safetycenter.BiometricSourcesUtils.REQUEST_CODE_FINGERPRINT_SETTING;

import android.app.admin.EnforcingAdmin;
import android.content.Context;
import android.content.Intent;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.safetycenter.SafetyEvent;
import android.safetycenter.SafetySourceIssue;

import com.android.settings.Utils;
import com.android.settings.biometrics.BiometricEnrollActivity;
import com.android.settings.biometrics.BiometricNavigationUtils;
import com.android.settings.biometrics.BiometricsFeatureProvider;
import com.android.settings.biometrics.BiometricUtils;
import com.android.settings.biometrics.fingerprint.FingerprintStatusUtils;
import com.android.settings.flags.Flags;
import com.android.settings.overlay.FeatureFactory;
import com.android.settingslib.RestrictedLockUtils;

/** Fingerprint biometrics Safety Source for Safety Center. */
public final class FingerprintSafetySource {

    public static final String SAFETY_SOURCE_ID = "AndroidFingerprintUnlock";

    private FingerprintSafetySource() {}

    /** Sets biometric safety data for Safety Center. */
    public static void setSafetySourceData(Context context, SafetyEvent safetyEvent) {
        if (!SafetyCenterManagerWrapper.get().isEnabled(context)) {
            return;
        }
        if (!Flags.biometricsOnboardingEducation()) { // this source is effectively turned off
            sendNullData(context, safetyEvent);
            return;
        }

        UserHandle userHandle = Process.myUserHandle();
        int userId = userHandle.getIdentifier();

        BiometricsFeatureProvider provider = FeatureFactory.getFeatureFactory()
                    .getBiometricsFeatureProvider();
        SafetySourceIssue safetySourceIssue = provider.getSafetySourceIssue(SAFETY_SOURCE_ID);
        if (Flags.biometricsNudge()) {
            // Proactively clear any existing snooze timestamp if the user is now secure.
            // This ensures that if the user later unenrolls/deletes their biometrics
            // (becoming insecure again), the warning card will resurface immediately
            // instead of being suppressed by an older snooze.
            if (BiometricUtils.isBiometricsSecure(context, userId)) {
                provider.clearSnoozeState();
            }

            // To resurface a dismissed/snoozed warning in Safety Center, we must first
            // clear the previous dismissal state. We achieve this by sending a null data
            // package first to reset Safety Center's state for this source, and then
            // falling through to immediately push the active warning data.
            if (safetySourceIssue != null && provider.isSnoozeExpired()) {
                provider.clearCurrentSnoozeState();
                sendNullData(context, safetyEvent);
            }
        }

        // Handle private profile case
        UserManager userManager = UserManager.get(context);
        if (userManager.isPrivateProfile()) {
            // SC always expects a response from the source if the broadcast has been sent for this
            // source, therefore, we need to send a null SafetySourceData.
            sendNullData(context, safetyEvent);
            return;
        }

        FingerprintManager fingerprintManager = Utils.getFingerprintManagerOrNull(context);
        FingerprintStatusUtils fingerprintStatusUtils =
                new FingerprintStatusUtils(context, fingerprintManager, userId);
        BiometricNavigationUtils biometricNavigationUtils = new BiometricNavigationUtils(userId);
        UserHandle profileParentUserHandle = userManager.getProfileParent(userHandle);
        if (profileParentUserHandle == null) {
            profileParentUserHandle = userHandle;
        }
        Context profileParentContext = context.createContextAsUser(profileParentUserHandle, 0);

        if (Utils.hasFingerprintHardware(context)) {
            boolean isMultipleBiometricsEnrollmentNeeded =
                    BiometricSourcesUtils.isMultipleBiometricsEnrollmentNeeded(context, userId);
            String settingClassName = isMultipleBiometricsEnrollmentNeeded
                            ? BiometricEnrollActivity.InternalActivity.class.getName()
                            : fingerprintStatusUtils.getSettingsClassName();
            Intent biometricSettingsIntent;
            boolean isFingerprintDisabledByAdmin;
            if (android.app.admin.flags.Flags.policyTransparencyRefactorEnabled()
                    && android.app.admin.flags.Flags.setKeyguardDisabledFeaturesCoexistence()) {
                EnforcingAdmin admin = fingerprintStatusUtils.getEnforcingAdmin();
                isFingerprintDisabledByAdmin = admin != null;
                biometricSettingsIntent = biometricNavigationUtils.getBiometricSettingsIntent(
                        context, settingClassName, admin, Bundle.EMPTY);
            } else {
                RestrictedLockUtils.EnforcedAdmin disablingAdmin =
                        fingerprintStatusUtils.getDisablingAdmin();
                isFingerprintDisabledByAdmin = disablingAdmin != null;
                biometricSettingsIntent = biometricNavigationUtils.getBiometricSettingsIntent(
                        context, settingClassName, disablingAdmin, Bundle.EMPTY);
            }
            BiometricSourcesUtils.setBiometricSafetySourceData(
                    SAFETY_SOURCE_ID,
                    context,
                    fingerprintStatusUtils.getTitle(),
                    fingerprintStatusUtils.getSummary(),
                    BiometricSourcesUtils.createPendingIntent(
                            profileParentContext,
                            biometricSettingsIntent
                                    .setIdentifier(Integer.toString(userId)),
                            REQUEST_CODE_FINGERPRINT_SETTING),
                    !isFingerprintDisabledByAdmin,
                    fingerprintStatusUtils.hasEnrolled(),
                    safetyEvent,
                    safetySourceIssue);
            return;
        }

        sendNullData(context, safetyEvent);
    }

    private static void sendNullData(Context context, SafetyEvent safetyEvent) {
        SafetyCenterManagerWrapper.get()
                .setSafetySourceData(
                        context, SAFETY_SOURCE_ID, /* safetySourceData= */ null, safetyEvent);
    }

    /** Notifies Safety Center of a change in fingerprint biometrics settings. */
    public static void onBiometricsChanged(Context context) {
        setSafetySourceData(
                context,
                new SafetyEvent.Builder(SafetyEvent.SAFETY_EVENT_TYPE_SOURCE_STATE_CHANGED)
                        .build());
    }
}
