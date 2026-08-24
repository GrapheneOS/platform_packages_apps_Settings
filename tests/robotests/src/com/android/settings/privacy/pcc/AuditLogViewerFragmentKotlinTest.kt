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
import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceCategory
import com.android.settings.R
import com.android.settingslib.widget.ButtonPreference
import com.android.settingslib.widget.ExpandablePreference
import com.android.settingslib.widget.LayoutPreference
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Collections
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when` as whenever
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class AuditLogViewerFragmentKotlinTest {

    private lateinit var fragment: AuditLogViewerFragmentKotlin
    private lateinit var activity: FragmentActivity
    private lateinit var viewModel: PccDashboardViewModel

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        activity.setTheme(R.style.Theme_Settings)

        viewModel = mock(PccDashboardViewModelKotlinImpl::class.java)
        val liveData = MutableLiveData<List<AuditLogDataEntry>>(Collections.emptyList())
        whenever(viewModel.auditLogsLiveData).thenReturn(liveData)

        attachFragment()
    }

    private fun attachFragment(args: android.os.Bundle? = null) {
        fragment =
            AuditLogViewerFragmentKotlin().apply {
                arguments = args
                viewModelFactory =
                    object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return viewModel as T
                        }
                    }
            }
        activity.supportFragmentManager.beginTransaction().add(fragment, null).commitNow()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun fragment_whenNoLogs_shouldShowEmptyViewerScreen() {
        val screen = fragment.preferenceScreen
        assertThat(screen.preferenceCount).isEqualTo(1)
        assertThat(screen.getPreference(0).key)
            .isEqualTo(AuditLogViewerFragmentKotlin.PREF_KEY_LOG_VIEWER_SUMMARY)
    }

    @Test
    fun fragment_whenHasLogs_shouldShowLogs() {
        val entry1 =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app1")
                .setEntryType(AuditLogDataEntry.ENTRY_TYPE_BINDER_TRANSACTION)
                .setFeature(AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE)
                .setAuditTimestampMillis(1000L)
                .setEgressedQuery("Query 1")
                .setResponse("Response 1")
                .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger1")
                .setEgressPackageName("com.example.egress1")
                .build()

        val entry2 =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app2")
                .setEntryType(AuditLogDataEntry.ENTRY_TYPE_PROACTIVE_ASSISTANCE)
                .setFeature(AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE)
                .setAuditTimestampMillis(2000L)
                .setProactiveAssistanceQueryTriggerPackageName("com.example.trigger")
                .setEgressedQuery("Query 2")
                .setResponse("Response 2")
                .setEgressPackageName("com.example.egress2")
                .build()

        val logs = listOf(entry1, entry2)

        val liveData = viewModel.auditLogsLiveData as MutableLiveData<List<AuditLogDataEntry>>
        liveData.value = logs
        ShadowLooper.idleMainLooper()

        val dateStr =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(1000L))

        val category = fragment.findPreference<PreferenceCategory>("pcc_date_category_1")
        assertThat(category).isNotNull()
        assertThat(category!!.title.toString()).isEqualTo(dateStr)
        assertThat(category.preferenceCount).isEqualTo(2)

        verifyLogPreference(
            category = category,
            indexInGroup = 0,
            entryIndex = 1,
            dateStr = dateStr,
            entry = entry2,
        )

        verifyLogPreference(
            category = category,
            indexInGroup = 1,
            entryIndex = 2,
            dateStr = dateStr,
            entry = entry1,
        )
    }

    @Test
    fun fragment_whenClickShowMore_shouldLaunchViewerForOneDate() {
        val logs = ArrayList<AuditLogDataEntry>()
        val day1Millis = 1000L
        val day2Millis = 86400000L * 5
        val maxEntries = AuditLogViewerDetailsController.MAX_ENTRIES_PER_CATEGORY
        val day1LogEntryNum = maxEntries + 1
        val dayOneEntryBuilder =
            AuditLogDataEntry.Builder()
                .setAuditTimestampMillis(day1Millis)
                .setEgressedQuery("Query")
                .setResponse("Response")
                .setProactiveAssistanceQueryTriggerPackageName(TRIGGER_PACKAGE_NAME)
                .setEgressPackageName(EGRESS_PACKAGE_NAME)
        for (i in 1..day1LogEntryNum) {
            logs.add(dayOneEntryBuilder.setAuditedPackageName("com.example.app.date1_$i").build())
        }
        val dayTwoEntryBuilder =
            AuditLogDataEntry.Builder()
                .setAuditTimestampMillis(day2Millis)
                .setEgressedQuery("Query")
                .setResponse("Response")
                .setProactiveAssistanceQueryTriggerPackageName(TRIGGER_PACKAGE_NAME)
                .setEgressPackageName(EGRESS_PACKAGE_NAME)
        for (i in 1..2) {
            logs.add(dayTwoEntryBuilder.setAuditedPackageName("com.example.app.date2_$i").build())
        }

        val liveData = viewModel.auditLogsLiveData as MutableLiveData<List<AuditLogDataEntry>>
        liveData.value = logs
        ShadowLooper.idleMainLooper()

        val category2 = fragment.findPreference<PreferenceCategory>("pcc_date_category_2")
        assertThat(category2).isNotNull()
        assertThat(category2!!.preferenceCount).isEqualTo(day1LogEntryNum)

        val showMorePref = category2.getPreference(maxEntries) as ButtonPreference
        assertThat(showMorePref.key).isEqualTo("pcc_show_more_logs_2")
        val rootView =
            android.view.View.inflate(category2.context, showMorePref.layoutResource, null)
        showMorePref.onBindViewHolder(
            androidx.preference.PreferenceViewHolder.createInstanceForTests(rootView)
        )
        showMorePref.button.performClick()
        ShadowLooper.idleMainLooper()

        val shadowActivity = org.robolectric.Shadows.shadowOf(activity)
        val intent = shadowActivity.nextStartedActivity
        assertThat(intent).isNotNull()
        assertThat(intent.getStringExtra(com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT))
            .isEqualTo(AuditLogViewerFragmentKotlin::class.java.name)

        val bundle =
            intent.getBundleExtra(
                com.android.settings.SettingsActivity.EXTRA_SHOW_FRAGMENT_ARGUMENTS
            )
        assertThat(bundle).isNotNull()
        assertThat(bundle!!.getString(AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE))
            .isEqualTo(category2.title.toString())

        val epochDay = bundle.getLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY)
        val expectedEpochDay =
            Instant.ofEpochMilli(day1Millis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toEpochDay()
        assertThat(epochDay).isEqualTo(expectedEpochDay)
    }

    @Test
    fun fragment_whenLaunchedWithArguments_shouldShowSpecifiedDateLogs() {
        val targetDate = TARGET_DATE
        val zoneId = ZoneId.systemDefault()
        val timestamp = targetDate.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val entry =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app.args")
                .setEntryType(AuditLogDataEntry.ENTRY_TYPE_BINDER_TRANSACTION)
                .setFeature(AuditLogDataEntry.FEATURE_PROACTIVE_ASSISTANCE)
                .setAuditTimestampMillis(timestamp)
                .setEgressedQuery("Query")
                .setResponse("Response")
                .setProactiveAssistanceQueryTriggerPackageName(TRIGGER_PACKAGE_NAME)
                .setEgressPackageName(EGRESS_PACKAGE_NAME)
                .build()

        val liveData = viewModel.auditLogsLiveData as MutableLiveData<List<AuditLogDataEntry>>
        liveData.value = listOf(entry)

        val args =
            android.os.Bundle().apply {
                putLong(AuditLogViewerFragmentKotlin.EXTRA_DATE_EPOCH_DAY, targetDate.toEpochDay())
                putString(AuditLogViewerFragmentKotlin.EXTRA_DATE_TITLE, DATE_TITLE)
            }

        activity.supportFragmentManager.beginTransaction().remove(fragment).commitNow()
        attachFragment(args)

        val screen = fragment.preferenceScreen
        assertThat(screen.key).isEqualTo(AuditLogViewerFragmentKotlin.PREF_KEY_LOG_VIEWER_SCREEN)
        assertThat(screen.title.toString()).isEqualTo(DATE_TITLE)

        val subCategory = screen.getPreference(0) as PreferenceCategory
        assertThat(subCategory.preferenceCount).isEqualTo(1)

        verifyLogPreference(
            category = subCategory,
            indexInGroup = 0,
            entryIndex = 1,
            dateStr = DATE_TITLE,
            entry = entry,
        )

        val otherTimestamp = targetDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        liveData.value =
            listOf(
                AuditLogDataEntry.Builder()
                    .setAuditedPackageName("com.example.app.other")
                    .setAuditTimestampMillis(otherTimestamp)
                    .setEgressedQuery("Query")
                    .setResponse("Response")
                    .setProactiveAssistanceQueryTriggerPackageName(TRIGGER_PACKAGE_NAME)
                    .setEgressPackageName(EGRESS_PACKAGE_NAME)
                    .build()
            )
        ShadowLooper.idleMainLooper()

        assertThat(screen.preferenceCount).isEqualTo(0)
    }

    @Test
    fun onAttach_initializesFactoryAndViewModel() {
        val productionFragment = AuditLogViewerFragmentKotlin()

        activity.supportFragmentManager
            .beginTransaction()
            .add(productionFragment, "production_fragment")
            .commitNow()

        ShadowLooper.idleMainLooper()

        assertThat(productionFragment.viewModelFactory).isNotNull()
        assertThat(productionFragment.wrapper).isNotNull()
    }

    @Test
    fun fragment_whenEntryWithNullEgressedQuery_displaysEmptySummary() {
        val targetDate = TARGET_DATE
        val zoneId = ZoneId.systemDefault()
        val timestamp = targetDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val entry =
            AuditLogDataEntry.Builder()
                .setAuditedPackageName("com.example.app")
                .setAuditTimestampMillis(timestamp)
                .setResponse("Response")
                .build()
        val liveData = viewModel.auditLogsLiveData as MutableLiveData<List<AuditLogDataEntry>>
        liveData.value = listOf(entry)
        ShadowLooper.idleMainLooper()

        val screen = fragment.preferenceScreen
        val category = screen.getPreference(1) as PreferenceCategory
        val pref = category.getPreference(0) as ExpandablePreference
        assertThat(pref.summary?.toString()).isEmpty()
        val detailsPref = pref.getPreference(0) as LayoutPreference
        val requestSentContainer = detailsPref.findViewById<View>(R.id.request_sent_container)
        assertThat(requestSentContainer.visibility).isEqualTo(View.GONE)
    }

    @Test
    fun onStop_whenNoBackstack_finishesActivity() {
        assertThat(activity.isFinishing).isFalse()

        fragment.onStop()

        assertThat(activity.isFinishing).isTrue()
    }

    @Test
    fun onStop_whenDoNotFinishActivity_doesNotFinishActivity() {
        assertThat(activity.isFinishing).isFalse()
        fragment.doNotFinishActivity = true

        fragment.onStop()

        assertThat(activity.isFinishing).isFalse()
    }

    companion object {
        private const val DATE_TITLE = "July 31, 2026"
        private val TARGET_DATE = LocalDate.of(2026, 7, 31)
        private const val TRIGGER_PACKAGE_NAME = "com.example.trigger"
        private const val EGRESS_PACKAGE_NAME = "com.example.egress"

        private fun verifyLogPreference(
            category: PreferenceCategory,
            indexInGroup: Int,
            entryIndex: Int,
            dateStr: String,
            entry: AuditLogDataEntry,
        ) {
            val pref = category.getPreference(indexInGroup) as ExpandablePreference
            val expectedKey = "pcc_audit_log_entry_${entryIndex}_$dateStr"
            assertThat(pref.key).isEqualTo(expectedKey)

            val context = category.context

            val timestampStr =
                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.ofEpochMilli(entry.auditTimestampMillis))
            val expectedTitle =
                context.getString(R.string.pcc_audit_log_viewer_entry_title, timestampStr)
            assertThat(pref.title.toString()).isEqualTo(expectedTitle)
            assertThat(pref.summary.toString()).isEqualTo(entry.egressedQuery)

            verifyDetails(pref, "pcc_details_$expectedKey", entry)
        }

        private fun verifyDetails(
            pref: ExpandablePreference,
            key: String,
            entry: AuditLogDataEntry,
        ) {
            val detailsPref = pref.getPreference(0) as LayoutPreference
            assertThat(detailsPref.key).isEqualTo(key)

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

        private fun verifyDetailField(
            container: android.view.View?,
            valueView: android.widget.TextView?,
            expectedValue: String?,
        ) {
            if (expectedValue.isNullOrEmpty()) {
                assertThat(container?.visibility).isEqualTo(android.view.View.GONE)
            } else {
                assertThat(container?.visibility).isEqualTo(android.view.View.VISIBLE)
                assertThat(valueView?.text.toString()).isEqualTo(expectedValue)
            }
        }
    }
}
