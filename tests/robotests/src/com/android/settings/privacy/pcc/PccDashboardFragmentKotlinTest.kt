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

import android.app.KeyguardManager
import android.app.privatecompute.AuditLogDataEntry
import android.app.privatecompute.AuditLogMetadata
import android.app.privatecompute.PccAuditException
import android.app.privatecompute.PccSandboxManager
import android.os.OutcomeReceiver
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceCategory
import com.android.settings.R
import com.android.settings.privacy.pcc.PccLoggingTogglePreferenceController.Companion.CONFIRM_DISABLE_LOGGING_REQUEST_KEY
import com.android.settings.testutils.shadow.ShadowAlertDialogCompat
import com.google.common.truth.Truth.assertThat
import java.util.function.Consumer
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.kotlin.any
import org.mockito.stubbing.Answer
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowAlertDialogCompat::class])
class PccDashboardFragmentKotlinTest {

    private lateinit var fragment: PccDashboardFragmentKotlin
    private lateinit var activity: FragmentActivity
    private lateinit var viewModel: PccDashboardViewModel
    private lateinit var sandboxManagerWrapper: PccSandboxManagerWrapper

    private val auditModeStatusLiveData = MutableLiveData<Int>()
    private val auditLogsLiveData = MutableLiveData<List<AuditLogDataEntry>>()
    private val auditLogMetadataLiveData = MutableLiveData<AuditLogMetadata>()
    private val statusMessageLiveData = MutableLiveData<String>()

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        activity.setTheme(R.style.Theme_Settings)

        val keyguardManager = activity.getSystemService(KeyguardManager::class.java)
        shadowOf(keyguardManager).setIsDeviceSecure(true)

        sandboxManagerWrapper = mock(PccSandboxManagerWrapper::class.java)
        viewModel = mock(PccDashboardViewModelKotlinImpl::class.java)

        whenever(viewModel.auditModeStatusLiveData).thenReturn(auditModeStatusLiveData)
        whenever(viewModel.auditLogsLiveData).thenReturn(auditLogsLiveData)
        whenever(viewModel.auditLogMetadataLiveData).thenReturn(auditLogMetadataLiveData)
        whenever(viewModel.statusMessageLiveData).thenReturn(statusMessageLiveData)
        whenever(viewModel.downloadButtonEnabledLiveData).thenReturn(MutableLiveData())

        doAnswer(answerWithModeStatus(PccSandboxManager.STATUS_OFF))
            .`when`(sandboxManagerWrapper)
            .getAuditModeStatus(any(), any())
        doAnswer(answerWithSuccess())
            .`when`(sandboxManagerWrapper)
            .setAuditModeStatus(anyInt(), any(), any())

        fragment = PccDashboardFragmentKotlin()
        fragment.viewModelFactory =
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return modelClass.cast(viewModel)!!
                }
            }

        activity.supportFragmentManager
            .beginTransaction()
            .add(android.R.id.content, fragment)
            .commitNow()

        ShadowLooper.idleMainLooper()
    }

    @Test
    fun fragment_shouldLoadSuccessfully() {
        assertThat(fragment).isNotNull()
        val scopeCategory = fragment.findPreference<PreferenceCategory>(PREF_KEY_SCOPE_CATEGORY)
        assertThat(scopeCategory).isNotNull()
    }

    @Test
    fun whenLoggingEnabled_categoriesShouldBeVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(true)
        auditModeStatusLiveData.value = PccSandboxManager.STATUS_LIMITED

        ShadowLooper.idleMainLooper()

        val scopeCategory = fragment.findPreference<PreferenceCategory>(PREF_KEY_SCOPE_CATEGORY)
        val downloadCategory =
            fragment.findPreference<PreferenceCategory>(PREF_KEY_DOWNLOAD_CATEGORY)
        val summaryCategory =
            fragment.findPreference<PreferenceCategory>(PREF_KEY_FEATURES_CATEGORY)
        assertThat(scopeCategory?.isVisible).isTrue()
        assertThat(downloadCategory?.isVisible).isTrue()
        assertThat(summaryCategory?.isVisible).isTrue()
    }

    @Test
    fun whenLoggingDisabled_categoriesShouldBeHidden() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)

        auditModeStatusLiveData.value = PccSandboxManager.STATUS_OFF
        ShadowLooper.idleMainLooper()

        val scopeCategory = fragment.findPreference<PreferenceCategory>(PREF_KEY_SCOPE_CATEGORY)
        val downloadCategory =
            fragment.findPreference<PreferenceCategory>(PREF_KEY_DOWNLOAD_CATEGORY)
        val summaryCategory =
            fragment.findPreference<PreferenceCategory>(PREF_KEY_FEATURES_CATEGORY)

        assertThat(scopeCategory?.isVisible).isFalse()
        assertThat(downloadCategory?.isVisible).isFalse()
        assertThat(summaryCategory?.isVisible).isFalse()
    }

    @Test
    fun whenStatusMessageChanges_toastShouldBeShown() {
        statusMessageLiveData.value = "Test Status Message"
        ShadowLooper.idleMainLooper()

        val toastText = org.robolectric.shadows.ShadowToast.getTextOfLatestToast()
        assertThat(toastText).isEqualTo("Test Status Message")
    }

    @Test
    fun onConfirm_withDisableRequestKey_shouldDisableLogging() {
        fragment.onConfirm(CONFIRM_DISABLE_LOGGING_REQUEST_KEY)

        verify(viewModel).setAuditModeStatus(PccSandboxManager.STATUS_OFF)
    }

    @Test
    fun onConfirm_withOtherRequestKey_shouldDoNothing() {
        fragment.onConfirm(OTHER_REQUEST_KEY)

        verify(viewModel, never()).setAuditModeStatus(anyInt())
    }

    @Test
    fun whenDeviceNotSecure_shouldShowToastAndFinish() {
        val unsecureActivity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        unsecureActivity.setTheme(R.style.Theme_Settings)
        val keyguardManager = unsecureActivity.getSystemService(KeyguardManager::class.java)
        shadowOf(keyguardManager).setIsDeviceSecure(false)

        val unsecureFragment = PccDashboardFragmentKotlin()
        unsecureFragment.viewModelFactory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return viewModel as T
                }
            }

        unsecureActivity.supportFragmentManager
            .beginTransaction()
            .add(android.R.id.content, unsecureFragment)
            .commitNow()

        ShadowLooper.idleMainLooper()

        val toastText = ShadowToast.getTextOfLatestToast()
        assertThat(toastText)
            .isEqualTo(unsecureActivity.getString(R.string.pcc_passcode_required_msg))
        assertThat(unsecureActivity.isFinishing).isTrue()
    }

    @Test
    fun onSaveInstanceState_savesAndRestoresIsAuthed() {
        val testActivity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        testActivity.setTheme(R.style.Theme_Settings)
        val keyguardManager = testActivity.getSystemService(KeyguardManager::class.java)
        shadowOf(keyguardManager).setIsDeviceSecure(true)

        val firstFragment = PccDashboardFragmentKotlin()
        firstFragment.viewModelFactory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return viewModel as T
                }
            }

        testActivity.supportFragmentManager
            .beginTransaction()
            .add(android.R.id.content, firstFragment)
            .commitNow()

        val field = PccDashboardFragmentKotlin::class.java.getDeclaredField("isAuthed")
        field.isAccessible = true
        field.set(firstFragment, true)

        val state = testActivity.supportFragmentManager.saveFragmentInstanceState(firstFragment)
        assertThat(state).isNotNull()

        val recreatedFragment = PccDashboardFragmentKotlin()
        recreatedFragment.viewModelFactory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return viewModel as T
                }
            }
        recreatedFragment.setInitialSavedState(state)

        testActivity.supportFragmentManager
            .beginTransaction()
            .replace(android.R.id.content, recreatedFragment)
            .commitNow()

        ShadowLooper.idleMainLooper()

        val restoredIsAuthed = field.get(recreatedFragment) as Boolean
        assertThat(restoredIsAuthed).isTrue()
    }

    companion object {
        private const val OTHER_REQUEST_KEY = "some_other_request_key"
        private const val PREF_KEY_SCOPE_CATEGORY = "pcc_audit_log_scope_category"
        private const val PREF_KEY_DOWNLOAD_CATEGORY = "pcc_audit_log_download_category"
        private const val PREF_KEY_FEATURES_CATEGORY = "pcc_features_category"

        private fun answerWithModeStatus(status: Int): Answer<Void> {
            return Answer { invocation ->
                val callback = invocation.getArgument(1) as Consumer<Int>
                callback.accept(status)
                null
            }
        }

        private fun answerWithSuccess(): Answer<Void> {
            return Answer { invocation ->
                val callback = invocation.getArgument(2) as OutcomeReceiver<Void, PccAuditException>
                callback.onResult(null)
                null
            }
        }
    }
}
