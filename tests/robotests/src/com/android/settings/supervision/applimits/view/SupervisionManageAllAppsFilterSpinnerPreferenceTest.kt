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

import android.content.Context
import android.os.Looper.getMainLooper
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.widget.SettingsSpinnerAdapter
import com.android.settingslib.widget.SettingsSpinnerPreference
import com.android.settingslib.widget.spinner.R as SpinnerResources
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.androidx.fragment.FragmentController

@RunWith(AndroidJUnit4::class)
class SupervisionManageAllAppsFilterSpinnerPreferenceTest {

    private val mockRepository = mock<SupervisionAppLimitsRepository>()
    private lateinit var testFragment: CatalystFragment
    private lateinit var mockLifeCycleContext: PreferenceLifecycleContext
    private lateinit var fragmentViewModel: ManageAllAppsViewModel
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        testFragment = CatalystFragment()
        FragmentController.of(testFragment).create().start().resume()

        mockLifeCycleContext =
            mock<PreferenceLifecycleContext>(
                useConstructor = withArguments(testFragment.requireContext()),
                defaultAnswer = CALLS_REAL_METHODS,
            )

        mockLifeCycleContext.stub {
            on { lifecycleOwner } doReturn testFragment
            on { lifecycleScope } doReturn TestScope(UnconfinedTestDispatcher())
        }

        // Mock repository to return some apps so counts are calculated
        val appBlocked =
            AppItemData(
                appName = "App Blocked",
                icon = null,
                packageName = "com.app.blocked",
                installationTime = java.time.Instant.ofEpochMilli(1000L),
                policy =
                    android.app.supervision.PackageUsagePolicy.Builder(
                            "com.app.blocked",
                            android.app.supervision.PackageUsagePolicy.TYPE_BLOCKED,
                        )
                        .build(),
                isSystemApp = false,
            )
        val appLimited =
            AppItemData(
                appName = "App Limit",
                icon = null,
                packageName = "com.app.limit",
                installationTime = java.time.Instant.ofEpochMilli(2000L),
                policy =
                    android.app.supervision.PackageUsagePolicy.Builder(
                            "com.app.limit",
                            android.app.supervision.PackageUsagePolicy.TYPE_TIME_LIMIT,
                        )
                        .setTimeLimit(java.time.Duration.ofHours(1))
                        .build(),
                isSystemApp = false,
            )
        runBlocking {
            whenever(mockRepository.loadInstalledApps()).thenReturn(listOf(appBlocked, appLimited))
        }

        val factory = ManageAllAppsViewModel.Factory(mockRepository)
        fragmentViewModel =
            ViewModelProvider(testFragment, factory).get(ManageAllAppsViewModel::class.java)
    }

    @Test
    fun onCreate_hasCorrectFilterOptionLabels() {
        val filterSpinnerPreference = SupervisionManageAllAppsFilterSpinnerPreference {
            fragmentViewModel
        }
        val widget = filterSpinnerPreference.createWidget(context) as SettingsSpinnerPreference

        mockLifeCycleContext.stub {
            on {
                findPreference<SettingsSpinnerPreference>(
                    SupervisionManageAllAppsFilterSpinnerPreference.KEY
                )
            } doReturn widget
        }

        filterSpinnerPreference.onCreate(mockLifeCycleContext)

        shadowOf(getMainLooper()).idle()

        val inflater = LayoutInflater.from(context)
        val rootView = inflater.inflate(widget.layoutResource, LinearLayout(context), false)
        val viewHolder = PreferenceViewHolder.createInstanceForTests(rootView)

        widget.onBindViewHolder(viewHolder)

        val spinner = viewHolder.findViewById(SpinnerResources.id.spinner) as Spinner
        val adapter = spinner.adapter as? SettingsSpinnerAdapter<String>

        assertThat(adapter).isNotNull()
        assertThat(adapter?.count).isEqualTo(3)

        assertThat(adapter?.getItem(0))
            .isEqualTo(context.getString(R.string.supervision_manage_all_apps_filter_by_limits, 1))
        assertThat(adapter?.getItem(1))
            .isEqualTo(context.getString(R.string.supervision_manage_all_apps_filter_by_blocked, 1))
        assertThat(adapter?.getItem(2))
            .isEqualTo(context.getString(R.string.supervision_manage_all_apps_filter_all_apps))
    }
}
