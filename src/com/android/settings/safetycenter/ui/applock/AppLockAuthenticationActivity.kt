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

import android.app.KeyguardManager
import android.app.settings.SettingsEnums
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.UserHandle
import android.util.Log
import androidx.fragment.app.FragmentActivity
import com.android.settings.core.SubSettingLauncher

/**
 * Translucent activity responsible for user authentication before entering the App Lock settings
 * page. This is launched via the Intent action `android.settings.APP_LOCK_SETTINGS`.
 */
class AppLockAuthenticationActivity : FragmentActivity() {
    private var cancellationSignal: CancellationSignal? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AppLockPreferenceController.isAvailable(this)) {
            Log.e(TAG, "App Lock is not available, finishing")
            finish()
            return
        }
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        if (keyguardManager.isDeviceSecure(UserHandle.myUserId())) {
            if (DEBUG) Log.d(TAG, "Device secure, showing biometric prompt")
            showBiometricPrompt()
        } else {
            if (DEBUG) Log.d(TAG, "Device insecure, launching settings directly")
            launchAppLockSettings()
        }
    }

    private fun showBiometricPrompt() {
        cancellationSignal = CancellationSignal()
        AppLockAuthHelper.showBiometricPrompt(
            this,
            cancellationSignal!!,
            mainExecutor,
            authenticationCallback,
        )
    }

    private val authenticationCallback =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                if (DEBUG) Log.d(TAG, "Authentication succeeded, launching settings")
                launchAppLockSettings()
                cancellationSignal = null
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (DEBUG) Log.d(TAG, "Authentication error: $errorCode ($errString), finishing")
                finish()
            }
        }

    private fun launchAppLockSettings() {
        val args = Bundle().apply { putBoolean(AppLockFragment.KEY_PRE_AUTHED, true) }
        SubSettingLauncher(this)
            .setDestination(AppLockFragment::class.java.name)
            .setArguments(args)
            .setSourceMetricsCategory(SettingsEnums.SAFETY_CENTER)
            .launch()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (DEBUG) Log.d(TAG, "onDestroy")
        cancellationSignal?.cancel()
    }

    companion object {
        private const val TAG = "AppLockAuthActivity"
        private val DEBUG = Build.isDebuggable() && Log.isLoggable(TAG, Log.DEBUG)
    }
}
