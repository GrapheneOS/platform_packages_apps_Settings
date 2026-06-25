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

package com.android.settings.biometrics

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.util.Log
import com.android.settings.flags.Flags
import com.android.settingslib.utils.ThreadUtils
import java.time.Clock
import java.util.concurrent.Executor

/** Broadcast receiver for handling biometric safety related actions. */
class BiometricsSafetyReceiver(
    private val executor: Executor = ThreadUtils.getBackgroundExecutor(),
    private val clock: Clock = Clock.systemDefaultZone()
) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!Flags.biometricsNudge()) {
            return
        }
        if (ACTION_DISMISS_BIOMETRICS_WARNING == intent.action) {
            val userId = intent.getIntExtra(Intent.EXTRA_USER_ID, UserHandle.myUserId())
            Log.d(TAG, "Received dismiss biometrics warning for user $userId")

            val pendingResult = goAsync()
            executor.execute {
                try {
                    BiometricsSafetySourceIssueController.handleDismiss(context, userId, clock)
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }

    companion object {
        private const val TAG = "BiometricsSafetyRec"
        const val ACTION_DISMISS_BIOMETRICS_WARNING =
            "com.android.settings.biometrics.action.DISMISS_BIOMETRICS_WARNING"
    }
}
