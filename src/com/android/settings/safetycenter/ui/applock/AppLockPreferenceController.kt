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

import android.app.admin.DevicePolicyManager
import android.app.supervision.SupervisionManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserHandle
import android.os.UserManager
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

            val pm = context.packageManager
            val isUnsupportedFormFactor =
                pm.hasSystemFeature(PackageManager.FEATURE_WATCH) ||
                    pm.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) ||
                    pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

            val isDeviceSupportedForAppLock =
                context.resources.getBoolean(com.android.internal.R.bool.config_enableAppLock)

            if (isUnsupportedFormFactor || !isDeviceSupportedForAppLock) {
                return UNSUPPORTED_ON_DEVICE
            }

            val um = context.getSystemService(UserManager::class.java)
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            val sm = context.getSystemService(SupervisionManager::class.java)

            if (um?.isProfile ?: false) return DISABLED_FOR_USER
            if (dpm?.isDeviceManaged ?: false) return DISABLED_FOR_USER
            if (dpm?.isOrganizationOwnedDeviceWithManagedProfile ?: false) return DISABLED_FOR_USER
            if (sm?.isSupervisionEnabledForUser(UserHandle.myUserId()) ?: false) {
                return DISABLED_FOR_USER
            }

            return AVAILABLE
        }
    }
}
