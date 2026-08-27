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

import android.app.Application
import android.app.settings.SettingsEnums
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModelProvider
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment

/** Fragment displaying the full list of PCC audit logs grouped by date category. */
class AuditLogViewerFragmentKotlin : DashboardFragment() {

    @VisibleForTesting @JvmField var wrapper: PccSandboxManagerWrapper? = null

    @VisibleForTesting @JvmField var viewModelFactory: ViewModelProvider.Factory? = null

    @VisibleForTesting @JvmField var doNotFinishActivity = false

    private var viewModel: PccDashboardViewModel? = null

    override fun getMetricsCategory(): Int = SettingsEnums.PCC_AUDIT_LOG_VIEWER

    override fun getPreferenceScreenResId(): Int = R.xml.pcc_audit_log_viewer_details_kotlin

    override fun getLogTag(): String = TAG

    override fun onAttach(context: Context) {
        super.onAttach(context)

        if (wrapper == null) {
            wrapper = PccSandboxManagerWrapper(context)
        }

        if (viewModelFactory == null) {
            viewModelFactory =
                PccDashboardViewModelKotlinImpl.Factory(
                    context.applicationContext as Application,
                    wrapper!!,
                )
        }
        viewModel =
            ViewModelProvider(this, viewModelFactory!!)
                .get(PccDashboardViewModelKotlinImpl::class.java)

        use(AuditLogViewerDetailsController::class.java).init(viewModel, arguments)
    }

    override fun onResume() {
        super.onResume()
        updateTitleFromArgs()
    }

    override fun onStop() {
        super.onStop()
        val act = activity ?: return
        if (!act.isChangingConfigurations && !doNotFinishActivity) {
            act.finish()
        }
    }

    private fun updateTitleFromArgs() {
        val dateTitle = arguments?.getString(EXTRA_DATE_TITLE)
        if (!dateTitle.isNullOrEmpty()) {
            activity?.title = dateTitle
            preferenceScreen?.title = dateTitle
        }
    }

    companion object {
        private const val TAG = "AuditLogViewerFragment"
        const val PREF_KEY_LOG_VIEWER_SCREEN = "pcc_audit_log_viewer_details_screen"
        const val PREF_KEY_LOG_VIEWER_SUMMARY = "pcc_log_viewer_summary"

        const val EXTRA_DATE_EPOCH_DAY = "extra_date_epoch_day"
        const val EXTRA_DATE_TITLE = "extra_date_title"
    }
}
