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

package com.android.settings.safetycenter.ui.applock

import android.content.Context
import android.hardware.biometrics.BiometricEnrollmentStatus
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import java.util.concurrent.Executor

/** Shared utility helper for App Lock authentication. */
object AppLockAuthHelper {

    /**
     * Builds and triggers the [BiometricPrompt] with the system default title and Class 3
     * Biometrics.
     */
    fun showBiometricPrompt(
        context: Context,
        cancellationSignal: CancellationSignal,
        executor: Executor,
        callback: BiometricPrompt.AuthenticationCallback,
    ) {
        val biometricPrompt =
            BiometricPrompt.Builder(context)
                .setUseDefaultTitle()
                .setUseDefaultSubtitle()
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()

        biometricPrompt.authenticate(cancellationSignal, executor, callback)
    }

    /** Returns whether the user has enrolled strong biometrics of the given type. */
    fun hasStrongBiometricsEnrolled(biometricManager: BiometricManager?, type: Int): Boolean {
        val enrollmentStatus = biometricManager?.enrollmentStatus ?: emptyMap()
        val status = enrollmentStatus[type]
        return status != null &&
            status.strength == BiometricManager.Authenticators.BIOMETRIC_STRONG &&
            status.enrollmentCount > 0
    }

    /**
     * Returns whether the device hardware supports strong (Class 3) biometrics of the given type.
     *
     * Note: [BiometricManager.getEnrollmentStatus] reports sensor hardware presence and strength
     * even when no biometrics are enrolled (count = 0). See
     * [com.android.server.biometrics.AuthService.getEnrollmentStatusListInternal].
     */
    fun isStrongBiometricSupportedForType(
        enrollmentStatus: Map<Int, BiometricEnrollmentStatus>?,
        type: Int,
    ): Boolean =
        enrollmentStatus?.get(type)?.strength == BiometricManager.Authenticators.BIOMETRIC_STRONG
}
