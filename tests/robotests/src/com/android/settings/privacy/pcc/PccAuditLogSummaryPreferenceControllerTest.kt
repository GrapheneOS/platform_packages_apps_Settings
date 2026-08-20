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

import android.app.privatecompute.AuditLogMetadata
import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.MutableLiveData
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.MockitoAnnotations
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PccAuditLogSummaryPreferenceControllerTest {

    @Mock private lateinit var viewModel: PccDashboardViewModel
    private lateinit var screen: PreferenceScreen

    private lateinit var context: Context
    private lateinit var controller: PccAuditLogSummaryPreferenceController
    private lateinit var category: PreferenceCategory

    private val auditModeStatusLiveData = MutableLiveData<Int>()
    private val auditLogMetadataLiveData = MutableLiveData<AuditLogMetadata>()

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()

        whenever(viewModel.auditModeStatusLiveData).thenReturn(auditModeStatusLiveData)
        whenever(viewModel.auditLogMetadataLiveData).thenReturn(auditLogMetadataLiveData)

        controller =
            PccAuditLogSummaryPreferenceController(
                    context,
                    PccDashboardFragment.PREF_KEY_SUMMARY_CATEGORY,
                )
                .apply { init(viewModel) }

        val preferenceManager = PreferenceManager(context)
        screen = preferenceManager.createPreferenceScreen(context)

        category = PreferenceCategory(context).apply { key = controller.preferenceKey }
        screen.addPreference(category)
        controller.onStart(context as FragmentActivity)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun updateState_loggingEnabledAndNoLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).hasLogs()
    }

    @Test
    fun updateState_loggingEnabledAndHasLogs_visible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isTrue()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).hasLogs()
    }

    @Test
    fun updateState_loggingDisabledAndHasLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        whenever(viewModel.hasLogs()).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun updateState_loggingDisabledAndNoLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        whenever(viewModel.hasLogs()).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun liveDataChanges_triggersUpdateView() {
        controller.displayPreference(screen)

        // Initially not visible
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(false)
        controller.updateState(category)
        assertThat(category.isVisible).isFalse()

        // Change live data so logs are present
        whenever(viewModel.hasLogs()).thenReturn(true)
        auditLogMetadataLiveData.value = null // Set to trigger observer

        assertThat(category.isVisible).isTrue()
    }
}
