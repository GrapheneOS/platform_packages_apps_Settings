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
import android.net.Uri
import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.MutableLiveData
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.testutils.shadow.ShadowThreadUtils
import com.android.settingslib.widget.BannerMessagePreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when` as whenever
import org.mockito.MockitoAnnotations
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(
    shadows =
        [
            PccAuditLogDownloadPreferenceControllerTest.ShadowBannerMessagePreference::class,
            ShadowThreadUtils::class,
        ]
)
class PccAuditLogDownloadPreferenceControllerTest {

    @Mock private lateinit var viewModel: PccDashboardViewModel
    private lateinit var screen: PreferenceScreen

    private lateinit var context: Context
    private lateinit var controller: PccAuditLogDownloadPreferenceController
    private lateinit var category: PreferenceCategory
    private lateinit var banner: BannerMessagePreference

    private val auditModeStatusLiveData = MutableLiveData<Int>()
    private val auditLogMetadataLiveData = MutableLiveData<AuditLogMetadata>()
    private val downloadButtonEnabledLiveData = MutableLiveData<Boolean>()

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        context = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()

        whenever(viewModel.auditModeStatusLiveData).thenReturn(auditModeStatusLiveData)
        whenever(viewModel.auditLogMetadataLiveData).thenReturn(auditLogMetadataLiveData)
        whenever(viewModel.downloadButtonEnabledLiveData).thenReturn(downloadButtonEnabledLiveData)

        controller =
            PccAuditLogDownloadPreferenceController(context, PccDashboardFragment.PREF_KEY_BANNER)
                .apply { init(viewModel) }

        val preferenceManager = PreferenceManager(context)
        screen = preferenceManager.createPreferenceScreen(context)

        category =
            PreferenceCategory(context).apply {
                key = PccDashboardFragment.PREF_KEY_DOWNLOAD_CATEGORY
            }
        screen.addPreference(category)

        banner =
            BannerMessagePreference(context).apply { key = PccDashboardFragment.PREF_KEY_BANNER }
        category.addPreference(banner)
        controller.onStart(context as FragmentActivity)
    }

    @org.junit.After
    fun tearDown() {
        ShadowThreadUtils.reset()
    }

    @Test
    fun getAvailabilityStatus_returnsAvailable() {
        assertThat(controller.availabilityStatus).isEqualTo(BasePreferenceController.AVAILABLE)
    }

    @Test
    fun updateState_loggingDisabled_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        whenever(viewModel.hasLogs()).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(banner)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun updateState_loggingEnabledAndNoLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(banner)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).hasLogs()
    }

    @Test
    fun updateState_loggingEnabledAndHasLogs_visible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(true)

        controller.displayPreference(screen)
        controller.updateState(banner)

        assertThat(category.isVisible).isTrue()
        verify(viewModel).isLoggingEnabled
        verify(viewModel).hasLogs()
    }

    @Test
    fun updateState_loggingDisabledAndNoLogs_notVisible() {
        whenever(viewModel.isLoggingEnabled).thenReturn(false)
        whenever(viewModel.hasLogs()).thenReturn(false)

        controller.displayPreference(screen)
        controller.updateState(banner)

        assertThat(category.isVisible).isFalse()
        verify(viewModel).isLoggingEnabled
    }

    @Test
    fun updateState_loggingEnabledAndHasLogs_withMetadata_setsFormattedInfoSummary() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(true)

        val metadata =
            AuditLogMetadata.Builder()
                .setLastAuditTimestampMillis(1710000000000L) // Some date
                .setDatabaseSizeBytes(2048)
                .build()
        auditLogMetadataLiveData.value = metadata

        controller.displayPreference(screen)
        controller.updateState(banner)

        assertThat(banner.summary?.toString()).contains("2.05")
    }

    @Test
    fun updateState_loggingEnabledAndHasLogs_noMetadata_showsNoEntriesAndZeroBytes() {
        whenever(viewModel.isLoggingEnabled).thenReturn(true)
        whenever(viewModel.hasLogs()).thenReturn(true)
        auditLogMetadataLiveData.value = null

        controller.displayPreference(screen)
        controller.updateState(banner)

        assertThat(banner.title?.toString())
            .isEqualTo(context.getString(R.string.pcc_audit_log_no_entries))
        assertThat(banner.summary?.toString())
            .isEqualTo(context.getString(R.string.pcc_audit_log_zero_bytes))
    }

    @Test
    fun bannerButtons_positiveButtonClicks_triggersDownload() {
        val fakeUri = Uri.parse("content://media/external/downloads/1")
        val mockProvider = org.mockito.Mockito.mock(android.content.ContentProvider::class.java)
        whenever(mockProvider.insert(any(), any())).thenReturn(fakeUri)
        ShadowContentResolver.registerProviderInternal("media", mockProvider)

        controller.displayPreference(screen)
        val shadowBanner =
            org.robolectric.shadow.api.Shadow.extract<ShadowBannerMessagePreference>(banner)
        shadowBanner.positiveButtonOnClickListener?.onClick(null)

        verify(viewModel).downloadLogs(fakeUri)
    }

    @Test
    fun bannerButtons_negativeButtonClicks_callsViewModelClearLogs() {
        controller.displayPreference(screen)
        val shadowBanner =
            org.robolectric.shadow.api.Shadow.extract<ShadowBannerMessagePreference>(banner)
        shadowBanner.negativeButtonOnClickListener?.onClick(null)

        verify(viewModel).clearLogs()
    }

    @Implements(BannerMessagePreference::class)
    class ShadowBannerMessagePreference {
        @RealObject lateinit var realBanner: BannerMessagePreference

        var positiveButtonOnClickListener: View.OnClickListener? = null
            private set

        var negativeButtonOnClickListener: View.OnClickListener? = null
            private set

        @Implementation
        fun setPositiveButtonOnClickListener(
            listener: View.OnClickListener?
        ): BannerMessagePreference {
            positiveButtonOnClickListener = listener
            return realBanner
        }

        @Implementation
        fun setNegativeButtonOnClickListener(
            listener: View.OnClickListener?
        ): BannerMessagePreference {
            negativeButtonOnClickListener = listener
            return realBanner
        }
    }
}
