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

package com.android.settings.connecteddevice.associateddevice

import android.content.Context
import android.os.UserHandle
import android.security.authenticationpolicy.AuthenticationPolicyManager
import com.android.settings.R
import com.android.settings.core.BasePreferenceController

/**
 * Controller for the "Device access since last time unlock" preference.
 */
class DeviceAccessSinceLastUnlockPreferenceController(
    context: Context,
    preferenceKey: String
) : BasePreferenceController(context, preferenceKey) {

    private val authenticationPolicyManager: AuthenticationPolicyManager? =
        context.getSystemService(AuthenticationPolicyManager::class.java)

    override fun getAvailabilityStatus(): Int {
        return if (authenticationPolicyManager != null) AVAILABLE else UNSUPPORTED_ON_DEVICE
    }

    override fun getSummary(): CharSequence {
        val manager = authenticationPolicyManager ?: return ""
        val minutes = manager.getCrossDeviceLastStrongAuthenticationIntervalMinutes(
            UserHandle.of(UserHandle.myUserId())
        )
        val displayMinutes = if (minutes > 0) minutes else DEFAULT_INTERVAL_MINUTES
        return mContext.getString(R.string.device_access_since_last_unlock_summary, displayMinutes)
    }

    companion object {
        const val DEFAULT_INTERVAL_MINUTES = 10
    }
}
