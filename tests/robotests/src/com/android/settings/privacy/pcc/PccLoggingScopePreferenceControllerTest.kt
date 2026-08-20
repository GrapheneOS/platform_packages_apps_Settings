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

import android.app.privatecompute.PccSandboxManager
import android.content.Context
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.lifecycle.MutableLiveData
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import com.android.settings.core.BasePreferenceController
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat
import com.android.settingslib.widget.SelectorWithWidgetPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.MockitoAnnotations
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.androidx.fragment.FragmentController

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAlertDialogCompat::class])
class PccLoggingScopePreferenceControllerTest {

    @Mock private lateinit var viewModel: PccDashboardViewModel
    private lateinit var screen: PreferenceScreen

    private lateinit var context: Context
    private lateinit var controller: PccLoggingScopePreferenceController
    private lateinit var category: PreferenceCategory
    private lateinit var limitedPref: SelectorWithWidgetPreference
    private lateinit var detailedPref: SelectorWithWidgetPreference

    private val auditModeStatusLiveData = MutableLiveData<Int>()
    private lateinit var testFragment: TestFragment

    class TestFragment : Fragment() {
        lateinit var viewModel: PccDashboardViewModel
    }

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        ShadowAlertDialogCompat.reset()

        val fragmentController =
            FragmentController.of(TestFragment(), Bundle()).create().start().resume().visible()
        testFragment = fragmentController.get()
        testFragment.viewModel = viewModel
        context = testFragment.requireContext()

        whenever(viewModel.auditModeStatusLiveData).thenReturn(auditModeStatusLiveData)

        controller =
            PccLoggingScopePreferenceController(
                    context,
                    PccDashboardFragment.PREF_KEY_SCOPE_CATEGORY,
                )
                .apply { init(viewModel) }

        val preferenceManager = PreferenceManager(context)
        screen = preferenceManager.createPreferenceScreen(context)

        category = PreferenceCategory(context).apply { key = controller.preferenceKey }
        screen.addPreference(category)

        limitedPref =
            SelectorWithWidgetPreference(context).apply {
                key = PccLoggingScopePreferenceController.PREF_KEY_SCOPE_LIMITED
            }
        category.addPreference(limitedPref)

        detailedPref =
            SelectorWithWidgetPreference(context).apply {
                key = PccLoggingScopePreferenceController.PREF_KEY_SCOPE_DETAILED
            }
        category.addPreference(detailedPref)
        controller.onStart(testFragment)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun updateState_loggingDisabled_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun updateState_loggingEnabledAndScopeLimited_checksLimited() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.auditModeStatus).thenReturn(PccSandboxManager.STATUS_LIMITED)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isTrue()
        assertThat(limitedPref.isChecked).isTrue()
        assertThat(detailedPref.isChecked).isFalse()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).auditModeStatus
    }

    @Test
    fun updateState_loggingEnabledAndScopeDetailed_checksDetailed() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.auditModeStatus).thenReturn(PccSandboxManager.STATUS_ALL)

        controller.displayPreference(screen)
        controller.updateState(category)

        assertThat(category.isVisible).isTrue()
        assertThat(limitedPref.isChecked).isFalse()
        assertThat(detailedPref.isChecked).isTrue()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).auditModeStatus
    }

    @Test
    fun clickLimited_whenNotChecked_setsStatusToLimited() {
        limitedPref.isChecked = false
        controller.displayPreference(screen)

        controller.handlePreferenceTreeClick(limitedPref)

        verify(viewModel).setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)
    }

    @Test
    fun clickLimited_whenAlreadyChecked_doesNothing() {
        limitedPref.isChecked = true
        controller.displayPreference(screen)

        controller.handlePreferenceTreeClick(limitedPref)

        verify(viewModel, never()).setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)
    }

    @Test
    fun clickDetailed_whenNotChecked_setsStatusToAll() {
        detailedPref.isChecked = false
        controller.displayPreference(screen)

        controller.handlePreferenceTreeClick(detailedPref)

        verify(viewModel).setAuditModeStatus(PccSandboxManager.STATUS_ALL)
    }

    @Test
    fun clickDetailed_whenAlreadyChecked_doesNothing() {
        detailedPref.isChecked = true
        controller.displayPreference(screen)

        controller.handlePreferenceTreeClick(detailedPref)

        verify(viewModel, never()).setAuditModeStatus(PccSandboxManager.STATUS_ALL)
    }
}
