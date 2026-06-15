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
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceViewHolder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.viewmodel.ManageAllAppsViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.android.settingslib.widget.SettingsSpinnerAdapter
import com.android.settingslib.widget.SettingsSpinnerPreference
import com.android.settingslib.widget.spinner.R as SpinnerResources
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.shadows.androidx.fragment.FragmentController

@RunWith(AndroidJUnit4::class)
class SupervisionManageAllAppsSortSpinnerPreferenceTest {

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

        runBlocking { whenever(mockRepository.loadInstalledApps()).thenReturn(emptyList()) }

        val factory = ManageAllAppsViewModel.Factory(mockRepository)
        fragmentViewModel =
            ViewModelProvider(testFragment, factory).get(ManageAllAppsViewModel::class.java)
    }

    @Test
    fun onCreate_hasCorrectSortOptionLabels() {
        val sortSpinnerPreference = SupervisionManageAllAppsSortSpinnerPreference {
            fragmentViewModel
        }
        val widget = sortSpinnerPreference.createWidget(context) as SettingsSpinnerPreference

        mockLifeCycleContext.stub {
            on {
                findPreference<SettingsSpinnerPreference>(
                    SupervisionManageAllAppsSortSpinnerPreference.KEY
                )
            } doReturn widget
        }

        sortSpinnerPreference.onCreate(mockLifeCycleContext)

        val inflater = LayoutInflater.from(context)
        val rootView = inflater.inflate(widget.layoutResource, LinearLayout(context), false)
        val viewHolder = PreferenceViewHolder.createInstanceForTests(rootView)

        widget.onBindViewHolder(viewHolder)

        val spinner = viewHolder.findViewById(SpinnerResources.id.spinner) as Spinner
        val adapter = spinner.adapter as? SettingsSpinnerAdapter<String>

        assertThat(adapter).isNotNull()
        assertThat(adapter?.count).isEqualTo(3)

        assertThat(adapter?.getItem(0))
            .isEqualTo(
                context.getString(R.string.supervision_manage_all_apps_sort_by_time_spent_today)
            )
        assertThat(adapter?.getItem(1))
            .isEqualTo(context.getString(R.string.supervision_manage_all_apps_sort_by_name))
        assertThat(adapter?.getItem(2))
            .isEqualTo(
                context.getString(R.string.supervision_manage_all_apps_sort_by_recently_installed)
            )
    }
}
