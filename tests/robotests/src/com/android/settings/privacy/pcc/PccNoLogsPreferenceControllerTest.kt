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
import androidx.preference.Preference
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
import org.robolectric.android.controller.ActivityController

@RunWith(RobolectricTestRunner::class)
class PccNoLogsPreferenceControllerTest {

    @Mock private lateinit var viewModel: PccDashboardViewModel
    @Mock private lateinit var screen: PreferenceScreen

    private lateinit var context: Context
    private lateinit var controller: PccNoLogsPreferenceController
    private lateinit var preference: Preference

    private val auditModeStatusLiveData = MutableLiveData<Int>()
    private val auditLogMetadataLiveData = MutableLiveData<AuditLogMetadata>()

    private lateinit var activityController: ActivityController<FragmentActivity>

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        activityController = Robolectric.buildActivity(FragmentActivity::class.java)
        context = activityController.setup().get()

        whenever(viewModel.auditModeStatusLiveData).thenReturn(auditModeStatusLiveData)
        whenever(viewModel.auditLogMetadataLiveData).thenReturn(auditLogMetadataLiveData)

        controller =
            PccNoLogsPreferenceController(context, PccDashboardFragment.PREF_KEY_NO_LOGS).apply {
                init(viewModel)
            }
        preference = Preference(context)
        preference.key = controller.preferenceKey
        whenever(screen.findPreference<Preference>(controller.preferenceKey)).thenReturn(preference)
        controller.onStart(context as FragmentActivity)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun updateState_loggingEnabledAndNoLogs_visible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(preference)

        assertThat(preference.isVisible).isTrue()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).hasLogs()
    }

    @Test
    fun updateState_loggingEnabledAndHasLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(preference)

        assertThat(preference.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).hasLogs()
    }

    @Test
    fun updateState_loggingDisabledAndNoLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        whenever(viewModel.hasLogs()).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(preference)

        assertThat(preference.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun liveDataChanges_triggersUpdateView() {
        controller.displayPreference(screen)

        // Initially visible
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(false)
        controller.updateState(preference)
        assertThat(preference.isVisible).isTrue()

        // Change live data so logging becomes disabled
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        auditModeStatusLiveData.value = 1 // Set to trigger observer

        assertThat(preference.isVisible).isFalse()
    }

    @Test
    fun onStartAndOnStop_registersAndUnregistersObservers() {
        assertThat(auditModeStatusLiveData.hasObservers()).isTrue()
        assertThat(auditLogMetadataLiveData.hasObservers()).isTrue()

        activityController.destroy()

        // Observers should be unregistered
        assertThat(auditModeStatusLiveData.hasObservers()).isFalse()
        assertThat(auditLogMetadataLiveData.hasObservers()).isFalse()
    }

    @Test
    fun updateState_loggingDisabledAndHasLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        whenever(viewModel.hasLogs()).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(preference)

        assertThat(preference.isVisible).isFalse()
    }

    @Test
    fun preferenceNull_doesNotCrash() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(false)

        auditModeStatusLiveData.value = 1 // Set to trigger observer

        assertThat(controller.preference).isNull()
    }
}
