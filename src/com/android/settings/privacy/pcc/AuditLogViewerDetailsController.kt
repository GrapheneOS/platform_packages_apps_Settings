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

package com.android.settings.privacy.pcc

import android.app.privatecompute.AuditLogDataEntry
import android.content.Context
import android.icu.text.MessageFormat
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.LifecycleOwner
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.core.SubSettingLauncher
import com.android.settingslib.widget.ButtonPreference
import com.android.settingslib.widget.ExpandablePreference
import com.android.settingslib.widget.LayoutPreference
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.ArrayList
import java.util.Locale
import java.util.TreeMap

class AuditLogViewerDetailsController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private var preferenceScreen: PreferenceScreen? = null
    private var viewModel: PccDashboardViewModel? = null
    private var args: Bundle? = null

    constructor(
        context: Context,
        key: String,
        viewModel: PccDashboardViewModel?,
        args: Bundle?,
    ) : this(context, key) {
        init(viewModel, args)
    }

    /** Initializes the controller with the ViewModel and arguments. */
    fun init(viewModel: PccDashboardViewModel?, args: Bundle?) {
        this.viewModel = viewModel
        this.args = args
    }

    override fun onViewCreated(lifecycleOwner: LifecycleOwner) {
        val vm = viewModel ?: return
        vm.auditLogsLiveData.observe(lifecycleOwner) { handleLogsUpdate(it) }

        if (vm.auditLogsLiveData.value.isNullOrEmpty()) {
            vm.refreshAuditLogs()
        } else {
            handleLogsUpdate(vm.auditLogsLiveData.value)
        }
    }

    private fun handleLogsUpdate(logs: List<AuditLogDataEntry>?) {
        if (isViewingSingleDate()) {
            filterAndDisplayLogsForDate(logs)
        } else {
            refreshLogs(logs)
        }
    }

    private fun filterAndDisplayLogsForDate(logs: List<AuditLogDataEntry>?) {
        val arguments = args ?: return
        val date =
            try {
                LocalDate.ofEpochDay(
                    arguments.getLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY)
                )
            } catch (e: DateTimeException) {
                Log.w(TAG, "Invalid epoch day", e)
                return
            }
        val dateStr = arguments.getString(AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE)
        val filteredLogs = logs?.filter { entry ->
            Instant.ofEpochMilli(entry.auditTimestampMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate() == date
        }
        displayLogsForDate(filteredLogs, dateStr)
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preferenceScreen = screen
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        if (isViewingSingleDate()) {
            // Viewer is looking at a specific day's logs, so no need to update.
            return
        }
        // Screen will be updated once the data is ready.
        viewModel?.refreshAuditLogs()
    }

    private fun isViewingSingleDate(): Boolean {
        val arguments = args
        return arguments != null &&
            arguments.containsKey(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY)
    }

    private fun displayLogsForDate(logs: List<AuditLogDataEntry>?, dateStr: String?) {
        val prefScreen = preferenceScreen ?: return
        prefScreen.removeAll()
        if (!dateStr.isNullOrEmpty()) {
            prefScreen.title = dateStr
        }

        if (logs.isNullOrEmpty()) {
            return
        }
        val subCategory = PreferenceCategory(mContext)
        prefScreen.addPreference(subCategory)
        val sortedLogs = logs.sortedByDescending { it.auditTimestampMillis }
        var entryIndex = 1
        for (entry in sortedLogs) {
            addLogPreference(subCategory, entry, entryIndex, dateStr ?: "")
            entryIndex++
        }
    }

    private fun refreshLogs(logs: List<AuditLogDataEntry>?) {
        if (logs.isNullOrEmpty()) {
            return
        }

        val prefScreen = preferenceScreen ?: return
        removeAllExceptSummary(prefScreen)

        val groupedLogs = groupLogsByDate(logs)

        var categoryIndex = 1
        for ((date, groupEntries) in groupedLogs) {
            displayLogsCategory(prefScreen, date, groupEntries, categoryIndex)
            categoryIndex++
        }
    }

    private fun displayLogsCategory(
        preferenceGroup: PreferenceGroup,
        date: LocalDate,
        groupEntries: List<AuditLogDataEntry>,
        categoryIndex: Int,
    ) {
        val sortedGroupEntries = groupEntries.sortedByDescending { it.auditTimestampMillis }
        val dateSubCategory = PreferenceCategory(mContext)
        val dateStr = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(date)
        dateSubCategory.key = String.format(Locale.US, KEY_DATE_CATEGORY_TEMPLATE, categoryIndex)
        dateSubCategory.title = dateStr
        preferenceGroup.addPreference(dateSubCategory)

        var entryIndex = 1
        for (entry in sortedGroupEntries) {
            if (entryIndex > MAX_ENTRIES_PER_CATEGORY) {
                break
            }
            addLogPreference(dateSubCategory, entry, entryIndex, dateStr)
            entryIndex++
        }

        if (groupEntries.size > MAX_ENTRIES_PER_CATEGORY) {
            val remaining = groupEntries.size - MAX_ENTRIES_PER_CATEGORY
            val showMorePref = ButtonPreference(mContext)
            showMorePref.setButtonStyle(ButtonPreference.TYPE_TONAL, ButtonPreference.SIZE_LARGE)
            showMorePref.key = String.format(Locale.US, KEY_SHOW_MORE_LOGS_TEMPLATE, categoryIndex)
            showMorePref.title =
                MessageFormat.format(
                    mContext.getString(R.string.pcc_audit_log_show_more_entries),
                    mapOf("count" to remaining),
                )

            showMorePref.setOnClickListener {
                val args =
                    Bundle().apply {
                        putLong(
                            AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY,
                            date.toEpochDay(),
                        )
                        putString(AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE, dateStr)
                    }
                SubSettingLauncher(mContext)
                    .setDestination(AuditLogViewerFragmentKotlin::class.java.name)
                    .setSourceMetricsCategory(viewBenchmarkMetricsCategory())
                    .setTitleText(dateStr)
                    .setArguments(args)
                    .launch()
                true
            }

            dateSubCategory.addPreference(showMorePref)
        }
    }

    private fun addLogPreference(
        group: PreferenceGroup,
        entry: AuditLogDataEntry,
        index: Int,
        category: String,
    ) {
        val expandablePref = ExpandablePreference(mContext)
        val key = String.format(Locale.US, KEY_AUDIT_LOG_ENTRY_TEMPLATE, index, category)
        expandablePref.key = key

        val timestamp =
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(entry.auditTimestampMillis))
        expandablePref.title =
            mContext.getString(R.string.pcc_audit_log_viewer_entry_title, timestamp)

        expandablePref.summary = entry.egressedQuery ?: ""

        group.addPreference(expandablePref)

        val detailsPref =
            LayoutPreference(mContext, R.layout.pcc_audit_log_entry_details).apply {
                this.key = String.format(Locale.US, KEY_DETAILS_TEMPLATE, key)
                isSelectable = false
            }

        bindDetailField(
            detailsPref.findViewById(R.id.request_sent_container),
            detailsPref.findViewById(R.id.request_sent_value),
            entry.egressedQuery,
        )
        bindDetailField(
            detailsPref.findViewById(R.id.response_container),
            detailsPref.findViewById(R.id.response_value),
            entry.response,
        )
        bindDetailField(
            detailsPref.findViewById(R.id.foreground_app_container),
            detailsPref.findViewById(R.id.foreground_app_value),
            entry.proactiveAssistanceQueryTriggerPackageName,
        )
        bindDetailField(
            detailsPref.findViewById(R.id.digital_assistant_container),
            detailsPref.findViewById(R.id.digital_assistant_value),
            entry.egressPackageName,
        )

        expandablePref.addPreference(detailsPref)
    }

    private fun bindDetailField(container: View?, valueView: TextView?, value: CharSequence?) {
        if (container == null || valueView == null) {
            return
        }
        if (value.isNullOrEmpty()) {
            container.visibility = View.GONE
        } else {
            container.visibility = View.VISIBLE
            valueView.text = value
        }
    }

    private fun groupLogsByDate(
        logs: List<AuditLogDataEntry>
    ): Map<LocalDate, List<AuditLogDataEntry>> {
        val groupedLogs =
            TreeMap<LocalDate, MutableList<AuditLogDataEntry>>(Comparator.reverseOrder())
        for (entry in logs) {
            val date =
                Instant.ofEpochMilli(entry.auditTimestampMillis)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
            groupedLogs.getOrPut(date) { ArrayList() }.add(entry)
        }
        return groupedLogs
    }

    private fun viewBenchmarkMetricsCategory(): Int {
        return android.app.settings.SettingsEnums.PCC_AUDIT_LOG_VIEWER
    }

    private fun removeAllExceptSummary(prefGroup: PreferenceGroup) {
        for (i in prefGroup.preferenceCount - 1 downTo 0) {
            val pref = prefGroup.getPreference(i)
            if (pref.key != KEY_SUMMARY) {
                prefGroup.removePreference(pref)
            }
        }
    }

    companion object {
        private const val TAG = "AuditLogViewerDetailsController"
        private const val KEY_SUMMARY = "pcc_log_viewer_summary"
        private const val KEY_DATE_CATEGORY_TEMPLATE = "pcc_date_category_%d"
        private const val KEY_SHOW_MORE_LOGS_TEMPLATE = "pcc_show_more_logs_%d"
        private const val KEY_AUDIT_LOG_ENTRY_TEMPLATE = "pcc_audit_log_entry_%d_%s"
        private const val KEY_DETAILS_TEMPLATE = "pcc_details_%s"

        @VisibleForTesting const val MAX_ENTRIES_PER_CATEGORY = 6
    }
}
