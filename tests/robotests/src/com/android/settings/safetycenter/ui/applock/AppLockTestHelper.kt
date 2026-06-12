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

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.android.settings.privatespace.PrivateSpaceAuthenticationActivity

object AppLockTestHelper {

    /**
     * Sets the enabled state of the Private Space settings activity in the package manager,
     * allowing tests to simulate whether Private Space is supported or unsupported.
     */
    fun setPrivateSpaceSupported(context: Context, supported: Boolean) {
        val componentName =
            ComponentName(context.packageName, PrivateSpaceAuthenticationActivity::class.java.name)
        val state =
            if (supported) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        context.packageManager.setComponentEnabledSetting(
            componentName,
            state,
            PackageManager.DONT_KILL_APP,
        )
    }
}
