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
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.CatalystFragment
import com.android.settings.R
import com.android.settings.spa.preference.ComposePreference
import com.android.settings.supervision.applimits.data.AppItemData
import com.android.settings.supervision.applimits.data.SupervisionAppLimitsRepository
import com.android.settings.supervision.applimits.viewmodel.AppLimitEditorViewModel
import com.android.settingslib.metadata.PreferenceLifecycleContext
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Answers.CALLS_REAL_METHODS
import org.mockito.kotlin.UseConstructor.Companion.withArguments
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.stub
import org.mockito.kotlin.whenever
import org.robolectric.shadows.androidx.fragment.FragmentController

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class SupervisionAppLimitEditorTimePickerPreferenceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val mockRepository = mock<SupervisionAppLimitsRepository>()
    private lateinit var testFragment: CatalystFragment
    private lateinit var mockLifecycleContext: PreferenceLifecycleContext
    private lateinit var viewModel: AppLimitEditorViewModel

    private val packageName = "com.example.app"
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        testFragment = CatalystFragment()
        FragmentController.of(testFragment).create().start().resume()

        mockLifecycleContext =
            mock<PreferenceLifecycleContext>(
                useConstructor = withArguments(testFragment.requireContext()),
                defaultAnswer = CALLS_REAL_METHODS,
            )

        mockLifecycleContext.stub { on { lifecycleOwner } doReturn testFragment }

        val initialPolicy =
            PackageUsagePolicy.Builder(packageName, PackageUsagePolicy.TYPE_TIME_LIMIT)
                .setTimeLimit(Duration.ofMinutes(30))
                .build()

        val appItemData =
            AppItemData(
                packageName = packageName,
                appName = "Example App",
                icon = null,
                installationTime = Instant.now(),
                policy = initialPolicy,
            )

        runBlocking {
            whenever(mockRepository.canBeDisabled(packageName)).thenReturn(true)
            whenever(mockRepository.getAppData(eq(packageName), anyOrNull(), any()))
                .thenReturn(appItemData)
        }

        val factory = AppLimitEditorViewModel.Factory(packageName, initialPolicy, mockRepository)
        viewModel = ViewModelProvider(testFragment, factory)[AppLimitEditorViewModel::class.java]
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun verifyMetadataAndWidgetCreation() {
        val preference = SupervisionAppLimitEditorTimePickerPreference()

        assertThat(preference.key).isEqualTo(SupervisionAppLimitEditorTimePickerPreference.KEY)
        assertThat(preference.purpose)
            .isEqualTo(R.string.supervision_app_limit_editor_time_picker_purpose)

        val widget = preference.createWidget(context)
        assertThat(widget).isInstanceOf(ComposePreference::class.java)
    }

    @Test
    fun onCreate_readsInitialDurationFromViewModel() {
        val timePickerPreference = SupervisionAppLimitEditorTimePickerPreference()
        val composePreference = ComposePreference(context)

        mockLifecycleContext.stub {
            on {
                findPreference<ComposePreference>(SupervisionAppLimitEditorTimePickerPreference.KEY)
            } doReturn composePreference
        }

        timePickerPreference.onCreate(mockLifecycleContext)

        assertThat(viewModel.timeLimit.value).isEqualTo(Duration.ofMinutes(30))
    }

    @Test
    fun whenDurationChange_updatesLimitPolicyInViewModel() {
        val timePickerPreference = SupervisionAppLimitEditorTimePickerPreference()
        val composePreference = ComposePreference(context)

        mockLifecycleContext.stub {
            on {
                findPreference<ComposePreference>(SupervisionAppLimitEditorTimePickerPreference.KEY)
            } doReturn composePreference
        }

        timePickerPreference.onCreate(mockLifecycleContext)

        val newDuration = Duration.ofHours(1).plusMinutes(15)
        viewModel.updateLimitPolicy(PackageUsagePolicy.TYPE_TIME_LIMIT, newDuration)

        assertThat(viewModel.timeLimit.value).isEqualTo(newDuration)
        assertThat(viewModel.isTimeLimitEnabled.value).isTrue()
        assertThat(viewModel.updatedPolicy?.type).isEqualTo(PackageUsagePolicy.TYPE_TIME_LIMIT)
        assertThat(viewModel.updatedPolicy?.timeLimit).isEqualTo(newDuration)
    }
}
