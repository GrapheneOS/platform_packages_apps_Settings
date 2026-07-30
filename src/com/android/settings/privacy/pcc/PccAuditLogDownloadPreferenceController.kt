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

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.utils.ThreadUtils
import com.android.settingslib.widget.BannerMessagePreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PccAuditLogDownloadPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key), DefaultLifecycleObserver {
    private var banner: BannerMessagePreference? = null
    private var viewModel: PccDashboardViewModel? = null
    private var parentCategory: PreferenceCategory? = null

    private val stateObserver = Observer<Any?> { banner?.let { updateState(it) } }

    private val buttonEnabledObserver =
        Observer<Boolean> { enabled -> banner?.setPositiveButtonEnabled(enabled) }

    /** Initializes the controller with the shared ViewModel. */
    fun init(viewModel: PccDashboardViewModel?) {
        this.viewModel = viewModel
    }

    override fun onStart(owner: LifecycleOwner) {
        viewModel?.auditModeStatusLiveData?.observe(owner, stateObserver)
        viewModel?.auditLogMetadataLiveData?.observe(owner, stateObserver)
        viewModel?.downloadButtonEnabledLiveData?.observe(owner, buttonEnabledObserver)
    }

    override fun getAvailabilityStatus(): Int = AVAILABLE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        banner = screen.findPreference(preferenceKey)
        parentCategory = banner?.parent as? PreferenceCategory
        banner?.let {
            it.setPositiveButtonText(R.string.pcc_audit_log_viewer_download_button_text)
            it.setPositiveButtonOnClickListener { downloadLogsToDownloadsDirectory() }
            it.setPositiveButtonVisible(true)

            it.setNegativeButtonText(R.string.pcc_audit_log_dashboard_clear_menu)
            it.setNegativeButtonOnClickListener { viewModel?.clearLogs() }
            it.setNegativeButtonVisible(true)
        }
    }

    private fun downloadLogsToDownloadsDirectory() {
        val vm = viewModel ?: return
        val timestamp = SimpleDateFormat(TIMESTAMP_PATTERN, Locale.US).format(Date())
        val filename = "pcc_audit_logs_$timestamp.json"

        ThreadUtils.postOnBackgroundThread {
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_JSON)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }

            val uri =
                mContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)

            ThreadUtils.postOnMainThread {
                if (uri != null) {
                    vm.downloadLogs(uri)
                }
            }
        }
    }

    override fun updateState(preference: Preference) {
        val banner = preference as? BannerMessagePreference ?: return
        val vm = viewModel
        val shouldShow = vm?.isLoggingEnabled == true && vm.hasLogs()

        banner.isVisible = shouldShow
        val category = parentCategory ?: (banner.parent as? PreferenceCategory)
        category?.isVisible = shouldShow

        if (shouldShow) {
            val metadata = vm.auditLogMetadataLiveData.value
            if (metadata != null && metadata.lastAuditTimestampMillis > 0) {
                banner.setTitle(mContext.getString(R.string.pcc_audit_log_download_banner_title))
                val lastAuditTime = metadata.lastAuditTimestampMillis
                val dateStr =
                    DateUtils.formatDateTime(
                        mContext,
                        lastAuditTime,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
                    )
                banner.setSummary(
                    mContext.getString(
                        R.string.pcc_audit_log_metadata_info,
                        dateStr,
                        Formatter.formatFileSize(mContext, metadata.databaseSizeBytes),
                    )
                )
            } else {
                banner.setTitle(mContext.getString(R.string.pcc_audit_log_no_entries))
                banner.setSummary(mContext.getString(R.string.pcc_audit_log_zero_bytes))
            }
        }
    }

    companion object {
        private const val TAG = "PccAuditLogDownloadPrefCtrl"
        private const val TIMESTAMP_PATTERN = "yyyyMMdd_HHmmss"
        private const val MIME_TYPE_JSON = "application/json"
    }
}
