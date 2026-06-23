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
import android.icu.text.MeasureFormat.FormatWidth
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settingslib.utils.StringUtil
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Custom preference for displaying each app item in the manage all apps screen. */
class AppLimitPreference(context: Context) : Preference(context) {

    private var appItemData: AppItemData? = null

    init {
        isPersistent = false
    }

    /** Updates the preference with the app info. */
    fun setAppItemData(appItemData: AppItemData, sortOption: ManageAllAppsViewModel.SortOption) {
        val oldPolicy = this.appItemData?.policy
        val newPolicy = appItemData.policy
        val policyChanged = oldPolicy != newPolicy

        this.appItemData = appItemData
        key = appItemData.packageName
        title = appItemData.appName
        icon = appItemData.icon

        val policy = appItemData.policy
        val isBlocked = policy?.getType() == PackageUsagePolicy.TYPE_BLOCKED
        val isTimeLimitReached =
            policy?.getType() == PackageUsagePolicy.TYPE_TIME_LIMIT &&
                policy.getTimeLimit() != null &&
                appItemData.usageDuration >= policy.getTimeLimit()

        summary = when {
            sortOption == ManageAllAppsViewModel.SortOption.RECENTLY_INSTALLED ->
                DATE_FORMATTER.format(appItemData.installationTime)
            isBlocked ->
                context.getString(R.string.supervision_app_limits_blocked_app_summary)
            isTimeLimitReached ->
                context.getString(R.string.supervision_app_limit_time_limit_reached_summary)
            else ->
                formatDuration(appItemData.usageDuration)
        }
        widgetLayoutResource = when (appItemData.policy?.getType()) {
            PackageUsagePolicy.TYPE_BLOCKED ->
                R.layout.supervision_app_limit_preference_blocked
            PackageUsagePolicy.TYPE_TIME_LIMIT ->
                R.layout.supervision_app_limit_preference_time_limit
            else -> 0
        }

        if (policyChanged) {
            notifyChanged()
        }
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val limitText =
            holder.findViewById(R.id.supervision_app_limit_preference_time_limit_text) as? TextView
        val limit = appItemData?.policy?.getTimeLimit()
        if (limitText != null && limit != null) {
            limitText.text = formatDurationNarrow(limit)
        }
    }

    private fun formatDurationNarrow(duration: Duration): String {
        return StringUtil.formatElapsedTime(
                context,
                duration.toMillis().toDouble(),
                /* withSeconds= */ false,
                /* collapseTimeUnit= */ false,
                FormatWidth.NARROW,
            )
            .toString()
    }

    private fun formatDuration(duration: Duration): String {
        val hours = duration.toHours().toInt()
        val minutes = (duration.toMinutes() % 60).toInt()
        val hoursString =
            StringUtil.getIcuPluralsString(
                context,
                hours,
                R.string.supervision_app_limit_usage_summary_hours,
            )
        val minutesString =
            StringUtil.getIcuPluralsString(
                context,
                minutes,
                R.string.supervision_app_limit_usage_summary_minutes,
            )
        return when {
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

    companion object {
        private val DATE_FORMATTER =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
    }
}
