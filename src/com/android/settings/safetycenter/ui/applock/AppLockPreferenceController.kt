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
import android.security.applock.AppLockManager
import com.android.settings.core.BasePreferenceController

/** Controller that manages the visibility and availability of the App Lock settings page. */
class AppLockPreferenceController(context: Context, preferenceKey: String) :
    BasePreferenceController(context, preferenceKey) {

    override fun getAvailabilityStatus(): Int = getAvailabilityStatus(mContext)

    companion object {
        @JvmStatic
        fun isAvailable(context: Context): Boolean {
            return getAvailabilityStatus(context) == AVAILABLE
        }

        @JvmStatic
        fun getAvailabilityStatus(context: Context): Int {
            if (!android.security.Flags.appLockApis() || !android.security.Flags.appLockCore()) {
                return CONDITIONALLY_UNAVAILABLE
            }

            val appLockManager = context.getSystemService(AppLockManager::class.java)
            if (appLockManager == null || !appLockManager.isAppLockSupportedForDevice()) {
                return UNSUPPORTED_ON_DEVICE
            }

            if (!appLockManager.isAppLockSupportedForUser(context.userId)) {
                return DISABLED_FOR_USER
            }

            return AVAILABLE
        }
    }
}
