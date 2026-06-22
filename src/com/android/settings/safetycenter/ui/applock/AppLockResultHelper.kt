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
import android.os.Parcelable
import android.util.Log
import android.widget.Toast
import kotlinx.parcelize.Parcelize

/** A data class representing a package name and its label pending for App Lock enablement. */
@Parcelize
data class PendingAppLockEnablement(val packageName: String, val packageLabel: String) : Parcelable

/** Helper for handling App Lock configuration results and displaying status notifications. */
object AppLockResultHelper {
    private const val TAG = "AppLockResultHelper"

    /** Shows a toast notifying the user that App Lock enablement failed for the specified app. */
    @JvmStatic
    fun showEnablementFailureToast(context: Context, packageLabel: CharSequence) {
        Log.d(TAG, "showEnablementFailureToast called for label: $packageLabel")
        val toastText =
            context.getString(
                com.android.internal.R.string.enable_app_lock_failure_toast_message,
                packageLabel,
            )
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
    }
}
