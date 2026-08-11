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
import android.view.View
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.MutableLiveData
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settingslib.widget.ExpandablePreference
import com.android.settingslib.widget.LayoutPreference
import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AuditLogViewerDetailsControllerTest {

    private lateinit var context: Context
    private lateinit var preferenceScreen: PreferenceScreen
    private lateinit var viewModel: PccDashboardViewModel
    private lateinit var lifecycleOwner: LifecycleOwner
    private lateinit var auditLogsLiveData: MutableLiveData<List<AuditLogDataEntry>>

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        val preferenceManager = PreferenceManager(context)
        preferenceScreen = preferenceManager.createPreferenceScreen(context)

        viewModel = mock(PccDashboardViewModel::class.java)
        auditLogsLiveData = MutableLiveData(Collections.emptyList())
        whenever(viewModel.auditLogsLiveData).thenReturn(auditLogsLiveData)

        lifecycleOwner = mock(LifecycleOwner::class.java)
        val lifecycle = LifecycleRegistry(lifecycleOwner)
        lifecycle.currentState = Lifecycle.State.STARTED
        whenever(lifecycleOwner.lifecycle).thenReturn(lifecycle)
    }

    private fun createController(args: Bundle? = null): AuditLogViewerDetailsController {
        return AuditLogViewerDetailsController(context, "test_key", viewModel, args).apply {
            displayPreference(preferenceScreen)
        }
    }

    @Test
    fun onViewCreated_observesLogs_andRefreshesIfEmpty() {
        val controller = createController()

        controller.onViewCreated(lifecycleOwner)

        assertThat(auditLogsLiveData.hasObservers()).isTrue()
        verify(viewModel).refreshAuditLogs()
    }

    @Test
    fun onViewCreated_observesLogs_andDoesNotRefreshIfNotEmpty() {
        auditLogsLiveData.value = listOf(ENTRY_OLDER)
        val controller = createController()

        controller.onViewCreated(lifecycleOwner)

        assertThat(auditLogsLiveData.hasObservers()).isTrue()
        verify(viewModel, org.mockito.Mockito.never()).refreshAuditLogs()
    }

    @Test
    fun handleLogsUpdate_allDates_groupsAndDisplaysCategories() {
        val logs = listOf(ENTRY_OLDER, ENTRY_NEWER)
        val controller = createController()
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        // We expect two categories: pcc_date_category_1 and pcc_date_category_2
        val category1 = preferenceScreen.findPreference<PreferenceCategory>("pcc_date_category_1")
        val category2 = preferenceScreen.findPreference<PreferenceCategory>("pcc_date_category_2")
        assertThat(category1).isNotNull()
        assertThat(category2).isNotNull()
        // Verify categories are sorted descending by date (newest first)
        assertThat(category1!!.title.toString()).isEqualTo(getExpectedDateStr(ENTRY_NEWER))
        assertThat(category2!!.title.toString()).isEqualTo(getExpectedDateStr(ENTRY_OLDER))
        assertThat(category1.preferenceCount).isEqualTo(1)
        assertThat(category2.preferenceCount).isEqualTo(1)
        val pref1 = category1.getPreference(0) as ExpandablePreference
        verifyPreference(pref1, ENTRY_NEWER)
        val pref2 = category2.getPreference(0) as ExpandablePreference
        verifyPreference(pref2, ENTRY_OLDER)
    }

    @Test
    fun handleLogsUpdate_multipleEntriesSameDay_sortsNewestFirst() {
        val olderEntry =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app1")
                .setAuditTimestampMillis(TIMESTAMP_OLDER + 1000L)
                .setEgressedQuery("Query 1")
                .setResponse("Response 1")
                .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger1")
                .setEgressPackageName("com.example.egress1")
                .build()
        val newerEntry =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app2")
                .setAuditTimestampMillis(TIMESTAMP_OLDER + 2000L)
                .setEgressedQuery("Query 2")
                .setResponse("Response 2")
                .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger2")
                .setEgressPackageName("com.example.egress2")
                .build()
        val logs = listOf(olderEntry, newerEntry)
        val controller = createController()
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        val category = preferenceScreen.findPreference<PreferenceCategory>("pcc_date_category_1")
        assertThat(category).isNotNull()
        assertThat(category!!.preferenceCount).isEqualTo(2)
        val pref1 = category.getPreference(0) as ExpandablePreference
        verifyPreference(pref1, newerEntry)
        val pref2 = category.getPreference(1) as ExpandablePreference
        verifyPreference(pref2, olderEntry)
    }

    @Test
    fun handleLogsUpdate_allDates_moreThanMaxEntries_showsShowMorePref() {
        val logs = ArrayList<AuditLogDataEntry>()
        val maxEntries = AuditLogViewerDetailsController.MAX_ENTRIES_PER_CATEGORY
        val day1LogEntryNum = maxEntries + 1
        val dayOneEntryBuilder =
            AuditLogDataEntry.Builder()
                .setAuditTimestampMillis(TIMESTAMP_OLDER)
                .setEgressedQuery("Query")
                .setResponse("Response")
                .setProactiveAssistanceQueryTriggerPackageName(TRIGGER_PACKAGE_NAME)
                .setEgressPackageName(EGRESS_PACKAGE_NAME)
        for (i in 1..day1LogEntryNum) {
            logs.add(dayOneEntryBuilder.setAuditedPackageName("com.example.app.date1_$i").build())
        }
        val controller = createController()
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        val category1 = preferenceScreen.findPreference<PreferenceCategory>("pcc_date_category_1")
        assertThat(category1).isNotNull()
        // It should have maxEntries (6) ExpandablePreferences + 1 "Show more" Preference = 7
        // preferences
        assertThat(category1!!.preferenceCount).isEqualTo(maxEntries + 1)
        val showMorePref = category1.getPreference(maxEntries)
        assertThat(showMorePref.key).isEqualTo("pcc_show_more_logs_1")
        val remaining = day1LogEntryNum - maxEntries
        assertThat(showMorePref.title.toString())
            .isEqualTo(
                MessageFormat.format(
                    context.getString(R.string.pcc_audit_log_show_more_entries),
                    mapOf("count" to remaining),
                )
            )
    }

    @Test
    fun handleLogsUpdate_singleDate_displaysFilteredLogs() {
        val logs = listOf(ENTRY_OLDER, ENTRY_NEWER)

        val args =
            Bundle().apply {
                putLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY, DATE_OLDER.toEpochDay())
                putString(
                    AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE,
                    getExpectedDateStr(ENTRY_OLDER),
                )
            }
        val controller = createController(args)
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        // When viewing single date, the preference screen title is set to the date title
        assertThat(preferenceScreen.title.toString()).isEqualTo(getExpectedDateStr(ENTRY_OLDER))
        // It should show only one subcategory
        assertThat(preferenceScreen.preferenceCount).isEqualTo(1)
        val subCategory = preferenceScreen.getPreference(0) as PreferenceCategory
        // And it should contain only 1 entry (ENTRY_OLDER)
        assertThat(subCategory.preferenceCount).isEqualTo(1)
        val pref = subCategory.getPreference(0) as ExpandablePreference
        verifyPreference(pref, ENTRY_OLDER)
    }

    @Test
    fun handleLogsUpdate_singleDate_invalidEpochDay_doesNotCrash() {
        val logs = listOf(ENTRY_OLDER, ENTRY_NEWER)
        val args =
            Bundle().apply {
                putLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY, Long.MAX_VALUE)
                putString(
                    AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE,
                    getExpectedDateStr(ENTRY_OLDER),
                )
            }
        val controller = createController(args)
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        assertThat(preferenceScreen.preferenceCount).isEqualTo(0)
    }

    @Test
    fun handleLogsUpdate_singleDate_multipleEntries_sortsNewestFirst() {
        val olderEntry =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app1")
                .setAuditTimestampMillis(TIMESTAMP_OLDER + 1000L)
                .build()
        val newerEntry =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app2")
                .setAuditTimestampMillis(TIMESTAMP_OLDER + 2000L)
                .build()

        val logs = listOf(olderEntry, newerEntry)
        val args =
            Bundle().apply {
                putLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY, DATE_OLDER.toEpochDay())
                putString(
                    AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE,
                    getExpectedDateStr(olderEntry),
                )
            }
        val controller = createController(args)
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        assertThat(preferenceScreen.preferenceCount).isEqualTo(1)
        val subCategory = preferenceScreen.getPreference(0) as PreferenceCategory
        assertThat(subCategory.preferenceCount).isEqualTo(2)

        val pref1 = subCategory.getPreference(0) as ExpandablePreference
        val pref2 = subCategory.getPreference(1) as ExpandablePreference

        verifyPreference(pref1, newerEntry)
        verifyPreference(pref2, olderEntry)
    }

    @Test
    fun handleLogsUpdate_preservesSummaryPreference() {
        val summaryPref =
            Preference(context).apply {
                key = AuditLogViewerFragmentKotlin.PREF_KEY_LOG_VIEWER_SUMMARY
            }
        preferenceScreen.addPreference(summaryPref)

        val controller = createController()
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = listOf(ENTRY_OLDER)

        // The summary pref should still be there, alongside the new category
        assertThat(
                preferenceScreen.findPreference<Preference>(
                    AuditLogViewerFragmentKotlin.PREF_KEY_LOG_VIEWER_SUMMARY
                )
            )
            .isNotNull()
    }

    @Test
    fun updateState_allDates_triggersRefresh() {
        val controller = createController()

        controller.updateState(mock(Preference::class.java))

        verify(viewModel).refreshAuditLogs()
    }

    @Test
    fun updateState_singleDate_doesNotTriggerRefresh() {
        val args =
            Bundle().apply { putLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY, 12345L) }
        val controller = createController(args)

        controller.updateState(mock(Preference::class.java))

        verify(viewModel, org.mockito.Mockito.never()).refreshAuditLogs()
    }

    @Test
    fun handleLogsUpdate_entryWithNullEgressedQuery_setsEmptySummary() {
        val entryWithNullQuery =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName(PACKAGE_NAME)
                .setAuditTimestampMillis(TIMESTAMP_OLDER)
                .setResponse("Response")
                .build()
        val logs = listOf(entryWithNullQuery)
        val controller = createController()
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        val category = preferenceScreen.findPreference<PreferenceCategory>("pcc_date_category_1")
        assertThat(category).isNotNull()
        assertThat(category!!.preferenceCount).isEqualTo(1)
        val pref = category.getPreference(0) as ExpandablePreference
        assertThat(pref.summary?.toString()).isEmpty()
        val detailsPref = pref.getPreference(0) as LayoutPreference
        val requestSentContainer = detailsPref.findViewById<View>(R.id.request_sent_container)
        assertThat(requestSentContainer.visibility).isEqualTo(View.GONE)
    }

    @Test
    fun handleLogsUpdate_entryWithMissingDetails_hidesEmptyDetailContainers() {
        val entryWithMissingDetails =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName(PACKAGE_NAME)
                .setAuditTimestampMillis(TIMESTAMP_OLDER)
                .setEgressedQuery("Query")
                .setEgressPackageName(EGRESS_PACKAGE_NAME)
                .build()
        val logs = listOf(entryWithMissingDetails)
        val controller = createController()
        controller.onViewCreated(lifecycleOwner)

        auditLogsLiveData.value = logs

        val category = preferenceScreen.findPreference<PreferenceCategory>("pcc_date_category_1")
        assertThat(category).isNotNull()
        val pref = category!!.getPreference(0) as ExpandablePreference
        val detailsPref = pref.getPreference(0) as LayoutPreference

        val requestSentContainer = detailsPref.findViewById<View>(R.id.request_sent_container)
        assertThat(requestSentContainer.visibility).isEqualTo(View.VISIBLE)
        val requestSentValue = detailsPref.findViewById<TextView>(R.id.request_sent_value)
        assertThat(requestSentValue.text.toString()).isEqualTo("Query")

        val responseContainer = detailsPref.findViewById<View>(R.id.response_container)
        assertThat(responseContainer.visibility).isEqualTo(View.GONE)

        val foregroundAppContainer = detailsPref.findViewById<View>(R.id.foreground_app_container)
        assertThat(foregroundAppContainer.visibility).isEqualTo(View.GONE)

        val digitalAssistantContainer =
            detailsPref.findViewById<View>(R.id.digital_assistant_container)
        assertThat(digitalAssistantContainer.visibility).isEqualTo(View.VISIBLE)
        val digitalAssistantValue = detailsPref.findViewById<TextView>(R.id.digital_assistant_value)
        assertThat(digitalAssistantValue.text.toString()).isEqualTo(EGRESS_PACKAGE_NAME)
    }

    private fun verifyPreference(pref: ExpandablePreference, entry: AuditLogDataEntry) {
        val timestamp =
            java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
                .withZone(java.time.ZoneId.systemDefault())
                .format(java.time.Instant.ofEpochMilli(entry.auditTimestampMillis))
        assertThat(pref.title.toString()).contains(timestamp)

        val queryText = entry.egressedQuery ?: ""
        assertThat(pref.summary.toString()).isEqualTo(queryText)

        val detailsPref = pref.getPreference(0) as LayoutPreference
        assertThat(detailsPref.key).isEqualTo("pcc_details_" + pref.key)

        verifyDetailField(
            detailsPref.findViewById(R.id.request_sent_container),
            detailsPref.findViewById(R.id.request_sent_value),
            entry.egressedQuery,
        )
        verifyDetailField(
            detailsPref.findViewById(R.id.response_container),
            detailsPref.findViewById(R.id.response_value),
            entry.response,
        )
        verifyDetailField(
            detailsPref.findViewById(R.id.foreground_app_container),
            detailsPref.findViewById(R.id.foreground_app_value),
            entry.proactiveAssistanceQueryTriggerPackageName,
        )
        verifyDetailField(
            detailsPref.findViewById(R.id.digital_assistant_container),
            detailsPref.findViewById(R.id.digital_assistant_value),
            entry.egressPackageName,
        )
    }

    private fun verifyDetailField(container: View?, valueView: TextView?, expectedValue: String?) {
        if (expectedValue.isNullOrEmpty()) {
            assertThat(container?.visibility).isEqualTo(View.GONE)
        } else {
            assertThat(container?.visibility).isEqualTo(View.VISIBLE)
            assertThat(valueView?.text.toString()).isEqualTo(expectedValue)
        }
    }

    private fun getExpectedDateStr(entry: AuditLogDataEntry): String {
        val date =
            java.time.Instant.ofEpochMilli(entry.auditTimestampMillis)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
        return java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG)
            .format(date)
    }

    companion object {
        private const val PACKAGE_NAME = "com.example.app"
        private const val TRIGGER_PACKAGE_NAME = "com.example.trigger"
        private const val EGRESS_PACKAGE_NAME = "com.example.egress"
        private val ZONE_ID = ZoneId.systemDefault()
        private val DATE_OLDER = LocalDate.of(2026, 7, 31)
        private val DATE_NEWER = LocalDate.of(2026, 8, 1)

        private val TIMESTAMP_OLDER = DATE_OLDER.atStartOfDay(ZONE_ID).toInstant().toEpochMilli()
        private val TIMESTAMP_NEWER = DATE_NEWER.atStartOfDay(ZONE_ID).toInstant().toEpochMilli()

        private val ENTRY_OLDER =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app1")
                .setAuditTimestampMillis(TIMESTAMP_OLDER)
                .setEgressedQuery("Query 1")
                .setResponse("Response 1")
                .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger1")
                .setEgressPackageName("com.example.egress1")
                .build()

        private val ENTRY_NEWER =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app2")
                .setAuditTimestampMillis(TIMESTAMP_NEWER)
                .setEgressedQuery("Query 2")
                .setResponse("Response 2")
                .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger2")
                .setEgressPackageName("com.example.egress2")
                .build()
    }
}
