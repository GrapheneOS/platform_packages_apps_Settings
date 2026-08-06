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
import android.content.Context
import android.provider.Settings
import com.android.settings.core.TogglePreferenceController

class StatusBarAgentIconPreferenceController(context: Context, key: String) :
    TogglePreferenceController(context, key) {

    private val statusBarManager: StatusBarManager? =
        context.getSystemService(StatusBarManager::class.java)

    override fun isChecked(): Boolean {
        val defaultValue =
            if (
                mContext.resources.getBoolean(
                    com.android.internal.R.bool.config_isAgentTaskSettingEnabledDefault
                )
            )
                1
            else 0
        return Settings.Secure.getInt(
            mContext.contentResolver,
            Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
            defaultValue,
        ) == 1
    }

    override fun setChecked(isChecked: Boolean): Boolean {
        return Settings.Secure.putInt(
            mContext.contentResolver,
            Settings.Secure.STATUS_BAR_AGENT_ICON_ENABLED,
            if (isChecked) 1 else 0,
        )
    }

    override fun getAvailabilityStatus(): Int {
        if (!Flags.statusBarAgentIcon()) {
            return UNSUPPORTED_ON_DEVICE
        }
        if (statusBarManager == null || !statusBarManager.isAgentTaskFeatureSupported) {
            return UNSUPPORTED_ON_DEVICE
        }
        return AVAILABLE
    }

    override fun getSliceHighlightMenuRes(): Int {
        // not needed since it's not sliceable
        return NO_RES
    }

    override fun isSliceable(): Boolean {
        return false
    }
}
