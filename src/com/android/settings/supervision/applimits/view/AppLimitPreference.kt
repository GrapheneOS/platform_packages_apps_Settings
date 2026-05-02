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

package com.android.settings.supervision.applimits.view

import android.app.supervision.PackageUsagePolicy
import android.content.Context
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData

/** Custom preference for displaying each app item in the manage all apps screen. */
class AppLimitPreference(context: Context) : Preference(context) {

    init {
        isPersistent = false
    }

    /** Updates the preference with the app info. */
    fun setAppItemData(appItemData: AppItemData) {
        key = appItemData.packageName
        title = appItemData.appName
        icon = appItemData.icon

        if (appItemData.policy?.getType() == PackageUsagePolicy.TYPE_BLOCKED) {
            setBlockedStatus()
        }
    }

    private fun setBlockedStatus() {
        widgetLayoutResource = R.layout.supervision_app_limit_preference_blocked
        summary = context.getString(R.string.supervision_manage_all_apps_blocked_app_summary)
    }
}
