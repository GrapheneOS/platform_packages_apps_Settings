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
import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import android.text.TextUtils
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModelProvider
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.flags.Flags
import com.android.settings.privacy.pcc.PccLoggingTogglePreferenceController.Companion.CONFIRM_DISABLE_LOGGING_REQUEST_KEY
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable

/**
 * Fragment for displaying controls for PCC (Private Compute Core) audit logs backed by
 * PccDashboardViewModel using PreferenceControllers.
 */
@SearchIndexable
class PccDashboardFragmentKotlin :
    DashboardFragment(), PccConfirmDialogFragment.PccConfirmationListener {

    @VisibleForTesting @JvmField var viewModelFactory: ViewModelProvider.Factory? = null

    private var dashboardViewModel: PccDashboardViewModel? = null

    override fun getMetricsCategory(): Int = SettingsEnums.PCC_AUDIT_LOG_VIEWER

    override fun getPreferenceScreenResId(): Int = R.xml.pcc_audit_log_dashboard_kotlin

    override fun getLogTag(): String = TAG

    override fun onAttach(context: Context) {
        super.onAttach(context)

        if (viewModelFactory == null) {
            val wrapper = PccSandboxManagerWrapper(context)
            viewModelFactory =
                PccDashboardViewModelKotlinImpl.Factory(requireActivity().application, wrapper)
        }
        dashboardViewModel =
            ViewModelProvider(this, viewModelFactory!!)
                .get(PccDashboardViewModelKotlinImpl::class.java)

        use(PccLoggingTogglePreferenceController::class.java).init(dashboardViewModel, this)
        use(PccLoggingScopePreferenceController::class.java).init(dashboardViewModel)
        use(PccAuditLogDownloadPreferenceController::class.java).init(dashboardViewModel)
        use(PccAuditLogSummaryPreferenceController::class.java).init(dashboardViewModel)
        use(PccNoLogsPreferenceController::class.java).init(dashboardViewModel)
    }

    override fun onStart() {
        super.onStart()
        requireActivity().setTitle(R.string.pcc_audit_log_dashboard_title)
    }

    override fun onCreate(icicle: Bundle?) {
        super.onCreate(icicle)
        observeStatusMessages()
    }

    private fun observeStatusMessages() {
        dashboardViewModel?.statusMessageLiveData?.observe(this) { message ->
            if (!TextUtils.isEmpty(message)) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                dashboardViewModel?.clearStatusMessage()
            }
        }
    }

    override fun onConfirm(requestKey: String) {
        if (requestKey == CONFIRM_DISABLE_LOGGING_REQUEST_KEY) {
            dashboardViewModel?.setAuditModeStatus(PccSandboxManager.STATUS_OFF)
        }
    }

    companion object {
        private const val TAG = "PccDashboardFragment"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            object : BaseSearchIndexProvider(R.xml.pcc_audit_log_dashboard_kotlin) {
                override fun isPageSearchEnabled(context: Context): Boolean {
                    return Flags.pccKotlinMigrationEnabled() &&
                        Flags.privacyDashboardPccAuditLogsEnabled() &&
                        android.app.privatecompute.flags.Flags.enablePccAuditabilityUpdates()
                }
            }
    }
}
