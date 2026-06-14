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
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settingslib.utils.StringUtil
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Custom preference for displaying each app item in the manage all apps screen. */
class AppLimitPreference(context: Context) : Preference(context) {

    init {
        isPersistent = false
    }

    /** Updates the preference with the app info. */
    fun setAppItemData(appItemData: AppItemData, sortOption: ManageAllAppsViewModel.SortOption) {
        key = appItemData.packageName
        title = appItemData.appName
        icon = appItemData.icon
        summary =
            if (appItemData.policy?.getType() == PackageUsagePolicy.TYPE_BLOCKED) {
                context.getString(R.string.supervision_app_limits_blocked_app_summary)
            } else if (sortOption == ManageAllAppsViewModel.SortOption.RECENTLY_INSTALLED) {
                DATE_FORMATTER.format(appItemData.installationTime)
            } else {
                val duration = appItemData.usageDuration
                val hours = duration.toHours().toInt()
                val minutes = (duration.toMinutes() % 60).toInt()
                val hoursString = StringUtil.getIcuPluralsString(
                    context, hours, R.string.supervision_app_limit_usage_summary_hours
                )
                val minutesString = StringUtil.getIcuPluralsString(
                    context, minutes, R.string.supervision_app_limit_usage_summary_minutes
                )
                when {
                    hours > 0 && minutes > 0 ->
                        context.getString(
                            R.string.supervision_app_limit_usage_summary_hours_minutes,
                            hoursString,
                            minutesString,
                        )
                    hours > 0 -> hoursString
                    else -> minutesString
                }
            }
        widgetLayoutResource =
            if (appItemData.policy?.getType() == PackageUsagePolicy.TYPE_BLOCKED) {
                R.layout.supervision_app_limit_preference_blocked
            } else {
                0
            }
    }

    companion object {
        private val DATE_FORMATTER =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    }
}
