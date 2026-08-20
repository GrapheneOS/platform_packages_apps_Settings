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
import android.content.DialogInterface
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.lifecycle.MutableLiveData
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat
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
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.androidx.fragment.FragmentController

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAlertDialogCompat::class])
class PccLoggingTogglePreferenceControllerTest {

    @Mock private lateinit var viewModel: PccDashboardViewModel
    @Mock private lateinit var screen: PreferenceScreen

    private lateinit var context: Context
    private lateinit var controller: PccLoggingTogglePreferenceController
    private lateinit var preference: SwitchPreferenceCompat

    private val auditModeStatusLiveData = MutableLiveData<Int>()
    private lateinit var testFragment: TestFragment

    class TestFragment : Fragment(), PccConfirmDialogFragment.PccConfirmationListener {
        lateinit var viewModel: PccDashboardViewModel

        override fun onConfirm(requestKey: String) {
            if (
                requestKey ==
                    PccLoggingTogglePreferenceController.CONFIRM_DISABLE_LOGGING_REQUEST_KEY
            ) {
                viewModel.setAuditModeStatus(PccSandboxManager.STATUS_OFF)
            }
        }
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
            PccLoggingTogglePreferenceController(
                    context,
                    PccDashboardFragment.PREF_KEY_ENABLE_TOGGLE,
                )
                .apply { init(viewModel, testFragment) }
        preference = SwitchPreferenceCompat(context).apply { key = controller.preferenceKey }
        whenever(screen.findPreference<SwitchPreferenceCompat>(controller.preferenceKey))
            .thenReturn(preference)
        controller.onStart(testFragment)
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun displayPreference_shouldAttachChangeListener() {
        controller.displayPreference(screen)
        assertThat(preference.onPreferenceChangeListener).isEqualTo(controller)
    }

    @Test
    fun updateState_loggingEnabled_checked() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(preference)

        assertThat(preference.isChecked).isTrue()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun updateState_loggingDisabled_unchecked() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(preference)

        assertThat(preference.isChecked).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun toggleOn_setsStatusToLimited() {
        controller.displayPreference(screen)

        controller.onPreferenceChange(preference, true)

        verify(viewModel).setAuditModeStatus(PccSandboxManager.STATUS_LIMITED)
    }

    @Test
    fun toggleOff_showsConfirmDialog_confirmSetsOff() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        preference.isChecked = true
        controller.displayPreference(screen)

        controller.onPreferenceChange(preference, false)
        ShadowLooper.idleMainLooper()

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()

        val shadowDialog = ShadowAlertDialogCompat.shadowOf(dialog)
        assertThat(shadowDialog.title)
            .isEqualTo(context.getString(R.string.pcc_audit_log_disable_confirm_title))

        // Mock state change that would happen when ViewModel updates
        whenever(viewModel.isLoggingEnabled).thenReturn(false)

        // Confirm dialog should set status to OFF and uncheck the preference
        dialog?.getButton(DialogInterface.BUTTON_POSITIVE)?.performClick()
        ShadowLooper.idleMainLooper()

        // Trigger LiveData observer callback
        auditModeStatusLiveData.postValue(PccSandboxManager.STATUS_OFF)
        ShadowLooper.idleMainLooper()

        verify(viewModel).setAuditModeStatus(PccSandboxManager.STATUS_OFF)
        assertThat(preference.isChecked).isFalse()
    }

    @Test
    fun toggleOff_showsConfirmDialog_cancelDoesNothing() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        preference.isChecked = true
        controller.displayPreference(screen)

        controller.onPreferenceChange(preference, false)
        ShadowLooper.idleMainLooper()

        val dialog = ShadowAlertDialogCompat.getLatestAlertDialog()
        assertThat(dialog).isNotNull()

        // Cancel dialog should not set status and keep preference checked
        dialog?.getButton(DialogInterface.BUTTON_NEGATIVE)?.performClick()
        ShadowLooper.idleMainLooper()
        verify(viewModel, never()).setAuditModeStatus(PccSandboxManager.STATUS_OFF)
        assertThat(preference.isChecked).isTrue()
    }

    @Test
    fun toggleOff_calledMultipleTimes_showsConfirmDialogOnlyOnce() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        preference.isChecked = true
        controller.displayPreference(screen)

        // Trigger toggle off twice
        controller.onPreferenceChange(preference, false)
        controller.onPreferenceChange(preference, false)
        ShadowLooper.idleMainLooper()

        val fragments = testFragment.childFragmentManager.fragments
        val dialogFragments = fragments.filterIsInstance<PccConfirmDialogFragment>()

        assertThat(dialogFragments).hasSize(1)
    }
}
