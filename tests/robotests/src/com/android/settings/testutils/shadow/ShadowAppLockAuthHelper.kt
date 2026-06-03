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

package com.android.settings.testutils.shadow

import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import com.android.settings.safetycenter.ui.applock.AppLockAuthHelper
import java.util.concurrent.Executor
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(AppLockAuthHelper::class)
class ShadowAppLockAuthHelper {
    @Implementation
    fun showBiometricPrompt(
        context: Context,
        cancellationSignal: CancellationSignal,
        executor: Executor,
        callback: BiometricPrompt.AuthenticationCallback,
    ) {
        showPromptCalled = true
        lastCallback = callback
    }

    companion object {
        var showPromptCalled = false
        var lastCallback: BiometricPrompt.AuthenticationCallback? = null

        fun reset() {
            showPromptCalled = false
            lastCallback = null
        }
    }
}
