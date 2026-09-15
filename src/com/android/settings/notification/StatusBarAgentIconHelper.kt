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

package com.android.settings.notification

import android.app.Flags
import android.app.StatusBarManager
import com.android.settings.core.BasePreferenceController.AVAILABLE
import com.android.settings.core.BasePreferenceController.UNSUPPORTED_ON_DEVICE

object StatusBarAgentIconHelper {
    /** Returns the availability for the agent icon status bar setting. */
    fun getAgentIconSettingAvailability(statusBarManager: StatusBarManager?): Int {
        return if (isAgentIconSettingAvailable(statusBarManager)) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
    }

    /** Returns true if the agent icon status bar setting is available. */
    fun isAgentIconSettingAvailable(statusBarManager: StatusBarManager?): Boolean {
        return when {
            !Flags.statusBarAgentIcon() -> false
            statusBarManager == null -> false
            !statusBarManager.isAgentTaskFeatureSupported -> false
            else -> true
        }
    }
}
